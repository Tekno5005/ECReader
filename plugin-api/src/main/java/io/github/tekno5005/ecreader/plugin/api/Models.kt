/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: Apache-2.0
 */
package io.github.tekno5005.ecreader.plugin.api

import org.json.JSONArray
import org.json.JSONObject

/** Aramada işaretlenebilen seçenek, örn. bir site. [group] aynı olanlar tek başlık altında gösterilir. */
data class FilterOption(val id: String, val label: String, val group: String? = null)

data class PluginInfo(
    /** Kalıcı kimlik, örn. "example-source". */
    val id: String,
    val name: String,
    /** İçerik dili, örn. "en". */
    val language: String,
    val baseUrl: String? = null,
    /** true ise [SourcePluginProvider.novel] kullanıcının yapıştırdığı site bağlantılarını da kabul eder. */
    val supportsLinks: Boolean = false,
    /** true ise ECReader ekrandaki sonuçlar için [SourcePluginProvider.details] çağırır. */
    val supportsDetails: Boolean = false,
    /** Boş değilse ECReader arama ekranında filtre düğmesi gösterir; seçilenler aramayla birlikte gönderilir. */
    val filters: List<FilterOption> = emptyList(),
    /** true ise bölümler resimlidir: ECReader metin yerine [SourcePluginProvider.images] ister. */
    val imageChapters: Boolean = false,
)

data class NovelItem(
    val url: String,
    val title: String,
    val author: String? = null,
    /** Doluysa kapak [SourcePluginProvider.cover] ile istenir; ECReader ağa kendisi çıkmaz. */
    val coverUrl: String? = null,
    /** Listede gösterilecek kısa ek bilgi, örn. site adı. */
    val note: String? = null,
    /** Kısa tanıtım; listede birkaç satırı gösterilir. */
    val description: String? = null,
)

/** Arama sonucunun sonradan gelen bilgileri; dolu alanlar [NovelItem]'dakilerin yerine geçer. */
data class NovelSummary(
    val url: String,
    val author: String? = null,
    val description: String? = null,
    val coverUrl: String? = null,
    val note: String? = null,
)

/**
 * Arama sonucu. Uzun süren aramalarda eklenti beklemeden [pending] = true ile o ana kadarki
 * sonuçları döndürür; ECReader aynı sorguyu ve sayfayı kısa aralıklarla yeniden ister ve her
 * yanıt öncekinin yerine geçer.
 */
data class SearchPage(
    val items: List<NovelItem>,
    val hasNextPage: Boolean,
    val pending: Boolean = false,
    /** Kullanıcıya gösterilecek durum, örn. "Siteler aranıyor: 12/80". */
    val message: String? = null,
    /** Sonraki sayfa düğmesinin yazısı; boşsa "Daha fazla". */
    val nextPageLabel: String? = null,
)

data class ChapterItem(val url: String, val title: String)

data class NovelDetails(
    val url: String,
    val title: String,
    val author: String? = null,
    val description: String? = null,
    val coverUrl: String? = null,
    val chapters: List<ChapterItem>,
)

/** Bölüm içeriği yalnızca düz metin paragraflardır (HTML değil). */
data class ChapterContent(val title: String, val paragraphs: List<String>)

/**
 * Resimli bölümün hazırlanma durumu. [file], [SourcePluginProvider.imagesDir] içindeki zip dosyasının adıdır ve
 * yalnızca [ready] iken doludur; zip'teki her dosya, ad sırasıyla bir sayfadır.
 */
data class ChapterImages(val ready: Boolean, val done: Int, val total: Int, val file: String? = null)

/** Toplu indirmede bir bölümün sonucu: metin veya indirilememe nedeni. */
data class DownloadedChapter(val url: String, val content: ChapterContent? = null, val error: String? = null)

/** Modeller ile JSON arasında dönüşüm; hem eklenti hem ECReader aynı kodu kullanır. */
object PluginJson {
    private fun JSONObject.optStr(name: String): String? =
        if (has(name) && !isNull(name)) getString(name) else null

    fun info(v: PluginInfo) = JSONObject()
        .put("id", v.id).put("name", v.name).put("language", v.language).put("baseUrl", v.baseUrl)
        .put("supportsLinks", v.supportsLinks).put("supportsDetails", v.supportsDetails)
        .put("filters", JSONArray(v.filters.map { JSONObject().put("id", it.id).put("label", it.label).put("group", it.group) }))
        .put("imageChapters", v.imageChapters)

    fun info(o: JSONObject) = PluginInfo(
        id = o.getString("id"),
        name = o.getString("name"),
        language = o.optString("language", "und"),
        baseUrl = o.optStr("baseUrl"),
        supportsLinks = o.optBoolean("supportsLinks", false),
        supportsDetails = o.optBoolean("supportsDetails", false),
        filters = o.optJSONArray("filters")?.let { arr ->
            List(arr.length()) {
                val f = arr.getJSONObject(it)
                FilterOption(f.getString("id"), f.getString("label"), f.optStr("group"))
            }
        }.orEmpty(),
        imageChapters = o.optBoolean("imageChapters", false),
    )

    private fun item(v: NovelItem) = JSONObject()
        .put("url", v.url).put("title", v.title).put("author", v.author).put("coverUrl", v.coverUrl)
        .put("note", v.note).put("description", v.description)

    private fun item(o: JSONObject) = NovelItem(
        url = o.getString("url"),
        title = o.getString("title"),
        author = o.optStr("author"),
        coverUrl = o.optStr("coverUrl"),
        note = o.optStr("note"),
        description = o.optStr("description"),
    )

    fun urls(v: List<String>) = JSONArray(v)

    fun urls(a: JSONArray): List<String> = List(a.length()) { a.getString(it) }

    fun summaries(v: List<NovelSummary>) = JSONObject().put(
        "items",
        JSONArray(v.map {
            JSONObject().put("url", it.url).put("author", it.author).put("description", it.description)
                .put("coverUrl", it.coverUrl).put("note", it.note)
        }),
    )

    fun summaries(o: JSONObject): List<NovelSummary> {
        val arr = o.getJSONArray("items")
        return List(arr.length()) {
            val s = arr.getJSONObject(it)
            NovelSummary(
                url = s.getString("url"),
                author = s.optStr("author"),
                description = s.optStr("description"),
                coverUrl = s.optStr("coverUrl"),
                note = s.optStr("note"),
            )
        }
    }

    fun searchPage(v: SearchPage) = JSONObject()
        .put("items", JSONArray(v.items.map(::item)))
        .put("hasNextPage", v.hasNextPage)
        .put("pending", v.pending).put("message", v.message).put("nextPageLabel", v.nextPageLabel)

    fun searchPage(o: JSONObject): SearchPage {
        val arr = o.getJSONArray("items")
        return SearchPage(
            items = List(arr.length()) { item(arr.getJSONObject(it)) },
            hasNextPage = o.optBoolean("hasNextPage", false),
            pending = o.optBoolean("pending", false),
            message = o.optStr("message"),
            nextPageLabel = o.optStr("nextPageLabel"),
        )
    }

    fun novel(v: NovelDetails) = JSONObject()
        .put("url", v.url).put("title", v.title).put("author", v.author)
        .put("description", v.description).put("coverUrl", v.coverUrl)
        .put("chapters", JSONArray(v.chapters.map { JSONObject().put("url", it.url).put("title", it.title) }))

    fun novel(o: JSONObject): NovelDetails {
        val arr = o.getJSONArray("chapters")
        return NovelDetails(
            url = o.getString("url"),
            title = o.getString("title"),
            author = o.optStr("author"),
            description = o.optStr("description"),
            coverUrl = o.optStr("coverUrl"),
            chapters = List(arr.length()) {
                val c = arr.getJSONObject(it)
                ChapterItem(c.getString("url"), c.getString("title"))
            },
        )
    }

    fun downloads(v: List<DownloadedChapter>) = JSONObject().put(
        "items",
        JSONArray(v.map {
            JSONObject().put("url", it.url).put("content", it.content?.let(::chapter)).put("error", it.error)
        }),
    )

    fun downloads(o: JSONObject): List<DownloadedChapter> {
        val arr = o.getJSONArray("items")
        return List(arr.length()) {
            val d = arr.getJSONObject(it)
            DownloadedChapter(d.getString("url"), d.optJSONObject("content")?.let(::chapter), d.optStr("error"))
        }
    }

    fun images(v: ChapterImages?): JSONObject = JSONObject().put(
        "images",
        v?.let { JSONObject().put("ready", it.ready).put("done", it.done).put("total", it.total).put("file", it.file) },
    )

    /** null: bölüm resimli değil. */
    fun images(o: JSONObject): ChapterImages? = o.optJSONObject("images")?.let {
        ChapterImages(it.getBoolean("ready"), it.getInt("done"), it.getInt("total"), it.optStr("file"))
    }

    fun chapter(v: ChapterContent) = JSONObject()
        .put("title", v.title).put("paragraphs", JSONArray(v.paragraphs))

    fun chapter(o: JSONObject): ChapterContent {
        val arr = o.getJSONArray("paragraphs")
        return ChapterContent(o.getString("title"), List(arr.length()) { arr.getString(it) })
    }
}
