/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.settings

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.util.UUID

private val Context.dataStore by preferencesDataStore(
    name = "settings",
    // Dosya bozulduysa uygulama hiç açılamaz; ayarlar varsayılana döner.
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class SettingsRepository(private val context: Context) {

    val themeMode: Flow<ThemeMode> = enumPref(KEY_THEME, ThemeMode.SYSTEM)
    val accent: Flow<AccentColor> = enumPref(KEY_ACCENT, AccentColor.GRAY)
    val librarySort: Flow<LibrarySort> = enumPref(KEY_SORT, LibrarySort.TITLE)
    val libraryViewMode: Flow<LibraryViewMode> = enumPref(KEY_VIEW, LibraryViewMode.LIST)
    /**
     * Yeniden akan metnin görünümü. Önceki sürümün ayrı tuttuğu yazı tipi ve boyut
     * tercihleri varsa ilk okumada bunlardan oluşturulur.
     */
    val readingStyle: Flow<ReadingStyle> = context.dataStore.data
        .map { prefs ->
            prefs[KEY_STYLE]?.let { json ->
                try {
                    ReadingStyle.fromJson(JSONObject(json))
                } catch (e: JSONException) {
                    null
                }
            } ?: ReadingStyle(
                font = ReadingFont.entries.firstOrNull { it.name == prefs[KEY_FONT] } ?: ReadingFont.LITERATA,
                fontSize = prefs[KEY_FONT_SIZE] ?: 1.0,
            )
        }
        .distinctUntilChanged()

    val epubPageTurn: Flow<PageTurn> = enumPref(KEY_EPUB_TURN, PageTurn.HORIZONTAL)
    val pdfPageTurn: Flow<PageTurn> = enumPref(KEY_PDF_TURN, PageTurn.VERTICAL)
    val twoPagesLandscape: Flow<Boolean> = boolPref(KEY_TWO_PAGES, true)
    val volumeKeys: Flow<Boolean> = boolPref(KEY_VOLUME_KEYS, true)
    val autoOpenLast: Flow<Boolean> = boolPref(KEY_AUTO_OPEN, false)

    /** Kitap indirme ve otomatik yeni bölüm denetimi mobil ağda çalışmaz. */
    val downloadWifiOnly: Flow<Boolean> = boolPref(KEY_WIFI_ONLY, true)

    val speechSpeed: Flow<Double> = context.dataStore.data.map { it[KEY_SPEECH_SPEED] ?: 1.0 }.distinctUntilChanged()

    suspend fun setSpeechSpeed(speed: Double) {
        context.dataStore.edit { it[KEY_SPEECH_SPEED] = speed.coerceIn(0.5, 3.0) }
    }

    suspend fun setReadingStyle(style: ReadingStyle) = put(KEY_STYLE, style.toJson().toString())
    suspend fun updateReadingStyle(change: (ReadingStyle) -> ReadingStyle) =
        setReadingStyle(change(readingStyle.first()))

    suspend fun setEpubPageTurn(turn: PageTurn) = put(KEY_EPUB_TURN, turn.name)
    suspend fun setPdfPageTurn(turn: PageTurn) = put(KEY_PDF_TURN, turn.name)
    suspend fun setTwoPagesLandscape(on: Boolean) = putBool(KEY_TWO_PAGES, on)
    suspend fun setVolumeKeys(on: Boolean) = putBool(KEY_VOLUME_KEYS, on)
    suspend fun setDownloadWifiOnly(on: Boolean) = putBool(KEY_WIFI_ONLY, on)
    suspend fun setAutoOpenLast(on: Boolean) = putBool(KEY_AUTO_OPEN, on)

    /** Kullanıcının etkinleştirdiği eklentiler: "paket:imzaSHA256". */
    val trustedPlugins: Flow<Set<String>> = context.dataStore.data
        .map { it[KEY_PLUGINS].orEmpty() }
        .distinctUntilChanged()

    suspend fun setPluginTrusted(key: String, trusted: Boolean) {
        context.dataStore.edit { prefs ->
            val current = prefs[KEY_PLUGINS].orEmpty()
            prefs[KEY_PLUGINS] = if (trusted) current + key else current - key
        }
    }

    /** Eşitleme klasörü (SAF ağaç URI'si); null = eşitleme kapalı. */
    val syncFolder: Flow<String?> = context.dataStore.data.map { it[KEY_SYNC_FOLDER] }.distinctUntilChanged()
    val lastSyncAt: Flow<Long> = context.dataStore.data.map { it[KEY_LAST_SYNC] ?: 0L }.distinctUntilChanged()

    suspend fun setSyncFolder(uri: String?) {
        context.dataStore.edit { prefs ->
            if (uri == null) {
                prefs.remove(KEY_SYNC_FOLDER)
            } else {
                prefs[KEY_SYNC_FOLDER] = uri
            }
        }
    }

    suspend fun setLastSyncAt(at: Long) {
        context.dataStore.edit { it[KEY_LAST_SYNC] = at }
    }

    /**
     * Bu cihazın kalıcı eşitleme kimliği; ilk istekte üretilir. Yedeğe ve telefon aktarımına girmeyen klasörde
     * durur: ayarlarla birlikte taşınsaydı iki telefon aynı kimliği kullanır, birbirinin dosyasını atlardı.
     */
    suspend fun deviceId(): String = withContext(Dispatchers.IO) {
        val file = File(context.noBackupFilesDir, "device_id")
        file.takeIf { it.exists() }?.readText()?.ifEmpty { null }?.let { return@withContext it }
        // Önceki sürüm ayarlarda tutuyordu; o kimlik bir kez devralınır.
        val id = context.dataStore.data.first()[KEY_DEVICE_ID] ?: UUID.randomUUID().toString().take(8)
        file.writeText(id)
        context.dataStore.edit { it.remove(KEY_DEVICE_ID) }
        id
    }

    suspend fun setThemeMode(mode: ThemeMode) = put(KEY_THEME, mode.name)
    suspend fun setAccent(accent: AccentColor) = put(KEY_ACCENT, accent.name)
    suspend fun setLibrarySort(sort: LibrarySort) = put(KEY_SORT, sort.name)
    suspend fun setLibraryViewMode(mode: LibraryViewMode) = put(KEY_VIEW, mode.name)

    private suspend fun put(key: Preferences.Key<String>, value: String) {
        context.dataStore.edit { it[key] = value }
    }

    private suspend fun putBool(key: Preferences.Key<Boolean>, value: Boolean) {
        context.dataStore.edit { it[key] = value }
    }

    private fun boolPref(key: Preferences.Key<Boolean>, default: Boolean): Flow<Boolean> =
        context.dataStore.data.map { it[key] ?: default }.distinctUntilChanged()

    private inline fun <reified E : Enum<E>> enumPref(key: Preferences.Key<String>, default: E): Flow<E> =
        context.dataStore.data
            .map { prefs -> prefs[key]?.let { name -> enumValues<E>().firstOrNull { it.name == name } } ?: default }
            .distinctUntilChanged()

    companion object {
        private val KEY_THEME = stringPreferencesKey("theme_mode")
        private val KEY_ACCENT = stringPreferencesKey("accent_color")
        private val KEY_SORT = stringPreferencesKey("library_sort")
        private val KEY_VIEW = stringPreferencesKey("library_view")
        private val KEY_FONT = stringPreferencesKey("reading_font")
        private val KEY_PLUGINS = stringSetPreferencesKey("trusted_plugins")
        private val KEY_SYNC_FOLDER = stringPreferencesKey("sync_folder")
        private val KEY_LAST_SYNC = longPreferencesKey("last_sync_at")
        // Eski sürümden; yalnızca aktarım için okunur.
        private val KEY_DEVICE_ID = stringPreferencesKey("device_id")
        private val KEY_FONT_SIZE = doublePreferencesKey("epub_font_size")
        private val KEY_STYLE = stringPreferencesKey("reading_style")
        private val KEY_EPUB_TURN = stringPreferencesKey("epub_page_turn")
        private val KEY_PDF_TURN = stringPreferencesKey("pdf_page_turn")
        private val KEY_TWO_PAGES = booleanPreferencesKey("two_pages_landscape")
        private val KEY_VOLUME_KEYS = booleanPreferencesKey("volume_keys")
        private val KEY_SPEECH_SPEED = doublePreferencesKey("speech_speed")
        private val KEY_WIFI_ONLY = booleanPreferencesKey("download_wifi_only")
        private val KEY_AUTO_OPEN = booleanPreferencesKey("auto_open_last")
    }
}
