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
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** Kütüphanedeki kitapların anahtarları; kitabın kaydı dosyaya şu an ulaşılamasa da durur. */
private const val LIBRARY_KEYS = "(SELECT COALESCE(NULLIF(fingerprint, ''), 'uri:' || documentUri) FROM books)"

/**
 * Kitabı kütüphanede olmayan kayıt. Yeri değişen dosya kütüphaneye yeni kitap olarak girer ve parmak izi okunana kadar
 * notlarına bağlanmaz; parmak izi boyutla başladığından, aynı boyutta böyle bir kitap varsa kayıt onun sayılır.
 */
private const val LEFTOVER = "deleted = 0 AND bookKey NOT IN " + LIBRARY_KEYS + " AND NOT EXISTS " +
    "(SELECT 1 FROM books WHERE COALESCE(fingerprint, '') = '' AND annotations.bookKey LIKE books.sizeBytes || '-%')"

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

    /** Silinenler dahil. */
    @Query("SELECT * FROM annotations WHERE bookKey = :bookKey")
    suspend fun allOf(bookKey: String): List<AnnotationEntity>

    /** Kalıcı olarak silinenler ([forget]) gönderilmez. */
    @Query("SELECT * FROM annotations WHERE locator != ''")
    suspend fun allForSync(): List<AnnotationEntity>

    @Query("SELECT * FROM annotations WHERE uid = :uid")
    suspend fun byUid(uid: String): AnnotationEntity?

    // --- Kütüphanede olmayan kitaplardan kalanlar ---

    /** Kitap silinince adı da bilinsin diye, adı yazılmamış kayıtlara kütüphanedeki kitabın adını yazar. */
    @Query(
        "UPDATE annotations SET bookTitle = (SELECT COALESCE(m.customTitle, b.title) FROM books b " +
            "LEFT JOIN book_marks m ON m.bookKey = annotations.bookKey " +
            "WHERE COALESCE(NULLIF(b.fingerprint, ''), 'uri:' || b.documentUri) = annotations.bookKey) " +
            "WHERE deleted = 0 AND bookTitle IS NULL AND bookKey IN " + LIBRARY_KEYS,
    )
    suspend fun fillBookTitles()

    @Query("SELECT * FROM annotations WHERE " + LEFTOVER + " ORDER BY bookKey, progress, createdAt")
    suspend fun leftovers(): List<AnnotationEntity>

    /**
     * Kayıtların içeriğini kalıcı olarak siler; kitabı bu arada kütüphaneye dönen kayda dokunmaz. Boşalan satır yalnızca
     * bu cihazdadır: diğer cihazdan aynı kayıt gelince daha yeni olduğu için onu geri çevirir. Diğer cihaza gönderilmez,
     * kitap orada duruyor olabilir.
     */
    @Query(
        "UPDATE annotations SET deleted = 1, locator = '', label = NULL, quote = NULL, note = NULL, bookTitle = NULL, " +
            "updatedAt = MAX(updatedAt + 1, :at) WHERE id IN (:ids) AND " + LEFTOVER,
    )
    suspend fun forgetSome(ids: List<Long>, at: Long): Int

    /** @return silinen kayıt sayısı */
    @Transaction
    suspend fun forget(ids: List<Long>, at: Long): Int = ids.chunked(500).sumOf { forgetSome(it, at) }
}
