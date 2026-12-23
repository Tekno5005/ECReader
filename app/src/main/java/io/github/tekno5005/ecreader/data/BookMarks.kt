/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Kullanıcının kitaba koyduğu işaretler. books satırları yeniden taramada silinip
 * eklenebildiği için ayrı tabloda, okuma konumuyla aynı anahtarla ([bookKey]) saklanır.
 */
@Entity(tableName = "book_marks")
data class BookMarksEntity(
    @PrimaryKey val bookKey: String,
    val favorite: Boolean = false,
    val toRead: Boolean = false,
    val finished: Boolean = false,
    /** Kütüphaneden kaldırıldı; dosya klasörde dursa da taramada yeniden görünmez. */
    val hidden: Boolean = false,
    /** null = dosyadan gelen başlık. */
    val customTitle: String? = null,
    /** null = dosyadan gelen yazar, "" = yazar yok. */
    val customAuthor: String? = null,
    val updatedAt: Long = 0,
)

@Entity(tableName = "shelves", indices = [Index(value = ["name"], unique = true)])
data class ShelfEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
)

@Entity(
    tableName = "shelf_books",
    primaryKeys = ["shelfId", "bookKey"],
    foreignKeys = [
        ForeignKey(
            entity = ShelfEntity::class,
            parentColumns = ["id"],
            childColumns = ["shelfId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("bookKey")],
)
data class ShelfBookEntity(val shelfId: Long, val bookKey: String)

/** Kütüphanede gösterilen kitap: dosya bilgisi, işaretler ve raflar bir arada. */
data class LibraryBook(
    /** Kullanıcının verdiği başlık/yazar uygulanmış hâli. */
    val book: BookEntity,
    val originalTitle: String,
    val originalAuthor: String?,
    val favorite: Boolean,
    val toRead: Boolean,
    val finished: Boolean,
    val hidden: Boolean,
    val shelfIds: Set<Long>,
) {
    val id: Long get() = book.id
}

@Dao
interface BookMarksDao {
    @Query("SELECT * FROM book_marks")
    fun observeMarks(): Flow<List<BookMarksEntity>>

    @Query("SELECT * FROM book_marks WHERE bookKey = :key")
    suspend fun marks(key: String): BookMarksEntity?

    @Upsert
    suspend fun upsertMarks(marks: BookMarksEntity)

    @Query("DELETE FROM book_marks WHERE bookKey = :key")
    suspend fun deleteMarks(key: String)

    @Query("UPDATE OR IGNORE shelf_books SET bookKey = :to WHERE bookKey = :from")
    suspend fun moveShelves(from: String, to: String)

    @Query("DELETE FROM shelf_books WHERE bookKey = :key")
    suspend fun deleteShelves(key: String)

    @Query("SELECT * FROM shelves ORDER BY name COLLATE NOCASE")
    fun observeShelves(): Flow<List<ShelfEntity>>

    @Query("SELECT * FROM shelves WHERE name = :name COLLATE NOCASE LIMIT 1")
    suspend fun shelfByName(name: String): ShelfEntity?

    @Insert
    suspend fun insertShelf(shelf: ShelfEntity): Long

    @Query("DELETE FROM shelves WHERE id = :id")
    suspend fun deleteShelf(id: Long)

    @Query("SELECT * FROM shelf_books")
    fun observeShelfBooks(): Flow<List<ShelfBookEntity>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addToShelf(item: ShelfBookEntity)

    @Query("DELETE FROM shelf_books WHERE shelfId = :shelfId AND bookKey = :bookKey")
    suspend fun removeFromShelf(shelfId: Long, bookKey: String)
}
