/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.speech


/** Cümlenin tek sesle okunacak parçası. */
class SpeechPart(val text: String, val dialogue: Boolean)

/**
 * Anlatıyı konuşmalardan ayırır: tırnak içi ve konuşma çizgisiyle başlayan paragraf. Kimin konuştuğuna bakmaz.
 *
 * Ayıramadıkları: tek tırnakla yazılan konuşma (‘…’ kesme işaretiyle karışır), çizgili paragrafın içindeki "dedi Ali" gibi
 * sözler ve konuşma gibi noktalanmış alıntılar.
 */
internal object Dialogue {
    private val CLOSING = mapOf('“' to "”“", '„' to "“”", '«' to "»", '»' to "«", '"' to "\"", '「' to "」", '『' to "』")
    private val LEADING_DASH = Regex("^\\s*[-–—―]\\s*[\\p{L}¿¡“\"«]")

    /** Öncesinde bunlardan biri varsa kapanmamış tırnak da konuşmadır. */
    private const val BEFORE_SPEECH = ".!?…:,;–—”\"»"

    /** Konuşma tırnak kapanmadan böyle biter. */
    private const val SPEECH_END = ".,!?…:;-–—"

    /** Türkçede konuşmanın sonuna noktalama konmadan "dedi", "diye sordu" gelebilir; "… diye bir kitap" ise addır. */
    private val SAID = Regex(
        "^\\s*(?:dedi(?:m|k|n|ler|niz)?|demişt?i?(?:ler|m)?|der(?:di|ler|ken|dim)?|deyi(?:p|nce|verdi)|diye(?! bir)(?:rek|n|cek)?|diyor\\p{L}*)(?!\\p{L})",
    )

    /** Bir birimin cümlelerinin parçaları; sırası ve sayısı [sentences] ile aynıdır. */
    fun split(sentences: List<Sentence>): List<List<SpeechPart>> {
        val out = ArrayList<List<SpeechPart>>(sentences.size)
        var from = 0
        while (from < sentences.size) {
            var to = from + 1
            while (to < sentences.size && !sentences[to].startsParagraph) to++
            val texts = sentences.subList(from, to).map { it.text }
            val speech = speechIn(texts.joinToString(" "))
            var start = 0
            for (text in texts) {
                out += parts(text, start, speech)
                start += text.length + 1
            }
            from = to
        }
        return out
    }

    /** [text], paragrafın [start]. harfinden başlar. */
    private fun parts(text: String, start: Int, speech: List<IntRange>): List<SpeechPart> {
        val out = mutableListOf<SpeechPart>()
        var at = 0
        while (at < text.length) {
            val range = speech.firstOrNull { it.last >= start + at }
            val dialogue = range != null && range.first <= start + at
            val end = when {
                range == null -> text.length
                dialogue -> range.last + 1 - start
                else -> range.first - start
            }.coerceAtMost(text.length)
            val part = text.substring(at, end)
            // Yalnızca noktalama kalan parça ayrıca okunmaz.
            if (part.any { it.isLetterOrDigit() }) out += SpeechPart(part.trim(), dialogue)
            at = end
        }
        return out.ifEmpty { listOf(SpeechPart(text, false)) }
    }

    /** Paragraftaki konuşmaların yerleri, tırnaklarıyla. */
    fun speechIn(paragraph: String): List<IntRange> {
        if (LEADING_DASH.containsMatchIn(paragraph)) return listOf(paragraph.indices)
        return quotesIn(paragraph).filter { isSpeech(paragraph, it.open, it.close) }
            .map { it.open..(if (it.close < 0) paragraph.lastIndex else it.close) }
    }

    /** [text]'in sonunda kapanmamış tırnak var mı. */
    fun endsInQuote(text: String): Boolean = quotesIn(text).lastOrNull()?.close == -1

    /** @param close kapanışın yeri; kapanmıyorsa -1 */
    private class Quote(val open: Int, val close: Int)

    private fun quotesIn(paragraph: String): List<Quote> {
        val out = mutableListOf<Quote>()
        var i = 0
        while (i < paragraph.length) {
            val closing = CLOSING[paragraph[i]]
            if (closing == null || !opens(paragraph, i)) {
                i++
                continue
            }
            val close = paragraph.indexOfAny(closing.toCharArray(), i + 1)
            out += Quote(i, close)
            if (close < 0) break
            i = close + 1
        }
        return out
    }

    /** Düz tırnağın açılışı kapanışıyla aynıdır: sözcüğe bitişik duran kapanıştır (ya da inç işareti). */
    private fun opens(text: String, at: Int) = text[at] != '"' || at == 0 || text[at - 1].let { it.isWhitespace() || it in "([–—-:'‘" }

    private fun isSpeech(text: String, open: Int, close: Int): Boolean {
        val before = text.substring(0, open).trimEnd().lastOrNull()
        if (close < 0) return before == null || before in BEFORE_SPEECH
        val after = text.substring(close + 1)
        return when {
            // “Kaşağı”yı, "Kaşağı"nın: ek almış ad
            after.firstOrNull()?.let { it.isLetter() || it in "'’" } == true -> false
            text.substring(open + 1, close).trimEnd(' ', '\'', '’').lastOrNull()?.let { it in SPEECH_END } == true -> true
            SAID.containsMatchIn(after) -> true
            else -> after.isBlank() && (before == null || before == ':')
        }
    }
}
