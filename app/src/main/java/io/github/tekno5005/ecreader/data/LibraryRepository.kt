/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.data

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.room.withTransaction
import io.github.tekno5005.ecreader.scanner.CoverGenerator
import io.github.tekno5005.ecreader.scanner.EpubMetadataExtractor
import io.github.tekno5005.ecreader.scanner.Fingerprint
import io.github.tekno5005.ecreader.scanner.FolderScanner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

data class ScanReport(
    val added: Int,
    val removed: Int,
    val failedFolders: List<String>,
)

class LibraryRepository(
    context: Context,
    private val db: AppDatabase,
    private val scanner: FolderScanner,
    private val covers: CoverGenerator,
    private val epubMetadata: EpubMetadataExtractor,
    /** Uygulama ömrü boyunca yaşayan kapsam: kapak üretimi ekran değişse de sürsün. */
    private val appScope: CoroutineScope,
) {
    private val resolver = context.contentResolver
    private val dao = db.libraryDao()
    private val scanMutex = Mutex()
    private val enrichMutex = Mutex()

    val books: Flow<List<BookEntity>> = dao.observeBooks()
    val folders: Flow<List<FolderEntity>> = dao.observeFolders()

    suspend fun book(id: Long): BookEntity? = dao.book(id)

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
                resolver.releasePersistableUriPermission(
                    Uri.parse(folder.treeUri),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION,
                )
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
                generateCovers()
                generateEpubMetadata()
                computeFingerprints()
            } finally {
                enrichMutex.unlock()
            }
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

    /** EPUB: Readium ile başlık, yazar ve kapak. Dosya başına bir kez (değişirse yeniden). */
    private suspend fun generateEpubMetadata() {
        while (true) {
            val batch = dao.pendingEpubCovers(limit = 5)
            if (batch.isEmpty()) return
            for (book in batch) {
                val result = runCatching { epubMetadata.extract(book) }.getOrNull()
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

    suspend fun savePosition(book: BookEntity, locator: String, progress: Float) = withContext(Dispatchers.IO) {
        val clamped = progress.coerceIn(0f, 1f)
        val key = computeKey(book)
        db.withTransaction {
            dao.upsertPosition(
                ReadingPositionEntity(
                    key = key,
                    locator = locator,
                    progress = clamped,
                    updatedAt = System.currentTimeMillis(),
                ),
            )
            dao.setProgress(book.id, clamped)
        }
    }

    private fun titleFromFileName(name: String): String =
        name.substringBeforeLast('.').replace('_', ' ').trim().ifEmpty { name }
}
