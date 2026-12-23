/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: Apache-2.0
 */
package io.github.tekno5005.ecreader.plugin.api

import org.json.JSONArray
import org.json.JSONObject

data class PluginInfo(
    /** Kalıcı kimlik, örn. "example-source". */
    val id: String,
    val name: String,
    /** İçerik dili, örn. "en". */
    val language: String,
    val baseUrl: String? = null,
    /** true ise [SourcePluginProvider.novel] kullanıcının yapıştırdığı site bağlantılarını da kabul eder. */
    val supportsLinks: Boolean = false,
)

data class NovelItem(
    val url: String,
    val title: String,
    val author: String? = null,
    val coverUrl: String? = null,
    /** Listede gösterilecek kısa ek bilgi, örn. site adı. */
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

/** Modeller ile JSON arasında dönüşüm; hem eklenti hem ECReader aynı kodu kullanır. */
object PluginJson {
    private fun JSONObject.optStr(name: String): String? =
        if (has(name) && !isNull(name)) getString(name) else null

    fun info(v: PluginInfo) = JSONObject()
        .put("id", v.id).put("name", v.name).put("language", v.language).put("baseUrl", v.baseUrl)
        .put("supportsLinks", v.supportsLinks)

    fun info(o: JSONObject) = PluginInfo(
        id = o.getString("id"),
        name = o.getString("name"),
        language = o.optString("language", "und"),
        baseUrl = o.optStr("baseUrl"),
        supportsLinks = o.optBoolean("supportsLinks", false),
    )

    private fun item(v: NovelItem) = JSONObject()
        .put("url", v.url).put("title", v.title).put("author", v.author).put("coverUrl", v.coverUrl)
        .put("note", v.note)

    private fun item(o: JSONObject) = NovelItem(
        url = o.getString("url"),
        title = o.getString("title"),
        author = o.optStr("author"),
        coverUrl = o.optStr("coverUrl"),
        note = o.optStr("note"),
    )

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

    fun chapter(v: ChapterContent) = JSONObject()
        .put("title", v.title).put("paragraphs", JSONArray(v.paragraphs))

    fun chapter(o: JSONObject): ChapterContent {
        val arr = o.getJSONArray("paragraphs")
        return ChapterContent(o.getString("title"), List(arr.length()) { arr.getString(it) })
    }
}
