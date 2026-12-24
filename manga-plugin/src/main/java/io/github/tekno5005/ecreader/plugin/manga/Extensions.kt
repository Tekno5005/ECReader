/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 *
 * Denetim ve yükleme adımları Mihon'un (v0.21.3, Apache-2.0) ExtensionLoader sınıfından uyarlandı.
 */
package io.github.tekno5005.ecreader.plugin.manga

import android.app.Application
import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import eu.kanade.tachiyomi.source.Source
import eu.kanade.tachiyomi.source.SourceFactory
import eu.kanade.tachiyomi.source.online.HttpSource
import mihon.data.dalvik.DelegateLastClassLoaderCompat
import uy.kohesive.injekt.Injekt
import uy.kohesive.injekt.api.InjektScope
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest

/** Bir site eklentisi paketinin kimliği. */
class ExtensionPackage(
    val file: File,
    val packageName: String,
    val name: String,
    val versionName: String,
    val versionCode: Long,
    /** İmza sertifikalarının SHA-256 özetleri. */
    val signatures: Set<String>,
    val sourceClasses: List<String>,
)

/** Eklentideki bir site. Adı ve kimliği eklentinin kodundan gelir; hatası yüklenirken çıksın diye burada okunur. */
class Site(val source: HttpSource) {
    val id: String = source.id.toString()
    val label: String = source.name + when (val language = source.lang) {
        "all" -> " (çok dilli)"
        "", "other" -> ""
        else -> " (${language.uppercase()})"
    }
}

/** Kurulu eklenti; yüklenemediyse [sites] boştur ve nedeni [error] söyler. */
class InstalledExtension(val info: ExtensionPackage, val sites: List<Site>, val error: String?)

/** Kullanıcının seçtiği Mihon site eklentilerini uygulamanın özel klasöründe tutar ve yükler. */
class Extensions private constructor(private val app: Application) {
    private val dir = File(app.filesDir, "extensions")
    private var loaded: List<InstalledExtension>? = null

    init {
        Injekt = InjektScope(InjektBindings(app))
    }

    /** İlk çağrı eklentileri yükler; ana iş parçacığından çağrılmaz. */
    @Synchronized
    fun all(): List<InstalledExtension> = loaded ?: dir.listFiles().orEmpty()
        .map { File(it, FILE) }
        .filter { it.isFile }
        .mapNotNull { file ->
            try {
                load(read(file))
            } catch (e: MangaException) {
                null // kurulurken denetlendi; ancak dosya bozulduysa olur
            }
        }
        .sortedBy { it.info.name.lowercase() }
        .also { loaded = it }

    fun installed(packageName: String): ExtensionPackage? = all().firstOrNull { it.info.packageName == packageName }?.info

    /**
     * Seçilen dosyayı kurulmaya hazırlar; kullanıcı onaylayınca [install], vazgeçince [discard] çağrılır.
     *
     * @throws MangaException paket kurulamaz
     */
    fun prepare(input: InputStream): ExtensionPackage {
        val staged = File(app.filesDir, STAGED)
        staged.delete()
        try {
            staged.outputStream().use { out ->
                // Android 14, yazılabilir dosyadan kod yüklemez; izin içerik yazılmadan kaldırılır.
                if (!staged.setReadOnly()) throw IOException("Dosya salt okunur yapılamadı")
                input.copyTo(out)
            }
            val info = read(staged)
            val current = installed(info.packageName) ?: return info
            if (info.signatures != current.signatures) {
                throw MangaException("Bu paketin imzası kurulu olandan farklı; güncelleme yapılmadı.")
            }
            if (info.versionCode < current.versionCode) {
                throw MangaException("Kurulu sürüm (${current.versionName}) bundan daha yeni.")
            }
            return info
        } catch (e: IOException) {
            staged.delete()
            throw e
        }
    }

    fun discard(info: ExtensionPackage) {
        info.file.delete()
    }

    /** [info]: [prepare] sonucu. */
    @Synchronized
    fun install(info: ExtensionPackage): InstalledExtension {
        val target = File(File(dir, info.packageName), FILE)
        target.parentFile?.mkdirs()
        if (!info.file.renameTo(target)) throw IOException("Eklenti kaydedilemedi")
        loaded = null
        return all().first { it.info.packageName == info.packageName }
    }

    @Synchronized
    fun remove(packageName: String) {
        val current = installed(packageName) ?: return
        current.file.parentFile?.deleteRecursively()
        loaded = null
    }

    /** @throws MangaException dosya, bu eklentinin çalıştırabileceği bir site eklentisi değil */
    @Suppress("DEPRECATION")
    private fun read(file: File): ExtensionPackage {
        val flags = PackageManager.GET_CONFIGURATIONS or PackageManager.GET_META_DATA or PackageManager.GET_SIGNATURES or
            (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) PackageManager.GET_SIGNING_CERTIFICATES else 0)
        val info = app.packageManager.getPackageArchiveInfo(file.path, flags)
            ?: throw MangaException("Seçilen dosya bir uygulama paketi (APK) değil.")
        if (info.reqFeatures.orEmpty().none { it.name == FEATURE }) {
            throw MangaException("Bu paket bir Mihon site eklentisi değil.")
        }
        val meta = info.applicationInfo?.metaData ?: Bundle.EMPTY
        // 1.4 eklentileri sürümü ayrıca bildirmez: "1.4.12" sürüm adının başıdır.
        val lib = meta.getFloat(META_LIB).takeIf { it != 0f }?.toString()
            ?: info.versionName.orEmpty().substringBeforeLast('.').takeIf { it.toDoubleOrNull() != null }
        if (lib !in LIB_VERSIONS) {
            throw MangaException(
                "Bu eklenti uyumsuz: " + (lib?.let { "eklenti sürümü $it" } ?: "eklenti sürümü belirtilmemiş") +
                    ", desteklenen sürümler ${LIB_VERSIONS.joinToString(" ve ")}.",
            )
        }
        val signatures = signatures(info)
        if (signatures.isEmpty()) throw MangaException("Paketin imzası doğrulanamadı.")
        val classes = meta.getString(META_CLASS).orEmpty().split(';').map { it.trim() }.filter { it.isNotEmpty() }
        if (classes.isEmpty()) throw MangaException("Bu eklentide kaynak bulunamadı.")
        return ExtensionPackage(
            file = file,
            packageName = info.packageName,
            name = meta.getString(META_NAME) ?: label(info, file) ?: info.packageName,
            versionName = info.versionName.orEmpty(),
            versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else info.versionCode.toLong(),
            signatures = signatures,
            sourceClasses = classes.map { if (it.startsWith(".")) info.packageName + it else it },
        )
    }

    /** 1.4 eklentileri adını uygulama etiketinde "Tachiyomi: Site" biçiminde taşır. */
    private fun label(info: PackageInfo, file: File): String? = info.applicationInfo?.let { application ->
        application.sourceDir = file.path // kurulu olmayan paketin etiketi ancak dosyası bilinirse okunur
        application.publicSourceDir = file.path
        app.packageManager.getApplicationLabel(application).toString().substringAfter("Tachiyomi: ")
    }

    @Suppress("DEPRECATION")
    private fun signatures(info: PackageInfo): Set<String> {
        val signers = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.signingInfo?.apkContentsSigners
        } else {
            info.signatures
        }
        return signers.orEmpty().mapTo(sortedSetOf()) { signer ->
            MessageDigest.getInstance("SHA-256").digest(signer.toByteArray()).joinToString("") { "%02x".format(it) }
        }
    }

    /** Eklentinin hatası yalnızca kendisini etkiler. */
    private fun load(info: ExtensionPackage): InstalledExtension = try {
        val loader = DelegateLastClassLoaderCompat(info.file.path, null, Extensions::class.java.classLoader!!)
        val sites = info.sourceClasses.flatMap { name ->
            when (val o = Class.forName(name, false, loader).getDeclaredConstructor().newInstance()) {
                is Source -> listOf(o)
                is SourceFactory -> o.createSources()
                else -> throw MangaException("$name bir kaynak değil")
            }
        }.filterIsInstance<HttpSource>().map(::Site)
        InstalledExtension(info, sites, if (sites.isEmpty()) "Eklentide internet kaynağı yok." else null)
    } catch (e: Throwable) {
        val cause = generateSequence(e) { it.cause }.last()
        InstalledExtension(info, emptyList(), "Yüklenemedi: ${cause.javaClass.simpleName}: ${cause.message}")
    }

    companion object {
        private const val FILE = "extension.apk"
        private const val STAGED = "secilen.apk"
        private const val FEATURE = "tachiyomi.extension"
        private const val META_CLASS = "tachiyomi.extension.class"
        private const val META_NAME = "tachiyomix.name"
        private const val META_LIB = "tachiyomix.extensionLib"
        private val LIB_VERSIONS = listOf("1.4", "1.6")

        private var instance: Extensions? = null

        @Synchronized
        fun get(context: Context): Extensions =
            instance ?: Extensions(context.applicationContext as Application).also { instance = it }
    }
}
