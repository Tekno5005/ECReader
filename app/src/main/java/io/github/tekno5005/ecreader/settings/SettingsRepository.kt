/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.settings

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "settings")

class SettingsRepository(private val context: Context) {

    val themeMode: Flow<ThemeMode> = enumPref(KEY_THEME, ThemeMode.SYSTEM)
    val librarySort: Flow<LibrarySort> = enumPref(KEY_SORT, LibrarySort.TITLE)
    val libraryViewMode: Flow<LibraryViewMode> = enumPref(KEY_VIEW, LibraryViewMode.GRID)
    val readingFont: Flow<ReadingFont> = enumPref(KEY_FONT, ReadingFont.LITERATA)

    /** EPUB yazı boyutu çarpanı; 1.0 = yayıncının varsayılanı. */
    val epubFontSize: Flow<Double> = context.dataStore.data
        .map { it[KEY_FONT_SIZE] ?: 1.0 }
        .distinctUntilChanged()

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

    /** Bu cihazın kalıcı eşitleme kimliği; ilk istekte üretilir. */
    suspend fun deviceId(): String {
        var id: String? = null
        context.dataStore.edit { prefs ->
            id = prefs[KEY_DEVICE_ID] ?: java.util.UUID.randomUUID().toString().take(8).also { prefs[KEY_DEVICE_ID] = it }
        }
        return id!!
    }

    suspend fun setThemeMode(mode: ThemeMode) = put(KEY_THEME, mode.name)
    suspend fun setLibrarySort(sort: LibrarySort) = put(KEY_SORT, sort.name)
    suspend fun setLibraryViewMode(mode: LibraryViewMode) = put(KEY_VIEW, mode.name)
    suspend fun setReadingFont(font: ReadingFont) = put(KEY_FONT, font.name)
    suspend fun setEpubFontSize(size: Double) {
        context.dataStore.edit { it[KEY_FONT_SIZE] = size.coerceIn(MIN_FONT_SIZE, MAX_FONT_SIZE) }
    }

    private suspend fun put(key: Preferences.Key<String>, value: String) {
        context.dataStore.edit { it[key] = value }
    }

    private inline fun <reified E : Enum<E>> enumPref(key: Preferences.Key<String>, default: E): Flow<E> =
        context.dataStore.data
            .map { prefs -> prefs[key]?.let { name -> enumValues<E>().firstOrNull { it.name == name } } ?: default }
            .distinctUntilChanged()

    companion object {
        const val MIN_FONT_SIZE = 0.7
        const val MAX_FONT_SIZE = 2.5

        private val KEY_THEME = stringPreferencesKey("theme_mode")
        private val KEY_SORT = stringPreferencesKey("library_sort")
        private val KEY_VIEW = stringPreferencesKey("library_view")
        private val KEY_FONT = stringPreferencesKey("reading_font")
        private val KEY_PLUGINS = stringSetPreferencesKey("trusted_plugins")
        private val KEY_SYNC_FOLDER = stringPreferencesKey("sync_folder")
        private val KEY_LAST_SYNC = longPreferencesKey("last_sync_at")
        private val KEY_DEVICE_ID = stringPreferencesKey("device_id")
        private val KEY_FONT_SIZE = doublePreferencesKey("epub_font_size")
    }
}
