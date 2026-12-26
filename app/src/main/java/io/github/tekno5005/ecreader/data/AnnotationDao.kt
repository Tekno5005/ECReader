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
import kotlinx.coroutines.flow.Flow

@Dao
interface AnnotationDao {
    @Query("SELECT * FROM annotations WHERE bookKey = :bookKey AND deleted = 0 ORDER BY progress, createdAt")
    fun observe(bookKey: String): Flow<List<AnnotationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(item: AnnotationEntity): Long

    @Query("UPDATE annotations SET deleted = :deleted, updatedAt = :at WHERE id = :id")
    suspend fun setDeleted(id: Long, deleted: Boolean, at: Long)

    @Query("UPDATE annotations SET note = :note, updatedAt = :at WHERE id = :id")
    suspend fun setNote(id: Long, note: String, at: Long)

    @Query("UPDATE annotations SET kind = :kind, updatedAt = :at WHERE id = :id")
    suspend fun setKind(id: Long, kind: Int, at: Long)

    /** [at] sıfırdan büyükse değişiklik zamanı da yenilenir: eşitlemede diğer cihazlar da yeni anahtarı alır. */
    @Query("UPDATE annotations SET bookKey = :to, updatedAt = MAX(updatedAt, :at) WHERE bookKey = :from")
    suspend fun moveTo(from: String, to: String, at: Long)

    @Query("SELECT * FROM annotations")
    suspend fun allForSync(): List<AnnotationEntity>

    @Query("SELECT * FROM annotations WHERE uid = :uid")
    suspend fun byUid(uid: String): AnnotationEntity?
}
