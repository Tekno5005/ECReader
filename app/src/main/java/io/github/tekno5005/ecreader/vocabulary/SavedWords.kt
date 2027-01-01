/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.vocabulary

import io.github.tekno5005.ecreader.dictionary.TextTools
import java.util.Locale

/** "Sözlüğüm"deki kelimeler; okunan metinde geçtikleri yerleri bulur. */
class SavedWords(words: Collection<String>) {

    /** [parts]: kaç kelimeden oluştuğu ("give up" → 2). */
    private class Entry(val spellings: Set<String>, val parts: Int)

    /** İlk kelimesine göre kayıtlar: metindeki her kelime için bütün sözlük dolaşılmaz. */
    private val byFirstPart = HashMap<String, MutableList<Entry>>()

    init {
        for (word in words) {
            val clean = TextTools.cleanWord(word)
            val end = partEnd(clean, 0)
            val entry = Entry(spellings(clean), countParts(clean))
            for (first in spellings(clean.substring(0, end))) byFirstPart.getOrPut(first) { mutableListOf() } += entry
        }
    }

    val isEmpty: Boolean get() = byFirstPart.isEmpty()

    /** [text] içinde geçtikleri yerler, sırayla ve örtüşmeden. Yalnızca bütün kelimeler eşleşir. */
    fun find(text: String): List<IntRange> {
        if (isEmpty) return emptyList()
        val found = mutableListOf<IntRange>()
        var start = partStart(text, 0)
        while (start < text.length) {
            val end = partEnd(text, start)
            val match = spellings(text.substring(start, end))
                .flatMap { byFirstPart[it].orEmpty() }
                .mapNotNull { matchEnd(text, start, it) }
                .maxOrNull()
            if (match != null) found += start until match
            start = partStart(text, match ?: end)
        }
        return found
    }

    /** İlk kelimesi [start]'ta geçen [entry] sonuna kadar uyuyorsa bittiği yer. */
    private fun matchEnd(text: String, start: Int, entry: Entry): Int? {
        var end = partEnd(text, start)
        if (entry.parts == 1) return end
        repeat(entry.parts - 1) { end = partEnd(text, partStart(text, end)) }
        return end.takeIf { spellings(TextTools.cleanWord(text.substring(start, it))).any(entry.spellings::contains) }
    }

    companion object {
        val NONE = SavedWords(emptyList())

        /** Biri sözlükteyken öbürünün de altı çizilir mi; yalnızca büyük küçük harfi ayrı olan yazılışlar aynıdır. */
        fun sameWord(a: String, b: String): Boolean =
            spellings(TextTools.cleanWord(a)).any(spellings(TextTools.cleanWord(b))::contains)

        private val TURKISH = Locale.forLanguageTag("tr")

        /** Bazı kitaplarda kelimelerin içinde duran, görünmeyen heceleme işareti. */
        private const val SOFT_HYPHEN = '\u00AD'

        /**
         * Karşılaştırılan yazılışlar: [TextTools.normalize]'daki küçültme ve büyük I/İ varsa Türkçe
         * küçültme. Dili bilinmediği için "Işık" hem "işık" hem "ışık" sayılır.
         */
        private fun spellings(text: String): Set<String> {
            val plain = text.replace("$SOFT_HYPHEN", "").replace('\u2019', '\'')
            val lower = plain.lowercase(Locale.ENGLISH)
            return if ('I' in plain || 'İ' in plain) setOf(lower, plain.lowercase(TURKISH)) else setOf(lower)
        }

        private fun isPart(c: Char) = c.isLetterOrDigit() || c == SOFT_HYPHEN

        private fun partStart(text: String, from: Int): Int {
            var i = from
            while (i < text.length && !isPart(text[i])) i++
            return i
        }

        /** Kesme işareti kelimeyi bitirir (Ahmet'in, cat's); yalnızca "don't", "can't" bütündür. */
        private fun partEnd(text: String, start: Int): Int {
            var i = start
            while (i < text.length && isPart(text[i])) i++
            val negated = i + 1 < text.length && text[i] in "'\u2019" && text[i + 1] in "tT" &&
                (i + 2 == text.length || !isPart(text[i + 2]))
            return if (negated) i + 2 else i
        }

        private fun countParts(text: String): Int {
            var count = 0
            var i = 0
            while (i < text.length) {
                count++
                i = partStart(text, partEnd(text, i))
            }
            return count
        }
    }
}
