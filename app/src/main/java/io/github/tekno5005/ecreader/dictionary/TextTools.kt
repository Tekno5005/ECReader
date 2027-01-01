/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.dictionary

import java.util.Locale

object TextTools {
    /** Sözlükte aranan ve kelime defterine eklenen en uzun metin. */
    const val MAX_WORD = 64

    /** Seçimin kenarlarındaki noktalama ve boşlukları atar; içteki kesme işaretini korur. */
    fun cleanWord(raw: String): String =
        raw.replace('\u2019', '\'').replace(Regex("\\s+"), " ").trim()
            .trim { !it.isLetterOrDigit() }
            .take(MAX_WORD)

    /** Çevrilecek seçim: satır sonu tirelemesi (PDF) ve görünmeyen heceleme işareti gider, satırlar birleşir. */
    fun cleanPassage(raw: String): String =
        raw.replace("\u00AD", "").replace(Regex("-\\s*\n\\s*"), "").replace(Regex("\\s+"), " ").trim()

    fun normalize(raw: String): String = cleanWord(raw).lowercase(Locale.ENGLISH)

    private const val ENDERS = ".!?…"
    private const val CLOSERS = "\"'”’»)"

    /**
     * [before] + [highlight] + [after] metninden vurgulanan kelimenin geçtiği cümleyi çıkarır.
     * Cümle sınırı bulunamazsa en fazla [maxSide] karakterlik bağlam kullanılır.
     */
    fun sentenceAround(before: String, highlight: String, after: String, maxSide: Int = 220): String {
        var start = 0
        for (i in before.length - 1 downTo 0) {
            val c = before[i]
            if (c == '\n' && i < before.length - 1 && before[i + 1] == '\n') { start = i + 1; break }
            if (c in ENDERS && (i + 1 >= before.length || before[i + 1].isWhitespace() || before[i + 1] in CLOSERS)) {
                var j = i + 1
                while (j < before.length && before[j] in CLOSERS) j++
                start = j
                break
            }
        }
        if (before.length - start > maxSide) start = before.length - maxSide
        var end = after.length
        for (i in after.indices) {
            if (after[i] in ENDERS) {
                var j = i + 1
                while (j < after.length && (after[j] in ENDERS || after[j] in CLOSERS)) j++
                end = j
                break
            }
        }
        if (end > maxSide) end = maxSide
        return (before.substring(start) + highlight + after.substring(0, end))
            .replace(Regex("-\\s*\n\\s*"), "") // satır sonu tirelemesi (PDF)
            .replace(Regex("\\s+"), " ")
            .trim()
    }

    /** Tüm metin ve kelimenin başlangıç konumundan cümle çıkarır. */
    fun sentenceAt(text: String, start: Int, length: Int): String {
        val s = start.coerceIn(0, text.length)
        val e = (s + length).coerceIn(s, text.length)
        return sentenceAround(text.substring(0, s), text.substring(s, e), text.substring(e))
    }
}
