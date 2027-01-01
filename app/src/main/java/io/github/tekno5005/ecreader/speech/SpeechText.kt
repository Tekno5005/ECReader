/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.speech

import io.github.tekno5005.ecreader.language.AppLanguage
import java.text.BreakIterator
import java.util.Locale

/** Metni okunacak parçalara böler ve ekranda görünen yeri bu parçalarda bulur. */
internal object SpeechText {
    /** Noktalamasız metinde tek parça çok uzamasın; ses motorlarının da üst sınırı var. */
    private const val MAX = 600

    /** Ekranın ilk karakteri birkaç harf kaymış ölçülebilir; o cümle yine de baştan sayılır. */
    private const val SLACK = 12
    private val LINE_HYPHEN = Regex("[-\u00AD\u0002\uFFFE][ \\t]*[\\r\\n]+[ \\t]*")
    private val SPACES = Regex("\\s+")

    /** [text] içindeki cümlelerin yerleri; okunacak harf içermeyenler atlanır. */
    fun sentences(text: String, locale: Locale?): List<IntRange> {
        // Satır sonu cümle sonu sayılmasın; uzunluk değişmez ki yerler özgün metinle aynı kalsın.
        val flat = text.replace('\r', ' ').replace('\n', ' ')
        val breaks = BreakIterator.getSentenceInstance(locale ?: AppLanguage.device)
        breaks.setText(flat)
        val out = mutableListOf<IntRange>()
        var start = breaks.first()
        while (true) {
            val end = breaks.next()
            if (end == BreakIterator.DONE) break
            addTrimmed(flat, start, end, out)
            start = end
        }
        return out
    }

    /** Uzun bir cümleyi boşluklardan böler. */
    fun split(text: String): List<IntRange> = mutableListOf<IntRange>().also { addTrimmed(text, 0, text.length, it) }

    private fun addTrimmed(text: String, from: Int, to: Int, out: MutableList<IntRange>) {
        var s = from
        var e = to
        while (s < e && text[s].isWhitespace()) s++
        while (e > s && text[e - 1].isWhitespace()) e--
        while (e - s > MAX) {
            val space = text.lastIndexOf(' ', s + MAX).takeIf { it > s + MAX / 2 } ?: (s + MAX)
            addPart(text, s, space, out)
            s = space
            while (s < e && text[s].isWhitespace()) s++
        }
        addPart(text, s, e, out)
    }

    private fun addPart(text: String, s: Int, e: Int, out: MutableList<IntRange>) {
        if ((s until e).any { text[it].isLetterOrDigit() }) out += s until e
    }

    /** Seslendirilecek hâli: satır sonu tirelemesi birleştirilir. */
    fun spoken(raw: String): String = raw.replace(LINE_HYPHEN, "").replace(SPACES, " ").trim()

    /**
     * [before] ile [after] arasındaki yerin cümlesi. [containing] ise o yeri içeren cümle, değilse
     * orada ya da sonrasında başlayan ilk cümle (yoksa sentences.size). Yer bulunamazsa null.
     */
    fun find(sentences: List<String>, before: String, after: String, containing: Boolean): Int? {
        val starts = IntArray(sentences.size)
        val all = StringBuilder()
        sentences.forEachIndexed { i, s ->
            starts[i] = all.length
            appendBare(all, s)
        }
        val next = bare(after)
        val previous = bare(before)
        // Araya okunmayan bir şey (ör. "* * *") girmişse kısa alıntı daha kolay bulunur.
        for (length in intArrayOf(80, 25, 10)) {
            val needle = next.take(length)
            if (needle.isEmpty()) return null
            var best = -1
            var bestScore = -1
            var at = all.indexOf(needle)
            while (at >= 0) {
                var same = 0
                while (same < previous.length && at - same > 0 && all[at - same - 1] == previous[previous.length - 1 - same]) same++
                if (same > bestScore) {
                    bestScore = same
                    best = at
                }
                at = all.indexOf(needle, at + 1)
            }
            if (best < 0) continue
            return if (containing) {
                starts.indexOfLast { it <= best }
            } else {
                starts.indexOfFirst { it >= best - SLACK }.let { if (it < 0) sentences.size else it }
            }
        }
        return null
    }

    private fun bare(text: String) = StringBuilder(text.length).also { appendBare(it, text) }.toString()

    private fun appendBare(out: StringBuilder, text: String) {
        for (c in text) if (!c.isWhitespace()) out.append(c)
    }
}
