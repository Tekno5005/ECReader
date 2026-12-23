/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugin.lncrawl

import io.github.tekno5005.ecreader.plugin.api.ChapterContent
import io.github.tekno5005.ecreader.plugin.api.ChapterItem
import io.github.tekno5005.ecreader.plugin.api.DownloadedChapter
import io.github.tekno5005.ecreader.plugin.api.NovelDetails
import io.github.tekno5005.ecreader.plugin.api.NovelItem
import io.github.tekno5005.ecreader.plugin.api.NovelSummary
import io.github.tekno5005.ecreader.plugin.api.SearchPage
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.Callable
import java.util.concurrent.ConcurrentHashMap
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

/** Arama listesinde gösterilen bilgiler. */
data class NovelInfo(val author: String?, val description: String?, val coverUrl: String?, val chapters: Int) {
    companion object {
        /** Listede birkaç satır görünür; uzun özetin tamamı saklanmaz. */
        fun shorten(html: String): String {
            val text = HtmlText.line(html)
            return if (text.length <= 300) text else text.take(300).substringBeforeLast(' ') + "…"
        }
    }
}

/** Bir kez alınan kitap bilgileri; anahtar kitabın adresi. */
interface InfoStore {
    fun info(url: String): NovelInfo?
    fun putInfo(url: String, info: NovelInfo)
}

/**
 * lncrawl sunucusunu ECReader'ın kaynak yöntemlerine uyarlar. Sunucu işleri kuyruğa alır:
 * önce iş oluşturulur, sonra durumu sorulur.
 */
class LncrawlSource(
    private val client: LncrawlClient,
    private val activeJob: ActiveJob,
    private val shelf: Shelf,
    private val infos: InfoStore,
    private val web: Web,
    private val sleep: (Long) -> Unit = Thread::sleep,
    private val now: () -> Long = System::currentTimeMillis,
) {
    private class Search(
        val query: String,
        val page: Int,
        val filters: Set<String>,
        /** Sırayla aranacak siteler; boşsa sunucudaki bütün siteler tek işte aranır. */
        val sites: List<String>,
        /** Boş değilse yalnızca bu sitelerin sonuçları gösterilir. */
        val only: Set<String>,
        val library: List<NovelItem>,
    ) {
        var at = 0
        val site: String? get() = sites.getOrNull(at)
        /** Süren iş; sıradaki site için henüz açılmadıysa null. */
        var jobId: String? = null
        var startedAt = 0L
        var found = 0
        var lastFoundAt = 0L
        /** Biten sitelerin sonuçları ve yanıt vermeyen siteler. */
        val earlier = ArrayList<NovelItem>()
        val silent = ArrayList<String>()
    }

    /** Bir arama sonucunun bilgilerini getiren sunucu işi. */
    private class Lookup(val jobId: String, val startedAt: Long)

    private var current: Search? = null
    private val lookups = ConcurrentHashMap<String, Lookup>()

    /** Son aramanın durumu: siteye soruldu mu, bilgisi bulunamayanlar, sonuç satırlarındaki notlar. */
    private var siteQuery: String? = null
    private val failed = HashSet<String>()
    private val notes = HashMap<String, String>()

    private val pool = Executors.newFixedThreadPool(4) { r -> Thread(r, "lncrawl").apply { isDaemon = true } }

    // ------------------------------------------------------------ Arama

    /** Beklemez: arama sürüyorsa pending = true ile eldeki sonuçları döndürür. */
    @Synchronized
    fun search(text: String, page: Int, filters: Set<String> = emptySet()): SearchPage {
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

        val search = current?.takeIf { it.query == query && it.page == page && it.filters == filters }
            ?: startSearch(query, page, filters)
        return poll(search)
    }

    private fun shelfItem(b: Book) = NovelItem(
        url = b.url,
        title = b.title,
        author = b.author,
        note = listOfNotNull(Links.host(b.url), "${b.chapters} bölüm", "daha önce açıldı").joinToString(" · "),
        coverUrl = infos.info(b.url)?.coverUrl,
        description = infos.info(b.url)?.description,
    )

    private fun startSearch(query: String, page: Int, filters: Set<String>): Search {
        // Sunucu, temel hesaplarda aynı anda tek aramaya izin verir.
        cancelActive()
        cancelLookups()
        siteQuery = query
        failed.clear()
        notes.clear()
        // Filtre ilk sayfa içindir; sonraki sayfa her zaman "Tüm sitelerde ara".
        val chosen = if (page == 1) Sites.all.filter { it.id in filters } else emptyList()
        val many = chosen.size > MAX_SITES
        val hosts = chosen.flatMapTo(HashSet()) { it.domains }
        val sites = when {
            page != 1 || many -> emptyList()
            chosen.isNotEmpty() -> chosen.map { it.id }
            else -> listOf(client.account.site).filter { it.isNotEmpty() }
        }
        val library = if (page == 1) {
            shelf.books()
                .filter { hosts.isEmpty() || inSites(it.url, hosts) }
                .filter { it.title.contains(query, ignoreCase = true) || it.author?.contains(query, ignoreCase = true) == true }
                .map(::shelfItem)
        } else {
            emptyList()
        }
        return Search(query, page, filters, sites, if (many) hosts else emptySet(), library).also { current = it }
    }

    /** Sıradaki sitenin arama işini açar; kabul edilmeyen siteler atlanır. Site kalmadıysa null. */
    private fun open(search: Search): String? {
        while (true) {
            val site = search.site
            if (site == null && search.sites.isNotEmpty()) return null
            try {
                val body = JSONObject().put("query", search.query).put("domain", site)
                val id = client.post("/job/create/search-sources", body).getString("id")
                activeJob.id = id
                search.jobId = id
                search.startedAt = now()
                search.lastFoundAt = search.startedAt
                search.found = 0
                return id
            } catch (e: LncrawlException) {
                // Sunucudaki lncrawl bu siteyi tanımıyor veya reddediyor olabilir.
                val refused = e.code in 400..499 && e.code != 401 && e.code != 429
                if (site == null || search.sites.size == 1 || !refused) throw e
                search.silent += site
                search.at++
            }
        }
    }

    /** Site sonuçlarını alt alan adıyla veya onsuz verebilir. */
    private fun inSites(url: String, sites: Set<String>): Boolean {
        val host = Links.host(url) ?: return false
        return sites.any { it == host || host.endsWith(".$it") || it.endsWith(".$host") }
    }

    private fun page(search: Search, found: List<NovelItem>): List<NovelItem> {
        val known = search.library.mapTo(HashSet()) { it.url.trimEnd('/') }
        return search.library + (search.earlier + found).filter { it.url.trimEnd('/') !in known }.distinctBy { it.url }
    }

    /** Seçilen sitelerin hepsi arandı. */
    private fun finish(search: Search): SearchPage {
        current = null
        return SearchPage(
            items = page(search, emptyList()),
            hasNextPage = true,
            message = search.silent.takeIf { it.isNotEmpty() }?.joinToString(prefix = "Yanıt vermeyen siteler: "),
            nextPageLabel = ALL_LABEL,
        )
    }

    private fun poll(search: Search): SearchPage {
        val id = search.jobId ?: open(search) ?: return finish(search)
        val job = try {
            client.get("/job/$id")
        } catch (e: LncrawlException) {
            // İş sunucudan silinmiş; "Yeniden dene" aynı işi değil, yeni bir aramayı sorsun.
            if (e.code == 404) {
                current = null
                activeJob.id = null
            }
            throw e
        }
        val site = search.site
        val several = search.sites.size > 1
        val all = job.optJSONObject("extra")?.optJSONArray("search_results").objects().mapNotNull { o ->
            val url = o.text("url") ?: return@mapNotNull null
            val link = Links.novel(url)
            val note = listOfNotNull(Links.host(link), o.text("info")?.let(HtmlText::line)).joinToString(" · ")
            notes[link] = note
            val known = infos.info(link)?.let { summary(link, it) }
            NovelItem(
                url = link,
                title = o.text("title") ?: link,
                author = known?.author,
                coverUrl = known?.coverUrl,
                note = known?.note ?: note,
                description = known?.description,
            )
        }
        val found = if (search.only.isEmpty()) all else all.filter { inSites(it.url, search.only) }
        val items = page(search, found)

        val done = job.optBoolean("is_done")
        val elapsed = now() - search.startedAt
        if (all.size != search.found) {
            search.found = all.size
            search.lastFoundAt = now()
        }
        val complete = when {
            done -> true
            site != null -> job.optInt("done") > 0
            // Sunucu, bulunan kitapların sayfaları inene dek işi bitmiş saymaz; sonuç akışının durmasına bakılır.
            else -> all.isNotEmpty() && elapsed > ALL_MINIMUM && now() - search.lastFoundAt > ALL_QUIET
        }
        val timedOut = elapsed > when {
            several -> SEVERAL_TIMEOUT
            site != null -> SITE_TIMEOUT
            else -> ALL_TIMEOUT
        }
        if (!complete && !timedOut) {
            val seconds = elapsed / 1000
            val step = if (several) " (${search.at + 1}/${search.sites.size})" else ""
            val name = site ?: if (search.only.isEmpty()) "Tüm siteler" else "Seçili siteler"
            val message = "$name$step aranıyor… $seconds sn"
            return SearchPage(items, hasNextPage = false, pending = true, message = message)
        }

        // Sonuçlar alındı. İş sürerse sunucu her sonucun sayfasını da tek tek indirir; gerek yok.
        if (!done) cancel(id)
        activeJob.id = null
        search.jobId = null
        val failure = if (done && job.optInt("status") == STATUS_FAILED) job.text("error") else null
        if (several && site != null) {
            search.earlier += found
            if (failure != null || !complete) search.silent += site
            search.at++
            if (search.site == null) return finish(search)
            val message = "${search.site} (${search.at + 1}/${search.sites.size}) aranıyor…"
            return SearchPage(items, hasNextPage = false, pending = true, message = message)
        }
        current = null
        if (failure != null && items.isEmpty() && site == null) throw LncrawlException("Arama başarısız: ${short(failure)}")
        return SearchPage(
            items = items,
            hasNextPage = site != null || search.only.isNotEmpty(),
            message = when {
                failure != null -> "${site ?: "Arama"} yanıt vermedi: ${short(failure)}"
                timedOut && !complete -> "Arama uzun sürdü; o ana kadar gelen sonuçlar gösteriliyor."
                else -> null
            },
            nextPageLabel = ALL_LABEL,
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

    // ------------------------------------------------------------ Sonuçların kapağı ve özeti

    /** Beklemez: hazır olanları döndürür, eksikler için iş açar. Boş liste süren işleri durdurur. */
    @Synchronized
    fun details(urls: List<String>): List<NovelSummary> {
        if (urls.isEmpty()) {
            cancelLookups()
            return emptyList()
        }
        // ECReader aramayı durdurmuşsa sunucudaki iş de dursun; yoksa bilgi işleri onun arkasında bekler.
        if (current != null) cancelActive()
        fun missing() = urls.filter { infos.info(it) == null && it !in failed }
        if (missing().any(Links::isNovelbuddy)) askNovelbuddy(missing())
        pollLookups()
        for (url in missing()) {
            if (!lookups.containsKey(url) && !startLookup(url)) break
        }
        return urls.mapNotNull { url ->
            infos.info(url)?.let { summary(url, it) } ?: if (url in failed) NovelSummary(url) else null
        }
    }

    private fun summary(url: String, info: NovelInfo) = NovelSummary(
        url = url,
        author = info.author,
        description = info.description,
        coverUrl = info.coverUrl,
        note = notes[url]?.let { if (info.chapters > 0) "$it · ${info.chapters} bölüm" else it },
    )

    private fun askNovelbuddy(urls: List<String>) {
        val query = siteQuery ?: return
        siteQuery = null
        val found = Novelbuddy.search(web, query)
        urls.filter(Links::isNovelbuddy).forEach { url -> found[Novelbuddy.slug(url)]?.let { infos.putInfo(url, it) } }
    }

    private fun pollLookups() {
        for ((url, lookup) in lookups) {
            val job = try {
                client.get("/job/${lookup.jobId}")
            } catch (e: LncrawlException) {
                if (e.code != 404) throw e
                null
            }
            when {
                job == null -> failed += url
                job.optBoolean("is_done") || job.optInt("done") > 0 -> {
                    val id = job.optJSONObject("extra")?.text("novel_id")
                    if (id == null || failure(job) != null) failed += url else remember(url, client.get("/novel/$id"))
                }
                now() - lookup.startedAt > LOOKUP_TIMEOUT -> {
                    failed += url
                    cancel(lookup.jobId)
                }
                else -> continue
            }
            lookups.remove(url)
        }
    }

    /** Şimdilik yeni iş açılamıyorsa false. */
    private fun startLookup(url: String): Boolean {
        shelf.books().firstOrNull { it.url == url }?.let { ready(it.id) }?.let {
            remember(url, it)
            return true
        }
        if (lookups.size >= MAX_LOOKUPS) return false
        try {
            val created = createNovelJob(url)
            val known = created.optJSONObject("extra")?.text("novel_id")?.let(::ready)
            if (known != null) {
                cancel(created.getString("id"))
                remember(url, known)
            } else {
                lookups[url] = Lookup(created.getString("id"), now())
            }
        } catch (e: LncrawlException) {
            // Hesabın iş sınırı dolu; yer açılınca denenir.
            if (e.code == 429) return false
            if (e.code !in 400..499 || e.code == 401) throw e
            failed += url
        }
        return true
    }

    private fun remember(url: String, novel: JSONObject) = infos.putInfo(
        url,
        NovelInfo(
            author = novel.text("authors"),
            description = novel.text("synopsis")?.let(NovelInfo::shorten),
            coverUrl = novel.text("cover_url"),
            chapters = novel.optInt("chapter_count"),
        ),
    )

    private fun cancelLookups() {
        lookups.keys.toList().forEach { url -> lookups.remove(url)?.let { cancel(it.jobId) } }
    }

    // ------------------------------------------------------------ Kitap

    private fun createNovelJob(link: String): JSONObject =
        client.post("/job/create/fetch-novels", JSONObject().put("urls", JSONArray().put(link)).put("full", false))

    fun novel(url: String, refresh: Boolean): NovelDetails {
        val link = Links.novel(url)
        // Açılan kitabın bilgisi zaten alınıyorsa o iş sürer; diğerleri sırayı tutmasın.
        val running = lookups.remove(link)
        cancelLookups()
        if (!refresh) {
            shelf.books().firstOrNull { it.url.trimEnd('/').equals(link.trimEnd('/'), ignoreCase = true) }
                ?.let { ready(it.id) }?.let { return details(it) }
        }
        val created = running?.let { client.get("/job/${it.jobId}") } ?: createNovelJob(link)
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
        ).also {
            shelf.put(Book(it.url, id, it.title, it.author, it.chapters.size))
            remember(it.url, novel)
        }
    }

    // ------------------------------------------------------------ Bölüm

    fun chapter(url: String): ChapterContent {
        val id = chapterId(url)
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
        val content = content(reply) ?: throw LncrawlException(NO_TEXT)
        reply.text("next_id")?.let(::prefetch)
        return content
    }

    private fun chapterId(url: String): String {
        val id = url.removePrefix(CHAPTER_PREFIX)
        require(url.startsWith(CHAPTER_PREFIX) && id.all { it.isLetterOrDigit() || it == '-' }) { "Bilinmeyen bölüm." }
        return id
    }

    /** Yanıtta metin yoksa null. */
    private fun content(reply: JSONObject): ChapterContent? {
        val title = reply.optJSONObject("chapter")?.text("title") ?: "Bölüm"
        val paragraphs = HtmlText.paragraphs(reply.text("content").orEmpty())
        if (paragraphs.isEmpty()) return null
        return ChapterContent(title, if (paragraphs.size > 1 && paragraphs[0] == title) paragraphs.drop(1) else paragraphs)
    }

    private fun read(id: String, fetch: Boolean = true) = client.get("/chapter/$id/read?auto_fetch=$fetch")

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

    // ------------------------------------------------------------ Çevrimdışı indirme

    /** Sunucuda birlikte indirilen bölümler. */
    private class Batch(val jobId: String, val urls: List<String>, val startedAt: Long)

    private val batches = ArrayList<Batch>()

    /**
     * Beklemez. Sunucuda hazır bölümleri döndürür, eksikler için en çok iki küçük iş açık tutar: aralarında
     * kullanıcının açtığı bölüm uzun süre sıra beklemesin.
     */
    fun download(urls: List<String>, fresh: Boolean): List<DownloadedChapter> = synchronized(batches) {
        val wanted = urls.toSet()
        for (batch in batches.filter { b -> b.urls.none { it in wanted } }) {
            batches.remove(batch)
            cancel(batch.jobId)
        }
        val out = ArrayList<DownloadedChapter>()
        for (batch in batches.toList()) {
            val job = try {
                client.get("/job/${batch.jobId}")
            } catch (e: LncrawlException) {
                if (e.code != 404) throw e
                null
            }
            val done = job == null || job.optBoolean("is_done")
            if (!done && now() - batch.startedAt < BATCH_TIMEOUT) continue
            val texts = readAll(batch.urls)
            if (!done) cancel(batch.jobId)
            batches.remove(batch)
            // Tek bölümlük işte sunucunun verdiği neden o bölüme aittir.
            val reason = job?.takeIf { batch.urls.size == 1 }?.let(::failure) ?: "site bölüm metnini vermedi"
            batch.urls.filter { it in wanted }.mapTo(out) { url ->
                texts[url]?.let { DownloadedChapter(url, it) } ?: DownloadedChapter(url, error = reason)
            }
        }
        val settled = out.mapTo(HashSet()) { it.url }
        var rest = urls.filter { url -> url !in settled && batches.none { url in it.urls } }
        while (rest.isNotEmpty() && batches.size < MAX_BATCHES) {
            // Sunucu, tek başına istenen bölümü elinde olsa da siteden yeniden indirir; toplu işte indirmez.
            val group = rest.take(if (fresh) 1 else BATCH_SIZE)
            rest = rest.drop(group.size)
            val ready = if (fresh) emptyMap() else readAll(group)
            ready.mapTo(out) { (url, text) -> DownloadedChapter(url, text) }
            val missing = group.filter { it !in ready }
            if (missing.isEmpty()) continue
            val job = try {
                client.post("/job/create/fetch-chapters", JSONObject().put("chapters", JSONArray(missing.map(::chapterId))))
            } catch (e: LncrawlException) {
                if (e.code == 429) break
                if (e.code == 404) throw LncrawlException("Sunucuda toplu bölüm indirme kapalı.", 404)
                throw e
            }
            batches += Batch(job.getString("id"), missing, now())
        }
        out
    }

    private fun stored(url: String): ChapterContent? = try {
        content(read(chapterId(url), fetch = false))
    } catch (e: LncrawlException) {
        if (e.code != 404) throw e
        null // bölüm sunucudaki listeden çıkmış
    }

    /** Sunucuda metni hazır olanlar. */
    private fun readAll(urls: List<String>): Map<String, ChapterContent> {
        val tasks = urls.map { url -> url to pool.submit(Callable { stored(url) }) }
        return try {
            tasks.mapNotNull { (url, task) -> task.get()?.let { url to it } }.toMap()
        } catch (e: ExecutionException) {
            tasks.forEach { it.second.cancel(false) }
            throw e.cause ?: e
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
        private const val NO_TEXT = "Bu bölümde metin yok."
        private const val BATCH_SIZE = 10
        private const val MAX_BATCHES = 2
        private const val BATCH_TIMEOUT = 600_000L
        private const val CHAPTER_PREFIX = "c/"
        private const val CHAPTER_PAGE = 100
        private const val STATUS_FAILED = 3
        private const val STATUS_CANCELED = 4
        private const val ALL_LABEL = "Tüm sitelerde ara"
        /** Daha çok site seçilirse sırayla aramak uzun sürer; hepsi birlikte aranıp sonuçlar süzülür. */
        private const val MAX_SITES = 8
        private const val SEVERAL_TIMEOUT = 60_000L
        private const val SITE_TIMEOUT = 120_000L
        private const val ALL_TIMEOUT = 300_000L
        private const val ALL_MINIMUM = 60_000L
        private const val ALL_QUIET = 45_000L
        /** Temel hesabın 10 iş sınırında okumaya yer kalsın, sunucunun belleği dolmasın. */
        private const val MAX_LOOKUPS = 3
        private const val LOOKUP_TIMEOUT = 180_000L
        private const val NOVEL_TIMEOUT = 240_000L
        private const val CHAPTER_TIMEOUT = 120_000L
    }
}
