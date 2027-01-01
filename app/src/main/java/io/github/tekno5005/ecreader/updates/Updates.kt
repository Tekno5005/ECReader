/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.updates

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.Signature
import android.text.format.Formatter
import androidx.annotation.StringRes
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.AppLanguage
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.plugins.PluginRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/** Mesajı kullanıcıya gösterilir. */
class UpdateException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Her sürümde kendi APK'sı olan parça: uygulama ve eklentileri. Dosya adlarını .github/workflows/surum.yml verir. */
enum class ReleasePart(
    val packageName: String,
    /** Depodaki klasörü; sürüm kodu oradaki build.gradle.kts dosyasından okunur. */
    val module: String,
    /** APK adının sürümden önceki bölümü. */
    val fileName: String,
    @StringRes private val titleId: Int,
    @StringRes private val aboutId: Int?,
) {
    APP("io.github.tekno5005.ecreader", "app", "ECReader", R.string.app_name, aboutId = null),
    STUDY(
        "io.github.tekno5005.ecreader.plugin.calis", "calis-plugin", "ECReader-calis-eklentisi",
        R.string.part_study, R.string.part_study_about,
    ),
    MANGA(PluginRepository.MANGA, "manga-plugin", "ECReader-manga-eklentisi", R.string.part_manga, R.string.part_manga_about),
    LNCRAWL(PluginRepository.LNCRAWL, "lncrawl-plugin", "ECReader-lncrawl-eklentisi", R.string.part_lncrawl, R.string.part_lncrawl_about),
    ;

    val title: String get() = string(titleId)

    /** Eklentinin ne yaptığı; uygulamanın kendisinde null. */
    val about: String? get() = aboutId?.let { string(it) }
}

class ReleaseFile(val address: String, val size: Long, val versionCode: Long)

/** GitHub'da yayımlanan sürüm. */
class Release(
    val version: String,
    /** Markdown. */
    val notes: String,
    /** [ReleasePart.APP] her zaman vardır. */
    val files: Map<ReleasePart, ReleaseFile>,
)

/** Cihazda kurulu uygulama ya da eklenti. */
class InstalledPart(
    val versionName: String?,
    val versionCode: Long,
    /** Yayımlanan sürümlerin anahtarıyla imzalı; değilse (deneme APK'sı) yayımlanan sürüm üstüne kurulamaz. */
    val official: Boolean,
)

/**
 * Uygulamanın ve eklentilerinin yeni sürümünü GitHub'daki Releases sayfasından alır. Yalnızca kullanıcı "Denetle"ye ya da
 * "İndir ve kur"a basınca internete çıkar; arka planda denetim yoktur. Ön sürümler (pre-release) sunulmaz. Kuran,
 * Android'in kendi kurucusudur; ona yalnızca paket adı, sürümü ve imzası beklenen dosya verilir.
 */
class Updates(private val context: Context) {
    private val dir = File(context.cacheDir, "updates")

    /**
     * Ön sürüm olmayan en yeni sürüm.
     *
     * @throws UpdateException
     */
    suspend fun latest(): Release = withContext(Dispatchers.IO) {
        try {
            val answer = JSONObject(text("https://api.github.com/repos/$REPOSITORY/releases/latest"))
            val tag = answer.getString("tag_name")
            if (!TAG.matches(tag)) throw JSONException("tag_name: $tag")
            val version = tag.removePrefix("v")
            val assets = answer.getJSONArray("assets")
            val sizes = (0 until assets.length()).map(assets::getJSONObject).associate { it.getString("name") to it.getLong("size") }
            val files = coroutineScope {
                ReleasePart.entries.mapNotNull { part ->
                    val name = "${part.fileName}-$version.apk"
                    sizes[name]?.let { size ->
                        async { part to ReleaseFile("https://github.com/$REPOSITORY/releases/download/$tag/$name", size, versionCode(part, tag)) }
                    }
                }.awaitAll().toMap()
            }
            if (ReleasePart.APP !in files) throw JSONException("assets: ${sizes.keys}")
            Release(version, if (answer.isNull("body")) "" else answer.getString("body"), files)
        } catch (e: JSONException) {
            throw UpdateException(string(R.string.github_unreadable), e)
        }
    }

    /** Dosya adındaki sürüm uygulamanınkidir; eklentinin yenilenip yenilenmediğini sürüm kodu söyler, o da yalnızca kaynak koddadır. */
    private suspend fun versionCode(part: ReleasePart, tag: String): Long {
        val build = text("https://raw.githubusercontent.com/$REPOSITORY/$tag/${part.module}/build.gradle.kts")
        return VERSION_CODE.find(build)?.groupValues?.get(1)?.toLong() ?: throw JSONException("versionCode: ${part.module}")
    }

    /** Cihazda kurulu olanlar. */
    suspend fun installed(): Map<ReleasePart, InstalledPart> = withContext(Dispatchers.IO) {
        ReleasePart.entries.mapNotNull { part -> installed(part)?.let { part to it } }.toMap()
    }

    private fun installed(part: ReleasePart): InstalledPart? = try {
        val info = context.packageManager.getPackageInfo(part.packageName, 0)
        InstalledPart(
            versionName = info.versionName,
            versionCode = PackageInfoCompat.getLongVersionCode(info),
            official = isOfficial(PackageInfoCompat.getSignatures(context.packageManager, part.packageName)),
        )
    } catch (e: PackageManager.NameNotFoundException) {
        null
    }

    /**
     * APK'yı indirip denetler; denetimden geçmiş dosya duruyorsa yeniden indirmez.
     *
     * @param onProgress 0-1; arka plandan çağrılır
     * @throws UpdateException
     */
    suspend fun download(part: ReleasePart, file: ReleaseFile, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val apk = File(dir, "${part.module}-${file.versionCode}.apk")
        if (apk.exists()) return@withContext apk
        filesOf(part).forEach { it.delete() }
        // Android kurarken bir kopya daha çıkarır.
        if (context.cacheDir.usableSpace < 2 * file.size) {
            throw UpdateException(string(R.string.update_no_space, Formatter.formatShortFileSize(AppLanguage.context, 2 * file.size)))
        }
        val partial = File(dir, "${part.module}-partial.apk")
        try {
            request(file.address) { input -> save(input, partial, file.size, onProgress) }
            verify(partial, part, file)
            if (!partial.renameTo(apk)) throw UpdateException(string(R.string.update_not_saved))
        } finally {
            partial.delete()
        }
        apk
    }

    private suspend fun save(input: InputStream, to: File, size: Long, onProgress: (Float) -> Unit) {
        dir.mkdirs()
        to.outputStream().use { output ->
            val buffer = ByteArray(64 * 1024)
            var done = 0L
            while (true) {
                // Ekran kapanınca indirme de durur.
                currentCoroutineContext().ensureActive()
                val n = input.read(buffer)
                if (n < 0) break
                done += n
                if (done > size) break
                output.write(buffer, 0, n)
                onProgress(done.toFloat() / size)
            }
            if (done != size) throw IOException("$done / $size")
        }
    }

    /** Android, kurulu uygulamanın üstüne başka imzayla kurmaz; ilk kez kurulan eklentinin imzasına ise yalnızca burada bakılır. */
    @SuppressLint("PackageManagerGetSignatures") // Android 10 ve öncesi dosyanın imzasını yalnızca GET_SIGNATURES ile verir.
    @Suppress("DEPRECATION")
    private fun verify(apk: File, part: ReleasePart, file: ReleaseFile) {
        val info = context.packageManager.getPackageArchiveInfo(apk.path, PackageManager.GET_SIGNATURES)
        val expected = info != null && info.packageName == part.packageName &&
            PackageInfoCompat.getLongVersionCode(info) == file.versionCode && isOfficial(info.signatures.orEmpty().toList())
        if (!expected) throw UpdateException(string(R.string.update_rejected))
    }

    private fun isOfficial(signatures: List<Signature>): Boolean = signatures.singleOrNull()?.let { signature ->
        MessageDigest.getInstance("SHA-256").digest(signature.toByteArray()).joinToString("") { "%02x".format(it) } == CERTIFICATE
    } ?: false

    /** Android'in kurucusu. ECReader'a uygulama kurma izni verilmemişse kullanıcıya önce onun ayarını gösterir. */
    fun installIntent(apk: File): Intent = Intent(Intent.ACTION_VIEW)
        .setDataAndType(FileProvider.getUriForFile(context, "io.github.tekno5005.ecreader.updates", apk), "application/vnd.android.package-archive")
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

    /** Kurulmuş dosyaları siler. Uygulama kendini güncellerken kapandığı için her öne gelişte bakılır. */
    suspend fun deleteInstalled() = withContext(Dispatchers.IO) {
        if (!dir.exists()) return@withContext
        installed().forEach { (part, app) ->
            filesOf(part).filter { file ->
                val version = file.name.removePrefix("${part.module}-").removeSuffix(".apk").toLongOrNull()
                version != null && version <= app.versionCode
            }.forEach { it.delete() }
        }
    }

    private fun filesOf(part: ReleasePart): List<File> = dir.listFiles().orEmpty().filter { it.name.startsWith("${part.module}-") }

    private suspend fun text(address: String): String = request(address) { input ->
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(16 * 1024)
        while (true) {
            val n = input.read(buffer)
            if (n < 0) break
            out.write(buffer, 0, n)
            if (out.size() > MAX_TEXT_BYTES) throw IOException(string(R.string.answer_too_large))
        }
        out.toByteArray().decodeToString()
    }

    private suspend fun <T> request(address: String, read: suspend (InputStream) -> T): T {
        // Yönlendirme izlenir (dosyalar githubusercontent.com'da durur); HttpURLConnection https'ten http'ye geçmez.
        val c = URL(address).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 20_000
            // Varsayılan değer telefonun modelini de yazar.
            c.setRequestProperty("User-Agent", "ECReader")
            return when (val code = c.responseCode) {
                200 -> c.inputStream.use { read(it) }
                403, 429 -> throw UpdateException(string(R.string.github_busy))
                else -> throw UpdateException(string(R.string.github_failed, code))
            }
        } catch (e: IOException) {
            throw UpdateException(string(R.string.github_unreachable), e)
        } finally {
            c.disconnect()
        }
    }

    private companion object {
        const val REPOSITORY = "Tekno5005/ECReader"

        /** Yayımlanan bütün APK'ların imza sertifikasının SHA-256'sı; .github/workflows/surum.yml içindeki SERTIFIKA ile aynıdır. */
        const val CERTIFICATE = "3a0befe58a1f694fb2e7f4206dab5fb6e9ec19eb1c1f32836d692d40ef38af45"
        val TAG = Regex("""v\d+(\.\d+)*""")
        val VERSION_CODE = Regex("""^ *versionCode = (\d{1,9})$""", RegexOption.MULTILINE)
        const val MAX_TEXT_BYTES = 1024 * 1024
    }
}
