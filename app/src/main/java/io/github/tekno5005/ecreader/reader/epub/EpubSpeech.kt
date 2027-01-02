/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
@file:OptIn(ExperimentalReadiumApi::class)

package io.github.tekno5005.ecreader.reader.epub

import io.github.tekno5005.ecreader.speech.Sentence
import io.github.tekno5005.ecreader.speech.SpeechSource
import io.github.tekno5005.ecreader.speech.SpeechText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.html.cssSelector
import org.readium.r2.shared.publication.services.content.Content
import org.readium.r2.shared.publication.services.content.TextContentTokenizer
import org.readium.r2.shared.publication.services.content.iterators.HtmlResourceContentIterator
import org.readium.r2.shared.publication.services.positionsByReadingOrder
import org.readium.r2.shared.util.Language
import org.readium.r2.shared.util.mediatype.MediaType
import org.readium.r2.shared.util.tokenizer.TextUnit
import java.util.Locale
import kotlin.math.ceil

/** Okunan cümlenin bölümdeki yeri. [part]: cümlenin, paragrafının neresinde başladığı (0..1). */
class EpubPlace(val locator: Locator, val part: Double)

/** Ekranda görünen ilk metin; [unit] okuma sırasındaki bölüm. */
class VisibleText(val unit: Int, val before: String, val after: String)

/** EPUB'un seslendirilecek metni; her bölüm bir birimdir. */
class EpubSpeech(
    private val publication: Publication,
    override val bookId: Long,
    override val key: String,
    override val title: String,
    private val savePosition: (Locator) -> Unit,
) : SpeechSource {
    private val links = publication.readingOrder
    private val contents = contentsPage(publication.manifest)
    private val indexes = chapterIndexes(links)
    private var positions: List<List<Locator>> = emptyList()

    override val locale: Locale? = publication.metadata.languages.firstOrNull()?.let(Locale::forLanguageTag)
    override val unitCount: Int = links.size

    fun unitOf(locator: Locator?): Int = indexes[locator?.chapterHref] ?: 0

    override suspend fun sentences(unit: Int): List<Sentence> = withContext(Dispatchers.Default) {
        if (positions.isEmpty()) positions = publication.positionsByReadingOrder()
        val link = links.getOrNull(unit)?.takeIf { it != contents } ?: return@withContext emptyList()
        val start = publication.locatorFromLink(link) ?: return@withContext emptyList()
        val resource = publication.get(link) ?: return@withContext emptyList()
        val tokenizer = TextContentTokenizer(locale?.let(::Language), TextUnit.Sentence)

        class Part(val text: String, val locator: Locator, val offset: Int, val part: Double, val first: Boolean)
        val parts = mutableListOf<Part>()
        var offset = 0
        try {
            // HTML olmayan bölümde (ör. tek başına resim) null döner.
            val iterator = HtmlResourceContentIterator.Factory()
                .create(publication.manifest, publication, unit, resource, link.mediaType ?: MediaType.XHTML, start)
                ?: return@withContext emptyList()
            while (true) {
                val element = iterator.nextOrNull() ?: break
                if (element !is Content.TextElement) continue
                val segments = tokenizer.tokenize(element).filterIsInstance<Content.TextElement>().flatMap { it.segments }
                val length = segments.sumOf { it.text.length }.coerceAtLeast(1)
                var inside = 0
                var first = true
                for (segment in segments) {
                    for (range in SpeechText.split(segment.text)) {
                        val text = segment.text.substring(range)
                        val quote = if (text.length == segment.text.trim().length) {
                            segment.locator.text
                        } else {
                            Locator.Text(
                                before = segment.text.substring(0, range.first),
                                highlight = text,
                                after = segment.text.substring(range.last + 1),
                            )
                        }
                        val at = inside + range.first
                        parts += Part(text, segment.locator.copy(text = quote), offset + at, at.toDouble() / length, first)
                        first = false
                    }
                    inside += segment.text.length
                }
                offset += inside
            }
        } finally {
            resource.close()
        }
        parts.map { p ->
            val progression = (p.offset.toDouble() / offset.coerceAtLeast(1)).coerceIn(0.0, 1.0)
            Sentence(SpeechText.spoken(p.text), EpubPlace(p.locator.copyWithLocations(progression = progression), p.part), startsParagraph = p.first)
        }
    }

    /** Okuyucunun kaydettiği konumla aynı biçimde: listedeki en yakın konum ve bölüm içi oran. */
    override fun save(unit: Int, sentence: Sentence) {
        val progression = (sentence.place as EpubPlace).locator.locations.progression ?: return
        val list = positions.getOrNull(unit).orEmpty()
        if (list.isEmpty()) return
        val at = ceil(progression * (list.size - 1)).toInt().coerceIn(list.indices)
        savePosition(list[at].copyWithLocations(progression = progression))
    }

    /** Başlangıç cümlesi; metin eşleşmezse bölümdeki orana göre. */
    fun pick(sentences: List<Sentence>, before: String, after: String, containing: Boolean, progression: Double): Int =
        SpeechText.find(sentences.map { it.text }, before, after, containing)
            ?: sentences.indexOfFirst { ((it.place as EpubPlace).locator.locations.progression ?: 0.0) >= progression }
                .let { if (it < 0) sentences.lastIndex else it }
}

/** Readium görünümünde ekranın ilk metni. */
suspend fun EpubNavigatorFragment.visibleText(unit: Int): VisibleText? {
    val raw = evaluateJavascript(FIRST_TEXT) ?: return null
    val json = runCatching { JSONObject(raw) }.getOrNull() ?: return null
    return VisibleText(unit, json.optString("before"), json.optString("after"))
}

/** Okunan cümle ekranda değilse oraya gider. */
suspend fun EpubNavigatorFragment.follow(place: EpubPlace, scroll: Boolean) {
    val css = place.locator.locations.cssSelector
    // Kaydırmalı görünümde her cümlede en üste sıçramasın; sayfalı görünümde aynı sayfaya gitmek zaten bir şey değiştirmez.
    if (scroll && css != null && currentLocator.value.chapterHref == place.locator.chapterHref) {
        val y = evaluateJavascript(
            "(function(){var e=document.querySelector(${JSONObject.quote(css)});if(!e)return -1;" +
                "var r=e.getBoundingClientRect();return (r.top+r.height*${place.part})/window.innerHeight})()",
        )?.toDoubleOrNull()
        if (y != null && y in 0.02..0.8) return
    }
    go(place.locator, animated = false)
}

/** reader.js'teki firstText ile aynı yöntem: ekranı yukarıdan tarar, ilk görünen harfi bulur. */
private const val FIRST_TEXT = """(function(){
var d=document,w=window.innerWidth,h=window.innerHeight,xs=[0.04,0.12,0.3];
for(var y=4;y<h;y+=8)for(var k=0;k<xs.length;k++){
var c=d.caretRangeFromPoint(w*xs[k],y);
if(!c||c.startContainer.nodeType!==3||!c.startContainer.data.trim())continue;
var n=c.startContainer,o=Math.min(c.startOffset,n.data.length-1),r=d.createRange();
r.setStart(n,o);r.setEnd(n,o+1);var b=r.getBoundingClientRect();
if(b.bottom<=0||b.top>=h||b.right<=0||b.left>=w)continue;
var p=d.createRange(),q=d.createRange();
p.selectNodeContents(d.body);p.setEnd(n,o);q.selectNodeContents(d.body);q.setStart(n,o);
return {before:p.toString().slice(-200),after:q.toString().slice(0,400)};}
return null;})()"""
