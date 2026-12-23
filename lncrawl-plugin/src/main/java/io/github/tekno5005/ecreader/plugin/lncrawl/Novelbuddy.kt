/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugin.lncrawl

import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.URLEncoder

/**
 * novelbuddy'nin arama yanıtında kapak, özet ve bölüm sayısı hazır gelir, ama lncrawl v4.14.0 bunları
 * sonuçlara koymaz. Aynı arama siteye bir kez sorulur; yoksa sunucunun her kitabı bütün bölüm
 * listesiyle tek tek taraması gerekirdi.
 */
object Novelbuddy {
    /** Kitap adresinin son parçası ("shadow-slave") ile bilgileri; siteye ulaşılamazsa boş. */
    fun search(web: Web, query: String): Map<String, NovelInfo> = try {
        val reply = JSONObject(String(web.get("$API/titles/search?q=" + URLEncoder.encode(query, "UTF-8"))))
        reply.optJSONObject("data")?.optJSONArray("items").objects().mapNotNull { o ->
            val slug = slug(Links.novel(SITE + (o.text("url") ?: return@mapNotNull null)))
            slug to NovelInfo(
                author = null,
                description = o.text("summary")?.let(NovelInfo::shorten),
                coverUrl = o.text("cover"),
                chapters = o.optJSONObject("stats")?.optInt("chapters_count") ?: 0,
            )
        }.toMap()
    } catch (e: IOException) {
        emptyMap()
    } catch (e: JSONException) {
        emptyMap()
    }

    fun slug(link: String): String = link.trimEnd('/').substringAfterLast('/').lowercase()

    private const val SITE = "https://novelbuddy.me"
    private const val API = "https://api.novelbuddy.me"
}
