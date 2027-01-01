/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.dictionary

import android.content.Context
import android.database.SQLException
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteFullException
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File

/** Uygulamayla gelen ve indirilen sözlükler; kelimeler bunlardan yalnızca seçili olanda ([active]) aranır. */
class Dictionaries(context: Context, private val settings: SettingsRepository) {
    val builtIn: Dictionary = OfflineDictionary(context)

    /** Yedeğe ve telefon aktarımına girmez: sözlükler yeniden indirilebilir, Android'in yedek sınırı ise 25 MB'tır. */
    private val dir = File(context.noBackupFilesDir, "dictionaries")
    private val changes = MutableStateFlow(0)
    private val wikDict = WikDict()

    /** İlki uygulamayla gelendir. */
    val all: Flow<List<Dictionary>> = changes.map { listOf(builtIn) + installed() }.flowOn(Dispatchers.IO)

    /** Seçili sözlük silindiyse ya da yedekten dönen ayarda dosyası yoksa uygulamayla gelendir. */
    val active: Flow<Dictionary> = combine(all, settings.dictionary) { all, id -> all.firstOrNull { it.id == id } ?: builtIn }

    suspend fun select(dictionary: Dictionary) = settings.setDictionary(dictionary.id)

    /** @throws DictionaryException */
    suspend fun online(): List<OnlineDictionary> = wikDict.list()

    /**
     * Sözlüğü indirir ve seçer.
     *
     * @param onProgress 0-1; arka plandan çağrılır
     * @throws DictionaryException
     */
    suspend fun install(languages: LanguagePair, onProgress: (Float) -> Unit) {
        withContext(Dispatchers.IO) {
            dir.mkdirs()
            val partial = File(dir, "partial")
            // Uygulama indirirken kapatıldıysa yarım dosya kalmıştır.
            SQLiteDatabase.deleteDatabase(partial)
            try {
                wikDict.read(languages) { source ->
                    val count = InstalledDictionary.write(partial, languages.from.locale, source, onProgress)
                    if (count == 0 || count != source.size) throw DictionaryException(string(R.string.wikdict_unreadable))
                }
                if (!partial.renameTo(fileOf(languages.toString()))) throw DictionaryException(string(R.string.dictionary_not_saved))
            } catch (e: SQLiteFullException) {
                throw DictionaryException(string(R.string.dictionary_no_space), e)
            } catch (e: SQLException) {
                throw DictionaryException(string(R.string.dictionary_not_saved), e)
            } finally {
                SQLiteDatabase.deleteDatabase(partial)
            }
        }
        settings.setDictionary(languages.toString())
        changes.update { it + 1 }
    }

    suspend fun delete(dictionary: Dictionary) {
        withContext(Dispatchers.IO) { SQLiteDatabase.deleteDatabase(fileOf(dictionary.id)) }
        changes.update { it + 1 }
    }

    private fun fileOf(id: String) = File(dir, "$id$EXTENSION")

    private fun installed(): List<Dictionary> = dir.listFiles().orEmpty().map { it.name }.filter { it.endsWith(EXTENSION) }.sorted()
        .mapNotNull { LanguagePair.parse(it.removeSuffix(EXTENSION)) }.map { InstalledDictionary(it, fileOf(it.toString())) }

    private companion object {
        const val EXTENSION = ".db"
    }
}
