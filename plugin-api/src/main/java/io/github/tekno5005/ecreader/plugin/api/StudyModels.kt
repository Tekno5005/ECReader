/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: Apache-2.0
 */
package io.github.tekno5005.ecreader.plugin.api

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** Kelimenin kitapta geçtiği cümle. [word] cümledeki yazılışıdır (running); cümle boş olabilir. */
data class StudySentence(val text: String, val word: String, val bookTitle: String?)

/**
 * Eklentinin bir kelime için sakladığı ilerleme.
 *
 * @param state eklentinin kendi biçimi; ECReader okumaz, saklar ve cihazlar arasında eşitler
 * @param learned true ise kelimenin kitaplardaki alt çizgisi kalkar
 * @param updatedAt ECReader'ın kaydettiği an (epoch ms)
 */
data class StudyProgress(val state: String, val learned: Boolean, val updatedAt: Long)

/** "Sözlüğüm"deki bir madde; aynı maddeye bağlanan yazılışlar (ran, running → run) tek kelimedir. */
data class StudyWord(
    val key: String,
    val headword: String,
    /** Sözlükte karşılığı yoksa boş. */
    val senses: List<String>,
    /** En son eklenen önce. */
    val sentences: List<StudySentence>,
    /** Kelimenin en son eklendiği an (epoch ms). */
    val addedAt: Long,
    /** Hiç çalışılmadıysa null. */
    val progress: StudyProgress?,
)

/** Kelimeler ile gzip edilmiş JSON arasında dönüşüm; hem eklenti hem ECReader aynı kodu kullanır. */
object StudyJson {
    fun pack(words: List<StudyWord>): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(JSONArray(words.map(::word)).toString().toByteArray()) }
        return out.toByteArray()
    }

    fun unpack(bytes: ByteArray): List<StudyWord> {
        val words = JSONArray(GZIPInputStream(bytes.inputStream()).bufferedReader().use { it.readText() })
        return List(words.length()) { word(words.getJSONObject(it)) }
    }

    private fun word(v: StudyWord) = JSONObject()
        .put("key", v.key).put("headword", v.headword).put("senses", JSONArray(v.senses))
        .put("sentences", JSONArray(v.sentences.map {
            JSONObject().put("text", it.text).put("word", it.word).put("bookTitle", it.bookTitle)
        }))
        .put("addedAt", v.addedAt)
        .put("progress", v.progress?.let {
            JSONObject().put("state", it.state).put("learned", it.learned).put("updatedAt", it.updatedAt)
        })

    private fun word(o: JSONObject): StudyWord {
        val senses = o.getJSONArray("senses")
        val sentences = o.getJSONArray("sentences")
        return StudyWord(
            key = o.getString("key"),
            headword = o.getString("headword"),
            senses = List(senses.length()) { senses.getString(it) },
            sentences = List(sentences.length()) {
                val s = sentences.getJSONObject(it)
                StudySentence(s.getString("text"), s.getString("word"), if (s.has("bookTitle")) s.getString("bookTitle") else null)
            },
            addedAt = o.getLong("addedAt"),
            progress = o.optJSONObject("progress")?.let {
                StudyProgress(it.getString("state"), it.getBoolean("learned"), it.getLong("updatedAt"))
            },
        )
    }
}
