/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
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
    /** null = dosyadan gelen sıra. */
    val customSeriesIndex: Double? = null,
    /** Kapak yerine başlıklı kart gösterilir. */
    @ColumnInfo(defaultValue = "0") val coverHidden: Boolean = false,
    /** Rafı elle seçildi ya da serisine göre bir kez yerleştirildi; bundan sonra kendiliğinden rafa girmez. */
    @ColumnInfo(defaultValue = "0") val shelfDecided: Boolean = false,
    val updatedAt: Long = 0,
    /** İşaretlerin son değişikliği, her biri ayrı: eşitlemede yenisi kazanır. 0 = sürüm 12'den önce konmuş ya da hiç değişmemiş. */
    @ColumnInfo(defaultValue = "0") val favoriteAt: Long = 0,
    @ColumnInfo(defaultValue = "0") val toReadAt: Long = 0,
    @ColumnInfo(defaultValue = "0") val finishedAt: Long = 0,
)

/** Önceki kayda göre değişen işaretlerin zamanını yazar. Diğer cihazın saati ilerideyse de son değişiklik bu olur. */
fun BookMarksEntity.stamped(before: BookMarksEntity, now: Long): BookMarksEntity {
    fun at(changed: Boolean, old: Long) = if (changed) maxOf(now, old + 1) else old
    return copy(
        favoriteAt = at(favorite != before.favorite, before.favoriteAt),
        toReadAt = at(toRead != before.toRead, before.toReadAt),
        finishedAt = at(finished != before.finished, before.finishedAt),
    )
}

/** [other]'ın daha yeni işaretlerini alır. Zamanlar eşitse konmuş işaret kalır; iki cihaz da aynı sonuca varır. */
fun BookMarksEntity.withNewerMarks(other: BookMarksEntity): BookMarksEntity {
    val favorites = isNewer(other.favoriteAt, other.favorite, favoriteAt, favorite)
    val toReads = isNewer(other.toReadAt, other.toRead, toReadAt, toRead)
    val finishes = isNewer(other.finishedAt, other.finished, finishedAt, finished)
    return copy(
        favorite = if (favorites) other.favorite else favorite,
        favoriteAt = if (favorites) other.favoriteAt else favoriteAt,
        toRead = if (toReads) other.toRead else toRead,
        toReadAt = if (toReads) other.toReadAt else toReadAt,
        finished = if (finishes) other.finished else finished,
        finishedAt = if (finishes) other.finishedAt else finishedAt,
    )
}

/** Gelen kayıt yereldekinin yerine geçer mi? Zamanlar eşitse "var" diyen kazanır. */
fun isNewer(remoteAt: Long, remoteOn: Boolean, localAt: Long, localOn: Boolean): Boolean =
    remoteAt > localAt || (remoteAt == localAt && remoteOn && !localOn)

/**
 * Raf. Cihazlar arasında adıyla tanınır (büyük-küçük harf ayrılmaz). Silinen rafın kaydı, diğer cihazlar da öğrensin
 * diye [deleted] olarak kalır; bu adda ikinci kayıt açılmaz, raf yeniden açılırsa aynı kayıt döner.
 */
@Entity(tableName = "shelves", indices = [Index(value = ["name"], unique = true)])
data class ShelfEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val createdAt: Long,
    /** Eşitlemede yenisi kazanır; 0 = kullanıcının kararı değil (sürüm 12'den önce ya da kendiliğinden açıldı). */
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0,
    @ColumnInfo(defaultValue = "0") val deleted: Boolean = false,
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
data class ShelfBookEntity(
    val shelfId: Long,
    val bookKey: String,
    /** Bkz. [ShelfEntity.updatedAt]. */
    @ColumnInfo(defaultValue = "0") val updatedAt: Long = 0,
    /** Raftan çıkarıldı; diğer cihazlar da öğrensin diye kayıt kalır. */
    @ColumnInfo(defaultValue = "0") val removed: Boolean = false,
)

/** Eşitleme için: rafın adıyla raftaki kitap. */
data class NamedShelfBook(val shelf: String, val bookKey: String, val updatedAt: Long, val removed: Boolean)

/** Kütüphanede gösterilen kitap: dosya bilgisi, işaretler, raflar ve seri bir arada. */
data class LibraryBook(
    /** Kullanıcının verdiği başlık, yazar ve sıra uygulanmış hâli; kapağı gizliyse coverPath null. */
    val book: BookEntity,
    val originalTitle: String,
    val originalAuthor: String?,
    val originalSeriesIndex: Double?,
    /** Sırayı kullanıcı verdi; dosyadakiyle aynı olabilir. */
    val seriesIndexGiven: Boolean,
    val coverHidden: Boolean,
    /** Kapağı kullanıcı seçti (bkz. [ChosenCovers]). */
    val coverChosen: Boolean,
    val favorite: Boolean,
    val toRead: Boolean,
    val finished: Boolean,
    val hidden: Boolean,
    val shelfIds: Set<Long>,
    /** Kitabın paketlendiği seri; null = seride değil. */
    val series: String?,
) {
    val id: Long get() = book.id
}

@Dao
interface BookMarksDao {
    @Query("SELECT * FROM book_marks")
    fun observeMarks(): Flow<List<BookMarksEntity>>

    @Query("SELECT bookKey FROM book_marks WHERE hidden = 1")
    suspend fun hiddenKeys(): List<String>

    @Query("SELECT COUNT(*) FROM book_marks WHERE finished = 1")
    fun observeFinishedCount(): Flow<Int>

    @Query("SELECT * FROM book_marks WHERE bookKey = :key")
    suspend fun marks(key: String): BookMarksEntity?

    @Upsert
    suspend fun upsertMarks(marks: BookMarksEntity)

    @Query("DELETE FROM book_marks WHERE bookKey = :key")
    suspend fun deleteMarks(key: String)

    @Query("SELECT * FROM shelves WHERE deleted = 0 ORDER BY name COLLATE NOCASE")
    fun observeShelves(): Flow<List<ShelfEntity>>

    /** Silinmiş olabilir. */
    @Query("SELECT * FROM shelves WHERE name = :name COLLATE NOCASE ORDER BY deleted LIMIT 1")
    suspend fun shelfByName(name: String): ShelfEntity?

    @Query("SELECT * FROM shelves WHERE id = :id")
    suspend fun shelf(id: Long): ShelfEntity

    @Insert
    suspend fun insertShelf(shelf: ShelfEntity): Long

    @Update
    suspend fun updateShelf(shelf: ShelfEntity)

    /** Silinmiş rafın kaydını da kaldırır; adı başka rafa verilecek. */
    @Query("DELETE FROM shelves WHERE name = :name COLLATE NOCASE AND deleted = 1")
    suspend fun dropDeletedShelf(name: String)

    /** Raf değişti: daha önce başka cihazda silindiyse silinmiş sayılmasın. */
    @Query("UPDATE shelves SET updatedAt = MAX(updatedAt, :at) WHERE id = :id")
    suspend fun touchShelf(id: Long, at: Long)

    @Query("SELECT shelfId FROM shelf_books WHERE bookKey = :key AND removed = 0")
    suspend fun shelvesOf(key: String): List<Long>

    @Query("SELECT EXISTS(SELECT 1 FROM books WHERE COALESCE(NULLIF(fingerprint, ''), 'uri:' || documentUri) = :key)")
    suspend fun isInLibrary(key: String): Boolean

    /** Dosyası bu cihazda olmayanlar da sayılır: raf, kitabın durduğu diğer cihazda dolu olabilir. */
    @Query("SELECT COUNT(*) FROM shelf_books WHERE shelfId = :id AND removed = 0")
    suspend fun countOnShelf(id: Long): Int

    @Query("SELECT * FROM shelf_books WHERE removed = 0")
    fun observeShelfBooks(): Flow<List<ShelfBookEntity>>

    @Query("SELECT * FROM shelf_books WHERE shelfId = :shelfId AND bookKey = :key")
    suspend fun shelfBook(shelfId: Long, key: String): ShelfBookEntity?

    @Upsert
    suspend fun upsertShelfBook(item: ShelfBookEntity)

    @Query("UPDATE shelf_books SET removed = 1, updatedAt = MAX(:at, updatedAt + 1) WHERE shelfId = :shelfId AND bookKey = :key AND removed = 0")
    suspend fun removeFromShelf(shelfId: Long, key: String, at: Long)

    @Query("UPDATE shelf_books SET removed = 1, updatedAt = MAX(:at, updatedAt + 1) WHERE bookKey = :key AND removed = 0")
    suspend fun removeFromShelves(key: String, at: Long)

    @Query("UPDATE shelf_books SET removed = 1, updatedAt = MAX(:at, updatedAt) WHERE shelfId = :shelfId AND removed = 0")
    suspend fun emptyShelf(shelfId: Long, at: Long)

    /** Raftaki kitapların kaydını tazeler; adı değişen rafla birlikte yeniden gönderilir. */
    @Query("UPDATE shelf_books SET updatedAt = MAX(:at, updatedAt) WHERE shelfId = :shelfId AND removed = 0")
    suspend fun touchShelfBooks(shelfId: Long, at: Long)

    @Query("SELECT * FROM shelf_books WHERE bookKey = :key")
    suspend fun shelfRecordsOf(key: String): List<ShelfBookEntity>

    @Query("DELETE FROM shelf_books WHERE bookKey = :key")
    suspend fun deleteShelfRecords(key: String)

    // --- Eşitleme: silinenler dahil; cihaza özgü "uri:" anahtarları hariç ---

    @Query(
        "SELECT * FROM book_marks WHERE bookKey NOT LIKE 'uri:%' AND " +
            "(favorite OR toRead OR finished OR favoriteAt > 0 OR toReadAt > 0 OR finishedAt > 0)",
    )
    suspend fun marksForSync(): List<BookMarksEntity>

    @Query("SELECT * FROM shelves")
    suspend fun shelvesForSync(): List<ShelfEntity>

    @Query(
        "SELECT s.name AS shelf, b.bookKey AS bookKey, b.updatedAt AS updatedAt, b.removed AS removed " +
            "FROM shelf_books b JOIN shelves s ON s.id = b.shelfId WHERE b.bookKey NOT LIKE 'uri:%'",
    )
    suspend fun shelfBooksForSync(): List<NamedShelfBook>

    @Query("SELECT * FROM shelf_books")
    suspend fun allShelfRecords(): List<ShelfBookEntity>

    @Query(
        "INSERT OR IGNORE INTO book_marks (bookKey, favorite, toRead, finished, hidden, updatedAt) " +
            "SELECT DISTINCT bookKey, 0, 0, 0, 0, 0 FROM shelf_books",
    )
    suspend fun createMarksOfShelfBooks()

    @Query("UPDATE book_marks SET shelfDecided = 1 WHERE shelfDecided = 0 AND bookKey IN (SELECT bookKey FROM shelf_books)")
    suspend fun decideShelfBooks()
}

/** Kitabı rafa koyar; aynı anda başka cihazda silinen raf geri gelir. */
suspend fun BookMarksDao.addToShelf(shelfId: Long, key: String, at: Long) {
    val record = shelfBook(shelfId, key)
    if (record?.removed == false) return
    // Kendiliğinden konan kitap (0), kullanıcının diğer cihazda verdiği hiçbir karara üstün gelmez.
    val stamp = if (record == null) at else maxOf(at, record.updatedAt + 1)
    upsertShelfBook(ShelfBookEntity(shelfId, key, stamp))
    touchShelf(shelfId, stamp)
}

/** Kitaplar kütüphanede kalır. */
suspend fun BookMarksDao.deleteShelf(id: Long, at: Long) {
    val shelf = shelf(id)
    val stamp = maxOf(at, shelf.updatedAt + 1)
    updateShelf(shelf.copy(deleted = true, updatedAt = stamp))
    emptyShelf(id, stamp)
}

/** Raf diğer cihazlarda adıyla tanındığından eski ad silinmiş raf olarak kalır. */
suspend fun BookMarksDao.renameShelf(id: Long, name: String, at: Long) {
    val shelf = shelf(id)
    if (shelf.name == name) return
    val stamp = maxOf(at, shelf.updatedAt + 1)
    dropDeletedShelf(name)
    updateShelf(shelf.copy(name = name, updatedAt = stamp))
    touchShelfBooks(id, stamp)
    if (shelfByName(shelf.name) == null) insertShelf(ShelfEntity(name = shelf.name, createdAt = shelf.createdAt, updatedAt = stamp, deleted = true))
}
