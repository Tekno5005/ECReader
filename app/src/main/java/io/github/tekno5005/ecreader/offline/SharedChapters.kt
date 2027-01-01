/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.offline

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest

/**
 * İndirilen kitabın, eksik bölümlerini isteyebilecek diğer cihaza verilen kaydı.
 *
 * @property format [OfflineFormat] adı
 * @property key yazılan dosyanın parmak izi; dosya yoksa null
 * @property state [ChapterList.state]; iki cihazda aynıysa alınacak bölüm yoktur
 */
class SharedChapters(val pkg: String, val url: String, val format: String, val key: String?, val state: String) {
    fun toJson(): JSONObject = JSONObject().put("pkg", pkg).put("url", url).put("format", format).put("key", key).put("state", state)

    companion object {
        /** @throws org.json.JSONException bozuk kayıt */
        fun fromJson(o: JSONObject) = SharedChapters(
            pkg = o.getString("pkg"),
            url = o.getString("url"),
            format = o.getString("format"),
            key = if (o.has("key")) o.getString("key") else null,
            state = o.getString("state"),
        )
    }
}

/** @property checkedAt listenin kaynaktan alındığı zaman */
class ChapterList(val checkedAt: Long, val chapters: List<Item>) {
    /**
     * @property id listenin sahibi olan cihazdaki numarası ([OfflineChapter.id])
     * @property ready metni o cihazda var ve güncel
     */
    class Item(val id: Int, val url: String, val title: String, val ready: Boolean)

    /** Bölümlerin ve hangilerinin indiğinin özeti; numaralar cihaza özgü olduğundan girmez. */
    val state: String
        get() {
            val digest = MessageDigest.getInstance("SHA-256")
            chapters.forEach { digest.update("${it.url}\n${it.title}\n${it.ready}\n".toByteArray()) }
            return digest.digest().joinToString("") { "%02x".format(it) }
        }

    fun toJson(): JSONObject = JSONObject().put("checkedAt", checkedAt).put(
        "chapters",
        JSONArray(chapters.map { JSONObject().put("id", it.id).put("url", it.url).put("title", it.title).put("ready", it.ready) }),
    )

    companion object {
        /** @throws org.json.JSONException bozuk liste */
        fun fromJson(o: JSONObject): ChapterList {
            val chapters = o.getJSONArray("chapters")
            return ChapterList(
                checkedAt = o.getLong("checkedAt"),
                chapters = List(chapters.length()) {
                    val c = chapters.getJSONObject(it)
                    Item(c.getInt("id"), c.getString("url"), c.getString("title"), c.getBoolean("ready"))
                },
            )
        }
    }
}
