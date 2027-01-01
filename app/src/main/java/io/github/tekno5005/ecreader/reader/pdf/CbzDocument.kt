/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader.pdf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.data.Container
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.resource.Resource
import org.readium.r2.shared.util.use
import java.io.IOException
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** CBZ: zip içindeki resimler, adlarının doğal sırasıyla (2 < 10) birer sayfadır. */
class CbzDocument private constructor(
    private val container: Container<Resource>,
    private val pages: List<Url>,
) : PagedDocument(pages.size, defaultAspect = 1f / 1.5f, aspectBatch = 16) {

    override suspend fun readAspect(index: Int): Float? {
        // Boyut genellikle dosyanın başındadır; büyük EXIF bloğu varsa resmin tamamı okunur.
        val size = read(index, HEADER)?.let(::bounds) ?: read(index)?.let(::bounds) ?: return null
        return pageAspect(size.first, size.second)
    }

    override suspend fun draw(index: Int, width: Int): Bitmap? = read(index)?.let { decode(it, width) }

    override fun release() = container.close()

    private suspend fun read(index: Int, limit: Long? = null): ByteArray? {
        if (closed) return null
        val resource = container[pages[index]] ?: return null
        return resource.use { it.read(limit?.let { end -> 0L until end }) }.getOrElse { null }
    }

    companion object {
        private const val HEADER = 64L * 1024
        private val IMAGES = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")

        /** Eklentiden gelen resimli bölüm: zip'teki her dosya bir sayfadır, uzantısı olmayabilir. @throws IOException zip boş */
        fun ofChapter(container: Container<Resource>): CbzDocument = create(
            container, container.entries.sortedWith { a, b -> compareNatural(a.path.orEmpty(), b.path.orEmpty()) },
        )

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
            return create(container, pages)
        }

        private fun create(container: Container<Resource>, pages: List<Url>): CbzDocument {
            if (pages.isEmpty()) {
                container.close()
                throw IOException(string(R.string.picture_missing))
            }
            return CbzDocument(container, pages)
        }

        /** Resmin genişliği ve yüksekliği; resim değilse null. */
        private fun bounds(bytes: ByteArray): Pair<Int, Int>? {
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            return if (options.outWidth > 0 && options.outHeight > 0) options.outWidth to options.outHeight else null
        }

        /** En çok [width] genişliğinde; küçük resim büyütülmez. */
        fun decode(bytes: ByteArray, width: Int): Bitmap? {
            val (w, h) = bounds(bytes) ?: return null
            var target = min(width, w)
            val pixels = target.toLong() * target * h / w
            if (pixels > MAX_PIXELS) target = max(1, (target * sqrt(MAX_PIXELS.toDouble() / pixels)).toInt())
            var sample = 1
            while (w / (sample * 2) >= target) sample *= 2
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
