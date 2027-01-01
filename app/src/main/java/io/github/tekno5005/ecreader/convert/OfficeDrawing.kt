/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.convert

import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import org.xmlpull.v1.XmlPullParser
import java.util.Locale

/** Üç belge türünde ortak çizim dili (DrawingML): resimler, metin kutuları, SmartArt. */
internal class OfficeDrawing(private val office: OfficeFile) {
    private val names = HashMap<String, String?>()
    private val found = mutableListOf<DraftImage>()
    val images: List<DraftImage> get() = found

    /** Tek resimlik şekil (pic, sp, wsp); içinde resim yoksa boş. */
    fun picture(xml: XmlPullParser, relations: Map<String, OfficeFile.Relation>): String {
        var id: String? = null
        var width: Int? = null
        fun visit(tag: String) {
            when (tag) {
                "blip" -> id = id ?: xml.relation("embed") ?: xml.relation("link")
                "ext" -> xml.attribute("cx")?.toLongOrNull()?.let { width = (it / EMU_PER_PIXEL).toInt() }
                else -> xml.children(::visit)
            }
        }
        xml.children(::visit)
        return id?.let { image(relations[it], width) }.orEmpty()
    }

    /** @param width özgün belgedeki genişlik (CSS pikseli); resim ekrana sığmıyorsa küçülür */
    fun image(relation: OfficeFile.Relation?, width: Int?): String {
        val name = relation?.takeIf { !it.external }?.let { name(it.target) } ?: return missing(string(R.string.book_picture))
        val size = width?.takeIf { it > 0 }?.let { " style=\"width:${it}px\"" }.orEmpty()
        return "<img src=\"$name\" alt=\"\"$size/>"
    }

    /** Aynı resim kitaba bir kez girer. WebView'un göstermediği türde (WMF, EMF, TIFF) null. */
    private fun name(part: String): String? = names.getOrPut(part) {
        val type = imageType(office.head(part, 12)) ?: return@getOrPut null
        "img${found.size + 1}".also { found += DraftImage(it, type) { office.bytes(part) } }
    }

    /** SmartArt'ın yalnızca yazıları, madde madde. [xml] relIds etiketinde. */
    fun smartArt(xml: XmlPullParser, relations: Map<String, OfficeFile.Relation>): String {
        val part = xml.relation("dm")?.let { relations[it]?.target } ?: return "<p>${missing(string(R.string.book_diagram))}</p>"
        val links = office.relations(part)
        val html = StringBuilder()
        office.read(part) { data ->
            fun visit(tag: String) {
                if (tag == "t") html.append(textBody(data, links) { true }) else data.children(::visit)
            }
            data.children(::visit)
        }
        return html.toString()
    }

    /**
     * Şekil içindeki yazı (txBody).
     *
     * @param bulleted düzeyi verilen paragrafın kendisi bir şey söylemiyorsa madde imi var mı
     */
    fun textBody(xml: XmlPullParser, relations: Map<String, OfficeFile.Relation>, bulleted: (Int) -> Boolean): String {
        val html = StringBuilder()
        val counters = IntArray(10)
        xml.children { if (it == "p") html.append(paragraph(xml, relations, counters, bulleted)) }
        return html.toString()
    }

    private fun paragraph(
        xml: XmlPullParser,
        relations: Map<String, OfficeFile.Relation>,
        counters: IntArray,
        bulleted: (Int) -> Boolean,
    ): String {
        val line = Line()
        var level = 0
        var align: String? = null
        var mark: String? = null
        var numbered = false
        var plain = false
        xml.children { tag ->
            when (tag) {
                "pPr" -> {
                    level = (xml.attribute("lvl")?.toIntOrNull() ?: 0).coerceIn(0, 8)
                    align = when (xml.attribute("algn")) {
                        "ctr" -> "center"
                        "r" -> "right"
                        else -> null
                    }
                    xml.children {
                        when (it) {
                            "buNone" -> plain = true
                            "buChar" -> mark = bullet(xml.attribute("char").orEmpty())
                            "buAutoNum" -> {
                                val start = xml.attribute("startAt")?.toIntOrNull() ?: 1
                                counters[level] = if (counters[level] == 0) start else counters[level] + 1
                                numbered = true
                                mark = autoNumber(counters[level], xml.attribute("type").orEmpty())
                            }
                        }
                    }
                }
                "r", "fld" -> run(xml, line, relations)
                "br" -> line.lineBreak()
                else -> math(xml, tag, line)
            }
        }
        if (!line.filled) return ""
        if (!numbered) counters[level] = 0
        counters.fill(0, level + 1)
        if (mark == null && !plain && bulleted(level)) mark = "•"
        return block("p", line.html(), mark, if (mark == null) level * 1.5 else (level + 1) * 1.5, align)
    }

    private fun run(xml: XmlPullParser, line: Line, relations: Map<String, OfficeFile.Relation>) {
        var format = TextFormat()
        var link: String? = null
        xml.children { tag ->
            when (tag) {
                "rPr" -> {
                    val baseline = xml.attribute("baseline")?.toIntOrNull() ?: 0
                    format = TextFormat(
                        bold = xml.attribute("b")?.let(xml::isOn),
                        italic = xml.attribute("i")?.let(xml::isOn),
                        underline = xml.attribute("u")?.let(xml::isOn),
                        strike = xml.attribute("strike")?.let(xml::isOn),
                        caps = xml.attribute("cap") == "all",
                        script = if (baseline > 0) "sup" else if (baseline < 0) "sub" else null,
                    )
                    xml.children { if (it == "hlinkClick") link = relations[xml.relation("id")].webAddress() }
                }
                "t" -> {
                    val text = xml.text()
                    line.link(link) { line.text(text, format) }
                }
            }
        }
    }

    companion object {
        private const val EMU_PER_PIXEL = 9525

        /** Metnin arasındaki formül; [tag] formül değilse bir şey yapmaz. */
        fun math(xml: XmlPullParser, tag: String, line: Line) {
            when (tag) {
                "m" -> xml.children { math(xml, it, line) } // PowerPoint formülü bununla sarar
                "oMath" -> line.raw(OfficeMath.html(xml))
                "oMathPara" -> xml.children { if (it == "oMath") line.raw("<span class=\"mb\">${OfficeMath.html(xml)}</span>") }
            }
        }

        /** Paragraf ya da başlık. [mark] madde imi ya da numarası; [indent] em. */
        fun block(tag: String, html: String, mark: String?, indent: Double, align: String?, id: String? = null): String = buildString {
            append('<').append(tag)
            id?.let { append(" id=\"").append(it).append('"') }
            val classes = listOfNotNull("doc".takeIf { tag != "p" }, "li".takeIf { mark != null && tag == "p" })
            if (classes.isNotEmpty()) append(" class=\"").append(classes.joinToString(" ")).append('"')
            val style = listOfNotNull(
                align?.takeIf { it != "left" }?.let { "text-align:$it" },
                indent.takeIf { it > 0 && tag == "p" }?.let { "margin-left:${it.coerceAtMost(MAX_INDENT)}em" },
            )
            if (style.isNotEmpty()) append(" style=\"").append(style.joinToString(";")).append('"')
            append('>')
            if (mark != null) append(if (tag == "p") "<span class=\"no\">${escapeXml(mark)}</span>" else "${escapeXml(mark)} ")
            append(html).append("</").append(tag).append(">\n")
        }

        private const val MAX_INDENT = 6.0

        /** Sayfaya sığdırılan tablo; çok sütunluda yazı küçülür, yoksa sözcükler harf harf bölünürdü. */
        fun tableStart(columns: Int): String {
            val size = (0.85 * READABLE_COLUMNS / columns.coerceAtLeast(READABLE_COLUMNS)).coerceAtLeast(0.5)
            return "<table class=\"tb\" style=\"font-size:${"%.2f".format(Locale.ROOT, size)}em\">"
        }

        private const val READABLE_COLUMNS = 5

        private fun autoNumber(value: Int, type: String): String {
            val number = listNumber(value, type)
            return when {
                type.endsWith("ParenBoth") -> "($number)"
                type.endsWith("ParenR") -> "$number)"
                type.endsWith("Plain") -> number
                else -> "$number."
            }
        }

        fun imageType(head: ByteArray): String? {
            fun at(i: Int, text: String) = head.size >= i + text.length && text.indices.all { head[i + it] == text[it].code.toByte() }
            return when {
                at(1, "PNG") -> "image/png"
                at(0, "GIF8") -> "image/gif"
                at(0, "BM") -> "image/bmp"
                at(0, "RIFF") && at(8, "WEBP") -> "image/webp"
                head.size > 2 && head[0] == 0xFF.toByte() && head[1] == 0xD8.toByte() -> "image/jpeg"
                else -> null
            }
        }
    }
}
