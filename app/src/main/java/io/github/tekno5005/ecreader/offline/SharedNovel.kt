/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.offline

import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.Base64

/**
 * EPUB olarak indirilen kitabın eşitlemedeki kaydı. Aynı kitap iki cihazda ayrı ayrı indiyse dosyaların parmak izleri
 * farklıdır; aynı kitap olduğu eklentisinden ve adresinden anlaşılır.
 *
 * @property key dosyanın parmak izi
 * @property chapters metni inmiş bölümlerin kimliği ([chapterId]) -> dosyadaki numarası ([OfflineChapter.id])
 */
class SharedNovel(val pkg: String, val url: String, val key: String, val chapters: Map<String, Int>) {

    /** @param replaces dosyanın önceki içeriklerinin anahtarları; bölüm numaraları onlarda da aynıdır */
    fun toJson(replaces: List<String>): JSONObject = JSONObject()
        .put("pkg", pkg).put("url", url).put("key", key)
        .put("replaces", JSONArray(replaces))
        .put("chapters", JSONObject().also { o -> chapters.forEach { (id, number) -> o.put(id, number) } })

    companion object {
        /** @throws org.json.JSONException bozuk kayıt */
        fun fromJson(o: JSONObject): SharedNovel {
            val chapters = o.getJSONObject("chapters")
            return SharedNovel(
                pkg = o.getString("pkg"),
                url = o.getString("url"),
                key = o.getString("key"),
                chapters = chapters.keys().asSequence().associateWith { chapters.getInt(it) },
            )
        }

        /**
         * Adres ve adın kısa özeti: binlerce bölümlük kitapların listesi eşitleme verisini şişirmesin. Adres tek başına
         * yetmez, sıraya bağlı olabilir (bkz. [OfflineBook.updated]).
         */
        fun chapterId(chapter: OfflineChapter): String {
            val hash = MessageDigest.getInstance("SHA-256").digest("${chapter.url}\n${chapter.title}".toByteArray())
            return Base64.getUrlEncoder().encodeToString(hash.copyOf(9))
        }
    }
}
