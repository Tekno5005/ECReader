/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.offline

import androidx.annotation.StringRes
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.plugin.api.ChapterItem
import io.github.tekno5005.ecreader.plugin.api.NovelDetails
import org.json.JSONArray
import org.json.JSONObject

enum class OfflineFormat(@param:StringRes private val labelId: Int, val extension: String, val mimeType: String) {
    APP(R.string.offline_format_app, "", ""),
    EPUB(R.string.offline_format_epub, "epub", "application/epub+zip"),
    TXT(R.string.offline_format_txt, "txt", "text/plain"),
    ;

    val label: String get() = string(labelId)
}

/**
 * @param id kitap içinde kalıcı; bölüm listede kaysa da metin dosyası ve EPUB'daki adresi değişmez.
 * @param stale metin kaynakta değişmiş (ya da yeniden denenecek); yenisi gelene kadar eldeki okunur.
 */
data class OfflineChapter(val id: Int, val url: String, val title: String, val stale: Boolean = false)

/** İndirilen kitabın kaydı; bölüm metinleri ayrı dosyalardadır. */
data class OfflineBook(
    val id: String,
    val pkg: String,
    val url: String,
    /** Kitabın açıldığı diğer adresler (eklenti adresi düzeltmiş olabilir). */
    val aliases: Set<String>,
    val title: String,
    val author: String?,
    val description: String?,
    val coverUrl: String?,
    val chapters: List<OfflineChapter>,
    val nextId: Int,
    val format: OfflineFormat = OfflineFormat.APP,
    val folder: String? = null,
    val file: String? = null,
    /** Son yazılan dosyanın parmak izi: yeniden yazılınca konum ve notlar buradan taşınır. */
    val fileKey: String? = null,
    /** Aynı kitabın diğer cihazlarda inen dosyalarının anahtarları; eşitleme o dosyaları bu cihaza almaz. */
    val copies: Set<String> = emptySet(),
    /** Dosya, indirilen bölümlerin gerisinde. */
    val filePending: Boolean = false,
    val autoUpdate: Boolean = false,
    val checkedAt: Long = 0,
    /** İndirme sürsün; kullanıcı durdurunca veya bitince false. */
    val active: Boolean = false,
    /** İndirilemeyen bölümler ve nedenleri. */
    val failed: Map<Int, String> = emptyMap(),
    val message: String? = null,
    /** Kitap tamamlandıktan sonra çıkan, otomatik indirilip bildirilecek bölümler. */
    val news: Set<Int> = emptySet(),
) {
    fun details() = NovelDetails(url, title, author, description, coverUrl, chapters.map { ChapterItem(it.url, it.title) })

    fun missing(have: Set<Int>): List<OfflineChapter> =
        chapters.filter { (it.stale || it.id !in have) && it.id !in failed }

    /**
     * [items]'daki bölümlerin buradaki karşılıkları. Adresler sıraya bağlı olabildiği için (araya bölüm eklenince adres
     * başka bölümü gösterir) önce adı tek olan bölümler adlarıyla, kalanlar adresleriyle eşlenir.
     */
    private fun match(items: List<ChapterItem>): Array<OfflineChapter?> {
        val same = chapters.associateBy { it.url to it.title }
        val oldTitles = chapters.groupBy { it.title }
        val newTitles = items.groupingBy { it.title }.eachCount()
        val taken = HashSet<Int>()
        val matched = arrayOfNulls<OfflineChapter>(items.size)
        fun pass(find: (ChapterItem) -> OfflineChapter?) = items.forEachIndexed { i, item ->
            if (matched[i] == null) find(item)?.takeIf { taken.add(it.id) }?.let { matched[i] = it }
        }
        pass { same[it.url to it.title] }
        pass { item -> oldTitles[item.title]?.singleOrNull()?.takeIf { newTitles[item.title] == 1 } }
        val byUrl = chapters.filter { it.id !in taken }.associateBy { it.url }
        // Adres aynı, ad farklı: ad düzeltilmiş de olabilir, adres başka bölüme geçmiş de; metin yeniden alınır.
        pass { byUrl[it.url] }
        return matched
    }

    /** Kaynaktaki güncel liste. Kaynaktan kalkan ama indirilmiş bölümler silinmez, yerlerinde kalır. */
    fun updated(fresh: NovelDetails, have: Set<Int>): OfflineBook {
        val matched = match(fresh.chapters)
        val taken = matched.mapNotNullTo(HashSet()) { it?.id }
        var next = nextId
        val result = fresh.chapters.mapIndexedTo(ArrayList()) { i, item ->
            val old = matched[i]
            when {
                old == null -> OfflineChapter(next++, item.url, item.title)
                old.title == item.title -> old.copy(url = item.url)
                else -> OfflineChapter(old.id, item.url, item.title, stale = true)
            }
        }
        chapters.forEachIndexed { i, old ->
            if (old.id in taken || old.id !in have) return@forEachIndexed
            val before = chapters.getOrNull(i - 1)?.id
            result.add(result.indexOfFirst { it.id == before } + 1, old.copy(stale = false))
        }
        val reopened = result.filter { it.stale }.mapTo(HashSet()) { it.id }
        val known = result.mapTo(HashSet()) { it.id }
        return copy(
            title = fresh.title,
            author = fresh.author ?: author,
            description = fresh.description ?: description,
            coverUrl = fresh.coverUrl ?: coverUrl,
            chapters = result,
            nextId = next,
            failed = failed.filterKeys { it in known && it !in reopened },
        )
    }

    /** [updated] ile aynı; otomatik güncellenen, eksiği olmayan kitapta yeni bölümleri [news]'e ekler. */
    fun updatedWithNews(fresh: NovelDetails, have: Set<Int>): OfflineBook {
        val after = updated(fresh, have)
        // İlk indirme bitmediyse yeni bölümler de onun parçasıdır.
        val complete = missing(have).all { it.id in news }
        val known = after.chapters.mapTo(HashSet()) { it.id }
        val added = if (autoUpdate && complete) known.filter { it >= nextId } else emptyList()
        return after.copy(news = news.filterTo(HashSet()) { it in known } + added)
    }

    fun chapterList(have: Set<Int>) = ChapterList(
        checkedAt, chapters.map { ChapterList.Item(it.id, it.url, it.title, ready = it.id in have && !it.stale) },
    )

    /**
     * Aynı kitabın diğer cihazdaki listesiyle birleşmiş hâli: kaynağa sonra bakan cihazın listesi geçerlidir. Diğer liste
     * eskiyse ondan yalnızca burada olmayan inmiş bölümler, oradaki yerlerine eklenir (kaynaktan kalkmış olabilirler).
     */
    fun joined(other: ChapterList, have: Set<Int>): OfflineBook {
        if (other.checkedAt > checkedAt) {
            return updatedWithNews(details().copy(chapters = other.items()), have).copy(checkedAt = other.checkedAt)
        }
        val matched = match(other.items())
        val result = ArrayList(chapters)
        var next = nextId
        var before: Int? = null
        other.chapters.forEachIndexed { i, item ->
            val own = matched[i]?.id
            if (own == null && item.ready) {
                result.add(result.indexOfFirst { it.id == before } + 1, OfflineChapter(next, item.url, item.title))
                before = next++
            } else if (own != null) {
                before = own
            }
        }
        return copy(chapters = result, nextId = next)
    }

    /** Diğer cihazda metni olup burada eksik olan bölümler: oradaki numarası -> buradaki. */
    fun wanted(other: ChapterList, have: Set<Int>): Map<Int, Int> {
        val matched = match(other.items())
        return other.chapters.withIndex().mapNotNull { (i, item) ->
            // Adı farklı olanın metni de farklı olabilir; o kaynaktan alınır.
            matched[i]?.takeIf { item.ready && it.title == item.title && (it.stale || it.id !in have) }?.let { item.id to it.id }
        }.toMap()
    }

    private fun ChapterList.items() = chapters.map { ChapterItem(it.url, it.title) }

    /** @param have metni inmiş bölümler; kitap EPUB olarak yazılmadıysa null */
    fun shared(have: Set<Int>): SharedNovel? {
        if (format != OfflineFormat.EPUB || fileKey == null) return null
        return SharedNovel(pkg, url, fileKey, chapters.filter { it.id in have }.associate { SharedNovel.chapterId(it) to it.id })
    }

    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("pkg", pkg).put("url", url).put("aliases", JSONArray(aliases.toList()))
        .put("title", title).put("author", author).put("description", description).put("coverUrl", coverUrl)
        .put("nextId", nextId).put("format", format.name).put("folder", folder).put("file", file)
        .put("fileKey", fileKey).put("copies", JSONArray(copies.toList())).put("filePending", filePending).put("autoUpdate", autoUpdate)
        .put("checkedAt", checkedAt).put("active", active).put("message", message)
        .put("news", JSONArray(news.toList()))
        .put("failed", JSONObject().also { o -> failed.forEach { (id, reason) -> o.put(id.toString(), reason) } })
        .put(
            "chapters",
            JSONArray(chapters.map { c ->
                JSONObject().put("id", c.id).put("url", c.url).put("title", c.title).also { if (c.stale) it.put("stale", true) }
            }),
        )

    companion object {
        fun of(id: String, pkg: String, askedUrl: String, novel: NovelDetails) = OfflineBook(
            id = id,
            pkg = pkg,
            url = novel.url,
            aliases = setOf(askedUrl, novel.url),
            title = novel.title,
            author = novel.author,
            description = novel.description,
            coverUrl = novel.coverUrl,
            chapters = novel.chapters.mapIndexed { i, c -> OfflineChapter(i, c.url, c.title) },
            nextId = novel.chapters.size,
            checkedAt = System.currentTimeMillis(),
        )

        fun fromJson(o: JSONObject): OfflineBook {
            fun text(name: String) = if (o.isNull(name)) null else o.getString(name)
            val aliases = o.getJSONArray("aliases")
            val chapters = o.getJSONArray("chapters")
            val failed = o.getJSONObject("failed")
            val news = o.optJSONArray("news") ?: JSONArray()
            val copies = o.optJSONArray("copies") ?: JSONArray()
            return OfflineBook(
                id = o.getString("id"),
                pkg = o.getString("pkg"),
                url = o.getString("url"),
                aliases = List(aliases.length()) { aliases.getString(it) }.toSet(),
                title = o.getString("title"),
                author = text("author"),
                description = text("description"),
                coverUrl = text("coverUrl"),
                chapters = List(chapters.length()) {
                    val c = chapters.getJSONObject(it)
                    OfflineChapter(c.getInt("id"), c.getString("url"), c.getString("title"), c.optBoolean("stale"))
                },
                nextId = o.getInt("nextId"),
                format = OfflineFormat.entries.firstOrNull { it.name == o.getString("format") } ?: OfflineFormat.APP,
                folder = text("folder"),
                file = text("file"),
                fileKey = text("fileKey"),
                copies = List(copies.length()) { copies.getString(it) }.toSet(),
                filePending = o.optBoolean("filePending"),
                autoUpdate = o.optBoolean("autoUpdate"),
                checkedAt = o.optLong("checkedAt"),
                active = o.optBoolean("active"),
                failed = failed.keys().asSequence().associate { it.toInt() to failed.getString(it) },
                message = text("message"),
                news = List(news.length()) { news.getInt(it) }.toSet(),
            )
        }
    }
}
