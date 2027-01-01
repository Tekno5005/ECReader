/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.offline

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.convert.DraftBook
import io.github.tekno5005.ecreader.convert.DraftChapter
import io.github.tekno5005.ecreader.convert.DraftImage
import io.github.tekno5005.ecreader.convert.EpubWriter
import io.github.tekno5005.ecreader.convert.TxtParser
import io.github.tekno5005.ecreader.convert.escapeXml
import io.github.tekno5005.ecreader.data.LibraryRepository
import io.github.tekno5005.ecreader.data.createInTree
import io.github.tekno5005.ecreader.data.safeFileName
import io.github.tekno5005.ecreader.language.string
import kotlinx.coroutines.CancellationException
import java.io.File
import java.io.IOException
import java.io.OutputStream

/** İndirilen bölümlerden kullanıcının seçtiği klasöre EPUB veya TXT yazar. */
internal class OfflineExporter(
    private val context: Context,
    private val store: OfflineStore,
    private val library: LibraryRepository,
) {
    class Result(val file: String, val fileKey: String?)

    /**
     * @return kitap şu an okuyucuda açıksa null; açık dosya altından değiştirilmez.
     * @throws IOException yazılamadı
     */
    suspend fun export(book: OfflineBook, cover: File?): Result? {
        val temp = File.createTempFile("export", null, context.cacheDir)
        var created: Uri? = null
        try {
            temp.outputStream().buffered().use { out ->
                if (book.format == OfflineFormat.EPUB) epub(book, cover, out) else txt(book, out)
            }
            val target = book.file?.let(Uri::parse)?.takeIf(::exists) ?: create(book).also { created = it }
            val key = library.replaceFile(target, book.fileKey, temp.length()) {
                val out = context.contentResolver.openOutputStream(target, "wt") ?: throw IOException(string(R.string.file_open_failed))
                out.use { o -> temp.inputStream().use { it.copyTo(o) } }
            } ?: return null
            created = null
            return Result(target.toString(), key.ifEmpty { null })
        } catch (e: CancellationException) {
            throw e
        } catch (e: SecurityException) {
            throw IOException(string(R.string.folder_no_write_permission))
        } catch (e: RuntimeException) {
            // Klasör silinmiş ya da sağlayıcı isteği reddetti.
            throw IOException(string(R.string.folder_write_failed, e.message))
        } finally {
            temp.delete()
            // Yazılamayan yeni dosya boş hâlde kalmasın.
            created?.let(::discard)
        }
    }

    private fun discard(file: Uri) {
        try {
            DocumentsContract.deleteDocument(context.contentResolver, file)
        } catch (e: Exception) {
            // Sağlayıcı silmeyi desteklemiyor; boş dosya kalır.
        }
    }

    private fun exists(file: Uri): Boolean = try {
        context.contentResolver.query(file, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null)
            ?.use { it.moveToFirst() } == true
    } catch (e: RuntimeException) {
        false
    }

    private fun create(book: OfflineBook): Uri {
        val tree = Uri.parse(book.folder ?: throw IOException(string(R.string.folder_not_chosen)))
        val name = safeFileName(book.title, maxLength = 100)
        return context.contentResolver.createInTree(tree, book.format.mimeType, "$name.${book.format.extension}")
    }

    private fun language(book: OfflineBook): String? =
        book.chapters.firstNotNullOfOrNull { store.chapter(book.id, it.id) }
            ?.let { TxtParser.guessLanguage(it.paragraphs.joinToString("\n")) }

    private fun epub(book: OfflineBook, cover: File?, out: OutputStream) {
        val draft = DraftBook(
            title = book.title,
            author = book.author,
            language = language(book),
            // Dosya adı bölümün kalıcı numarasından gelir; araya bölüm girince kayıtlı konumlar kaymaz.
            chapters = book.chapters.map { DraftChapter(title = it.title, file = it.id) },
            images = listOfNotNull(cover?.let { DraftImage("cover.jpg", "image/jpeg", cover = true, bytes = it::readBytes) }),
            contentsPage = true,
        )
        // Metinler teker teker okunur: binlerce bölüm belleğe birlikte sığmayabilir.
        EpubWriter.write(draft, out) { i ->
            val chapter = book.chapters[i]
            buildString {
                append("<h2>").append(escapeXml(chapter.title)).append("</h2>\n")
                for (p in paragraphs(book, chapter)) append("<p>").append(escapeXml(p)).append("</p>\n")
            }
        }
    }

    private fun txt(book: OfflineBook, out: OutputStream) {
        val writer = out.writer()
        writer.write(book.title + "\n\n")
        book.author?.let { writer.write(it + "\n\n") }
        for (chapter in book.chapters) {
            writer.write("\n" + chapter.title + "\n\n")
            for (p in paragraphs(book, chapter)) writer.write(p + "\n\n")
        }
        writer.flush()
    }

    private fun paragraphs(book: OfflineBook, chapter: OfflineChapter): List<String> =
        store.chapter(book.id, chapter.id)?.paragraphs ?: listOf(string(R.string.book_chapter_not_downloaded))
}
