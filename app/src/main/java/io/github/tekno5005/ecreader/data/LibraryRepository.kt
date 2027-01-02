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
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.scanner.BookMetadataExtractor
import io.github.tekno5005.ecreader.scanner.Fingerprint
import io.github.tekno5005.ecreader.scanner.FolderScanner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class ScanReport(
    val added: Int,
    val removed: Int,
    val failedFolders: List<String>,
    /** Bir bölümü okunamayan klasörler (ör. bulut klasörü yükleniyor). */
    val incompleteFolders: List<String>,
)

enum class DeleteFileResult { DELETED, NEEDS_PERMISSION, FAILED }

/**
 * Eşitlenen cihazların birbirine verdiği kitap dosyası.
 *
 * @property key parmak izi
 * @property replaces dosyanın önceki içeriklerinin anahtarları
 */
data class SharedFile(val key: String, val name: String, val format: BookFormat, val size: Long, val replaces: List<String>)

class LibraryRepository(
    context: Context,
    private val db: AppDatabase,
    private val scanner: FolderScanner,
    private val metadata: BookMetadataExtractor,
    private val chosenCovers: ChosenCovers,
    /** Uygulama ömrü boyunca yaşayan kapsam: kapak üretimi ekran değişse de sürsün. */
    private val appScope: CoroutineScope,
    /** Klasör iznini bırakır; başka kullanan varsa izin kalır. */
    private val releaseFolder: suspend (treeUri: String) -> Unit,
) {
    private val resolver = context.contentResolver
    private val openedDir = openedFilesDir(context)
    private val dao = db.libraryDao()
    private val marksDao = db.bookMarksDao()
    private val seriesDao = db.seriesDao()
    private val scanMutex = Mutex()
    private val enrichMutex = Mutex()

    val books: Flow<List<LibraryBook>> =
        combine(
            dao.observeBooks(), marksDao.observeMarks(), marksDao.observeShelfBooks(), seriesDao.observe(), chosenCovers.files,
        ) { books, marks, shelfBooks, seriesBooks, covers ->
            val marksByKey = marks.associateBy { it.bookKey }
            val seriesByKey = seriesBooks.associate { it.bookKey to it.series }
            val shelvesByKey = shelfBooks.groupBy({ it.bookKey }, { it.shelfId })
            books.map { book ->
                val key = book.knownKey()
                val m = marksByKey[key]
                LibraryBook(
                    book = book.withCustom(m, covers[key]),
                    originalTitle = book.title,
                    originalAuthor = book.author,
                    originalSeriesIndex = book.seriesIndex,
                    seriesIndexGiven = m?.customSeriesIndex != null,
                    coverHidden = m?.coverHidden == true,
                    coverChosen = key in covers,
                    favorite = m?.favorite == true,
                    toRead = m?.toRead == true,
                    finished = m?.finished == true,
                    hidden = m?.hidden == true,
                    shelfIds = shelvesByKey[key]?.toSet().orEmpty(),
                    series = seriesByKey[key],
                )
            }
        }
    val shelves: Flow<List<ShelfEntity>> = marksDao.observeShelves()
    val folders: Flow<List<FolderEntity>> = dao.observeFolders()

    /** Kullanıcının kitap bilgisinde yaptığı değişiklikler uygulanmış kitap. */
    suspend fun book(id: Long): BookEntity? = withContext(Dispatchers.IO) {
        dao.book(id)?.let { it.withCustom(marksDao.marks(it.knownKey()), chosenCovers.all()[it.knownKey()]) }
    }

    /** Kullanıcı başlığı değiştirdiyse o, değilse null. */
    suspend fun customTitle(book: BookEntity): String? = marksDao.marks(book.knownKey())?.customTitle

    private fun BookEntity.knownKey(): String = keyOf(fingerprint, documentUri)

    private fun keyOf(fingerprint: String?, documentUri: String): String =
        fingerprint?.takeIf { it.isNotEmpty() } ?: "uri:$documentUri"

    private fun BookEntity.withCustom(m: BookMarksEntity?, chosenCover: File?): BookEntity = copy(
        title = m?.customTitle ?: title,
        author = if (m?.customAuthor != null) m.customAuthor.ifEmpty { null } else author,
        seriesIndex = m?.customSeriesIndex ?: seriesIndex,
        coverPath = if (m?.coverHidden == true) null else chosenCover?.path ?: coverPath,
    )

    // --- İşaretler, raflar ve seriler ---

    /** Kitabın işaretlerini değiştirir (favori, okunacak, okundu, gizli, kitap bilgisi). */
    suspend fun updateMarks(bookId: Long, change: (BookMarksEntity) -> BookMarksEntity) = withContext(Dispatchers.IO) {
        val book = dao.book(bookId) ?: return@withContext
        val key = computeKey(book)
        db.withTransaction {
            val current = marksDao.marks(key) ?: BookMarksEntity(bookKey = key)
            val now = System.currentTimeMillis()
            marksDao.upsertMarks(change(current).copy(bookKey = key, updatedAt = now).stamped(current, now))
        }
    }

    /** Kitap bilgisini değiştirir; sıra serinin diğer cihazdaki kaydına da geçer. */
    suspend fun updateInfo(bookId: Long, change: (BookMarksEntity) -> BookMarksEntity) = withContext(Dispatchers.IO) {
        val key = computeKey(dao.book(bookId) ?: return@withContext)
        db.withTransaction {
            val index = marksDao.marks(key)?.customSeriesIndex
            updateMarks(bookId, change)
            if (marksDao.marks(key)?.customSeriesIndex != index) seriesDao.touch(key, System.currentTimeMillis())
        }
    }

    /**
     * @param image kitabın yeni kapağı; null = dosyadaki kapağa dönülür
     * @throws IOException kaydedilemedi
     */
    suspend fun chooseCover(bookId: Long, image: File?) = withContext(Dispatchers.IO) {
        val book = dao.book(bookId) ?: return@withContext
        // Parmak izi yoksa kapak kitaba bağlanamaz.
        val key = computeKey(book).takeUnless { it.startsWith("uri:") } ?: throw IOException(string(R.string.book_file_unreadable_now))
        chosenCovers.set(key, image)
    }

    /**
     * Serinin adını ve kitaplarını birlikte kaydeder.
     *
     * @param series null = yeni seri
     * @return yerini seriye bırakıp silinen rafların adları
     */
    suspend fun saveSeries(series: String?, name: String, add: Set<Long>, remove: Set<Long>): List<String> =
        withContext(Dispatchers.IO) {
            db.withTransaction {
                val now = System.currentTimeMillis()
                if (series != null && series != name) seriesDao.rename(series, name, now)
                remove.mapNotNull { dao.book(it) }.forEach { seriesDao.upsert(SeriesBookEntity(computeKey(it), null, now)) }
                val books = add.mapNotNull { dao.book(it) }.map { SeriesBookEntity(computeKey(it), name, now) }
                if (books.isEmpty()) emptyList() else db.putInSeries(books)
            }
        }

    /** Kitaplara verilen sırayla 1, 2, 3… yazar; sıra bir bütün olarak eşitlensin diye hepsinin seri kaydı tazelenir. */
    suspend fun orderSeries(bookIds: List<Long>) = withContext(Dispatchers.IO) {
        db.withTransaction {
            val now = System.currentTimeMillis()
            bookIds.mapNotNull { dao.book(it) }.forEachIndexed { i, book ->
                updateMarks(book.id) { it.copy(customSeriesIndex = i + 1.0) }
                seriesDao.touch(computeKey(book), now)
            }
        }
    }

    /** Kitaplar kütüphanede tek tek görünür; dosyalara dokunulmaz. */
    suspend fun dissolveSeries(series: String) = seriesDao.rename(series, null, System.currentTimeMillis())

    /** Serideki kitapla birlikte rafa giren ve çıkanlar: serinin bütün kitapları. */
    private suspend fun packedWith(key: String): List<String> =
        seriesDao.find(key)?.series?.let { seriesDao.keysOf(it) } ?: listOf(key)

    suspend fun setOnShelf(bookId: Long, shelfId: Long, on: Boolean) = withContext(Dispatchers.IO) {
        val book = dao.book(bookId) ?: return@withContext
        val key = computeKey(book)
        db.withTransaction { packedWith(key).forEach { place(it, shelfId, on, System.currentTimeMillis()) } }
    }

    /** Rafı oluşturur (aynı ad varsa onu kullanır) ve kitabı ekler. */
    suspend fun addToNewShelf(bookId: Long, name: String) = withContext(Dispatchers.IO) {
        val book = dao.book(bookId) ?: return@withContext
        val key = computeKey(book)
        db.withTransaction {
            val now = System.currentTimeMillis()
            val shelfId = shelfNamed(name, now)
            packedWith(key).forEach { place(it, shelfId, on = true, now) }
        }
    }

    /**
     * Rafın adını ve kitaplarını birlikte kaydeder.
     *
     * @param shelfId null = yeni raf
     */
    suspend fun saveShelf(shelfId: Long?, name: String, add: Set<Long>, remove: Set<Long>) = withContext(Dispatchers.IO) {
        db.withTransaction {
            val now = System.currentTimeMillis()
            if (shelfId != null) marksDao.renameShelf(shelfId, name, now)
            val id = shelfId ?: shelfNamed(name, now)
            suspend fun keysOf(ids: Set<Long>) = ids.mapNotNull { dao.book(it) }.flatMap { packedWith(computeKey(it)) }.distinct()
            keysOf(add).forEach { place(it, id, on = true, now) }
            keysOf(remove).forEach { place(it, id, on = false, now) }
        }
    }

    suspend fun deleteShelf(shelfId: Long) = db.withTransaction { marksDao.deleteShelf(shelfId, System.currentTimeMillis()) }

    /**
     * Bu addaki raf; yoksa oluşturulur, silinmişse geri gelir.
     *
     * @param at bkz. [ShelfEntity.updatedAt]
     */
    private suspend fun shelfNamed(name: String, at: Long): Long {
        val known = marksDao.shelfByName(name)
            ?: return marksDao.insertShelf(ShelfEntity(name = name, createdAt = System.currentTimeMillis(), updatedAt = at))
        if (known.deleted) marksDao.updateShelf(known.copy(name = name, deleted = false, updatedAt = maxOf(at, known.updatedAt + 1)))
        return known.id
    }

    /** Kitabı rafa koyar ya da raftan çıkarır; bundan sonra serisi kitabın rafını değiştirmez. */
    private suspend fun place(key: String, shelfId: Long, on: Boolean, at: Long) {
        if (on) marksDao.addToShelf(shelfId, key, at) else marksDao.removeFromShelf(shelfId, key, at)
        val marks = marksDao.marks(key) ?: BookMarksEntity(bookKey = key)
        marksDao.upsertMarks(marks.copy(shelfDecided = true))
    }

    /**
     * Aynı serinin en az iki kitabını seri adındaki rafa toplar; o adda raf varsa tek kitap da ona girer. Kullanıcı o adda
     * bir seri paketlediyse yanına raf açılmaz.
     */
    private suspend fun groupSeries() = db.withTransaction {
        dao.booksAwaitingShelf().groupBy { it.series.orEmpty().lowercase(Locale.ROOT) }.values.forEach { books ->
            val name = books.first().series.orEmpty()
            if (seriesDao.exists(name)) return@forEach
            val keys = books.map { it.knownKey() }.distinct()
            if (keys.size > 1 || marksDao.shelfByName(name)?.deleted == false) {
                val shelfId = shelfNamed(name, at = 0)
                keys.forEach { place(it, shelfId, on = true, at = 0) }
            }
        }
    }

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
        val writable = folder.isOpenedFiles ||
            resolver.persistedUriPermissions.any { it.isWritePermission && it.uri.toString() == folder.treeUri }
        if (!writable) return@withContext DeleteFileResult.NEEDS_PERMISSION
        val file = Uri.parse(book.documentUri)
        val deleted = try {
            DocumentsContract.deleteDocument(resolver, file)
        } catch (e: FileNotFoundException) {
            false
        } catch (e: RuntimeException) {
            // Sağlayıcı silmeyi desteklemiyor veya reddetti.
            false
        }
        if (!deleted) return@withContext DeleteFileResult.FAILED
        scanMutex.withLock {
            val rows = rowsOf(file)
            dao.rememberRemoved(rows.map { it.id })
            dao.deleteBooks(rows.map { it.id })
            rows.forEach { row -> row.coverPath?.let { File(it).delete() } }
        }
        DeleteFileResult.DELETED
    }

    /**
     * Dosyanın kayıtları; iç içe klasörler eklendiyse birden çoktur. Aynı dosyanın adresi, hangi klasör izniyle
     * erişildiğine göre değişir; belge kimliği değişmez.
     */
    private suspend fun rowsOf(file: Uri): List<BookEntity> {
        val documentId = DocumentsContract.getDocumentId(file)
        return dao.allBooks().filter {
            val uri = Uri.parse(it.documentUri)
            uri.authority == file.authority && DocumentsContract.getDocumentId(uri) == documentId
        }
    }

    // --- Uygulamanın yenilediği dosya ---

    /** Okuyucuda açık kitaplar; dosyaları altlarından değiştirilmez. */
    private val opened = ConcurrentHashMap.newKeySet<Long>()

    fun setOpened(bookId: Long, open: Boolean) {
        if (open) opened.add(bookId) else opened.remove(bookId)
    }

    /**
     * [write] ile dosyanın içeriğini değiştirir. İçerik değişince parmak izi de değiştiğinden konum, notlar,
     * işaretler, raflar ve seri yeni anahtara taşınır.
     *
     * @param knownKey dosyanın son yazılıştaki parmak izi; kitap kütüphanede olmasa da eşitlemeden konumu olabilir
     * @return yeni parmak izi (hesaplanamadıysa ""); kitap okuyucuda açıksa null, dosyaya dokunulmaz
     */
    suspend fun replaceFile(file: Uri, knownKey: String?, size: Long, write: () -> Unit): String? = withContext(Dispatchers.IO) {
        scanMutex.withLock {
            val rows = rowsOf(file)
            if (rows.any { it.id in opened }) return@withLock null
            val oldKeys = (rows.map { computeKey(it) } + listOfNotNull(knownKey)).distinct()
            write()
            val key = Fingerprint.of(resolver, file, size) ?: return@withLock ""
            db.withTransaction {
                // Aynı içerik kütüphanede eşitlemeyle gelmiş bir kopya olarak da durabilir: birini kaldıran kullanıcının
                // gördüğü diğeri kaybolmaz.
                val shown = dao.countWithFingerprint(key) > 0 && (oldKeys + key).any { isShown(it) }
                oldKeys.filter { it != key }.forEach { moveKey(it, key, System.currentTimeMillis()) }
                if (shown) setHidden(key, false)
                rows.forEach { dao.setFingerprint(it.id, key) }
            }
            key
        }
    }

    /**
     * Konumu, notları, işaretleri, seçilen kapağı, rafları ve seriyi yeni anahtara taşır. Yeni anahtarın kaydı olabilir:
     * dosya diğer cihazda daha önce değişmiş, kayıtları eşitlemeyle gelmiştir.
     *
     * @param notesChangedAt notların yeni değişiklik zamanı. Verilmezse notlar diğer cihazlarda taşınmaz; orada
     * dosyanın eski kopyası duruyor olabilir.
     */
    private suspend fun moveKey(from: String, to: String, notesChangedAt: Long = 0) {
        dao.position(from)?.let { movePosition(it, to) }
        db.annotationDao().moveTo(from, to, notesChangedAt)
        moveMarks(from, to)
        if (!from.startsWith("uri:")) {
            dao.forwardReplaced(from, to)
            dao.upsertReplaced(ReplacedBookEntity(from, to))
            // İçerik eski hâline döndü.
            dao.deleteReplaced(to)
        }
    }

    /** Kitap kütüphanede; kullanıcı kütüphaneden kaldırmamış. */
    private suspend fun isShown(key: String): Boolean = dao.countWithFingerprint(key) > 0 && marksDao.marks(key)?.hidden != true

    private suspend fun setHidden(key: String, hidden: Boolean) {
        marksDao.marks(key)?.let { if (it.hidden != hidden) marksDao.upsertMarks(it.copy(hidden = hidden)) }
    }

    private suspend fun movePosition(old: ReadingPositionEntity, to: String, locator: String = old.locator) {
        val current = dao.position(to)
        if (current == null || current.updatedAt < old.updatedAt) dao.upsertPosition(old.copy(key = to, locator = locator))
        dao.deletePosition(old.key)
    }

    /** İşaretler, seçilen kapak, raflar ve seri. */
    private suspend fun moveMarks(from: String, to: String) {
        marksDao.marks(from)?.let { old ->
            val current = marksDao.marks(to)
            marksDao.upsertMarks(
                current?.withNewerMarks(old)?.copy(
                    hidden = current.hidden || old.hidden,
                    customTitle = current.customTitle ?: old.customTitle,
                    customAuthor = current.customAuthor ?: old.customAuthor,
                    customSeriesIndex = current.customSeriesIndex ?: old.customSeriesIndex,
                    coverHidden = current.coverHidden || old.coverHidden,
                    shelfDecided = current.shelfDecided || old.shelfDecided,
                ) ?: old.copy(bookKey = to),
            )
            marksDao.deleteMarks(from)
        }
        chosenCovers.move(from, to)
        marksDao.shelfRecordsOf(from).forEach { old ->
            val current = marksDao.shelfBook(old.shelfId, to)
            if (current == null || isNewer(old.updatedAt, !old.removed, current.updatedAt, !current.removed)) {
                marksDao.upsertShelfBook(old.copy(bookKey = to))
            }
        }
        marksDao.deleteShelfRecords(from)
        seriesDao.find(from)?.let { old ->
            val current = seriesDao.find(to)
            if (current == null || current.updatedAt < old.updatedAt) seriesDao.upsert(old.copy(bookKey = to))
            seriesDao.delete(from)
        }
    }

    // --- Başka uygulamadan açılan dosya ---

    /**
     * [file]'ı taşıyarak kütüphaneye ekler ve açılmış sayar. Aynı içerik kütüphanede varsa ikinci kopya oluşmaz, o kitap
     * döner; kütüphaneden kaldırılmışsa geri gelir.
     *
     * @return kitabın numarası
     * @throws IOException kaydedilemedi
     */
    suspend fun addOpenedFile(file: File, name: String, format: BookFormat): Long = withContext(Dispatchers.IO) {
        val key = Fingerprint.of(resolver, Uri.fromFile(file), file.length()) ?: throw IOException(string(R.string.file_unreadable))
        val id = dao.booksWithFingerprint(key).firstOrNull(::canOpen)?.id ?: insertOpenedFile(file, name, format, key)
        if (marksDao.marks(key)?.hidden == true) updateMarks(id) { it.copy(hidden = false) }
        dao.markOpened(id, System.currentTimeMillis())
        enrichInBackground()
        id
    }

    private suspend fun insertOpenedFile(file: File, name: String, format: BookFormat, key: String): Long {
        val now = System.currentTimeMillis()
        val tree = OPENED_FILES.toString()
        dao.insertFolder(FolderEntity(treeUri = tree, displayName = "Açılan dosyalar", addedAt = now))
        val folder = dao.folderByUri(tree) ?: throw IOException(string(R.string.folder_record_failed))

        // 80 karakter, UTF-8'de ek ve uzantıyla birlikte 255 baytlık sınırı aşmaz.
        val base = safeFileName(name.replace(BOOK_EXTENSION, ""), maxLength = 80)
        val target = generateSequence(1) { it + 1 }
            .map { File(openedDir, if (it == 1) "$base.${format.extension}" else "$base ($it).${format.extension}") }
            .first { !it.exists() }
        if (!file.renameTo(target)) throw IOException(string(R.string.file_not_saved))

        val documentUri = DocumentsContract.buildDocumentUriUsingTree(OPENED_FILES, target.name).toString()
        dao.insertBooks(
            listOf(
                BookEntity(
                    folderId = folder.id,
                    documentUri = documentUri,
                    fileName = target.name,
                    title = titleFromFileName(target.name),
                    format = format,
                    sizeBytes = target.length(),
                    lastModified = target.lastModified(),
                    fingerprint = key,
                    addedAt = now,
                ),
            ),
        )
        return dao.bookId(documentUri)
    }

    // --- Eşitlenen kitap dosyaları ---

    /** Silindiği için eşitlemenin geri getirmediği kitapların sayısı. */
    val removedCount: Flow<Int> = dao.observeRemovedCount()

    /** Bu cihazda silinenler de sonraki eşitlemede yeniden alınır. */
    suspend fun forgetRemoved() = dao.forgetRemoved()

    /** Diğer cihaza verilebilecek kitaplar; kütüphaneden kaldırılan ve parmak izi henüz okunmamış olan verilmez. */
    suspend fun sharedFiles(): List<SharedFile> = withContext(Dispatchers.IO) {
        val hidden = marksDao.hiddenKeys().toSet()
        val older = dao.replacedBooks().groupBy({ it.newKey }, { it.oldKey })
        dao.allBooks()
            .filter { !it.fingerprint.isNullOrEmpty() && it.sizeBytes > 0 && it.fingerprint !in hidden }
            .distinctBy { it.fingerprint }
            .map { SharedFile(it.knownKey(), it.fileName, it.format, it.sizeBytes, older[it.knownKey()].orEmpty()) }
    }

    /** Kitabın dosyası bu cihazda silinmiş; yeri değişip yeniden bulunan sayılmaz. */
    suspend fun isRemoved(key: String): Boolean = withContext(Dispatchers.IO) {
        key in dao.removedKeys() && dao.countWithFingerprint(key) == 0
    }

    /**
     * Diğer cihazın dosyalarından bu cihazda eksik olanlar. Burada silinmiş kitap, burada yenilenmiş dosyanın eski hâli ve
     * şu an okuyucuda açık olan kitabın yeni hâli istenmez.
     *
     * @param copies burada da inmiş kitapların diğer cihazdaki dosyaları -> buradaki; bkz. [joinTwins]
     */
    suspend fun missingFiles(offered: List<SharedFile>, copies: Map<String, String>): List<SharedFile> = withContext(Dispatchers.IO) {
        val books = dao.allBooks()
        val here = books.mapNotNull { it.fingerprint }.toSet()
        val reading = books.filter { it.id in opened }.mapNotNull { it.fingerprint }.toSet()
        val removed = dao.removedKeys().toSet()
        val outdated = dao.replacedBooks().map { it.oldKey }.toSet()
        offered.filter { file ->
            file.key !in here && file.key !in removed && file.key !in outdated && file.replaces.none { it in reading } &&
                (file.replaces.any { it in here } || file.replaces.none { it in removed }) &&
                copies[file.key].let { it !in here && it !in removed }
        }
    }

    /**
     * İki cihazda ayrı ayrı inmiş kitapları bu cihazda tek kitap yapar: diğer dosyanın konumu, notları, işaretleri, rafları
     * ve serisi bu cihazın dosyasına geçer, dosyanın eşitlemeyle gelmiş kopyası silinir. Kullanıcının klasöründeki dosyaya
     * dokunulmaz.
     *
     * Kopya şu durumlarda kalır ve kitap sonraki eşitlemeye kadar eskisi gibi iki ayrı kitaptır: bu cihazın dosyasında
     * olmayan bir bölümü var, okuyucuda açık, kullanıcının klasöründe duruyor ya da bu cihazın dosyası açılamıyor.
     *
     * @return tek kitap olanlar
     */
    suspend fun joinTwins(twins: List<NovelTwin>): List<NovelTwin> = withContext(Dispatchers.IO) {
        if (twins.isEmpty()) return@withContext emptyList()
        scanMutex.withLock {
            val removed = dao.removedKeys().toSet()
            val recorded = dao.recordedKeys().toSet()
            twins.filter { twin ->
                val rows = dao.booksWithFingerprint(twin.own)
                if (rows.isEmpty() && twin.own !in removed) return@filter false
                val known = twin.others.filter { it in recorded }
                val copies = known.flatMap { dao.booksWithFingerprint(it) }
                val replaceable = copies.isEmpty() || (twin.complete && rows.any(::canOpen) &&
                    copies.all { it.id !in opened && dao.folder(it.folderId)?.isOpenedFiles == true })
                if (!replaceable) return@filter false
                db.withTransaction { join(twin, known, copies) }
                deleteFilesOf(copies)
                true
            }
        }
    }

    private fun deleteFilesOf(copies: List<BookEntity>) = copies.forEach { copy ->
        copy.coverPath?.let { File(it).delete() }
        File(openedDir, DocumentsContract.getDocumentId(Uri.parse(copy.documentUri))).delete()
    }

    private suspend fun join(twin: NovelTwin, known: List<String>, copies: List<BookEntity>) {
        // Kullanıcı iki kitaptan birini kütüphaneden kaldırdıysa kalan görünmeye devam eder.
        val hidden = marksDao.marks(twin.own)?.hidden == true && copies.all { marksDao.marks(it.knownKey())?.hidden == true }
        for (key in known) {
            // Bölümü burada olmayan konum ve not yerinde kalır; o bölüm inince taşınır.
            dao.position(key)?.let { old -> twin.place(old.locator)?.let { movePosition(old, twin.own, it) } }
            db.annotationDao().allOf(key).forEach { note ->
                twin.place(note.locator)?.let { db.annotationDao().insert(note.copy(bookKey = twin.own, locator = it)) }
            }
            moveMarks(key, twin.own)
        }
        setHidden(twin.own, hidden)
        copies.mapNotNull { it.lastOpenedAt }.maxOrNull()?.let { dao.raiseLastOpened(twin.own, it) }
        dao.deleteBooks(copies.map { it.id })
    }

    /**
     * İki cihazda da TXT olarak inmiş kitabın eşitlemeyle gelmiş kopyalarını bu cihazın dosyasıyla tek kitap yapar. TXT'de
     * bölümün değişmeyen bir adresi yoktur; kopya ancak bu cihazın dosyası baytı baytına onunla başlıyorsa silinir: bütün
     * içeriği buradadır, kayıtlı yerleri de burada aynı yeri gösterir. Konumu, notları, işaretleri, rafları ve serisi bu
     * cihazın dosyasına geçer.
     *
     * İçeriği farklı olan, okuyucuda açık olan ve kullanıcının klasöründe duran kopya kalır.
     *
     * @param own bu cihazın dosyasının anahtarı
     * @param others diğer cihazın dosyasının şimdiki ve önceki anahtarları
     */
    suspend fun joinTextCopies(own: String, others: Set<String>) = withContext(Dispatchers.IO) {
        scanMutex.withLock {
            val (ownCopies, ownFiles) = copiesAndFiles(own)
            val file = ownFiles.firstOrNull(::canOpen) ?: return@withLock
            for (key in others + own) {
                val (copies, files) = if (key == own) ownCopies to emptyList() else copiesAndFiles(key)
                if (copies.isEmpty() || files.isNotEmpty() || copies.any { it.id in opened || !startsWith(file, it) }) continue
                db.withTransaction {
                    if (key != own) {
                        // Kullanıcı iki kitaptan birini kütüphaneden kaldırdıysa kalan görünmeye devam eder.
                        val shown = isShown(key) || isShown(own)
                        moveKey(key, own)
                        setHidden(own, !shown)
                    }
                    copies.mapNotNull { it.lastOpenedAt }.maxOrNull()?.let { dao.raiseLastOpened(own, it) }
                    dao.deleteBooks(copies.map { it.id })
                    dao.refreshProgressFromPositions()
                }
                deleteFilesOf(copies)
            }
        }
    }

    /** Bu anahtarlı kitaplar: uygulamanın kendi klasöründekiler ve kullanıcının klasörlerindekiler. */
    private suspend fun copiesAndFiles(key: String): Pair<List<BookEntity>, List<BookEntity>> =
        dao.booksWithFingerprint(key).partition { dao.folder(it.folderId)?.isOpenedFiles == true }

    /** [book] dosyası [start] dosyasının bütün baytlarıyla başlıyor; biri okunamıyorsa false. */
    private fun startsWith(book: BookEntity, start: BookEntity): Boolean {
        fun open(b: BookEntity) = resolver.openInputStream(Uri.parse(b.documentUri))?.buffered() ?: throw FileNotFoundException(b.documentUri)
        return try {
            open(book).use { whole ->
                open(start).use { part -> generateSequence { part.read().takeIf { it >= 0 } }.all { it == whole.read() } }
            }
        } catch (e: IOException) {
            false
        } catch (e: RuntimeException) {
            // Sağlayıcı isteği reddetti.
            false
        }
    }

    /** Diğer cihaza gönderilecek kopya; hiçbiri açılamıyorsa null. */
    suspend fun fileOf(key: String): Uri? = withContext(Dispatchers.IO) {
        dao.booksWithFingerprint(key).firstOrNull(::canOpen)?.let { Uri.parse(it.documentUri) }
    }

    /** Eşitlemeyle gelen kitaplar için cihazdaki boş yer. */
    fun freeSpace(): Long = openedDir.usableSpace

    /**
     * Tamamı gelmiş [file]'ı taşıyarak kütüphaneye ekler. Kitabın önceki hâli daha önce eşitlemeyle geldiyse onun yerine
     * geçer. Ardından [rescanAll] çağrılmalıdır: kapak ve dosya boyu orada yenilenir.
     *
     * @return eklendiyse true; içerik beklenen değilse, kitap zaten varsa ya da önceki hâli şu an açıksa false
     * @throws IOException kaydedilemedi
     */
    suspend fun addSharedFile(file: File, shared: SharedFile): Boolean = withContext(Dispatchers.IO) {
        if (Fingerprint.of(resolver, Uri.fromFile(file), file.length()) != shared.key) return@withContext false
        // Kopyalanırken bu cihaza başka yoldan da gelmiş olabilir.
        if (dao.countWithFingerprint(shared.key) > 0) return@withContext false
        val previous = shared.replaces.flatMap { dao.booksWithFingerprint(it) }.firstOrNull { dao.folder(it.folderId)?.isOpenedFiles == true }
        if (previous != null) {
            val target = Uri.parse(previous.documentUri)
            replaceFile(target, knownKey = null, size = file.length()) {
                if (!file.renameTo(File(openedDir, DocumentsContract.getDocumentId(target)))) throw IOException(string(R.string.file_not_saved))
            } ?: return@withContext false
        } else {
            insertOpenedFile(file, shared.name, shared.format, shared.key)
        }
        // Konumu ve son açılma zamanı dosyadan önce gelmişti.
        db.withTransaction {
            dao.refreshProgressFromPositions()
            dao.restoreLastOpened()
        }
        true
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
                dao.rememberRemovedOfFolder(folder.id)
                dao.deleteBooksOfFolder(folder.id)
                dao.deleteFolder(folder.id)
            }
        }
        releaseFolder(folder.treeUri)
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
            val incomplete = mutableListOf<String>()
            db.annotationDao().fillBookTitles()
            for (folder in dao.folders()) {
                try {
                    val (a, r, complete) = syncFolder(folder)
                    added += a
                    removed += r
                    if (!complete) incomplete += folder.shownName
                } catch (e: SecurityException) {
                    failed += folder.shownName
                } catch (e: IOException) {
                    // Kart takılı değil, klasör silinmiş veya sağlayıcı artık yok; kayıtlar olduğu gibi kalır.
                    failed += folder.shownName
                }
            }
            ScanReport(added, removed, failed, incomplete)
        }
        enrichInBackground()
        report
    }

    /** Tarar ve parmak izlerini bekler: yeri değişen dosyalar konumlarına ve notlarına bağlanmış olur. */
    suspend fun rescanWithKeys(): ScanReport = withContext(Dispatchers.IO) { rescanAll().also { computeFingerprints() } }

    /** @return eklenen ve silinen kitap sayısı, klasörün tamamı okundu mu */
    private suspend fun syncFolder(folder: FolderEntity): Triple<Int, Int, Boolean> {
        // Kayıtlar listeden önce okunur: tarama sürerken eklenen dosya ([addOpenedFile]) silinmiş sanılmasın.
        val existing = dao.snapshots(folder.id).associateBy { it.documentUri }
        val scan = scanner.scan(Uri.parse(folder.treeUri))
        val now = System.currentTimeMillis()

        val toInsert = mutableListOf<BookEntity>()
        for (file in scan.files) {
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
                old.sizeBytes != file.size || old.lastModified != file.lastModified -> fileChanged(old, file)
            }
        }
        val foundUris = scan.files.mapTo(HashSet()) { it.documentUri }
        val gone = if (scan.complete) existing.values.filter { it.documentUri !in foundUris } else emptyList()

        db.withTransaction {
            if (toInsert.isNotEmpty()) dao.insertBooks(toInsert)
            gone.map { it.id }.chunked(500).forEach { ids ->
                // Uygulamanın kendi klasöründe dosyası olmayan kayıt silinmiş değildir, yedekten dosyasız dönmüştür.
                if (!folder.isOpenedFiles) dao.rememberRemoved(ids)
                dao.deleteBooks(ids)
            }
        }
        gone.forEach { it.coverPath?.let { path -> File(path).delete() } }
        return Triple(toInsert.size, gone.size, scan.complete)
    }

    /** Dosya uygulama dışında değişmiş: kapağı yeniden üretilir, konumu ve notları yeni parmak izine taşınır. */
    private suspend fun fileChanged(old: BookSnapshot, file: FolderScanner.FoundFile) {
        // Şu an okunamıyorsa kayıt eski hâliyle kalır; sonraki tarama yeniden dener.
        val key = Fingerprint.of(resolver, Uri.parse(file.documentUri), file.size) ?: return
        val oldKey = keyOf(old.fingerprint, old.documentUri)
        db.withTransaction {
            dao.markChanged(old.id, file.size, file.lastModified, key)
            // Kitabın değişmemiş bir kopyası daha varsa konum ve notlar onda kalır.
            if (key != oldKey && dao.countWithFingerprint(oldKey) == 0) moveKey(oldKey, key)
        }
    }

    /** Parmak izlerini, sonra kapakları sırayla üretir, ardından serileri toplar. Aynı anda tek çalışma; yeni istek sırasını bekler. */
    fun enrichInBackground() {
        appScope.launch(Dispatchers.IO) {
            enrichMutex.withLock {
                fillMissingPages()
                computeFingerprints()
                resetLostCovers()
                generateCovers()
                groupSeries()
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

    /** Kapak dosyaları yedeğe girmez: yedekten dönen kayıtların kapağı yeniden üretilir. */
    private suspend fun resetLostCovers() {
        dao.allBooks()
            .filter { book -> book.coverState == CoverState.DONE && book.coverPath?.let { File(it).exists() } != true }
            .forEach { dao.setCover(it.id, path = null, state = CoverState.PENDING) }
    }

    /** Kapak, başlık, yazar ve seri. Dosya başına bir kez (değişirse yeniden). */
    private suspend fun generateCovers() {
        var after = 0L
        while (true) {
            val batch = dao.pendingCovers(after, limit = 10)
            if (batch.isEmpty()) return
            after = batch.last().id
            for (book in batch) {
                if (!canOpen(book)) continue
                val result = runCatching { metadata.extract(book) }.getOrNull()
                val file = result?.cover
                book.coverPath?.takeIf { it != file?.path }?.let { File(it).delete() }
                if (result != null) {
                    dao.setMetadata(book.id, result.title, result.author, result.series, result.seriesIndex)
                }
                dao.setCover(
                    id = book.id,
                    path = file?.path,
                    state = if (file != null) CoverState.DONE else CoverState.FAILED,
                )
            }
        }
    }

    /** Kart takılı değilse, izin yoksa veya bulut çevrimdışıysa false: kitap bozuk sayılmaz, sonraki taramada denenir. */
    private fun canOpen(book: BookEntity): Boolean = try {
        resolver.openFileDescriptor(Uri.parse(book.documentUri), "r")?.use { true } == true
    } catch (e: Exception) {
        false
    }

    private suspend fun computeFingerprints() {
        var after = 0L
        var found = false
        while (true) {
            val batch = dao.missingFingerprints(after, limit = 50)
            if (batch.isEmpty()) break
            after = batch.last().id
            val computed = batch.mapNotNull { todo ->
                Fingerprint.of(resolver, Uri.parse(todo.documentUri), todo.sizeBytes)?.let { todo to it }
            }
            if (computed.isEmpty()) continue
            found = true
            db.withTransaction { computed.forEach { (todo, key) -> assignFingerprint(todo.id, todo.documentUri, key) } }
        }
        if (!found) return
        // Taşınan veya klasörü yeniden eklenen kitap: konumu duruyor, kütüphanedeki kaydı yeni.
        db.withTransaction {
            dao.refreshProgressFromPositions()
            dao.restoreLastOpened()
        }
    }

    /** Parmak izi bilinmeden kaydedilenler de yeni anahtara taşınır. */
    private suspend fun assignFingerprint(id: Long, documentUri: String, fingerprint: String) {
        moveKey(keyOf(null, documentUri), fingerprint)
        dao.setFingerprint(id, fingerprint)
    }

    /** Kitabın konum anahtarı; parmak izi henüz yoksa şimdi hesaplanır (64 KB okuma). */
    suspend fun positionKey(book: BookEntity): String = withContext(Dispatchers.IO) { computeKey(book) }

    private suspend fun computeKey(book: BookEntity): String {
        // Okuyucunun elindeki kayıt eskimiş olabilir: parmak izi sonradan hesaplanır, dosya değişince yenilenir.
        val current = dao.book(book.id) ?: book
        if (!current.fingerprint.isNullOrEmpty()) return current.fingerprint
        val computed = Fingerprint.of(resolver, Uri.parse(current.documentUri), current.sizeBytes) ?: return current.knownKey()
        db.withTransaction { assignFingerprint(current.id, current.documentUri, computed) }
        return computed
    }

    suspend fun loadPosition(book: BookEntity): ReadingPositionEntity? = withContext(Dispatchers.IO) {
        dao.position(computeKey(book))
    }

    fun observePosition(book: BookEntity): Flow<ReadingPositionEntity?> =
        flow { emitAll(dao.observePosition(computeKey(book))) }.flowOn(Dispatchers.IO)

    /**
     * @param updatedAt kaydın tarihi
     * @param known okuyucunun bildiği son kaydın tarihi
     * @return kaydedildiyse true; bu arada daha yeni bir konum geldiyse false, gelen kalır
     */
    suspend fun savePosition(
        book: BookEntity,
        locator: String,
        progress: Float,
        pages: PageProgress,
        updatedAt: Long,
        known: Long,
    ): Boolean = withContext(Dispatchers.IO) {
        val clamped = progress.coerceIn(0f, 1f)
        val key = computeKey(book)
        db.withTransaction {
            if ((dao.position(key)?.updatedAt ?: 0) > known) return@withTransaction false
            dao.upsertPosition(
                ReadingPositionEntity(
                    key = key,
                    locator = locator,
                    progress = clamped,
                    updatedAt = updatedAt,
                    page = pages.page,
                    pageCount = pages.count,
                ),
            )
            dao.setProgress(book.id, clamped, pages.page, pages.count)
            true
        }
    }

    private fun titleFromFileName(name: String): String =
        name.substringBeforeLast('.').removeSuffix(".fb2").replace('_', ' ').trim().ifEmpty { name }

    private companion object {
        val BOOK_EXTENSION = Regex("\\.(pdf|epub|txt|fb2|fb2\\.zip|cbz|docx|xlsx|pptx)$", RegexOption.IGNORE_CASE)
    }
}
