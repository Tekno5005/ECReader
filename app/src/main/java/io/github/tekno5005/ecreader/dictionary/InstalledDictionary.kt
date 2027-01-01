/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.dictionary

import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteStatement
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/** İndirilmiş sözlük. Dosya [write] ile yazılır ve bir daha değişmez. */
data class InstalledDictionary(private val languages: LanguagePair, private val file: File) : Dictionary {
    override val id get() = languages.toString()
    override val title get() = languages.title

    override suspend fun lookup(raw: String): List<DictionaryEntry> = withContext(Dispatchers.IO) {
        val word = TextTools.cleanWord(raw)
        SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY or SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { db ->
            candidates(word, languages.from).firstNotNullOfOrNull { candidate -> db.find(candidate).ifEmpty { null } }.orEmpty()
        }
    }

    /** Almanca "Liebe": önce yazılışı aynı olan (Liebe), sonra aynı harflerle yazılan, sonra çekimi olduğu maddeler (lieben, lieb). */
    private fun SQLiteDatabase.find(word: String): List<DictionaryEntry> {
        val form = formOf(word, languages.from.locale)
        val senses = LinkedHashMap<String, MutableSet<String>>()
        rawQuery(FIND, arrayOf(form)).use { rows ->
            while (rows.moveToNext()) senses.getOrPut(rows.getString(0)) { LinkedHashSet() } += rows.getString(1).split('\n')
        }
        return senses.map { (headword, all) -> DictionaryEntry(headword, all.toList()) }.sortedBy {
            when {
                it.headword == word -> 0
                formOf(it.headword, languages.from.locale) == form -> 1
                else -> 2
            }
        }
    }

    companion object {
        private const val FIND = "SELECT headword, senses FROM form JOIN entry ON entry.id = form.entry WHERE form.form = ? ORDER BY entry.id"

        /** Sözlükte aranan ve dosyada saklanan yazılış. */
        private fun formOf(word: String, locale: Locale): String = TextTools.cleanWord(word).lowercase(locale)

        /** Kelime, yoksa kesme işaretinin ayırdığı parçaları: l'homme → homme, Ahmet'in → Ahmet. */
        internal fun candidates(word: String, language: DictionaryLanguage): List<String> {
            val parts = word.split('\'').filter { it.isNotEmpty() }
            val articleFirst = language in setOf(DictionaryLanguage.FRENCH, DictionaryLanguage.ITALIAN, DictionaryLanguage.CATALAN)
            return (listOf(word) + if (articleFirst) parts.reversed() else parts).distinct()
        }

        /**
         * Sözlüğü [file]'a yazar.
         *
         * @param onProgress 0-1; arka plandan çağrılır
         * @return madde sayısı
         */
        suspend fun write(file: File, locale: Locale, source: TeiReader, onProgress: (Float) -> Unit): Int =
            SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.CREATE_IF_NECESSARY or SQLiteDatabase.NO_LOCALIZED_COLLATORS).use { db ->
                db.beginTransaction()
                try {
                    db.execSQL("CREATE TABLE entry (id INTEGER PRIMARY KEY, headword TEXT NOT NULL, senses TEXT NOT NULL)")
                    db.execSQL("CREATE TABLE form (form TEXT NOT NULL, entry INTEGER NOT NULL, PRIMARY KEY (form, entry)) WITHOUT ROWID")
                    var count = 0
                    db.compileStatement("INSERT INTO entry (headword, senses) VALUES (?, ?)").use { addEntry ->
                        db.compileStatement("INSERT INTO form VALUES (?, ?)").use { addForm ->
                            while (true) {
                                // Ekran kapanınca indirme de durur.
                                currentCoroutineContext().ensureActive()
                                val entry = source.next() ?: break
                                add(entry, locale, addEntry, addForm)
                                count++
                                source.size?.let { if (count % 200 == 0) onProgress((count.toFloat() / it).coerceAtMost(1f)) }
                            }
                        }
                    }
                    db.setTransactionSuccessful()
                    count
                } finally {
                    db.endTransaction()
                }
            }

        private fun add(entry: TeiEntry, locale: Locale, addEntry: SQLiteStatement, addForm: SQLiteStatement) {
            addEntry.bindString(1, entry.headword)
            // " | " kelime defterinde anlamları ayırır (bkz. vocabulary/VocabularyScreen.kt).
            addEntry.bindString(2, entry.senses.joinToString("\n") { it.replace(" | ", " / ") })
            val id = addEntry.executeInsert()
            (entry.forms + entry.headword).mapTo(HashSet()) { formOf(it, locale) }.filter { it.isNotEmpty() }.forEach { form ->
                addForm.bindString(1, form)
                addForm.bindLong(2, id)
                addForm.executeInsert()
            }
        }
    }
}
