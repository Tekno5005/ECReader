/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader.pdf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.RectF
import android.net.Uri
import android.util.LruCache
import io.github.tekno5005.ecreader.data.BookEntity
import io.github.tekno5005.ecreader.data.BookFormat
import io.github.tekno5005.ecreader.reader.epub.EpubOpenException
import io.github.tekno5005.ecreader.reader.epub.ReadiumServices
import io.github.tekno5005.ecreader.vocabulary.SavedWords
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
import kotlin.math.min

/** Bir sayfa en çok bu kadar pikselle çizilir. */
internal const val MAX_PIXELS = 12_000_000L

/** Genişlik / yükseklik; boyutu bozuk sayfada null. Ekrana yerleştirilemeyecek kadar uzun şeritler sınırlanır. */
internal fun pageAspect(width: Int, height: Int): Float? =
    if (width > 0 && height > 0) (width.toFloat() / height).coerceIn(1f / 64, 64f) else null

/**
 * Sayfaları resim olarak gösterilen kitap: PDF ya da çizgi roman (CBZ).
 *
 * Dosyaya bütün erişim tek iş parçacıklı [dispatcher] üzerinden sırayla yapılır. Çizilen sayfalar LRU önbellekte
 * tutulur; önbellek ortaktır ki birkaç kitap açıkken bellek katlanmasın.
 *
 * @param defaultAspect oranı henüz okunmamış sayfalar için
 * @param aspectBatch oranlar bu kadar sayfalık öbeklerle okunur
 */
abstract class PagedDocument(val pageCount: Int, defaultAspect: Float, private val aspectBatch: Int) {

    @OptIn(ExperimentalCoroutinesApi::class)
    protected val dispatcher = Dispatchers.IO.limitedParallelism(1)

    private val _aspects = MutableStateFlow(FloatArray(pageCount) { defaultAspect })

    /** Sayfa en/boy oranları (genişlik / yükseklik). Arka planda doldurulur. */
    val aspects: StateFlow<FloatArray> = _aspects

    @Volatile
    protected var closed = false
        private set

    // Aşağıdaki üçü yalnızca [dispatcher] üzerinde çağrılır. Okunamayan sayfada ve kapanmış kitapta sonuç null'dır.

    protected abstract suspend fun readAspect(index: Int): Float?

    /** Sayfanın [width] piksel genişliğinde resmi; [MAX_PIXELS] aşılacaksa daha küçüğü. */
    protected abstract suspend fun draw(index: Int, width: Int): Bitmap?

    protected abstract fun release()

    /**
     * İlk çizimden önce [page] sayfasının oranını okur ve tüm sayfalara varsayılan olarak verir:
     * çoğu kitapta sayfalar aynı boyuttadır. Kalanları [loadAllAspects] okur.
     */
    suspend fun primeAspects(page: Int) = withContext(dispatcher) {
        if (pageCount == 0) return@withContext
        val guess = readAspect(page.coerceIn(0, pageCount - 1)) ?: return@withContext
        _aspects.value = FloatArray(pageCount) { guess }
    }

    fun loadAllAspects(scope: CoroutineScope): Job = scope.launch(dispatcher) {
        var start = 0
        while (start < pageCount && !closed) {
            val end = min(start + aspectBatch, pageCount)
            val next = _aspects.value.copyOf()
            for (i in start until end) {
                readAspect(i)?.let { next[i] = it }
                // Bekleyen render işlerine sıra ver; ilk sayfa bütün öbeği beklemesin.
                yield()
            }
            _aspects.value = next
            start = end
        }
    }

    fun cached(index: Int, width: Int): Bitmap? = cache.get(PageKey(this, index, width))

    suspend fun render(index: Int, width: Int): Bitmap? {
        if (index !in 0 until pageCount || width <= 0) return null
        val key = PageKey(this, index, width)
        cache.get(key)?.let { return it }
        return withContext(dispatcher) {
            cache.get(key)?.let { return@withContext it }
            try {
                draw(index, width)?.also { cache.put(key, it) }
            } catch (e: OutOfMemoryError) {
                cache.evictAll()
                null
            }
        }
    }

    /** Sayfalarda seçilebilir ve okunabilir metin olabilir mi. */
    open val hasText: Boolean get() = false

    /** Sayfada [fx], [fy] (0..1 oranları) noktasındaki kelime ve geçtiği cümle; yoksa null. */
    open suspend fun wordAt(index: Int, fx: Float, fy: Float): PdfWord? = null

    /** Boşluktaki noktadan önceki kelimenin [pageText] içindeki yeri; yoksa null. */
    open suspend fun wordBefore(index: Int, fx: Float, fy: Float): IntRange? = null

    /** Sayfanın düz metni; yoksa boş. */
    open suspend fun pageText(index: Int): String = ""

    /** [pageText] içindeki aralığın sayfadaki kutuları (0..1). */
    open suspend fun textBounds(index: Int, range: IntRange): List<RectF> = emptyList()

    /** [pageText]'in [range] parçası; okunamazsa null. */
    open suspend fun passage(index: Int, range: IntRange): PdfPassage? = null

    /** Her alıntının (metin, sayfa metnindeki oranı) sayfadaki kutuları; bulunamayanın listesi boştur. */
    open suspend fun quoteBounds(index: Int, quotes: List<Pair<String, Float>>): List<List<RectF>> = emptyList()

    /** [words]'ün sayfada geçtiği yerlerin kutuları (0..1). */
    open suspend fun savedWordBounds(index: Int, words: SavedWords): List<RectF> = emptyList()

    suspend fun close() = withContext(NonCancellable) {
        withContext(dispatcher) {
            if (closed) return@withContext
            closed = true
            cache.snapshot().keys.filter { it.document === this@PagedDocument }.forEach(cache::remove)
            release()
        }
    }

    private data class PageKey(val document: PagedDocument, val index: Int, val width: Int)

    companion object {
        private val cache = object : LruCache<PageKey, Bitmap>(min(Runtime.getRuntime().maxMemory() / 4, 256L * 1024 * 1024).toInt()) {
            override fun sizeOf(key: PageKey, value: Bitmap): Int = value.byteCount
        }

        /**
         * @throws SecurityException parola korumalı PDF veya izin kaldırılmış klasör
         * @throws IOException bozuk veya ulaşılamayan dosya, içinde resim olmayan CBZ
         * @throws EpubOpenException zip biçiminde olmayan CBZ
         */
        suspend fun open(context: Context, readium: ReadiumServices, book: BookEntity): PagedDocument =
            withContext(Dispatchers.IO) {
                val uri = Uri.parse(book.documentUri)
                if (book.format == BookFormat.CBZ) CbzDocument.of(readium.openZip(uri)) else PdfDocument.open(context, uri)
            }
    }
}
