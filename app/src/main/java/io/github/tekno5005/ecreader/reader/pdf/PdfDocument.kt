/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.util.LruCache
import io.github.tekno5005.ecreader.data.openForReading
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield
import java.io.IOException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * PdfRenderer sarmalayıcısı.
 *
 * PdfRenderer aynı anda tek sayfa açabilir ve thread-safe değildir; bu yüzden
 * tüm erişim tek iş parçacıklı [dispatcher] üzerinden sırayla yapılır.
 * Render edilen sayfalar (sayfa, genişlik) anahtarıyla LRU önbellekte tutulur.
 */
class PdfDocument private constructor(private val renderer: PdfRenderer) : PagedDocument {

    @OptIn(ExperimentalCoroutinesApi::class)
    private val dispatcher = Dispatchers.IO.limitedParallelism(1)

    override val hasText: Boolean get() = PdfText.supported

    override val pageCount: Int = renderer.pageCount

    private val _aspects = MutableStateFlow(FloatArray(pageCount) { DEFAULT_ASPECT })
    override val aspects: StateFlow<FloatArray> = _aspects

    private val cache = object : LruCache<Long, Bitmap>(cacheBytes()) {
        override fun sizeOf(key: Long, value: Bitmap): Int = value.byteCount
    }

    @Volatile
    private var closed = false

    /**
     * Önce [page] sayfasının oranını okur ve tüm sayfalara varsayılan olarak verir
     * (çoğu PDF'te sayfalar aynı boyuttadır), sonra kalanları sırayla okur.
     */
    override suspend fun primeAspects(page: Int) = withContext(dispatcher) {
        if (pageCount == 0) return@withContext
        val guess = readAspect(page.coerceIn(0, pageCount - 1)) ?: return@withContext
        _aspects.value = FloatArray(pageCount) { guess }
    }

    override fun loadAllAspects(scope: CoroutineScope): Job = scope.launch(dispatcher) {
        var start = 0
        while (start < pageCount && !closed) {
            val end = min(start + 32, pageCount)
            val next = _aspects.value.copyOf()
            for (i in start until end) readAspect(i)?.let { next[i] = it }
            _aspects.value = next
            start = end
            // Bekleyen render işlerine sıra ver.
            yield()
        }
    }

    private fun readAspect(index: Int): Float? = withPage(index) { pageAspect(it.width, it.height) }

    /**
     * Sayfayı açıp [read] ile okur; yalnızca [dispatcher] üzerinde çağrılır. PdfRenderer bozuk sayfada hata atar:
     * o sayfa boş kalır (null), kitabın kalanı okunur.
     */
    private inline fun <T> withPage(index: Int, read: (PdfRenderer.Page) -> T?): T? = try {
        if (closed) null else renderer.openPage(index).use(read)
    } catch (e: RuntimeException) {
        null
    }

    override fun cached(index: Int, width: Int): Bitmap? = cache.get(key(index, width))

    /** [width] piksel genişliğinde render eder; çok büyük sayfalarda piksel sayısı sınırlanır. */
    override suspend fun render(index: Int, width: Int): Bitmap? {
        if (index !in 0 until pageCount || width <= 0) return null
        val key = key(index, width)
        cache.get(key)?.let { return it }
        return withContext(dispatcher) {
            cache.get(key)?.let { return@withContext it }
            try {
                withPage(index) { draw(it, width) }?.also { cache.put(key, it) }
            } catch (e: OutOfMemoryError) {
                cache.evictAll()
                null
            }
        }
    }

    private fun draw(page: PdfRenderer.Page, width: Int): Bitmap? {
        val aspect = pageAspect(page.width, page.height) ?: return null
        val w = min(width.toFloat(), sqrt(MAX_PIXELS * aspect))
        val bitmap = Bitmap.createBitmap(max(1, w.roundToInt()), max(1, (w / aspect).roundToInt()), Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        return bitmap
    }

    /**
     * Sayfada [fx], [fy] (0..1 oranları) noktasındaki kelimeyi ve geçtiği cümleyi döndürür.
     * Metin katmanı olmayan (taranmış) sayfalarda ve Android 15 öncesinde null.
     */
    override suspend fun wordAt(index: Int, fx: Float, fy: Float): PdfWord? =
        withText(index) { PdfText.wordAt(it, fx, fy) }

    override suspend fun pageText(index: Int): String = withText(index) { PdfText.pageText(it) }.orEmpty()

    override suspend fun textBounds(index: Int, range: IntRange): List<RectF> =
        withText(index) { PdfText.bounds(it, range) }.orEmpty()

    private suspend fun <T> withText(index: Int, read: (PdfRenderer.Page) -> T?): T? =
        if (PdfText.supported && index in 0 until pageCount) withContext(dispatcher) { withPage(index, read) } else null

    override suspend fun close() = withContext(NonCancellable) {
        withContext(dispatcher) {
            if (closed) return@withContext
            closed = true
            cache.evictAll()
            renderer.close() // dosya tanımlayıcısını da kapatır
        }
    }

    companion object {
        private const val DEFAULT_ASPECT = 1f / 1.414f // A4
        private const val MAX_PIXELS = 12_000_000f

        private fun key(index: Int, width: Int): Long = (index.toLong() shl 32) or width.toLong()

        private fun cacheBytes(): Int =
            min(Runtime.getRuntime().maxMemory() / 4, 256L * 1024 * 1024).toInt()

        /**
         * @throws SecurityException parola korumalı PDF veya izin kaldırılmış klasör
         * @throws IOException bozuk veya ulaşılamayan dosya
         */
        suspend fun open(context: Context, uri: Uri): PdfDocument = withContext(Dispatchers.IO) {
            val pfd = context.contentResolver.openForReading(uri)
            try {
                PdfDocument(PdfRenderer(pfd))
            } catch (e: Exception) {
                pfd.close()
                // Sağlayıcı dosya yerine akış verdiyse (bulut) PdfRenderer IllegalArgumentException atar.
                throw e as? SecurityException ?: IOException(e)
            }
        }
    }
}
