/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugins

import android.content.ComponentName
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ComponentInfo
import android.content.pm.PackageManager
import android.content.pm.ProviderInfo
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.RemoteException
import android.util.LruCache
import androidx.core.content.pm.PackageInfoCompat
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.offline.OfflineBooks
import io.github.tekno5005.ecreader.plugin.api.ChapterContent
import io.github.tekno5005.ecreader.plugin.api.ChapterImages
import io.github.tekno5005.ecreader.plugin.api.ChapterItem
import io.github.tekno5005.ecreader.plugin.api.DownloadedChapter
import io.github.tekno5005.ecreader.plugin.api.NovelDetails
import io.github.tekno5005.ecreader.plugin.api.NovelSummary
import io.github.tekno5005.ecreader.plugin.api.PluginContract
import io.github.tekno5005.ecreader.plugin.api.PluginInfo
import io.github.tekno5005.ecreader.plugin.api.PluginJson
import io.github.tekno5005.ecreader.plugin.api.SearchPage
import io.github.tekno5005.ecreader.plugin.api.StudyColors
import io.github.tekno5005.ecreader.plugin.api.StudyContract
import io.github.tekno5005.ecreader.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.zip.GZIPInputStream

class PluginException(message: String) : RuntimeException(message)

enum class PluginKind {
    /** Kitap getirir. Bkz. [PluginContract]. */
    SOURCE,

    /** "Sözlüğüm"deki kelimeleri öğretir. Bkz. [StudyContract]. */
    STUDY,
}

/** Cihazda kurulu bir eklenti APK'sı. */
data class InstalledPlugin(
    val packageName: String,
    val kind: PluginKind,
    /** Kaynakta ContentProvider'ın authority'si, çalışma eklentisinde Activity'nin sınıf adı. */
    val entry: String,
    val label: String,
    val versionName: String?,
    val apiVersion: Int,
    /** İmza sertifikasının SHA-256'sı (onaltılık). Güncellemede imza değişirse eklenti devre dışı kalır. */
    val certSha256: String,
) {
    /** Türü de taşır: kitap getirmesine izin verilen eklenti güncellenip sözlüğe kendiliğinden erişemesin. */
    val trustKey: String get() = "$packageName:$certSha256" + if (kind == PluginKind.STUDY) ":study" else ""
    val compatible: Boolean get() = apiVersion == PluginContract.API_VERSION
}

/**
 * Eklentileri bulur, kullanıcı onayını (güven) tutar ve çağrıları yapar.
 *
 * Eklenti kodu ECReader sürecine yüklenmez: eklenti kendi sürecinde ContentProvider
 * olarak çalışır, ECReader [ContentResolver] üzerinden çağırır ve yalnızca JSON alır.
 * Çalışma eklentisi tersine kendi ekranından ECReader'ı çağırır (bkz. vocabulary/StudyWordsProvider.kt).
 */
class PluginRepository(
    private val context: Context,
    private val settings: SettingsRepository,
    offline: () -> OfflineBooks,
) {
    private val offline by lazy(offline)

    val trusted: Flow<Set<String>> = settings.trustedPlugins

    private val novelCache = LruCache<String, NovelDetails>(16)
    private val searches = HashMap<String, SourceSearch>()
    private val coverDir = File(context.cacheDir, "plugin_covers")
    private val coverSlots = Semaphore(4)
    private val missingCovers = ConcurrentHashMap<String, Long>()
    private val progress = context.getSharedPreferences("plugin_progress", Context.MODE_PRIVATE)

    /** Bölüm içinde kalınan yerler. */
    val positions = ChapterPositions(context)

    private val filterPrefs = context.getSharedPreferences("plugin_filters", Context.MODE_PRIVATE)

    /** Kaynakta seçili arama filtreleri. */
    fun filters(pkg: String): Set<String> = filterPrefs.getStringSet(pkg, null)?.toSet().orEmpty()

    fun setFilters(pkg: String, filters: Set<String>) = filterPrefs.edit().putStringSet(pkg, filters).apply()

    /** Kaynağın arama durumu; kitap açılıp geri dönülünce sonuçlar durur. Yalnızca ana iş parçacığından. */
    fun searchState(pkg: String): SourceSearch = searches.getOrPut(pkg) { SourceSearch(this, pkg) }

    /** Eklentinin ayar ekranı; yoksa null. */
    fun settingsIntent(pkg: String): Intent? {
        val intent = Intent(PluginContract.ACTION_SETTINGS).setPackage(pkg)
        return intent.resolveActivity(context.packageManager)?.let { intent.setComponent(it) }
    }

    /** Web romanda en son açılan bölümün sırası. */
    fun lastChapter(pkg: String, novelUrl: String): Int? =
        progress.getInt("$pkg|$novelUrl", -1).takeIf { it >= 0 }

    fun setLastChapter(pkg: String, novelUrl: String, index: Int) =
        progress.edit().putInt("$pkg|$novelUrl", index).apply()

    suspend fun discover(): List<InstalledPlugin> = withContext(Dispatchers.IO) {
        val pm = context.packageManager
        val sources = pm.providers(PluginContract.ACTION).mapNotNull { p ->
            val authority = p.authority?.split(';')?.firstOrNull() ?: return@mapNotNull null
            installed(pm, p, PluginKind.SOURCE, authority)
        }
        val studies = pm.activities(StudyContract.ACTION).mapNotNull { installed(pm, it, PluginKind.STUDY, it.name) }
        // Bir APK'da birden çok kaynak olabilir.
        (sources + studies).sortedBy { it.label.lowercase() }.distinctBy { it.packageName to it.kind }
    }

    private fun PackageManager.providers(action: String): List<ProviderInfo> {
        val found = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            queryIntentContentProviders(Intent(action), PackageManager.ResolveInfoFlags.of(PackageManager.GET_META_DATA.toLong()))
        } else {
            @Suppress("DEPRECATION")
            queryIntentContentProviders(Intent(action), PackageManager.GET_META_DATA)
        }
        return found.mapNotNull { it.providerInfo }
    }

    private fun PackageManager.activities(action: String): List<ActivityInfo> {
        val found = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            queryIntentActivities(Intent(action), PackageManager.ResolveInfoFlags.of(PackageManager.GET_META_DATA.toLong()))
        } else {
            @Suppress("DEPRECATION")
            queryIntentActivities(Intent(action), PackageManager.GET_META_DATA)
        }
        return found.mapNotNull { it.activityInfo }
    }

    private fun installed(pm: PackageManager, c: ComponentInfo, kind: PluginKind, entry: String): InstalledPlugin? {
        if (!c.exported || c.packageName == context.packageName) return null
        val cert = try {
            PackageInfoCompat.getSignatures(pm, c.packageName).firstOrNull()?.toByteArray()?.let(::sha256)
        } catch (e: PackageManager.NameNotFoundException) {
            null
        } ?: return null
        val version = try {
            pm.getPackageInfo(c.packageName, 0).versionName
        } catch (e: PackageManager.NameNotFoundException) {
            null
        }
        @Suppress("DEPRECATION")
        val api = c.metaData?.get(PluginContract.META_API)?.toString()?.toIntOrNull() ?: 0
        return InstalledPlugin(
            packageName = c.packageName,
            kind = kind,
            entry = entry,
            label = c.loadLabel(pm).toString(),
            versionName = version,
            apiVersion = api,
            certSha256 = cert,
        )
    }

    suspend fun setTrusted(plugin: InstalledPlugin, trusted: Boolean) =
        settings.setPluginTrusted(plugin.trustKey, trusted)

    /** Kurulu, uyumlu ve etkin eklentiler; kullanıcı eklentiyi açıp kapattıkça yeniden bildirilir. */
    val enabled: Flow<List<InstalledPlugin>> = trusted.map { keys -> discover().filter { it.compatible && it.trustKey in keys } }

    /** Yalnızca kurulu, uyumlu ve kullanıcının (aynı imzayla) etkinleştirdiği eklenti. */
    private suspend fun authorityFor(packageName: String): String {
        val plugin = discover().firstOrNull { it.kind == PluginKind.SOURCE && it.packageName == packageName }
            ?: throw PluginException(string(R.string.plugin_not_installed))
        if (!plugin.compatible) throw PluginException(string(R.string.plugin_incompatible, plugin.apiVersion))
        if (plugin.trustKey !in trusted.first()) throw PluginException(string(R.string.plugin_not_enabled))
        return plugin.entry
    }

    /** Etkin çalışma eklentisi. İlerlemenin biçimi eklentiye özgü olduğundan aynı anda yalnızca biri (ilk bulunan) kullanılır. */
    suspend fun studyPlugin(): InstalledPlugin? {
        val keys = trusted.first()
        return discover().firstOrNull { it.kind == PluginKind.STUDY && it.compatible && it.trustKey in keys }
    }

    /** @throws PluginException [packageName] etkin çalışma eklentisi değil */
    suspend fun requireStudyPlugin(packageName: String?) {
        val active = studyPlugin() ?: throw PluginException(string(R.string.plugin_not_enabled_open))
        if (active.packageName != packageName) {
            throw PluginException(string(R.string.plugin_other_study_active, active.label))
        }
    }

    /** Çalışma eklentisinin ekranı. */
    fun studyIntent(plugin: InstalledPlugin, colors: StudyColors): Intent =
        colors.putInto(Intent(StudyContract.ACTION).setComponent(ComponentName(plugin.packageName, plugin.entry)))

    suspend fun info(pkg: String): PluginInfo = PluginJson.info(call(pkg, PluginContract.METHOD_INFO, null))

    suspend fun search(pkg: String, query: String, page: Int, filters: Set<String>): SearchPage {
        val extras = Bundle().apply {
            putInt(PluginContract.EXTRA_PAGE, page)
            putStringArray(PluginContract.EXTRA_FILTERS, filters.toTypedArray())
        }
        return PluginJson.searchPage(call(pkg, PluginContract.METHOD_SEARCH, query, extras))
    }

    /** İndirilmiş kitapta liste telefondan gelir; [refresh] ise kaynaktan alınıp indirilene işlenir. */
    suspend fun novel(pkg: String, url: String, refresh: Boolean = false): NovelDetails {
        val key = "$pkg|$url"
        if (!refresh) (offline.find(pkg, url)?.details() ?: novelCache.get(key))?.let { return it }
        val fresh = PluginJson.novel(call(
            pkg, PluginContract.METHOD_NOVEL, url,
            Bundle().apply { putBoolean(PluginContract.EXTRA_REFRESH, refresh) },
        ))
        novelCache.put(key, fresh)
        return offline.merge(pkg, url, fresh)?.details() ?: fresh
    }

    /** İndirilmişse telefondan, değilse eklentiden. */
    suspend fun chapter(pkg: String, novelUrl: String, chapter: ChapterItem): ChapterContent =
        offline.chapter(pkg, novelUrl, chapter)
            ?: PluginJson.chapter(call(pkg, PluginContract.METHOD_CHAPTER, chapter.url))

    /** Kitabın bölümleri resimli olabilir mi. İndirilmiş kitap metindir; eklentiye sorulmaz. */
    suspend fun imageChapters(pkg: String, novelUrl: String): Boolean {
        if (offline.find(pkg, novelUrl) != null) return false
        return try {
            info(pkg).imageChapters
        } catch (e: PluginException) {
            false // asıl çağrı aynı hatayı gösterir
        }
    }

    /** Bkz. SourcePluginProvider.images. */
    suspend fun images(pkg: String, url: String): ChapterImages? =
        PluginJson.images(call(pkg, PluginContract.METHOD_IMAGES, url))

    /** Hazır resimli bölümün ([ChapterImages.file]) adresi. */
    suspend fun imagesUri(pkg: String, file: String): Uri = Uri.Builder().scheme(ContentResolver.SCHEME_CONTENT)
        .authority(authorityFor(pkg)).appendPath(PluginContract.PATH_IMAGES).appendPath(file).build()

    /** Bkz. SourcePluginProvider.download. */
    suspend fun download(pkg: String, urls: List<String>, fresh: Boolean): List<DownloadedChapter> {
        val extras = Bundle().apply { putBoolean(PluginContract.EXTRA_FRESH, fresh) }
        return PluginJson.downloads(call(pkg, PluginContract.METHOD_DOWNLOAD, PluginJson.urls(urls).toString(), extras))
    }

    /** [block] boyunca eklentinin süreci açık tutulur. */
    suspend fun <T> connected(pkg: String, block: suspend () -> T): T {
        val client = try {
            context.contentResolver.acquireUnstableContentProviderClient(authorityFor(pkg))
        } catch (e: PluginException) {
            null // çağrılar aynı hatayı kullanıcıya gösterilecek biçimde verir
        }
        return try {
            block()
        } finally {
            client?.close()
        }
    }

    suspend fun details(pkg: String, urls: List<String>): List<NovelSummary> =
        PluginJson.summaries(call(pkg, PluginContract.METHOD_DETAILS, PluginJson.urls(urls).toString()))

    /** Kapağı eklentiden alır ve önbellekte saklar; internete eklenti çıkar. Kapak yoksa null. */
    suspend fun cover(pkg: String, url: String): File? {
        val key = "$pkg|$url"
        val file = File(coverDir, sha256(key.toByteArray()) + ".jpg")
        if (withContext(Dispatchers.IO) { file.exists() }) return file
        missingCovers[key]?.let { if (System.currentTimeMillis() - it < COVER_RETRY_MS) return null }
        val saved = coverSlots.withPermit {
            try {
                request(pkg, PluginContract.METHOD_COVER, url, Bundle()) { result ->
                    result.getByteArray(PluginContract.KEY_BYTES)?.let { save(file, it) }
                }
            } catch (e: PluginException) {
                null
            }
        }
        if (saved == null) missingCovers[key] = System.currentTimeMillis()
        return saved
    }

    private fun save(file: File, bytes: ByteArray): File {
        coverDir.mkdirs()
        val old = coverDir.listFiles().orEmpty()
        if (old.size >= MAX_COVERS) old.sortedBy { it.lastModified() }.take(MAX_COVERS / 4).forEach { it.delete() }
        val part = File.createTempFile("cover", null, coverDir)
        part.writeBytes(bytes)
        if (!part.renameTo(file)) throw IOException(string(R.string.cover_not_saved))
        return file
    }

    private suspend fun call(pkg: String, method: String, arg: String?, extras: Bundle = Bundle()): JSONObject {
        extras.putBoolean(PluginContract.EXTRA_ACCEPT_GZIP, true)
        return request(pkg, method, arg, extras) { result ->
            val packed = result.getByteArray(PluginContract.KEY_JSON_GZIP)
                ?.let { bytes -> GZIPInputStream(bytes.inputStream()).bufferedReader().use { it.readText() } }
            JSONObject(packed ?: result.getString(PluginContract.KEY_JSON) ?: throw PluginException(string(R.string.plugin_empty_answer)))
        }
    }

    private suspend fun <T> request(pkg: String, method: String, arg: String?, extras: Bundle, read: (Bundle) -> T): T {
        val authority = authorityFor(pkg)
        return withContext(Dispatchers.IO) {
            // "Unstable" istemci: eklenti çökerse ECReader süreci etkilenmez.
            val client = context.contentResolver.acquireUnstableContentProviderClient(authority)
                ?: throw PluginException(string(R.string.plugin_unreachable))
            try {
                val result = client.call(method, arg, extras) ?: throw PluginException(string(R.string.plugin_empty_answer))
                result.getString(PluginContract.KEY_ERROR)?.let { throw PluginException(it) }
                read(result)
            } catch (e: RemoteException) {
                throw PluginException(string(R.string.plugin_no_answer))
            } catch (e: JSONException) {
                throw PluginException(string(R.string.plugin_answer_unreadable))
            } catch (e: IOException) {
                throw PluginException(string(R.string.plugin_answer_unreadable))
            } catch (e: RuntimeException) {
                if (e is PluginException) throw e
                throw PluginException(string(R.string.plugin_error, e.message))
            } finally {
                client.close()
            }
        }
    }

    private fun sha256(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    companion object {
        /** Etkinken kütüphane ekranında kendi düğmesi olan eklentiler. */
        const val LNCRAWL = "io.github.tekno5005.ecreader.plugin.lncrawl"
        const val MANGA = "io.github.tekno5005.ecreader.plugin.manga"

        private const val MAX_COVERS = 600
        private const val COVER_RETRY_MS = 5 * 60_000L
    }
}
