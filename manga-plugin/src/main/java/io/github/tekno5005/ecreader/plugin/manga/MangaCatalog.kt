/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugin.manga

import eu.kanade.tachiyomi.network.GET
import eu.kanade.tachiyomi.network.awaitSuccess
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import io.github.tekno5005.ecreader.plugin.api.ChapterImages
import io.github.tekno5005.ecreader.plugin.api.ChapterItem
import io.github.tekno5005.ecreader.plugin.api.FilterOption
import io.github.tekno5005.ecreader.plugin.api.NovelDetails
import io.github.tekno5005.ecreader.plugin.api.NovelItem
import io.github.tekno5005.ecreader.plugin.api.SearchPage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import java.io.File

/** Kurulu site eklentilerini ECReader kaynağının arama, seri ve bölüm çağrılarına bağlar. */
class MangaCatalog(
    imagesDir: File,
    private val now: () -> Long = System::currentTimeMillis,
    private val extensions: () -> List<InstalledExtension>,
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val store = ChapterStore(imagesDir, scope)
    private var search: Search? = null

    /** Tek siteli eklentiler başlıksız, çok siteliler eklenti adı altında. */
    fun filters(): List<FilterOption> {
        val (single, several) = extensions().partition { it.sites.size <= 1 }
        return single.flatMap { e -> e.sites.map { FilterOption(it.id, it.label) } } +
            several.flatMap { e -> e.sites.map { FilterOption(it.id, it.label, e.info.name) } }
    }

    private fun sites(): List<Site> = extensions().flatMap { it.sites }.distinctBy { it.id }

    private fun site(id: String): Site =
        sites().firstOrNull { it.id == id } ?: throw MangaException("Bu seriyi açan site eklentisi kurulu değil.")

    // ------------------------------------------------------------ Arama

    private class Search(val query: String, val page: Int, val filters: Set<String>, val sites: List<Site>) {
        var job: Job? = null
        /** Sıradaki site. */
        var at = 0
        var askedAt = 0L
        val items = mutableListOf<NovelItem>()
        val failures = mutableListOf<String>()
        /** Sonraki sayfası olan siteler. */
        val more = mutableSetOf<String>()
        /** Bitmiş hali bildirildi; aynı arama yeniden istenirse baştan yapılır. */
        var reported = false
    }

    /** Beklemez: siteler sırayla aranır, o ana kadarki sonuçlar pending = true ile döner. */
    fun search(text: String, page: Int, filters: Set<String>): SearchPage {
        val all = sites()
        val query = text.trim()
        synchronized(this) {
            val previous = search
            if (all.isEmpty() || query.isEmpty()) {
                previous?.job?.cancel()
                search = null
                return SearchPage(
                    emptyList(), hasNextPage = false,
                    message = if (all.isEmpty()) "Önce sağ üstteki ayar düğmesinden bir site eklentisi kurun." else "Aramak için seri adını yazın.",
                )
            }
            val same = previous?.takeIf { it.query == query && it.filters == filters }
            val current = same?.takeIf { it.page == page && !it.reported } ?: run {
                previous?.job?.cancel()
                val chosen = all.filter { it.id in filters }.ifEmpty { all }
                val rest = if (same != null && same.page == page - 1) chosen.filter { it.id in same.more } else chosen
                Search(query, page, filters, rest).also { search = it }
            }
            current.askedAt = now()
            if (current.at < current.sites.size) {
                if (current.job?.isActive != true) current.job = scope.launch { run(current) }
                val site = current.sites[current.at]
                val step = if (current.sites.size > 1) " (${current.at + 1}/${current.sites.size})" else ""
                return SearchPage(current.items.toList(), hasNextPage = false, pending = true, message = "${site.label}$step aranıyor")
            }
            current.reported = true
            return SearchPage(
                current.items.toList(),
                hasNextPage = current.more.isNotEmpty(),
                message = current.failures.takeIf { it.isNotEmpty() }?.joinToString("\n"),
            )
        }
    }

    /** ECReader sormayı bırakırsa sıradaki siteye geçilmez; yeniden sorarsa kaldığı yerden sürer. */
    private suspend fun run(current: Search) {
        while (true) {
            val site = synchronized(this) {
                if (now() - current.askedAt > ABANDONED_MS) return
                current.sites.getOrNull(current.at) ?: return
            }
            var more = false
            var failure: String? = null
            val found = try {
                askSite {
                    val result = site.source.getSearchManga(current.page, current.query, site.source.getFilterList())
                    more = result.hasNextPage
                    result.mangas.map { m ->
                        NovelItem(
                            url = Addresses.manga(site.id, m),
                            title = m.title,
                            author = m.author,
                            coverUrl = m.thumbnail_url?.takeIf { it.isNotBlank() }?.let { Addresses.cover(site.id, it) },
                            note = site.label,
                            description = m.description,
                        )
                    }
                }
            } catch (e: MangaException) {
                failure = "${site.label}: ${e.message}"
                emptyList()
            }
            synchronized(this) {
                current.items += found
                if (more) current.more += site.id
                failure?.let { current.failures += it }
                current.at++
            }
        }
    }

    // ------------------------------------------------------------ Seri ve bölüm

    fun novel(address: String): NovelDetails = runBlocking(Dispatchers.IO) {
        val asked = Addresses.manga(address)
        val site = site(asked.site)
        askSite {
            val known = asked.value
            val update = site.source.getMangaUpdate(known.copy(), emptyList(), fetchDetails = true, fetchChapters = true)
            // Kaynak yalnızca bulduğu alanları doldurur; adı ve adresi hiç vermeyebilir.
            val manga = update.manga
            val title = titleOf(manga).ifBlank { known.title }
            val series = known.copy().also { it.title = title }
            val chapters = update.chapters.distinctBy { it.url }.asReversed() // siteler yeniden eskiye sıralar
            chapters.forEach { @Suppress("DEPRECATION") site.source.prepareNewChapter(it, series) } // bazıları adı burada düzeltir
            val groups = chapters.mapNotNullTo(HashSet()) { it.scanlator }
            NovelDetails(
                url = Addresses.series(site.id, known.url),
                title = title,
                author = manga.author ?: manga.artist ?: known.author,
                description = manga.description ?: known.description,
                coverUrl = (manga.thumbnail_url ?: known.thumbnail_url)?.let { Addresses.cover(site.id, it) },
                chapters = chapters.map { ChapterItem(Addresses.chapter(site.id, it), title(it, withGroup = groups.size > 1)) },
            )
        }
    }

    /** Aynı bölümü birden çok grup çevirmişse grup adı ayırt ettirir. */
    private fun title(chapter: SChapter, withGroup: Boolean): String =
        if (withGroup && !chapter.scanlator.isNullOrBlank()) "${chapter.name} · ${chapter.scanlator}" else chapter.name

    /** Kaynak doldurmadıysa boş; Mihon'da ad sonradan atanan bir alandır. */
    private fun titleOf(manga: SManga): String = try {
        manga.title
    } catch (e: UninitializedPropertyAccessException) {
        ""
    }

    /** Kapak sitenin kendi istemcisi ve başlıklarıyla alınır; alınamazsa null. */
    fun cover(address: String): ByteArray? = runBlocking(Dispatchers.IO) {
        try {
            val asked = Addresses.cover(address)
            val source = site(asked.site).source
            askSite { source.client.newCall(GET(asked.value, source.headers)).awaitSuccess().body.bytes() }
        } catch (e: MangaException) {
            null
        }
    }

    /** Boş [address] süren işi durdurur. */
    fun images(address: String): ChapterImages {
        if (address.isEmpty()) {
            store.stop()
            return ChapterImages(ready = false, done = 0, total = 0)
        }
        val asked = Addresses.chapter(address)
        return store.images(site(asked.site), asked.value)
    }

    private companion object {
        const val ABANDONED_MS = 15_000L
    }
}
