/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.convert

import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import org.xmlpull.v1.XmlPullParser

/**
 * PowerPoint sunusu -> [DraftBook]. Her slayt bir bölümdür: başlığı, yazıları, resimleri ve tabloları
 * sırayla akar. Slaytın yerleşimi, arka planı ve canlandırmaları taşınmaz.
 */
internal class PptxParser(private val office: OfficeFile, private val title: String) {

    /** Slayttaki yer tutucu; düzendeki (layout) karşılığı aynı numaralı olandır. */
    private class Place(val type: String, val index: String)

    private inner class Slide(val relations: Map<String, OfficeFile.Relation>) {
        val body = StringBuilder()
        var title: String? = null

        /** Yer tutucu numarası → düzenin madde imini kapattığı düzeyler. */
        val plainLevels: Map<String, Set<Int>> =
            relations.values.firstOrNull { it.type == "slideLayout" }?.let { plainLevels(it.target) }.orEmpty()
    }

    private val drawing = OfficeDrawing(office)
    private val layouts = HashMap<String, Map<String, Set<Int>>>()

    fun parse(): DraftBook {
        val relations = office.relations(office.main)
        val slides = mutableListOf<String>()
        office.read(office.main) { xml ->
            if (xml.name != "presentation") throw ConvertException(string(R.string.not_powerpoint))
            xml.children { tag ->
                if (tag == "sldIdLst") xml.children { relations[xml.relation("id")]?.let { slides += it.target } }
            }
        }
        val chapters = slides.mapIndexedNotNull { i, part -> chapter(part, i + 1) }
        if (chapters.isEmpty()) throw ConvertException(string(R.string.presentation_empty))
        val sample = chapters.joinToString(" ") { TAG.replace(it.body, "") }
        return DraftBook(title, null, TxtParser.guessLanguage(sample), chapters, drawing.images, css = OFFICE_CSS)
    }

    /** Gizlenmiş slaytta null. */
    private fun chapter(part: String, number: Int): DraftChapter? {
        val slide = Slide(office.relations(part))
        val hidden = office.read(part) { xml ->
            val show = xml.attribute("show")
            xml.children { tag ->
                if (tag == "cSld") xml.children { if (it == "spTree") shapes(xml, slide) }
            }
            show == "0" || show == "false"
        }
        if (hidden) return null
        val name = slide.title ?: string(R.string.book_slide, number)
        val chapter = DraftChapter(title = if (slide.title == null) name else "$number. $name")
        chapter.body.append("<h2 class=\"doc\">").append(escapeXml(name)).append("</h2>\n").append(slide.body)
        return chapter
    }

    private fun shapes(xml: XmlPullParser, slide: Slide) = xml.children { shape(xml, it, slide) }

    private fun shape(xml: XmlPullParser, tag: String, slide: Slide) {
        when (tag) {
            "sp" -> text(xml, slide)
            "pic" -> image(xml, slide)
            "graphicFrame" -> xml.children { if (it == "graphic") graphic(xml, slide) }
            // Fallback, aynı şeklin eski PowerPoint için kopyasıdır.
            "grpSp", "AlternateContent", "Choice" -> shapes(xml, slide)
        }
    }

    private fun image(xml: XmlPullParser, slide: Slide) {
        val html = drawing.picture(xml, slide.relations)
        if (html.isNotEmpty()) slide.body.append("<div class=\"img\">").append(html).append("</div>\n")
    }

    private fun graphic(xml: XmlPullParser, slide: Slide) {
        xml.children { tag ->
            when (tag) {
                "graphicData", "AlternateContent", "Choice" -> graphic(xml, slide)
                "tbl" -> table(xml, slide)
                "relIds" -> slide.body.append(drawing.smartArt(xml, slide.relations))
                "chart" -> slide.body.append("<p>").append(missing(string(R.string.book_chart))).append("</p>\n")
                "oleObj" -> slide.body.append("<p>").append(missing(string(R.string.book_embedded_object))).append("</p>\n")
            }
        }
    }

    private fun text(xml: XmlPullParser, slide: Slide) {
        var place: Place? = null
        xml.children { tag ->
            when (tag) {
                "nvSpPr" -> place = place(xml)
                "spPr" -> image(xml, slide) // resimle doldurulmuş şekil
                "txBody" -> when (place?.type) {
                    "dt", "ftr", "sldNum", "hdr" -> Unit
                    "title", "ctrTitle" -> plainText(xml).takeIf { it.isNotEmpty() }?.let { slide.title = it }
                    else -> slide.body.append(drawing.textBody(xml, slide.relations) { level -> isBulleted(place, level, slide) })
                }
            }
        }
    }

    /** Satır ve paragraf araları boşluk olur. */
    private fun plainText(xml: XmlPullParser): String {
        val text = StringBuilder()
        fun visit(tag: String) {
            if (tag == "t") text.append(xml.text()) else xml.children(::visit)
            if (tag == "p" || tag == "br") text.append(' ')
        }
        xml.children(::visit)
        return text.trim().replace(SPACES, " ")
    }

    // İçerik yer tutucusunun maddeleri imlidir (asıl slayttan gelir); düz metin kutusununkiler değil.
    private fun isBulleted(place: Place?, level: Int, slide: Slide): Boolean =
        place != null && place.type in setOf("obj", "body") && level !in slide.plainLevels[place.index].orEmpty()

    private fun plainLevels(layout: String): Map<String, Set<Int>> = layouts.getOrPut(layout) {
        val found = HashMap<String, Set<Int>>()
        office.read(layout) { xml ->
            fun visit(tag: String) {
                if (tag != "sp") return xml.children(::visit)
                var place: Place? = null
                val levels = HashSet<Int>()
                xml.children { part ->
                    if (part == "nvSpPr") place = place(xml)
                    if (part == "txBody") xml.children { if (it == "lstStyle") levels += plainListLevels(xml) }
                }
                place?.let { found[it.index] = levels }
            }
            xml.children(::visit)
        }
        found
    }

    private fun plainListLevels(xml: XmlPullParser): Set<Int> {
        val levels = HashSet<Int>()
        xml.children { tag ->
            val level = LEVEL.matchEntire(tag)?.groupValues?.get(1)?.toInt()
            xml.children { if (it == "buNone" && level != null) levels += level - 1 }
        }
        return levels
    }

    /** nvSpPr içindeki yer tutucu; düz şekilde null. */
    private fun place(xml: XmlPullParser): Place? {
        var place: Place? = null
        xml.children { tag ->
            if (tag == "nvPr") xml.children {
                if (it == "ph") place = Place(xml.attribute("type") ?: "obj", xml.attribute("idx") ?: "0")
            }
        }
        return place
    }

    private fun table(xml: XmlPullParser, slide: Slide) {
        xml.children { tag ->
            if (tag == "tblGrid") {
                var columns = 0
                xml.children { columns++ }
                slide.body.append(OfficeDrawing.tableStart(columns))
            }
            if (tag == "tr") {
                slide.body.append("<tr>")
                xml.children { if (it == "tc") cell(xml, slide) }
                slide.body.append("</tr>")
            }
        }
        slide.body.append("</table>\n")
    }

    private fun cell(xml: XmlPullParser, slide: Slide) {
        // Birleşmiş hücrenin devamı; yeri ilk hücrenin colspan/rowspan'ındadır.
        if (listOf("hMerge", "vMerge").any { name -> xml.attribute(name)?.let(xml::isOn) == true }) return
        slide.body.append("<td")
        for ((name, html) in listOf("gridSpan" to "colspan", "rowSpan" to "rowspan")) {
            val span = xml.attribute(name)?.toIntOrNull() ?: 1
            if (span > 1) slide.body.append(" $html=\"$span\"")
        }
        slide.body.append('>')
        xml.children { if (it == "txBody") slide.body.append(drawing.textBody(xml, slide.relations) { false }) }
        slide.body.append("</td>")
    }

    private companion object {
        val TAG = Regex("<[^>]*>")
        val SPACES = Regex("\\s+")
        val LEVEL = Regex("lvl([1-9])pPr")
    }
}
