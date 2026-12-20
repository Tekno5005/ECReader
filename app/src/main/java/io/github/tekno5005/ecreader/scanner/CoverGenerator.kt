/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.scanner

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import io.github.tekno5005.ecreader.data.BookEntity
import java.io.File

/**
 * PDF kapağı: ilk sayfanın küçük render'ı, filesDir/covers altına JPEG.
 * Çağıran tek bir coroutine'den sırayla çağırmalı (PdfRenderer örnek başına thread-safe değil).
 */
class CoverGenerator(context: Context) {
    private val resolver = context.contentResolver
    private val dir = File(context.filesDir, "covers")

    fun renderPdfCover(book: BookEntity): File? {
        dir.mkdirs()
        val pfd = try {
            resolver.openFileDescriptor(Uri.parse(book.documentUri), "r")
        } catch (e: Exception) {
            null
        } ?: return null

        // PdfRenderer pfd'nin sahibi olur; renderer kapanınca pfd de kapanır.
        val renderer = try {
            PdfRenderer(pfd)
        } catch (e: Exception) {
            // Bozuk veya şifreli PDF.
            pfd.close()
            return null
        }
        try {
            if (renderer.pageCount == 0) return null
            val page = renderer.openPage(0)
            try {
                val width = COVER_WIDTH
                val height = (width.toFloat() * page.height / page.width).toInt().coerceIn(1, width * 2)
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                val out = File(dir, "${book.id}_${book.lastModified}.jpg")
                out.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 85, it) }
                bitmap.recycle()
                return out
            } finally {
                page.close()
            }
        } catch (e: Exception) {
            return null
        } finally {
            renderer.close()
        }
    }

    private companion object {
        const val COVER_WIDTH = 360
    }
}
