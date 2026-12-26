/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader.pdf

import android.graphics.Point
import android.graphics.RectF
import android.graphics.pdf.PdfRenderer
import android.graphics.pdf.models.selection.SelectionBoundary
import android.os.Build
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.annotation.RequiresApi
import io.github.tekno5005.ecreader.dictionary.TextTools
import io.github.tekno5005.ecreader.vocabulary.SavedWords
import kotlin.math.abs
import kotlin.math.roundToInt

/** @param range sayfa metnindeki yeri; bulunamadıysa null */
data class PdfWord(val word: String, val sentence: String, val range: IntRange?)

/**
 * Sayfa metninin seçilen parçası.
 *
 * @param at metnin neresinde başladığı, 0..1
 * @param boxes sayfadaki kutuları (0..1)
 */
class PdfPassage(val page: Int, val range: IntRange, val text: String, val sentence: String, val at: Float, val boxes: List<RectF>)

/** PdfRenderer metin seçimi (API 35, Android 15); önce [supported] sorulur. */
internal object PdfText {

    @get:ChecksSdkIntAtLeast(api = Build.VERSION_CODES.VANILLA_ICE_CREAM)
    val supported: Boolean get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    fun pageText(page: PdfRenderer.Page): String = page.textContents.joinToString("") { it.text }

    /** Sayfa metnindeki [range]'in kutuları; sayfa boyutuna oranlı (0..1). */
    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    fun bounds(page: PdfRenderer.Page, range: IntRange): List<RectF> {
        val w = page.width.toFloat()
        val h = page.height.toFloat()
        return page.selectContent(SelectionBoundary(range.first), SelectionBoundary(range.last + 1))
            ?.selectedTextContents.orEmpty()
            .flatMap { it.bounds }
            .map { RectF(it.left / w, it.top / h, it.right / w, it.bottom / h) }
    }

    /** [words]'ün sayfada geçtiği yerlerin kutuları (0..1). */
    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    fun savedWordBounds(page: PdfRenderer.Page, words: SavedWords): List<RectF> =
        words.find(pageText(page)).flatMap { bounds(page, it) }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    fun wordAt(page: PdfRenderer.Page, fx: Float, fy: Float): PdfWord? {
        val point = Point((fx * page.width).roundToInt(), (fy * page.height).roundToInt())
        // Başlangıç ve bitiş aynı nokta: dokunulan kelime seçilir.
        val selection = page.selectContent(SelectionBoundary(point), SelectionBoundary(point))
        val selected = selection?.selectedTextContents.orEmpty().joinToString("") { it.text }
        val pageText = pageText(page)
        val start = selection?.start?.index ?: -1

        // Metindeki hâli; [cleanWord] kesme işaretini düzleştirir, sayfada öyle aranamaz.
        val written = selected.trim { !it.isLetterOrDigit() }
        var word = TextTools.cleanWord(selected)
        var wordStart = if (word.isNotEmpty()) occurrenceAt(page, pageText, written, point) else -1
        var wordEnd = wordStart + written.length
        if (word.isEmpty() && start in pageText.indices) {
            // Seçim boş geldiyse kelimeyi metin konumundan genişlet.
            var s = start
            var e = start
            while (s > 0 && isWordChar(pageText[s - 1])) s--
            while (e < pageText.length && isWordChar(pageText[e])) e++
            word = TextTools.cleanWord(pageText.substring(s, e))
            wordStart = s
            wordEnd = e
        }
        if (word.isEmpty()) return null
        if (wordStart < 0) return PdfWord(word, sentence = "", range = null)
        return PdfWord(word, TextTools.sentenceAt(pageText, wordStart, wordEnd - wordStart), wordStart until wordEnd)
    }

    /**
     * Sayfada birkaç kez geçen [written]'ın [point]'teki yeri; metinde yoksa -1. Android noktadan yapılan seçimin metindeki
     * yerini bildirmez; sayfanın başından noktaya kadarki metnin uzunluğu söyler.
     */
    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun occurrenceAt(page: PdfRenderer.Page, pageText: String, written: String, point: Point): Int {
        val before = lengthUntil(page, point)
        return occurrences(pageText, written).minByOrNull { abs(before - (it + written.length / 2)) } ?: -1
    }

    /** Nokta kelimelerin arasındaki boşluktayken ondan önceki kelime; yoksa null. */
    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    fun wordBefore(page: PdfRenderer.Page, fx: Float, fy: Float): IntRange? {
        val text = pageText(page)
        var end = lengthUntil(page, Point((fx * page.width).roundToInt(), (fy * page.height).roundToInt())).coerceAtMost(text.length)
        while (end > 0 && !isWordChar(text[end - 1])) end--
        while (end < text.length && isWordChar(text[end])) end++
        var start = end
        while (start > 0 && isWordChar(text[start - 1])) start--
        return if (start < end) start until end else null
    }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private fun lengthUntil(page: PdfRenderer.Page, point: Point): Int =
        page.selectContent(SelectionBoundary(0), SelectionBoundary(point))?.selectedTextContents.orEmpty().sumOf { it.text.length }

    private fun occurrences(text: String, part: String): Sequence<Int> =
        generateSequence(text.indexOf(part)) { text.indexOf(part, it + 1) }.takeWhile { it >= 0 }

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    fun passage(page: PdfRenderer.Page, range: IntRange): PdfPassage {
        val text = pageText(page)
        return PdfPassage(
            page.index, range, text.substring(range), TextTools.sentenceAt(text, range.first, range.last + 1 - range.first),
            at = range.first.toFloat() / text.length, boxes = bounds(page, range),
        )
    }

    /** Alıntıların sayfadaki kutuları, sırasıyla; birkaç kez geçenin, metnin verilen oranına en yakın olanı. */
    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    fun quoteBounds(page: PdfRenderer.Page, quotes: List<Pair<String, Float>>): List<List<RectF>> {
        val text = pageText(page)
        return quotes.map { (quote, at) ->
            occurrences(text, quote).minByOrNull { abs(it - at * text.length) }
                ?.let { bounds(page, it until it + quote.length) }.orEmpty()
        }
    }

    private fun isWordChar(c: Char) = c.isLetterOrDigit() || c == '\'' || c == '\u2019' || c == '-'
}
