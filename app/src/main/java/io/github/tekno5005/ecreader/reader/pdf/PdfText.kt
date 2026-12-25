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
import kotlin.math.roundToInt

data class PdfWord(val word: String, val sentence: String)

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

        var word = TextTools.cleanWord(selected)
        var wordStart = if (word.isNotEmpty()) pageText.indexOf(word, startIndex = start.coerceAtLeast(0)) else -1
        if (word.isEmpty() && start in pageText.indices) {
            // Seçim boş geldiyse kelimeyi metin konumundan genişlet.
            var s = start
            var e = start
            while (s > 0 && isWordChar(pageText[s - 1])) s--
            while (e < pageText.length && isWordChar(pageText[e])) e++
            word = TextTools.cleanWord(pageText.substring(s, e))
            wordStart = s
        }
        if (word.isEmpty()) return null
        if (wordStart < 0) wordStart = pageText.indexOf(word)
        val sentence = if (wordStart >= 0) TextTools.sentenceAt(pageText, wordStart, word.length) else ""
        return PdfWord(word, sentence)
    }

    private fun isWordChar(c: Char) = c.isLetterOrDigit() || c == '\'' || c == '\u2019' || c == '-'
}
