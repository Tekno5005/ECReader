/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.dictionary

import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException

/** @param forms kelimenin çekimleri (gehen -> ging, gegangen) */
class TeiEntry(val headword: String, val forms: List<String>, val senses: List<String>)

/** WikDict'in TEI sözlüğünü baştan sona bir kez okur; biçimi wikdict-gen deposundaki src/tei.py yazar. */
class TeiReader(private val xml: XmlPullParser) {
    /** Başlıkta yazan madde sayısı; başlık [next]'in ilk çağrısında okunur. */
    var size: Int? = null
        private set

    /** Sıradaki madde; bittiyse null. */
    fun next(): TeiEntry? {
        while (xml.next() != XmlPullParser.END_DOCUMENT) {
            if (xml.eventType != XmlPullParser.START_TAG) continue
            when (xml.name) {
                "extent" -> size = text().substringBefore(' ').toIntOrNull()
                "entry" -> return entry()
            }
        }
        return null
    }

    /** İlk <orth> maddenin kendisi, sonrakiler çekimleridir. */
    private fun entry(): TeiEntry {
        val spellings = mutableListOf<String>()
        val senses = mutableListOf<String>()
        while (true) {
            when (xml.next()) {
                XmlPullParser.START_TAG -> when (xml.name) {
                    "orth" -> spellings += text()
                    "sense" -> senses += sense()
                }
                XmlPullParser.END_TAG -> if (xml.name == "entry") return TeiEntry(spellings.first(), spellings.drop(1), senses)
                XmlPullParser.END_DOCUMENT -> throw XmlPullParserException("entry")
            }
        }
    }

    /** Bir anlamın çevirileri (<quote>) ve kelimenin kendi dilindeki açıklamaları (iç içe <sense> içindeki <def>). */
    private fun sense(): String {
        val translations = mutableListOf<String>()
        val notes = mutableListOf<String>()
        var depth = 1
        while (depth > 0) {
            when (xml.next()) {
                XmlPullParser.START_TAG -> when (xml.name) {
                    "sense" -> depth++
                    "quote" -> translations += text()
                    "def" -> notes += text()
                }
                XmlPullParser.END_TAG -> if (xml.name == "sense") depth--
                XmlPullParser.END_DOCUMENT -> throw XmlPullParserException("sense")
            }
        }
        return translations.joinToString(", ") + if (notes.isEmpty()) "" else notes.joinToString("; ", " (", ")")
    }

    private fun text(): String = xml.nextText().replace(SPACES, " ").trim()

    private companion object {
        val SPACES = Regex("\\s+")
    }
}
