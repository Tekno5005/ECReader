/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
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
)

data class NovelItem(
    val url: String,
    val title: String,
    val author: String? = null,
    val coverUrl: String? = null,
)

data class SearchPage(val items: List<NovelItem>, val hasNextPage: Boolean)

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

    fun info(o: JSONObject) = PluginInfo(
        id = o.getString("id"),
        name = o.getString("name"),
        language = o.optString("language", "und"),
        baseUrl = o.optStr("baseUrl"),
    )

    private fun item(v: NovelItem) = JSONObject()
        .put("url", v.url).put("title", v.title).put("author", v.author).put("coverUrl", v.coverUrl)

    private fun item(o: JSONObject) = NovelItem(
        url = o.getString("url"),
        title = o.getString("title"),
        author = o.optStr("author"),
        coverUrl = o.optStr("coverUrl"),
    )

    fun searchPage(v: SearchPage) = JSONObject()
        .put("items", JSONArray(v.items.map(::item)))
        .put("hasNextPage", v.hasNextPage)

    fun searchPage(o: JSONObject): SearchPage {
        val arr = o.getJSONArray("items")
        return SearchPage(
            items = List(arr.length()) { item(arr.getJSONObject(it)) },
            hasNextPage = o.optBoolean("hasNextPage", false),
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
