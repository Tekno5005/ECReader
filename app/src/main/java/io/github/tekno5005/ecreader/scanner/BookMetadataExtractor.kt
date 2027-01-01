/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.scanner

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import io.github.tekno5005.ecreader.convert.ConvertedBooks
import io.github.tekno5005.ecreader.data.BookEntity
import io.github.tekno5005.ecreader.data.BookFormat
import io.github.tekno5005.ecreader.reader.epub.ReadiumServices
import io.github.tekno5005.ecreader.reader.pdf.CbzDocument
import io.github.tekno5005.ecreader.reader.pdf.PagedDocument
import org.readium.r2.shared.publication.services.cover
import java.io.File
import kotlin.math.roundToInt

/** Kitaplardan başlık, yazar, seri ve kapak çıkarır. Kapaklar filesDir/covers altında JPEG olarak durur. */
class BookMetadataExtractor(
    private val context: Context,
    /** Yalnızca kapak üretilirken istenir: kütüphanenin açılması Readium'un yüklenmesini beklemesin. */
    readium: () -> ReadiumServices,
    private val converted: ConvertedBooks,
) {
    private val readium by lazy(readium)
    private val dir = File(context.filesDir, "covers")

    data class Result(
        val title: String?,
        val author: String?,
        val cover: File?,
        val series: String? = null,
        val seriesIndex: Double? = null,
    )

    suspend fun extract(book: BookEntity): Result? = when (book.format) {
        BookFormat.EPUB -> epub(book)
        BookFormat.FB2 -> {
            val header = converted.fb2Header(book)
            val cover = header.cover?.let { CbzDocument.decode(it, COVER_WIDTH) }
            Result(header.title, header.author, cover?.let { saveCover(book, it) })
        }
        // Başlıkları dosya adından gelir; kapak ilk sayfadır.
        BookFormat.PDF, BookFormat.CBZ -> {
            val document = PagedDocument.open(context, readium, book)
            try {
                Result(null, null, document.render(0, COVER_WIDTH)?.let { saveCover(book, it) })
            } finally {
                document.close()
            }
        }
        BookFormat.TXT, BookFormat.DOCX, BookFormat.XLSX, BookFormat.PPTX -> null
    }

    private suspend fun epub(book: BookEntity): Result? {
        val publication = try {
            readium.open(Uri.parse(book.documentUri)).publication
        } catch (e: Exception) {
            return null
        }
        try {
            val title = publication.metadata.title?.trim()?.takeIf { it.isNotEmpty() }
            val author = publication.metadata.authors
                .map { it.name.trim() }
                .filter { it.isNotEmpty() }
                .takeIf { it.isNotEmpty() }
                ?.joinToString(", ")
            val cover = runCatching { publication.cover() }.getOrNull()?.let { saveCover(book, it) }
            val series = publication.metadata.belongsToSeries.firstOrNull { it.name.isNotBlank() }
            return Result(title, author, cover, series?.name?.trim(), series?.position)
        } finally {
            publication.close()
        }
    }

    private fun saveCover(book: BookEntity, source: Bitmap): File? = try {
        dir.mkdirs()
        val scaled = if (source.width > COVER_WIDTH) {
            val h = (source.height * COVER_WIDTH.toFloat() / source.width).roundToInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(source, COVER_WIDTH, h, true)
        } else {
            source
        }
        val out = File(dir, "${book.id}_${book.lastModified}.jpg")
        out.outputStream().use { scaled.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        out
    } catch (e: Exception) {
        null
    }

    companion object {
        /** Kütüphanedeki kapakların en büyük genişliği. */
        const val COVER_WIDTH = 360
    }
}
