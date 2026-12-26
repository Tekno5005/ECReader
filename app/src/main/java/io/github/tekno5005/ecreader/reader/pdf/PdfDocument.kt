/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import io.github.tekno5005.ecreader.data.openForReading
import io.github.tekno5005.ecreader.vocabulary.SavedWords
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Android'in PdfRenderer'ı ile açılan PDF. Metin yalnızca Android 15 ve sonrasında, taranmamış sayfalarda vardır. */
class PdfDocument private constructor(private val renderer: PdfRenderer) :
    PagedDocument(renderer.pageCount, defaultAspect = A4, aspectBatch = 32) {

    /** Sayfayı açıp [read] ile okur. PdfRenderer bozuk sayfada hata atar: o sayfa boş kalır, kitabın kalanı okunur. */
    private inline fun <T> withPage(index: Int, read: (PdfRenderer.Page) -> T?): T? = try {
        if (closed) null else renderer.openPage(index).use(read)
    } catch (e: RuntimeException) {
        null
    }

    override suspend fun readAspect(index: Int): Float? = withPage(index) { pageAspect(it.width, it.height) }

    override suspend fun draw(index: Int, width: Int): Bitmap? = withPage(index) { page ->
        val aspect = pageAspect(page.width, page.height) ?: return@withPage null
        val w = min(width.toFloat(), sqrt(MAX_PIXELS * aspect))
        val bitmap = Bitmap.createBitmap(max(1, w.roundToInt()), max(1, (w / aspect).roundToInt()), Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        bitmap
    }

    /** Dosya tanımlayıcısını da kapatır. */
    override fun release() = renderer.close()

    override val hasText: Boolean get() = PdfText.supported

    override suspend fun wordAt(index: Int, fx: Float, fy: Float): PdfWord? = withText(index) { PdfText.wordAt(it, fx, fy) }

    override suspend fun wordBefore(index: Int, fx: Float, fy: Float): IntRange? = withText(index) { PdfText.wordBefore(it, fx, fy) }

    override suspend fun pageText(index: Int): String = withText(index) { PdfText.pageText(it) }.orEmpty()

    override suspend fun textBounds(index: Int, range: IntRange): List<RectF> =
        withText(index) { PdfText.bounds(it, range) }.orEmpty()

    override suspend fun passage(index: Int, range: IntRange): PdfPassage? = withText(index) { PdfText.passage(it, range) }

    override suspend fun quoteBounds(index: Int, quotes: List<Pair<String, Float>>): List<List<RectF>> =
        if (quotes.isEmpty()) emptyList() else withText(index) { PdfText.quoteBounds(it, quotes) }.orEmpty()

    override suspend fun savedWordBounds(index: Int, words: SavedWords): List<RectF> =
        if (words.isEmpty) emptyList() else withText(index) { PdfText.savedWordBounds(it, words) }.orEmpty()

    @ChecksSdkIntAtLeast(api = Build.VERSION_CODES.VANILLA_ICE_CREAM, lambda = 1)
    private suspend fun <T> withText(index: Int, read: (PdfRenderer.Page) -> T?): T? =
        if (hasText && index in 0 until pageCount) withContext(dispatcher) { withPage(index, read) } else null

    companion object {
        private const val A4 = 1f / 1.414f

        /** Bkz. [PagedDocument.open]. */
        fun open(context: Context, uri: Uri): PdfDocument {
            val pfd = context.contentResolver.openForReading(uri)
            try {
                return PdfDocument(PdfRenderer(pfd))
            } catch (e: Exception) {
                pfd.close()
                // Sağlayıcı dosya yerine akış verdiyse (bulut) PdfRenderer IllegalArgumentException atar.
                throw e as? SecurityException ?: IOException(e)
            }
        }
    }
}
