/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.vocabulary

import io.github.tekno5005.ecreader.data.StudyProgressEntity
import io.github.tekno5005.ecreader.data.VocabularyEntity
import io.github.tekno5005.ecreader.plugin.api.StudyProgress
import io.github.tekno5005.ecreader.plugin.api.StudySentence
import io.github.tekno5005.ecreader.plugin.api.StudyWord
import java.util.Locale

/**
 * Çalışılan kelimenin anahtarı. Aynı sözlük maddesine bağlanan yazılışların (running, runs → run) anlamı da aynıdır;
 * hepsi tek kelime olarak sorulur ve birlikte öğrenilir.
 */
val VocabularyEntity.studyKey: String get() = headword?.lowercase(Locale.ENGLISH) ?: normalized

/** Çalışma eklentisine verilen kelimeler. */
fun studyWords(items: List<VocabularyEntity>, progress: List<StudyProgressEntity>): List<StudyWord> {
    val saved = progress.associateBy { it.word }
    return items.groupBy { it.studyKey }.map { (key, group) ->
        val rows = group.sortedByDescending { it.createdAt }
        val newest = rows.first()
        StudyWord(
            key = key,
            headword = newest.headword ?: newest.word,
            senses = newest.translation?.split(" | ").orEmpty().filter { it.isNotBlank() },
            sentences = rows.map { StudySentence(it.sentence, it.word, it.bookTitle) },
            addedAt = newest.createdAt,
            progress = saved[key]?.let { StudyProgress(it.state, it.learned, it.updatedAt) },
        )
    }
}

/**
 * Öğrenilmemiş kelimeler. Öğrenildikten sonra yeniden sözlüğe eklenen kelime unutulmuş demektir; bir daha çalışılana dek
 * öğrenilmemiş sayılır.
 */
fun unlearned(items: List<VocabularyEntity>, progress: List<StudyProgressEntity>): List<VocabularyEntity> {
    val learnedAt = progress.filter { it.learned }.associate { it.word to it.updatedAt }
    val addedAgain = items.filter { item -> learnedAt[item.studyKey]?.let { item.createdAt > it } == true }.map { it.studyKey }
    val learned = learnedAt.keys - addedAgain.toSet()
    return items.filterNot { it.studyKey in learned }
}
