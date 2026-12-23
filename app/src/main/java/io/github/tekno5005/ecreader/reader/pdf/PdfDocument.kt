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
import java.io.FileNotFoundException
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
        if (pageCount == 0 || closed) return@withContext
        val guess = readAspect(page.coerceIn(0, pageCount - 1))
        _aspects.value = FloatArray(pageCount) { guess }
    }

    override fun loadAllAspects(scope: CoroutineScope): Job = scope.launch(dispatcher) {
        var start = 0
        while (start < pageCount && !closed) {
            val end = min(start + 32, pageCount)
            val next = _aspects.value.copyOf()
            for (i in start until end) next[i] = readAspect(i)
            _aspects.value = next
            start = end
            // Bekleyen render işlerine sıra ver.
            yield()
        }
    }

    private fun readAspect(index: Int): Float {
        val page = renderer.openPage(index)
        try {
            return if (page.height > 0) page.width.toFloat() / page.height else DEFAULT_ASPECT
        } finally {
            page.close()
        }
    }

    override fun cached(index: Int, width: Int): Bitmap? = cache.get(key(index, width))

    /** [width] piksel genişliğinde render eder; çok büyük sayfalarda piksel sayısı sınırlanır. */
    override suspend fun render(index: Int, width: Int): Bitmap? {
        if (index !in 0 until pageCount || width <= 0) return null
        val key = key(index, width)
        cache.get(key)?.let { return it }
        return withContext(dispatcher) {
            if (closed) return@withContext null
            cache.get(key)?.let { return@withContext it }
            val page = renderer.openPage(index)
            try {
                var w = width
                var h = (w * page.height.toFloat() / page.width).roundToInt()
                val pixels = w.toLong() * h
                if (pixels > MAX_PIXELS) {
                    val s = sqrt(MAX_PIXELS.toDouble() / pixels)
                    w = (w * s).toInt()
                    h = (h * s).toInt()
                }
                val bitmap = Bitmap.createBitmap(max(1, w), max(1, h), Bitmap.Config.ARGB_8888)
                bitmap.eraseColor(Color.WHITE)
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                cache.put(key, bitmap)
                bitmap
            } catch (e: OutOfMemoryError) {
                cache.evictAll()
                null
            } finally {
                page.close()
            }
        }
    }

    /**
     * Sayfada [fx], [fy] (0..1 oranları) noktasındaki kelimeyi ve geçtiği cümleyi döndürür.
     * Metin katmanı olmayan (taranmış) sayfalarda ve Android 15 öncesinde null.
     */
    override suspend fun wordAt(index: Int, fx: Float, fy: Float): PdfWord? {
        if (!PdfText.supported || index !in 0 until pageCount) return null
        return withContext(dispatcher) {
            if (closed) return@withContext null
            val page = renderer.openPage(index)
            try {
                PdfText.wordAt(page, fx, fy)
            } catch (e: RuntimeException) {
                null
            } finally {
                page.close()
            }
        }
    }

    override suspend fun pageText(index: Int): String = withText(index, "") { PdfText.pageText(it) }

    override suspend fun textBounds(index: Int, range: IntRange): List<RectF> =
        withText(index, emptyList()) { PdfText.bounds(it, range) }

    private suspend fun <T> withText(index: Int, none: T, read: (PdfRenderer.Page) -> T): T {
        if (!PdfText.supported || index !in 0 until pageCount) return none
        return withContext(dispatcher) {
            if (closed) return@withContext none
            try {
                val page = renderer.openPage(index)
                try {
                    read(page)
                } finally {
                    page.close()
                }
            } catch (e: RuntimeException) {
                none
            }
        }
    }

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
        private const val MAX_PIXELS = 12_000_000L

        private fun key(index: Int, width: Int): Long = (index.toLong() shl 32) or width.toLong()

        private fun cacheBytes(): Int =
            min(Runtime.getRuntime().maxMemory() / 4, 256L * 1024 * 1024).toInt()

        /**
         * @throws SecurityException parola korumalı PDF veya izin kaldırılmış klasör
         * @throws java.io.IOException bozuk dosya
         */
        suspend fun open(context: Context, uri: Uri): PdfDocument = withContext(Dispatchers.IO) {
            val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                ?: throw FileNotFoundException(uri.toString())
            try {
                PdfDocument(PdfRenderer(pfd))
            } catch (e: Exception) {
                pfd.close()
                throw e
            }
        }
    }
}
