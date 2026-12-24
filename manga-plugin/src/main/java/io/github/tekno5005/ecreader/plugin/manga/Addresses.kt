/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugin.manga

import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.model.SManga
import eu.kanade.tachiyomi.source.model.UpdateStrategy
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * ECReader'a verilen adresler. Her biri site kimliğini ve sitenin geri isteyeceği alanları (1.6 eklentilerinin
 * doldurabildiklerinin hepsini) taşır; böylece eklenti hiçbir listeyi saklamak zorunda kalmaz.
 */
object Addresses {
    class Address<T>(val site: String, val value: T)

    /** Serinin değişmeyen adresi; okunan bölüm bununla hatırlanır. */
    fun series(site: String, url: String): String = json(site, url).toString()

    fun manga(site: String, m: SManga): String = json(
        site, m.url,
        "title" to text(m.title),
        "cover" to text(m.thumbnail_url),
        "author" to text(m.author),
        "artist" to text(m.artist),
        "description" to text(m.description),
        "genres" to texts(m.genres),
        "status" to m.status.takeIf { it != SManga.UNKNOWN }?.let { JsonPrimitive(it) },
        "update" to m.update_strategy.takeIf { it != UpdateStrategy.ALWAYS_UPDATE }?.let { JsonPrimitive(it.name) },
        "initialized" to m.initialized.takeIf { it }?.let { JsonPrimitive(it) },
        "memo" to m.memo.takeIf { it.isNotEmpty() },
    ).toString()

    fun manga(address: String): Address<SManga> = read(address) { o ->
        SManga.create().apply {
            url = o.text("url")!!
            title = o.text("title").orEmpty()
            thumbnail_url = o.text("cover")
            author = o.text("author")
            artist = o.text("artist")
            description = o.text("description")
            genres = o.texts("genres")
            o.text("status")?.let { status = it.toInt() }
            o.text("update")?.let { update_strategy = UpdateStrategy.valueOf(it) }
            initialized = o.text("initialized") != null
            o["memo"]?.let { memo = it.jsonObject }
        }
    }

    fun chapter(site: String, c: SChapter): String = json(
        site, c.url,
        "name" to text(c.name),
        "number" to text(c.number),
        "groups" to texts(c.scanlators),
        "date" to c.date_upload.takeIf { it != 0L }?.let { JsonPrimitive(it) },
        "memo" to c.memo.takeIf { it.isNotEmpty() },
    ).toString()

    fun chapter(address: String): Address<SChapter> = read(address) { o ->
        SChapter.create().apply {
            url = o.text("url")!!
            name = o.text("name").orEmpty()
            number = o.text("number")
            scanlators = o.texts("groups")
            o.text("date")?.let { date_upload = it.toLong() }
            o["memo"]?.let { memo = it.jsonObject }
        }
    }

    fun cover(site: String, url: String): String = json(site, url).toString()

    fun cover(address: String): Address<String> = read(address) { it.text("url")!! }

    private fun json(site: String, url: String, vararg fields: Pair<String, JsonElement?>) =
        buildJsonObject {
            put("site", JsonPrimitive(site))
            put("url", JsonPrimitive(url))
            fields.forEach { (name, value) -> if (value != null) put(name, value) }
        }

    private fun text(value: String?) = value?.takeIf { it.isNotEmpty() }?.let { JsonPrimitive(it) }

    private fun texts(values: List<String>) = values.takeIf { it.isNotEmpty() }?.let { v -> JsonArray(v.map { JsonPrimitive(it) }) }

    private fun JsonObject.text(name: String): String? = get(name)?.jsonPrimitive?.content

    private fun JsonObject.texts(name: String): List<String> = get(name)?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty()

    private fun <T> read(address: String, build: (JsonObject) -> T): Address<T> = try {
        val o = Json.parseToJsonElement(address).jsonObject
        Address(o.text("site")!!, build(o))
    } catch (e: SerializationException) {
        throw MangaException("Adres tanınmadı.")
    } catch (e: IllegalArgumentException) {
        throw MangaException("Adres tanınmadı.")
    } catch (e: NullPointerException) {
        throw MangaException("Adres tanınmadı.")
    }
}
