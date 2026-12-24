/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader.epub

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.services.PositionsService
import org.readium.r2.shared.util.mediatype.MediaType
import java.io.File
import java.io.IOException

/**
 * Konum listesinin diskteki hâli. Her Locator'ı JSON olarak yazmak, okurken hesaplamaktan
 * yavaş olurdu; liste bölüm başına konum sayısından birebir üretilebildiği için yalnızca
 * sayılar saklanır. cacheDir silinirse yeniden hesaplanır.
 */
class PositionsCache(private val dir: File) {

    fun load(key: String, readingOrder: List<Link>): List<Int>? {
        return try {
            val file = file(key)?.takeIf { it.isFile } ?: return null
            val lines = file.readLines()
            if (lines.size != 2 || lines[0] != signature(readingOrder)) return null
            lines[1].split(',').map { it.toInt() }
                .takeIf { counts -> counts.size == readingOrder.size && counts.all { it >= 0 } }
        } catch (e: IOException) {
            null
        } catch (e: NumberFormatException) {
            null
        }
    }

    fun save(key: String, readingOrder: List<Link>, counts: List<Int>) {
        val file = file(key) ?: return
        try {
            dir.mkdirs()
            val tmp = File.createTempFile("pos", ".tmp", dir)
            tmp.writeText(signature(readingOrder) + "\n" + counts.joinToString(","))
            if (!tmp.renameTo(file)) tmp.delete()
        } catch (e: IOException) {
            // Önbellek yazılamadı; bir sonraki açılışta yeniden hesaplanır.
        }
    }

    /** Biçim sürümü + bölüm adresleri; bölüm yapısı farklıysa kayıt kullanılmaz. */
    private fun signature(readingOrder: List<Link>): String =
        "1:${readingOrder.size}:${readingOrder.fold(7) { h, link -> 31 * h + link.href.toString().hashCode() }}"

    private fun file(key: String): File? =
        key.takeIf { k -> k.isNotEmpty() && k.all { it.isLetterOrDigit() || it == '-' } }?.let { File(dir, it) }
}

/**
 * Readium'un EpubPositionsService'i ile aynı konumları verir (kayıtlı yer imleri ve ilerleme
 * değişmez), ama sayıları diskten okur ve bölüm başlıklarını içindekilerden doldurur.
 */
class StoredPositionsService(
    private val readingOrder: List<Link>,
    private val titles: Map<String, String?>,
    private val original: PositionsService,
    private val cache: PositionsCache,
    private val cacheKey: String?,
    /** Konumu olmayan sayfa: eklendiği kitapta kayıtlı yerlerin sayfa numaraları kaymaz. */
    private val uncounted: Link?,
) : PositionsService {

    private class Positions(val byReadingOrder: List<List<Locator>>, val flat: List<Locator>)

    private val mutex = Mutex()

    @Volatile
    private var loaded: Positions? = null

    /** Son yüklemede sayılar diskten mi geldi (süre logu için). */
    @Volatile
    var fromDisk = false
        private set

    override suspend fun positionsByReadingOrder(): List<List<Locator>> = load().byReadingOrder

    override suspend fun positions(): List<Locator> = load().flat

    private suspend fun load(): Positions = loaded ?: mutex.withLock {
        loaded ?: withContext(Dispatchers.IO) {
            val stored = cacheKey?.let { cache.load(it, readingOrder) }
            fromDisk = stored != null
            val counts = stored ?: original.positionsByReadingOrder()
                .mapIndexed { i, list -> if (readingOrder[i] == uncounted) 0 else list.size }
                .also { if (cacheKey != null) cache.save(cacheKey, readingOrder, it) }
            val lists = build(counts)
            Positions(lists, lists.flatten())
        }.also { loaded = it }
    }

    private fun build(counts: List<Int>): List<List<Locator>> {
        val total = counts.sum().toDouble()
        var previous = 0
        return readingOrder.mapIndexed { index, link ->
            val count = counts[index]
            val href = link.url()
            val type = link.mediaType ?: MediaType.XHTML
            val title = titles[link.chapterHref] ?: link.title
            val start = previous
            previous += count
            List(count) { i ->
                Locator(
                    href = href,
                    mediaType = type,
                    title = title,
                    locations = Locator.Locations(
                        progression = i / count.toDouble(),
                        position = start + i + 1,
                        totalProgression = (start + i) / total,
                    ),
                )
            }
        }
    }
}

/**
 * Bölüm dosyasının adresi -> içindekiler başlığı. Üst başlık alt başlığa üstün gelir. Dosyanın içine (#) giden
 * başlık, o düzeyde dosyanın tek başlığıysa kullanılır; birkaç bölümlük dosyada hangisinin okunduğu bilinmez.
 */
fun titlesByFile(toc: List<Link>): Map<String, String?> {
    val result = HashMap<String, String?>()
    var level = toc
    while (level.isNotEmpty()) {
        for ((file, links) in level.filter { !it.title.isNullOrEmpty() }.groupBy { it.chapterHref }) {
            if (file in result) continue
            result[file] = (links.lastOrNull { '#' !in it.href.toString() } ?: links.singleOrNull())?.title
        }
        level = level.flatMap { it.children }
    }
    return result
}
