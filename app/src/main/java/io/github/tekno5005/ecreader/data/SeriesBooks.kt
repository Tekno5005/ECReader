/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/**
 * Kullanıcının seri olarak paketlediği kitap. Bir kitap en çok bir seridedir; seri, adını taşıyan kayıtlardan oluşur.
 * Dosyada yazan seri adı ([BookEntity.series]) bundan ayrıdır.
 */
@Entity(tableName = "series_books")
data class SeriesBookEntity(
    /** Okuma konumuyla aynı anahtar. */
    @PrimaryKey val bookKey: String,
    /** null = seriden çıkarıldı; diğer cihazlar da öğrensin diye kayıt kalır. */
    val series: String?,
    /** Eşitlemede yenisi kazanır. */
    val updatedAt: Long,
)

@Dao
interface SeriesDao {
    @Query("SELECT * FROM series_books WHERE series IS NOT NULL")
    fun observe(): Flow<List<SeriesBookEntity>>

    @Query("SELECT * FROM series_books WHERE bookKey = :key")
    suspend fun find(key: String): SeriesBookEntity?

    @Query("SELECT bookKey FROM series_books WHERE series = :series")
    suspend fun keysOf(series: String): List<String>

    @Query("SELECT EXISTS(SELECT 1 FROM series_books WHERE series = :series COLLATE NOCASE)")
    suspend fun exists(series: String): Boolean

    @Upsert
    suspend fun upsert(item: SeriesBookEntity)

    @Query("DELETE FROM series_books WHERE bookKey = :key")
    suspend fun delete(key: String)

    /** @param to null = seri dağıtılır */
    @Query("UPDATE series_books SET series = :to, updatedAt = :at WHERE series = :from")
    suspend fun rename(from: String, to: String?, at: Long)

    /** Kitabın sırası değişti; seri kaydıyla birlikte eşitlensin. */
    @Query("UPDATE series_books SET updatedAt = :at WHERE bookKey = :key AND series IS NOT NULL")
    suspend fun touch(key: String, at: Long)

    /** Serideki kitaplar; cihaza özgü anahtarlar dahil. */
    @Query("SELECT * FROM series_books WHERE series IS NOT NULL")
    suspend fun packed(): List<SeriesBookEntity>

    /** Cihaza özgü "uri:" anahtarları hariç; parmak izi her cihazda aynıdır. */
    @Query("SELECT * FROM series_books WHERE bookKey NOT LIKE 'uri:%'")
    suspend fun allForSync(): List<SeriesBookEntity>
}

/**
 * Eşitlemeden sonra serilerin raflarını birleştirir: seri rafta tek kitap gibidir, iki cihazda ayrı ayrı toplanan
 * kitapları farklı raflarda kalabilir. Her rafta serinin en son kaydı bütün kitapları için geçerli olur.
 *
 * Çağıran işlemi (transaction) kendisi açar.
 */
suspend fun AppDatabase.alignSeriesShelves() {
    val marks = bookMarksDao()
    val records = marks.allShelfRecords().groupBy { it.bookKey }
    seriesDao().packed().groupBy({ it.series }, { it.bookKey }).values.filter { it.size > 1 }.forEach { keys ->
        keys.flatMap { records[it].orEmpty() }.groupBy { it.shelfId }.forEach { (shelfId, known) ->
            val last = known.reduce { a, b -> if (isNewer(b.updatedAt, !b.removed, a.updatedAt, !a.removed)) b else a }
            val settled = known.filter { it.removed == last.removed }.map { it.bookKey }.toSet()
            (keys - settled).forEach { marks.upsertShelfBook(last.copy(bookKey = it)) }
        }
    }
}

/**
 * Kitapları seriye koyar; [books] boş olmayan tek bir serinin kayıtlarıdır. Seri tek kitap gibi davrandığından kitapları hep aynı raflardadır: sonradan giren kitap serinin
 * raflarına geçer, yeni seri kitaplarının ortak raflarında kalır. Yalnızca bu kitaplardan oluşan raf silinir, yerini seri alır.
 *
 * Çağıran işlemi (transaction) kendisi açar.
 *
 * @return silinen rafların adları
 */
suspend fun AppDatabase.putInSeries(books: List<SeriesBookEntity>): List<String> {
    val dao = seriesDao()
    val marks = bookMarksDao()
    val keys = books.map { it.bookKey }
    val now = books.maxOf { it.updatedAt }
    val inSeries = dao.keysOf(requireNotNull(books.first().series)) - keys.toSet()
    // Adı değişen serinin kitapları zaten paketliydi; rafları olduğu gibi kalır.
    val packed = keys.any { dao.find(it)?.series == null }
    books.forEach { dao.upsert(it) }

    val before = keys.filter { marks.isInLibrary(it) }.map { marks.shelvesOf(it).toSet() }
    keys.forEach { marks.removeFromShelves(it, now) }
    val left = if (packed) before.flatten().distinct().filter { marks.countOnShelf(it) == 0 } else emptyList()
    val shelves = if (inSeries.isNotEmpty()) {
        inSeries.flatMap { marks.shelvesOf(it) }.toSet()
    } else {
        before.reduceOrNull { common, next -> common intersect next }.orEmpty() - left.toSet()
    }
    for (shelfId in shelves) keys.forEach { marks.addToShelf(shelfId, it, now) }
    return left.map { id -> marks.shelf(id).name.also { marks.deleteShelf(id, now) } }
}
