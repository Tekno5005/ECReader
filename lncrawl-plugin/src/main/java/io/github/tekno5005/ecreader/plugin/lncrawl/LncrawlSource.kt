/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugin.lncrawl

import io.github.tekno5005.ecreader.plugin.api.ChapterContent
import io.github.tekno5005.ecreader.plugin.api.ChapterItem
import io.github.tekno5005.ecreader.plugin.api.NovelDetails
import io.github.tekno5005.ecreader.plugin.api.NovelItem
import io.github.tekno5005.ecreader.plugin.api.SearchPage
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Callable
import java.util.concurrent.ExecutionException
import java.util.concurrent.Executors

/** Süren arama işinin kimliği; eklenti süreci kapansa da eski iş bulunup durdurulabilsin. */
interface ActiveJob {
    var id: String?
}

/** Bu telefonda açılmış kitap; [id] sunucudaki kimliğidir. */
data class Book(val url: String, val id: String, val title: String, val author: String?, val chapters: Int)

interface Shelf {
    /** En son açılan başta. */
    fun books(): List<Book>
    fun put(book: Book)
}

/**
 * lncrawl sunucusunu ECReader'ın kaynak yöntemlerine uyarlar. Sunucu işleri kuyruğa alır:
 * önce iş oluşturulur, sonra durumu sorulur.
 */
class LncrawlSource(
    private val client: LncrawlClient,
    private val activeJob: ActiveJob,
    private val shelf: Shelf,
    private val sleep: (Long) -> Unit = Thread::sleep,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private class Search(
        val query: String,
        val page: Int,
        val site: String,
        val jobId: String,
        val library: List<NovelItem>,
        val startedAt: Long,
    ) {
        var found = 0
        var lastFoundAt = startedAt
    }

    private var current: Search? = null
    private val pool = Executors.newFixedThreadPool(4) { r -> Thread(r, "lncrawl").apply { isDaemon = true } }

    // ------------------------------------------------------------ Arama

    /** Beklemez: arama sürüyorsa pending = true ile eldeki sonuçları döndürür. */
    @Synchronized
    fun search(text: String, page: Int): SearchPage {
        val query = text.trim()
        if (query.isEmpty()) {
            val books = shelf.books().map(::shelfItem)
            return SearchPage(
                items = books,
                hasNextPage = false,
                message = if (books.isEmpty()) "Ad yazıp arayın veya kitabın bağlantısını yapıştırın." else "Açtığınız kitaplar",
            )
        }
        if (Links.isLink(query)) {
            val link = Links.novel(query)
            return SearchPage(listOf(NovelItem(link, link, note = Links.host(link))), hasNextPage = false)
        }
        if (query.length !in 2..50) throw LncrawlException("Arama 2 ile 50 karakter arasında olmalı.")

        val search = current?.takeIf { it.query == query && it.page == page } ?: startSearch(query, page)
        return poll(search)
    }

    private fun shelfItem(b: Book) = NovelItem(
        url = b.url,
        title = b.title,
        author = b.author,
        note = listOfNotNull(Links.host(b.url), "${b.chapters} bölüm", "daha önce açıldı").joinToString(" · "),
    )

    private fun startSearch(query: String, page: Int): Search {
        // Sunucu, temel hesaplarda aynı anda tek aramaya izin verir.
        cancelActive()
        val site = if (page == 1) client.account.site else ""
        val library = if (page == 1) {
            shelf.books()
                .filter { it.title.contains(query, ignoreCase = true) || it.author?.contains(query, ignoreCase = true) == true }
                .map(::shelfItem)
        } else {
            emptyList()
        }
        val body = JSONObject().put("query", query)
        if (site.isNotEmpty()) body.put("domain", site)
        val id = client.post("/job/create/search-sources", body).getString("id")
        activeJob.id = id
        return Search(query, page, site, id, library, now()).also { current = it }
    }

    private fun poll(search: Search): SearchPage {
        val job = client.get("/job/${search.jobId}")
        val found = job.optJSONObject("extra")?.optJSONArray("search_results").objects().mapNotNull { o ->
            val url = o.text("url") ?: return@mapNotNull null
            val link = Links.novel(url)
            NovelItem(
                url = link,
                title = o.text("title") ?: link,
                note = listOfNotNull(Links.host(link), o.text("info")?.let(HtmlText::line)).joinToString(" · "),
            )
        }
        val known = search.library.mapTo(HashSet()) { it.url.trimEnd('/') }
        val items = search.library + found.filter { it.url.trimEnd('/') !in known }.distinctBy { it.url }

        val done = job.optBoolean("is_done")
        val elapsed = now() - search.startedAt
        if (found.size != search.found) {
            search.found = found.size
            search.lastFoundAt = now()
        }
        val complete = when {
            done -> true
            search.site.isNotEmpty() -> job.optInt("done") > 0
            // Sunucu, bulunan kitapların sayfaları inene dek işi bitmiş saymaz; sonuç akışının durmasına bakılır.
            else -> found.isNotEmpty() && elapsed > ALL_MINIMUM && now() - search.lastFoundAt > ALL_QUIET
        }
        val timedOut = elapsed > if (search.site.isNotEmpty()) SITE_TIMEOUT else ALL_TIMEOUT
        if (!complete && !timedOut) {
            val seconds = elapsed / 1000
            val message = "${search.site.ifEmpty { "Tüm siteler" }} aranıyor… $seconds sn"
            return SearchPage(items, hasNextPage = false, pending = true, message = message)
        }

        // Sonuçlar alındı. İş sürerse sunucu her sonucun sayfasını da tek tek indirir; gerek yok.
        current = null
        if (done) activeJob.id = null else cancelActive()
        val failure = if (done && job.optInt("status") == STATUS_FAILED) job.text("error") else null
        if (failure != null && items.isEmpty() && search.site.isEmpty()) throw LncrawlException("Arama başarısız: ${short(failure)}")
        return SearchPage(
            items = items,
            hasNextPage = search.site.isNotEmpty(),
            message = when {
                failure != null -> "${search.site.ifEmpty { "Arama" }} yanıt vermedi: ${short(failure)}"
                timedOut && !complete -> "Arama uzun sürdü; o ana kadar gelen sonuçlar gösteriliyor."
                else -> null
            },
            nextPageLabel = "Tüm sitelerde ara",
        )
    }

    private fun cancelActive() {
        val id = activeJob.id ?: return
        current = null
        cancel(id)
        activeJob.id = null
    }

    private fun cancel(jobId: String) {
        try {
            client.post("/job/$jobId/cancel")
        } catch (e: LncrawlException) {
            // İş silinmiş veya başka hesaba ait olabilir; devam etmeyi engellemez.
            if (e.code != 403 && e.code != 404) throw e
        }
    }

    // ------------------------------------------------------------ Kitap

    fun novel(url: String, refresh: Boolean): NovelDetails {
        val link = Links.novel(url)
        if (!refresh) {
            shelf.books().firstOrNull { it.url.trimEnd('/').equals(link.trimEnd('/'), ignoreCase = true) }
                ?.let { ready(it.id) }?.let { return details(it) }
        }
        val created = client.post("/job/create/fetch-novels", JSONObject().put("urls", JSONArray().put(link)).put("full", false))
        if (!refresh) {
            // Kitap sunucuda zaten varsa kimliği iş oluşturulurken gelir; yeniden taranması beklenmez.
            created.optJSONObject("extra")?.text("novel_id")?.let(::ready)?.let { novel ->
                cancel(created.getString("id"))
                return details(novel)
            }
        }
        val job = await(created, NOVEL_TIMEOUT, "Kitap bilgileri hâlâ alınıyor. Biraz sonra yeniden deneyin.")
        failure(job)?.let { throw LncrawlException("Kitap alınamadı: $it") }
        val id = job.optJSONObject("extra")?.text("novel_id") ?: throw LncrawlException("Kitap alınamadı.")
        return details(client.get("/novel/$id"))
    }

    /** Bölüm listesi hazır kitap; sunucudan silinmiş veya hiç taranmamışsa null. */
    private fun ready(id: String): JSONObject? = try {
        client.get("/novel/$id").takeIf { it.optInt("chapter_count") > 0 }
    } catch (e: LncrawlException) {
        if (e.code != 404) throw e
        null
    }

    private fun details(novel: JSONObject): NovelDetails {
        val id = novel.getString("id")
        fun page(offset: Int) = client.get("/novel/$id/chapters?limit=$CHAPTER_PAGE&offset=$offset")
        val first = page(0)
        val rest = (CHAPTER_PAGE until first.optInt("total") step CHAPTER_PAGE)
            .map { offset -> pool.submit(Callable { page(offset) }) }
        val pages = try {
            listOf(first) + rest.map { it.get() }
        } catch (e: ExecutionException) {
            rest.forEach { it.cancel(false) }
            throw e.cause ?: e
        }
        return NovelDetails(
            url = novel.getString("url"),
            title = novel.optString("title"),
            author = novel.text("authors"),
            description = novel.text("synopsis")?.let { HtmlText.paragraphs(it).joinToString("\n\n") },
            coverUrl = novel.text("cover_url"),
            chapters = pages.flatMap { it.optJSONArray("items").objects() }
                .sortedBy { it.optInt("serial") }
                .distinctBy { it.getString("id") }
                .map { ChapterItem(CHAPTER_PREFIX + it.getString("id"), it.text("title") ?: "Bölüm ${it.optInt("serial")}") },
        ).also { shelf.put(Book(it.url, id, it.title, it.author, it.chapters.size)) }
    }

    // ------------------------------------------------------------ Bölüm

    fun chapter(url: String): ChapterContent {
        val id = url.removePrefix(CHAPTER_PREFIX)
        require(url.startsWith(CHAPTER_PREFIX) && id.all { it.isLetterOrDigit() || it == '-' }) { "Bilinmeyen bölüm." }
        var reply = read(id)
        if (reply.text("content") == null) {
            // Sunucu, bölümün eski işini bitmiş veya başarısız olsa da döndürür; o zaman yenisi açılır.
            val job = reply.optJSONObject("job")?.takeIf { !it.optBoolean("is_done") }
                ?: retry(id, reply.optJSONObject("job"))
            val ended = await(job, CHAPTER_TIMEOUT, "Bölüm hâlâ indiriliyor. Biraz sonra yeniden deneyin.")
            reply = read(id)
            if (reply.text("content") == null) {
                throw LncrawlException("Bölüm indirilemedi: ${failure(ended) ?: "site boş yanıt verdi"}")
            }
        }
        val title = reply.optJSONObject("chapter")?.text("title") ?: "Bölüm"
        val paragraphs = HtmlText.paragraphs(reply.getString("content"))
        if (paragraphs.isEmpty()) throw LncrawlException("Bu bölümde metin yok.")
        reply.text("next_id")?.let(::prefetch)
        return ChapterContent(title, if (paragraphs.size > 1 && paragraphs[0] == title) paragraphs.drop(1) else paragraphs)
    }

    private fun read(id: String) = client.get("/chapter/$id/read?auto_fetch=true")

    private fun retry(chapterId: String, old: JSONObject?): JSONObject = try {
        client.post("/job/create/fetch-chapters", JSONObject().put("chapters", JSONArray().put(chapterId)))
    } catch (e: LncrawlException) {
        if (e.code != 404) throw e
        val reason = old?.let(::failure) ?: "site boş yanıt verdi"
        throw LncrawlException("Bölüm daha önce indirilememiş ($reason) ve sunucuda yeniden indirme kapalı.", 404)
    }

    /** Yalnızca bir sonraki bölüm: sunucuda yoksa indirme işi açılır, sayfa çevrilince hazır olur. */
    private fun prefetch(id: String) {
        pool.execute {
            try {
                read(id)
            } catch (e: RuntimeException) {
                // Bölüm açılınca yeniden denenir, hata orada gösterilir.
            }
        }
    }

    // ------------------------------------------------------------ Ortak

    /** Asıl iş bitince döner; resim indirme gibi alt işler beklenmez. */
    private fun await(created: JSONObject, timeout: Long, late: String): JSONObject {
        val id = created.getString("id")
        val start = now()
        var job = created
        while (!job.optBoolean("is_done") && job.optInt("done") == 0) {
            if (now() - start > timeout) throw LncrawlException(late)
            sleep(1000)
            job = client.get("/job/$id")
        }
        return job
    }

    private fun failure(job: JSONObject): String? = when (job.optInt("status")) {
        STATUS_FAILED, STATUS_CANCELED -> short(job.text("error") ?: "bilinmeyen hata")
        else -> null
    }

    private fun short(message: String) = message.lineSequence().first().take(200)

    companion object {
        private const val CHAPTER_PREFIX = "c/"
        private const val CHAPTER_PAGE = 100
        private const val STATUS_FAILED = 3
        private const val STATUS_CANCELED = 4
        private const val SITE_TIMEOUT = 120_000L
        private const val ALL_TIMEOUT = 300_000L
        private const val ALL_MINIMUM = 60_000L
        private const val ALL_QUIET = 45_000L
        private const val NOVEL_TIMEOUT = 240_000L
        private const val CHAPTER_TIMEOUT = 120_000L
    }
}
