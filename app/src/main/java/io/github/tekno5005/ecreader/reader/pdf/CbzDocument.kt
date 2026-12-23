/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader.pdf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.RectF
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
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.data.Container
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.resource.Resource
import java.io.IOException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** CBZ: zip içindeki resimler, adlarının doğal sırasıyla (2 < 10) birer sayfadır. */
class CbzDocument private constructor(
    private val container: Container<Resource>,
    private val pages: List<Url>,
) : PagedDocument {

    @OptIn(ExperimentalCoroutinesApi::class)
    private val dispatcher = Dispatchers.IO.limitedParallelism(1)

    override val pageCount: Int = pages.size
    override val hasText = false

    private val _aspects = MutableStateFlow(FloatArray(pageCount) { DEFAULT_ASPECT })
    override val aspects: StateFlow<FloatArray> = _aspects

    private val cache = object : LruCache<Long, Bitmap>(
        min(Runtime.getRuntime().maxMemory() / 4, 256L * 1024 * 1024).toInt(),
    ) {
        override fun sizeOf(key: Long, value: Bitmap): Int = value.byteCount
    }

    @Volatile
    private var closed = false

    override suspend fun primeAspects(page: Int) = withContext(dispatcher) {
        if (pageCount == 0 || closed) return@withContext
        val guess = readAspect(page.coerceIn(0, pageCount - 1)) ?: DEFAULT_ASPECT
        _aspects.value = FloatArray(pageCount) { guess }
    }

    override fun loadAllAspects(scope: CoroutineScope): Job = scope.launch(dispatcher) {
        var start = 0
        while (start < pageCount && !closed) {
            val end = min(start + 16, pageCount)
            val next = _aspects.value.copyOf()
            for (i in start until end) readAspect(i)?.let { next[i] = it }
            _aspects.value = next
            start = end
            // Bekleyen render işlerine sıra ver.
            yield()
        }
    }

    private suspend fun readAspect(index: Int): Float? {
        // Boyut genellikle dosyanın başındadır; büyük EXIF bloğu varsa resmin tamamı okunur.
        val size = read(index, HEADER)?.let(::bounds) ?: read(index)?.let(::bounds) ?: return null
        return pageAspect(size.first, size.second)
    }

    private fun bounds(bytes: ByteArray): Pair<Int, Int>? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        return if (options.outWidth > 0 && options.outHeight > 0) options.outWidth to options.outHeight else null
    }

    private suspend fun read(index: Int, limit: Long? = null): ByteArray? {
        if (closed) return null
        val resource = container[pages[index]] ?: return null
        return resource.read(limit?.let { 0L until it }).getOrElse { null }
    }

    override fun cached(index: Int, width: Int): Bitmap? = cache.get(key(index, width))

    override suspend fun render(index: Int, width: Int): Bitmap? {
        if (index !in 0 until pageCount || width <= 0) return null
        val key = key(index, width)
        cache.get(key)?.let { return it }
        return withContext(dispatcher) {
            cache.get(key)?.let { return@withContext it }
            try {
                read(index)?.let { decode(it, width) }?.also { cache.put(key, it) }
            } catch (e: OutOfMemoryError) {
                cache.evictAll()
                null
            }
        }
    }

    override suspend fun wordAt(index: Int, fx: Float, fy: Float): PdfWord? = null

    override suspend fun pageText(index: Int): String = ""

    override suspend fun textBounds(index: Int, range: IntRange): List<RectF> = emptyList()

    override suspend fun close() = withContext(NonCancellable) {
        withContext(dispatcher) {
            if (closed) return@withContext
            closed = true
            cache.evictAll()
            container.close()
        }
    }

    companion object {
        private const val DEFAULT_ASPECT = 1f / 1.5f
        private const val HEADER = 64L * 1024
        private const val MAX_PIXELS = 12_000_000L
        private val IMAGES = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")

        private fun key(index: Int, width: Int): Long = (index.toLong() shl 32) or width.toLong()

        /** @throws IOException içinde resim yok */
        fun of(container: Container<Resource>): CbzDocument {
            val pages = container.entries
                .map { it to it.path.orEmpty() }
                .filter { (_, path) ->
                    path.substringAfterLast('.', "").lowercase() in IMAGES &&
                        path.split('/').none { it.startsWith(".") || it == "__MACOSX" }
                }
                .sortedWith { a, b -> compareNatural(a.second, b.second) }
                .map { it.first }
            if (pages.isEmpty()) {
                container.close()
                throw IOException("Resim yok")
            }
            return CbzDocument(container, pages)
        }

        /** En çok [width] genişliğinde; küçük resim büyütülmez. */
        fun decode(bytes: ByteArray, width: Int): Bitmap? {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            if (options.outWidth <= 0 || options.outHeight <= 0) return null
            var target = min(width, options.outWidth)
            val pixels = target.toLong() * target * options.outHeight / options.outWidth
            if (pixels > MAX_PIXELS) target = max(1, (target * sqrt(MAX_PIXELS.toDouble() / pixels)).toInt())
            var sample = 1
            while (options.outWidth / (sample * 2) >= target) sample *= 2
            val decoded = BitmapFactory.decodeByteArray(
                bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample },
            ) ?: return null
            if (decoded.width <= target) return decoded
            val height = (decoded.height * target.toFloat() / decoded.width).roundToInt().coerceAtLeast(1)
            return Bitmap.createScaledBitmap(decoded, target, height, true).also { if (it !== decoded) decoded.recycle() }
        }

        /** Rakam dizilerini sayı olarak karşılaştırır: sayfa2 < sayfa10. */
        internal fun compareNatural(a: String, b: String): Int {
            var i = 0
            var j = 0
            while (i < a.length && j < b.length) {
                if (a[i].isDigit() && b[j].isDigit()) {
                    val x = a.substring(i).takeWhile { it.isDigit() }
                    val y = b.substring(j).takeWhile { it.isDigit() }
                    val p = x.trimStart('0')
                    val q = y.trimStart('0')
                    val order = if (p.length != q.length) p.length - q.length else p.compareTo(q)
                    if (order != 0) return order
                    i += x.length
                    j += y.length
                } else {
                    val order = a[i].lowercaseChar().compareTo(b[j].lowercaseChar())
                    if (order != 0) return order
                    i++
                    j++
                }
            }
            val rest = (a.length - i) - (b.length - j)
            return if (rest != 0) rest else a.compareTo(b)
        }
    }
}
