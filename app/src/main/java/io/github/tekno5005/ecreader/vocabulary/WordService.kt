/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.vocabulary

import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.data.StudyProgressEntity
import io.github.tekno5005.ecreader.data.VocabularyDao
import io.github.tekno5005.ecreader.data.VocabularyEntity
import io.github.tekno5005.ecreader.dictionary.Dictionaries
import io.github.tekno5005.ecreader.dictionary.TextTools
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.plugin.api.StudyContract
import io.github.tekno5005.ecreader.plugin.api.StudyWord
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.util.UUID

/** Okurken seçilen kelime ve geçtiği yer. */
data class WordContext(
    val word: String,
    val sentence: String,
    /** "Sayfa 12" veya bölüm adı. */
    val location: String?,
    /** Çevrilecek metin: seçimin tamamı. [word] en çok [TextTools.MAX_WORD] karakterdir. */
    val text: String = word,
)

/** Kişisel kelime defteri; eklenen kelimenin anlamı seçili sözlükten alınır. */
class WordService(
    val dictionaries: Dictionaries,
    private val dao: VocabularyDao,
) {
    fun observeAll(): Flow<List<VocabularyEntity>> = dao.observeAll()

    /** Kitaplarda altı çizilecek kelimeler: öğrenilenler dışındakiler. */
    fun observeSaved(): Flow<SavedWords> = combine(dao.observeAll(), dao.observeProgress(), ::unlearned)
        .map { items -> items.map { it.word }.distinct() }
        .distinctUntilChanged()
        .map(::SavedWords)
        .flowOn(Dispatchers.Default)

    /** [word] sözlükte mi; hangi cümleyle eklendiğine ve öğrenilip öğrenilmediğine bakılmaz. */
    fun observeIsSaved(word: String): Flow<Boolean> = dao.observeAll()
        .map { items -> items.any { SavedWords.sameWord(it.word, word) } }
        .distinctUntilChanged()
        .flowOn(Dispatchers.Default)

    /** @return eklendiyse true; aynı kelime aynı cümleyle zaten varsa false. */
    suspend fun add(ctx: WordContext, bookId: Long?, bookTitle: String?): Boolean {
        val word = TextTools.cleanWord(ctx.word)
        if (word.isEmpty()) return false
        val normalized = TextTools.normalize(word)
        if (dao.count(normalized, ctx.sentence) > 0) return false
        val entry = dictionaries.active.first().lookup(word).firstOrNull()
        val now = System.currentTimeMillis()
        dao.insert(
            VocabularyEntity(
                uid = UUID.randomUUID().toString(),
                word = word,
                normalized = normalized,
                headword = entry?.headword,
                translation = entry?.senses?.joinToString(" | "),
                sentence = ctx.sentence,
                bookId = bookId,
                bookTitle = bookTitle,
                location = ctx.location,
                createdAt = now,
                updatedAt = now,
            ),
        )
        return true
    }

    /** Kelimeyi bütün cümleleriyle çıkarır; biri kalsa altı çizilmeye devam ederdi. */
    suspend fun remove(word: String) {
        val ids = dao.observeAll().first().filter { SavedWords.sameWord(it.word, word) }.map { it.id }
        dao.setDeleted(ids, true, System.currentTimeMillis())
    }

    /** Çalışma eklentisine verilen kelimeler. */
    suspend fun studyWords(): List<StudyWord> = studyWords(dao.observeAll().first(), dao.observeProgress().first())

    /** @param key [StudyWord.key] */
    suspend fun saveProgress(key: String, state: String, learned: Boolean) {
        require(state.length <= StudyContract.MAX_STATE_CHARS) { string(R.string.study_progress_too_long) }
        require(dao.observeAll().first().any { it.studyKey == key }) { string(R.string.study_word_gone) }
        dao.upsertProgress(StudyProgressEntity(key, state, learned, System.currentTimeMillis()))
    }

    suspend fun delete(item: VocabularyEntity) = dao.setDeleted(listOf(item.id), true, System.currentTimeMillis())

    suspend fun restore(item: VocabularyEntity) = dao.setDeleted(listOf(item.id), false, System.currentTimeMillis())
}
