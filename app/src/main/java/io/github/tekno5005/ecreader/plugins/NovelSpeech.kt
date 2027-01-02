/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugins

import io.github.tekno5005.ecreader.plugin.api.NovelDetails
import io.github.tekno5005.ecreader.speech.Sentence
import io.github.tekno5005.ecreader.speech.SpeechSource
import io.github.tekno5005.ecreader.speech.SpeechText
import java.util.Locale

class ChapterPlace(val paragraph: Int, val range: IntRange, val part: Float)

/** Web romanın seslendirilecek metni; sonraki bölüm sırası gelince eklentiden istenir. */
class NovelSpeech(
    private val repo: PluginRepository,
    private val pkg: String,
    private val novel: NovelDetails,
    override val key: String,
) : SpeechSource {
    override val title: String = novel.title
    override val bookId: Long? = null
    override val locale: Locale? = null
    override val unitCount: Int = novel.chapters.size

    override suspend fun sentences(unit: Int): List<Sentence> =
        repo.chapter(pkg, novel.url, novel.chapters[unit]).paragraphs.flatMapIndexed { i, paragraph ->
            SpeechText.sentences(paragraph, null).mapIndexed { n, it ->
                Sentence(SpeechText.spoken(paragraph.substring(it)), ChapterPlace(i, it, it.first.toFloat() / paragraph.length), startsParagraph = n == 0)
            }
        }
}
