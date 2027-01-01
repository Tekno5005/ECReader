/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

@Dao
interface VocabularyDao {
    @Query("SELECT * FROM vocabulary WHERE deleted = 0 ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<VocabularyEntity>>

    @Query("SELECT COUNT(*) FROM vocabulary WHERE deleted = 0 AND normalized = :normalized AND sentence = :sentence")
    suspend fun count(normalized: String, sentence: String): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: VocabularyEntity): Long

    /** Silme işareti; eşitlemeyle diğer cihazlardan da silinir. */
    @Query("UPDATE vocabulary SET deleted = :deleted, updatedAt = :at WHERE id IN (:ids)")
    suspend fun setDeleted(ids: List<Long>, deleted: Boolean, at: Long)

    // --- Çalışma ilerlemesi ---

    @Query("SELECT * FROM study_progress")
    fun observeProgress(): Flow<List<StudyProgressEntity>>

    @Query("SELECT * FROM study_progress WHERE word = :word")
    suspend fun progress(word: String): StudyProgressEntity?

    @Upsert
    suspend fun upsertProgress(item: StudyProgressEntity)

    // --- Eşitleme ---

    /** Silinenler dahil tümü. */
    @Query("SELECT * FROM vocabulary")
    suspend fun allForSync(): List<VocabularyEntity>

    @Query("SELECT * FROM vocabulary WHERE uid = :uid")
    suspend fun byUid(uid: String): VocabularyEntity?
}
