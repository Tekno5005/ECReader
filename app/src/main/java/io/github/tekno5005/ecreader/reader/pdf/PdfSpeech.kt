/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader.pdf

import io.github.tekno5005.ecreader.speech.Dialogue
import io.github.tekno5005.ecreader.speech.Sentence
import io.github.tekno5005.ecreader.speech.SpeechSource
import io.github.tekno5005.ecreader.speech.SpeechText
import java.util.Locale

/** Cümlenin sayfa metnindeki yeri. */
class PdfPlace(val range: IntRange, val fraction: Float)

/** PDF'in metin katmanı (Android 15+); her sayfa bir birimdir. */
class PdfSpeech(
    private val doc: PagedDocument,
    override val bookId: Long,
    override val key: String,
    override val title: String,
    private val savePosition: (page: Int, fraction: Float, progress: Float) -> Unit,
) : SpeechSource {
    override val locale: Locale? = null
    override val unitCount: Int = doc.pageCount

    override suspend fun sentences(unit: Int): List<Sentence> {
        val text = doc.pageText(unit)
        var paragraph = 0
        var previousEnd = 0
        return SpeechText.sentences(text, null)
            .map {
                // PDF paragrafı bildirmez: önceki cümle satırın sonunda bittiyse ve tırnak açık değilse yeni paragraf sayılır.
                val newLine = text.substring(previousEnd, it.first).any { c -> c == '\n' || c == '\r' }
                val startsParagraph = previousEnd == 0 || newLine && !Dialogue.endsInQuote(text.substring(paragraph, it.first))
                if (startsParagraph) paragraph = it.first
                previousEnd = it.last + 1
                Sentence(SpeechText.spoken(text.substring(it)), PdfPlace(it, it.first.toFloat() / text.length), startsParagraph)
            }
            .filter { it.text.isNotEmpty() }
    }

    override fun save(unit: Int, sentence: Sentence) = savePosition(unit, 0f, unit.toFloat() / doc.pageCount)
}
