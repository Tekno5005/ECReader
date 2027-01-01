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
interface LibraryDao {

    // --- Klasörler ---

    @Query("SELECT * FROM folders ORDER BY displayName COLLATE NOCASE")
    fun observeFolders(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders")
    suspend fun folders(): List<FolderEntity>

    @Query("SELECT * FROM folders WHERE treeUri = :treeUri")
    suspend fun folderByUri(treeUri: String): FolderEntity?

    @Query("SELECT * FROM folders WHERE id = :id")
    suspend fun folder(id: Long): FolderEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertFolder(folder: FolderEntity): Long

    @Query("DELETE FROM folders WHERE id = :folderId")
    suspend fun deleteFolder(folderId: Long)

    // --- Kitaplar ---

    @Query("SELECT * FROM books")
    fun observeBooks(): Flow<List<BookEntity>>

    @Query("SELECT * FROM books WHERE id = :id")
    suspend fun book(id: Long): BookEntity?

    @Query("SELECT * FROM books")
    suspend fun allBooks(): List<BookEntity>

    @Query("SELECT * FROM books WHERE fingerprint = :fingerprint")
    suspend fun booksWithFingerprint(fingerprint: String): List<BookEntity>

    @Query("SELECT id FROM books WHERE documentUri = :documentUri")
    suspend fun bookId(documentUri: String): Long

    @Query("DELETE FROM reading_positions WHERE `key` = :key")
    suspend fun deletePosition(key: String)

    @Query("SELECT id, documentUri, sizeBytes, lastModified, coverPath, fingerprint FROM books WHERE folderId = :folderId")
    suspend fun snapshots(folderId: Long): List<BookSnapshot>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertBooks(books: List<BookEntity>)

    /** Dosya değişmiş: kapak yeniden üretilecek. */
    @Query(
        "UPDATE books SET sizeBytes = :size, lastModified = :modified, fingerprint = :fingerprint, " +
            "coverState = 0 WHERE id = :id",
    )
    suspend fun markChanged(id: Long, size: Long, modified: Long, fingerprint: String)

    @Query("SELECT COUNT(*) FROM books WHERE fingerprint = :fingerprint")
    suspend fun countWithFingerprint(fingerprint: String): Int

    @Query("DELETE FROM books WHERE id IN (:ids)")
    suspend fun deleteBooks(ids: List<Long>)

    @Query("DELETE FROM books WHERE folderId = :folderId")
    suspend fun deleteBooksOfFolder(folderId: Long)

    @Query("SELECT coverPath FROM books WHERE folderId = :folderId AND coverPath IS NOT NULL")
    suspend fun coverPathsOfFolder(folderId: Long): List<String>

    @Query("UPDATE books SET lastOpenedAt = :at WHERE id = :id")
    suspend fun markOpened(id: Long, at: Long)

    /** Kütüphaneden kaldırılan kitaplar hariç. */
    @Query(
        "SELECT id FROM books WHERE lastOpenedAt IS NOT NULL AND " +
            "COALESCE(NULLIF(fingerprint, ''), 'uri:' || documentUri) NOT IN " +
            "(SELECT bookKey FROM book_marks WHERE hidden = 1) ORDER BY lastOpenedAt DESC LIMIT 1",
    )
    suspend fun lastOpenedBookId(): Long?

    // --- Eşitlenen dosyalar ---

    /** Silinen kitapların anahtarları saklanır: eşitleme onları geri getirmesin. */
    @Query(
        "INSERT OR IGNORE INTO removed_books (bookKey) SELECT DISTINCT fingerprint FROM books " +
            "WHERE id IN (:ids) AND fingerprint IS NOT NULL AND fingerprint != ''",
    )
    suspend fun rememberRemoved(ids: List<Long>)

    @Query(
        "INSERT OR IGNORE INTO removed_books (bookKey) SELECT DISTINCT fingerprint FROM books " +
            "WHERE folderId = :folderId AND fingerprint IS NOT NULL AND fingerprint != ''",
    )
    suspend fun rememberRemovedOfFolder(folderId: Long)

    @Query("SELECT bookKey FROM removed_books")
    suspend fun removedKeys(): List<String>

    /** Yeri değişip yeniden taranan kitap kütüphanededir, sayılmaz. */
    @Query("SELECT COUNT(*) FROM removed_books WHERE bookKey NOT IN (SELECT fingerprint FROM books WHERE fingerprint IS NOT NULL)")
    fun observeRemovedCount(): Flow<Int>

    @Query("DELETE FROM removed_books")
    suspend fun forgetRemoved()

    /** Kitabı ya da kitaba bağlı bir kaydı olan anahtarlar. */
    @Query(
        "SELECT fingerprint FROM books WHERE fingerprint IS NOT NULL UNION SELECT `key` FROM reading_positions " +
            "UNION SELECT bookKey FROM annotations UNION SELECT bookKey FROM book_marks " +
            "UNION SELECT bookKey FROM shelf_books UNION SELECT bookKey FROM series_books",
    )
    suspend fun recordedKeys(): List<String>

    @Query("SELECT * FROM replaced_books")
    suspend fun replacedBooks(): List<ReplacedBookEntity>

    @Query("UPDATE replaced_books SET newKey = :to WHERE newKey = :from")
    suspend fun forwardReplaced(from: String, to: String)

    @Query("DELETE FROM replaced_books WHERE oldKey = :key")
    suspend fun deleteReplaced(key: String)

    @Upsert
    suspend fun upsertReplaced(item: ReplacedBookEntity)

    // --- Arka plan zenginleştirme ---
    // after: önceki öbeğin son numarası. Dosyası açılamadığı için bekleyen kitap aynı turda yeniden gelmez.

    @Query("SELECT * FROM books WHERE coverState = 0 AND id > :after ORDER BY id LIMIT :limit")
    suspend fun pendingCovers(after: Long, limit: Int): List<BookEntity>

    /** EPUB meta verisinden gelen bilgiler; başlık ve yazar null gelirse değiştirilmez. */
    @Query(
        "UPDATE books SET title = COALESCE(:title, title), author = COALESCE(:author, author), " +
            "series = :series, seriesIndex = :seriesIndex WHERE id = :id",
    )
    suspend fun setMetadata(id: Long, title: String?, author: String?, series: String?, seriesIndex: Double?)

    /** Dosyasında serisi yazan, kütüphaneden kaldırılmamış, rafı henüz belli olmayan ve seri olarak paketlenmemiş kitaplar. */
    @Query(
        "SELECT * FROM books WHERE series IS NOT NULL AND " +
            "COALESCE(NULLIF(fingerprint, ''), 'uri:' || documentUri) NOT IN " +
            "(SELECT bookKey FROM book_marks WHERE shelfDecided = 1 OR hidden = 1 UNION SELECT bookKey FROM series_books) ORDER BY id",
    )
    suspend fun booksAwaitingShelf(): List<BookEntity>

    @Query("UPDATE books SET coverPath = :path, coverState = :state WHERE id = :id")
    suspend fun setCover(id: Long, path: String?, state: Int)

    @Query(
        "SELECT id, documentUri, sizeBytes FROM books " +
            "WHERE (fingerprint IS NULL OR fingerprint = '') AND id > :after ORDER BY id LIMIT :limit",
    )
    suspend fun missingFingerprints(after: Long, limit: Int): List<FingerprintTodo>

    @Query("UPDATE books SET fingerprint = :fingerprint WHERE id = :id")
    suspend fun setFingerprint(id: Long, fingerprint: String)

    // --- Okuma konumu ---

    @Query("SELECT * FROM reading_positions WHERE `key` = :key")
    suspend fun position(key: String): ReadingPositionEntity?

    @Query("SELECT * FROM reading_positions WHERE `key` = :key")
    fun observePosition(key: String): Flow<ReadingPositionEntity?>

    @Upsert
    suspend fun upsertPosition(position: ReadingPositionEntity)

    @Query("UPDATE books SET progress = :progress, page = :page, pageCount = :pageCount WHERE id = :id")
    suspend fun setProgress(id: Long, progress: Float, page: Int?, pageCount: Int?)

    @Query("SELECT * FROM reading_positions WHERE pageCount IS NULL")
    suspend fun positionsWithoutPages(): List<ReadingPositionEntity>

    /** updatedAt değişmez: konum yeni okunmuş sayılmasın. */
    @Query("UPDATE reading_positions SET page = :page, pageCount = :pageCount WHERE `key` = :key AND pageCount IS NULL")
    suspend fun setPages(key: String, page: Int, pageCount: Int)

    // --- Eşitleme ---

    /** Cihaza özgü "uri:" anahtarları hariç; parmak izi her cihazda aynıdır. */
    @Query("SELECT * FROM reading_positions WHERE `key` NOT LIKE 'uri:%'")
    suspend fun syncablePositions(): List<ReadingPositionEntity>

    @Query(
        "SELECT fingerprint, MAX(lastOpenedAt) AS lastOpenedAt FROM books " +
            "WHERE fingerprint IS NOT NULL AND fingerprint != '' AND lastOpenedAt IS NOT NULL GROUP BY fingerprint",
    )
    suspend fun openedByFingerprint(): List<OpenedBook>

    @Query("UPDATE books SET lastOpenedAt = :at WHERE fingerprint = :fingerprint AND (lastOpenedAt IS NULL OR lastOpenedAt < :at)")
    suspend fun raiseLastOpened(fingerprint: String, at: Long)

    /** Taşınan veya yeniden eklenen kitap "Okumaya devam et"te eski sırasını alır. */
    @Query(
        "UPDATE books SET lastOpenedAt = (SELECT p.updatedAt FROM reading_positions p WHERE p.`key` = books.fingerprint) " +
            "WHERE lastOpenedAt IS NULL AND fingerprint IN (SELECT `key` FROM reading_positions)",
    )
    suspend fun restoreLastOpened()

    /** Kitap ilerlemelerini konum tablosundan yeniler (eşitlemeyle gelen veya dosyası taşınan kitaplar için). */
    @Query(
        "UPDATE books SET " +
            "progress = (SELECT p.progress FROM reading_positions p WHERE p.`key` = " +
            "COALESCE(NULLIF(books.fingerprint, ''), 'uri:' || books.documentUri)), " +
            "page = (SELECT p.page FROM reading_positions p WHERE p.`key` = " +
            "COALESCE(NULLIF(books.fingerprint, ''), 'uri:' || books.documentUri)), " +
            "pageCount = (SELECT p.pageCount FROM reading_positions p WHERE p.`key` = " +
            "COALESCE(NULLIF(books.fingerprint, ''), 'uri:' || books.documentUri)) " +
            "WHERE COALESCE(NULLIF(fingerprint, ''), 'uri:' || documentUri) IN (SELECT `key` FROM reading_positions)",
    )
    suspend fun refreshProgressFromPositions()
}
