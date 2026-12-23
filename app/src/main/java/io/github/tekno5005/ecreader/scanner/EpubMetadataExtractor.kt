/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.scanner

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import io.github.tekno5005.ecreader.data.BookEntity
import io.github.tekno5005.ecreader.reader.epub.ReadiumServices
import org.readium.r2.shared.publication.services.cover
import java.io.File
import kotlin.math.roundToInt

/** EPUB'dan başlık, yazar ve kapak çıkarır (Readium ile). */
class EpubMetadataExtractor(context: Context, private val readium: ReadiumServices) {
    private val dir = File(context.filesDir, "covers")

    data class Result(val title: String?, val author: String?, val cover: File?)

    suspend fun extract(book: BookEntity): Result? {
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
            return Result(title, author, cover)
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

    private companion object {
        const val COVER_WIDTH = 360
    }
}
