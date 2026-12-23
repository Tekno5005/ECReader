/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.DocumentsContract
import androidx.room.withTransaction
import io.github.tekno5005.ecreader.scanner.CoverGenerator
import io.github.tekno5005.ecreader.scanner.BookMetadataExtractor
import io.github.tekno5005.ecreader.scanner.Fingerprint
import io.github.tekno5005.ecreader.scanner.FolderScanner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.util.concurrent.ConcurrentHashMap

data class ScanReport(
    val added: Int,
    val removed: Int,
    val failedFolders: List<String>,
)

enum class DeleteFileResult { DELETED, NEEDS_PERMISSION, FAILED }

class LibraryRepository(
    context: Context,
    private val db: AppDatabase,
    private val scanner: FolderScanner,
    private val covers: CoverGenerator,
    private val metadata: BookMetadataExtractor,
    /** Uygulama ömrü boyunca yaşayan kapsam: kapak üretimi ekran değişse de sürsün. */
    private val appScope: CoroutineScope,
) {
    private val resolver = context.contentResolver
    private val dao = db.libraryDao()
    private val marksDao = db.bookMarksDao()
    private val scanMutex = Mutex()
    private val enrichMutex = Mutex()

    val books: Flow<List<LibraryBook>> =
        combine(dao.observeBooks(), marksDao.observeMarks(), marksDao.observeShelfBooks()) { books, marks, shelfBooks ->
            val marksByKey = marks.associateBy { it.bookKey }
            val shelvesByKey = shelfBooks.groupBy({ it.bookKey }, { it.shelfId })
            books.map { book ->
                val key = book.knownKey()
                val m = marksByKey[key]
                LibraryBook(
                    book = book.withCustom(m),
                    originalTitle = book.title,
                    originalAuthor = book.author,
                    favorite = m?.favorite == true,
                    toRead = m?.toRead == true,
                    finished = m?.finished == true,
                    hidden = m?.hidden == true,
                    shelfIds = shelvesByKey[key]?.toSet().orEmpty(),
                )
            }
        }
    val shelves: Flow<List<ShelfEntity>> = marksDao.observeShelves()
    val folders: Flow<List<FolderEntity>> = dao.observeFolders()

    /** Kullanıcının verdiği başlık/yazar uygulanmış kitap. */
    suspend fun book(id: Long): BookEntity? =
        dao.book(id)?.let { it.withCustom(marksDao.marks(it.knownKey())) }

    /** Kullanıcı başlığı değiştirdiyse o, değilse null. */
    suspend fun customTitle(book: BookEntity): String? = marksDao.marks(book.knownKey())?.customTitle

    private fun BookEntity.knownKey(): String = fingerprint?.takeIf { it.isNotEmpty() } ?: ("uri:$documentUri")

    private fun BookEntity.withCustom(m: BookMarksEntity?): BookEntity = when {
        m == null || (m.customTitle == null && m.customAuthor == null) -> this
        else -> copy(
            title = m.customTitle ?: title,
            author = if (m.customAuthor != null) m.customAuthor.ifEmpty { null } else author,
        )
    }

    // --- İşaretler ve raflar ---

    /** Kitabın işaretlerini değiştirir (favori, okunacak, okundu, gizli, başlık/yazar). */
    suspend fun updateMarks(bookId: Long, change: (BookMarksEntity) -> BookMarksEntity) = withContext(Dispatchers.IO) {
        val book = dao.book(bookId) ?: return@withContext
        val key = computeKey(book)
        db.withTransaction {
            val current = marksDao.marks(key) ?: BookMarksEntity(bookKey = key)
            marksDao.upsertMarks(change(current).copy(bookKey = key, updatedAt = System.currentTimeMillis()))
        }
    }

    suspend fun setOnShelf(bookId: Long, shelfId: Long, on: Boolean) = withContext(Dispatchers.IO) {
        val book = dao.book(bookId) ?: return@withContext
        val key = computeKey(book)
        if (on) marksDao.addToShelf(ShelfBookEntity(shelfId, key)) else marksDao.removeFromShelf(shelfId, key)
    }

    /** Rafı oluşturur (aynı ad varsa onu kullanır) ve kitabı ekler. */
    suspend fun addToNewShelf(bookId: Long, name: String) = withContext(Dispatchers.IO) {
        val book = dao.book(bookId) ?: return@withContext
        val key = computeKey(book)
        db.withTransaction {
            val shelfId = marksDao.shelfByName(name)?.id
                ?: marksDao.insertShelf(ShelfEntity(name = name, createdAt = System.currentTimeMillis()))
            marksDao.addToShelf(ShelfBookEntity(shelfId, key))
        }
    }

    suspend fun deleteShelf(shelfId: Long) = marksDao.deleteShelf(shelfId)

    // --- Dosyayı silme ---

    suspend fun folderOf(bookId: Long): FolderEntity? = dao.book(bookId)?.let { dao.folder(it.folderId) }

    /** Klasörler salt okunur izinle eklenir; yazma izni yalnızca dosya silinecekse istenir. */
    suspend fun grantWrite(treeUri: Uri) = withContext(Dispatchers.IO) {
        resolver.takePersistableUriPermission(treeUri, READ_WRITE)
    }

    /** Kitap dosyasını cihazdan kalıcı olarak siler. Okuma konumu ve notlar veritabanında kalır. */
    suspend fun deleteFile(bookId: Long): DeleteFileResult = withContext(Dispatchers.IO) {
        val book = dao.book(bookId) ?: return@withContext DeleteFileResult.FAILED
        val folder = dao.folder(book.folderId) ?: return@withContext DeleteFileResult.FAILED
        val writable = resolver.persistedUriPermissions.any { it.isWritePermission && it.uri.toString() == folder.treeUri }
        if (!writable) return@withContext DeleteFileResult.NEEDS_PERMISSION
        val deleted = try {
            DocumentsContract.deleteDocument(resolver, Uri.parse(book.documentUri))
        } catch (e: FileNotFoundException) {
            false
        } catch (e: RuntimeException) {
            // Sağlayıcı silmeyi desteklemiyor veya reddetti.
            false
        }
        if (!deleted) return@withContext DeleteFileResult.FAILED
        scanMutex.withLock { dao.deleteBooks(listOf(book.id)) }
        book.coverPath?.let { File(it).delete() }
        DeleteFileResult.DELETED
    }

    // --- Uygulamanın yenilediği dosya ---

    /** Okuyucuda açık kitaplar; dosyaları altlarından değiştirilmez. */
    private val opened = ConcurrentHashMap.newKeySet<Long>()

    fun setOpened(bookId: Long, open: Boolean) {
        if (open) opened.add(bookId) else opened.remove(bookId)
    }

    /**
     * [write] ile dosyanın içeriğini değiştirir. İçerik değişince parmak izi de değiştiğinden konum, notlar,
     * işaretler ve raflar yeni anahtara taşınır.
     *
     * @param knownKey dosyanın son yazılıştaki parmak izi; kitap kütüphanede olmasa da eşitlemeden konumu olabilir
     * @return yeni parmak izi (hesaplanamadıysa ""); kitap okuyucuda açıksa null, dosyaya dokunulmaz
     */
    suspend fun replaceFile(file: Uri, knownKey: String?, size: Long, write: () -> Unit): String? = withContext(Dispatchers.IO) {
        scanMutex.withLock {
            // Aynı dosyanın adresi, hangi klasör izniyle erişildiğine göre değişir; belge kimliği değişmez.
            val documentId = DocumentsContract.getDocumentId(file)
            val rows = dao.allBooks().filter {
                val uri = Uri.parse(it.documentUri)
                uri.authority == file.authority && DocumentsContract.getDocumentId(uri) == documentId
            }
            if (rows.any { it.id in opened }) return@withLock null
            val oldKeys = (rows.map { computeKey(it) } + listOfNotNull(knownKey)).distinct()
            write()
            val key = Fingerprint.of(resolver, file, size) ?: return@withLock ""
            db.withTransaction {
                oldKeys.filter { it != key }.forEach { moveKey(it, key) }
                rows.forEach { dao.setFingerprint(it.id, key) }
            }
            key
        }
    }

    private suspend fun moveKey(from: String, to: String) {
        dao.position(from)?.let { old ->
            val current = dao.position(to)
            if (current == null || current.updatedAt < old.updatedAt) dao.upsertPosition(old.copy(key = to))
            dao.deletePosition(from)
        }
        db.annotationDao().moveTo(from, to, System.currentTimeMillis())
        marksDao.marks(from)?.let { old ->
            if (marksDao.marks(to) == null) marksDao.upsertMarks(old.copy(bookKey = to))
            marksDao.deleteMarks(from)
        }
        marksDao.moveShelves(from, to)
        marksDao.deleteShelves(from)
    }

    /** @return yeni eklendiyse true, zaten varsa false. SecurityException fırlatabilir. */
    suspend fun addFolder(treeUri: Uri): Boolean = withContext(Dispatchers.IO) {
        resolver.takePersistableUriPermission(treeUri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        if (dao.folderByUri(treeUri.toString()) != null) return@withContext false
        val name = runCatching { scanner.displayName(treeUri) }.getOrNull()
            ?: treeUri.lastPathSegment?.substringAfterLast(':')
            ?: "Klasör"
        dao.insertFolder(
            FolderEntity(treeUri = treeUri.toString(), displayName = name, addedAt = System.currentTimeMillis()),
        ) != -1L
    }

    suspend fun removeFolder(folder: FolderEntity) = withContext(Dispatchers.IO) {
        scanMutex.withLock {
            dao.coverPathsOfFolder(folder.id).forEach { File(it).delete() }
            db.withTransaction {
                dao.deleteBooksOfFolder(folder.id)
                dao.deleteFolder(folder.id)
            }
            runCatching {
                resolver.releasePersistableUriPermission(Uri.parse(folder.treeUri), READ_WRITE)
            }
        }
    }

    suspend fun lastOpenedBookId(): Long? = withContext(Dispatchers.IO) { dao.lastOpenedBookId() }

    suspend fun markOpened(bookId: Long) = withContext(Dispatchers.IO) {
        dao.markOpened(bookId, System.currentTimeMillis())
    }

    /** Tüm klasörleri artımlı olarak tarar: sadece yeni, değişen ve silinen dosyalar işlenir. */
    suspend fun rescanAll(): ScanReport = withContext(Dispatchers.IO) {
        val report = scanMutex.withLock {
            var added = 0
            var removed = 0
            val failed = mutableListOf<String>()
            for (folder in dao.folders()) {
                try {
                    val (a, r) = syncFolder(folder)
                    added += a
                    removed += r
                } catch (e: SecurityException) {
                    failed += folder.displayName
                } catch (e: IllegalArgumentException) {
                    // Klasör silinmiş veya sağlayıcı artık yok.
                    failed += folder.displayName
                }
            }
            ScanReport(added, removed, failed)
        }
        enrichInBackground()
        report
    }

    private suspend fun syncFolder(folder: FolderEntity): Pair<Int, Int> {
        val found = scanner.scan(Uri.parse(folder.treeUri))
        val existing = dao.snapshots(folder.id).associateBy { it.documentUri }
        val now = System.currentTimeMillis()

        val toInsert = mutableListOf<BookEntity>()
        val changed = mutableListOf<Pair<BookSnapshot, FolderScanner.FoundFile>>()
        for (file in found) {
            val old = existing[file.documentUri]
            when {
                old == null -> toInsert += BookEntity(
                    folderId = folder.id,
                    documentUri = file.documentUri,
                    fileName = file.name,
                    title = titleFromFileName(file.name),
                    format = file.format,
                    sizeBytes = file.size,
                    lastModified = file.lastModified,
                    addedAt = now,
                )
                old.sizeBytes != file.size || old.lastModified != file.lastModified ->
                    changed += old to file
            }
        }
        val foundUris = found.mapTo(HashSet()) { it.documentUri }
        val gone = existing.values.filter { it.documentUri !in foundUris }

        db.withTransaction {
            if (toInsert.isNotEmpty()) dao.insertBooks(toInsert)
            changed.forEach { (old, file) -> dao.markChanged(old.id, file.size, file.lastModified) }
            gone.chunked(500).forEach { chunk -> dao.deleteBooks(chunk.map { it.id }) }
        }
        gone.forEach { it.coverPath?.let { path -> File(path).delete() } }
        return toInsert.size to gone.size
    }

    /** Kapakları, sonra parmak izlerini sırayla üretir. Aynı anda tek çalışma. */
    fun enrichInBackground() {
        appScope.launch(Dispatchers.IO) {
            if (!enrichMutex.tryLock()) return@launch
            try {
                fillMissingPages()
                generateCovers()
                generateMetadata()
                computeFingerprints()
            } finally {
                enrichMutex.unlock()
            }
        }
    }

    /** Eski kayıtlarda sayfa sayısını konumdan geri hesaplar; bulunamayan, kitap açılınca yazılır. */
    private suspend fun fillMissingPages() {
        val found = dao.positionsWithoutPages().mapNotNull { p ->
            PageProgress.derive(p.locator, p.progress)?.let { p.key to it }
        }
        if (found.isEmpty()) return
        db.withTransaction {
            found.forEach { (key, pages) -> dao.setPages(key, pages.page, pages.count) }
            dao.refreshProgressFromPositions()
        }
    }

    private suspend fun generateCovers() {
        while (true) {
            val batch = dao.pendingPdfCovers(limit = 10)
            if (batch.isEmpty()) return
            for (book in batch) {
                val file = runCatching { covers.renderPdfCover(book) }.getOrNull()
                book.coverPath?.takeIf { it != file?.path }?.let { File(it).delete() }
                dao.setCover(
                    id = book.id,
                    path = file?.path,
                    state = if (file != null) CoverState.DONE else CoverState.FAILED,
                )
            }
        }
    }

    /** PDF dışındakiler: başlık, yazar ve kapak. Dosya başına bir kez (değişirse yeniden). */
    private suspend fun generateMetadata() {
        while (true) {
            val batch = dao.pendingOtherCovers(limit = 5)
            if (batch.isEmpty()) return
            for (book in batch) {
                val result = runCatching { metadata.extract(book) }.getOrNull()
                val file = result?.cover
                book.coverPath?.takeIf { it != file?.path }?.let { File(it).delete() }
                if (result != null) dao.setMetadata(book.id, result.title, result.author)
                dao.setCover(
                    id = book.id,
                    path = file?.path,
                    state = if (file != null) CoverState.DONE else CoverState.FAILED,
                )
            }
        }
    }

    private suspend fun computeFingerprints() {
        while (true) {
            val batch = dao.missingFingerprints(limit = 50)
            if (batch.isEmpty()) return
            for (todo in batch) {
                val fp = Fingerprint.of(resolver, Uri.parse(todo.documentUri), todo.sizeBytes)
                dao.setFingerprint(todo.id, fp ?: "")
            }
        }
    }

    /** Kitabın konum anahtarı; parmak izi henüz yoksa şimdi hesaplanır (64 KB okuma). */
    suspend fun positionKey(book: BookEntity): String = withContext(Dispatchers.IO) { computeKey(book) }

    private suspend fun computeKey(book: BookEntity): String {
        val existing = book.fingerprint?.takeIf { it.isNotEmpty() }
        if (existing != null) return existing
        val computed = if (book.fingerprint == null) {
            Fingerprint.of(resolver, Uri.parse(book.documentUri), book.sizeBytes)
                ?.also { dao.setFingerprint(book.id, it) }
        } else {
            null
        }
        return computed ?: ("uri:" + book.documentUri)
    }

    suspend fun loadPosition(book: BookEntity): String? = withContext(Dispatchers.IO) {
        dao.position(computeKey(book))?.locator
    }

    suspend fun savePosition(book: BookEntity, locator: String, progress: Float, pages: PageProgress) = withContext(Dispatchers.IO) {
        val clamped = progress.coerceIn(0f, 1f)
        val key = computeKey(book)
        db.withTransaction {
            dao.upsertPosition(
                ReadingPositionEntity(
                    key = key,
                    locator = locator,
                    progress = clamped,
                    updatedAt = System.currentTimeMillis(),
                    page = pages.page,
                    pageCount = pages.count,
                ),
            )
            dao.setProgress(book.id, clamped, pages.page, pages.count)
        }
    }

    private fun titleFromFileName(name: String): String =
        name.substringBeforeLast('.').removeSuffix(".fb2").replace('_', ' ').trim().ifEmpty { name }

    private companion object {
        const val READ_WRITE = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
    }
}
