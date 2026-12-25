/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.convert

import org.xmlpull.v1.XmlPullParser

/** Paragrafın (ya da stilin) metin dışındaki özellikleri; null alan stilden gelir. */
internal class ParagraphFormat(
    /** 0 = "Başlık 1"; 9 = gövde metni. */
    val outline: Int? = null,
    val align: String? = null,
    /** Sol girinti, em. */
    val indent: Double? = null,
    val list: String? = null,
    val listLevel: Int? = null,
) {
    fun over(base: ParagraphFormat) = ParagraphFormat(
        outline ?: base.outline, align ?: base.align, indent ?: base.indent, list ?: base.list, listLevel ?: base.listLevel,
    )
}

/** word/styles.xml: başlık düzeyi, hizalama, kalın/italik gibi miras alınan özellikler. */
internal class DocxStyles(office: OfficeFile, part: String?) {

    private class Raw(val base: String?, val title: Boolean, val paragraph: ParagraphFormat, val text: TextFormat)

    class Style(
        val id: String?,
        /** Belge adı ("Konu Başlığı"); bölüm başlığı değildir. */
        val isTitle: Boolean = false,
        val paragraph: ParagraphFormat = ParagraphFormat(),
        val text: TextFormat = TextFormat(),
    )

    private val raw = HashMap<String, Raw>()
    private val resolved = HashMap<String, Style>()
    private var defaultParagraph: String? = null

    init {
        if (part != null) office.read(part) { xml -> xml.children { if (it == "style") style(xml) } }
    }

    /** Stili belirtilmeyen paragraf "Normal"dir. */
    fun paragraph(id: String?): Style = resolve(id ?: defaultParagraph, 0)

    fun character(id: String): TextFormat = resolve(id, 0).text

    private fun resolve(id: String?, depth: Int): Style {
        val own = raw[id] ?: return Style(id)
        return resolved.getOrPut(id!!) {
            // Kendine dönen miras zinciri bozuk dosyadır; bir yerde kesilir.
            val base = if (own.base == null || depth > 20) Style(null) else resolve(own.base, depth + 1)
            Style(id, own.title, own.paragraph.over(base.paragraph), own.text.over(base.text))
        }
    }

    private fun style(xml: XmlPullParser) {
        val id = xml.attribute("styleId") ?: return
        if (xml.attribute("type") == "paragraph" && xml.attribute("default")?.let(xml::isOn) == true) defaultParagraph = id
        var base: String? = null
        var name = ""
        var paragraph = ParagraphFormat()
        var text = TextFormat()
        xml.children { tag ->
            when (tag) {
                "name" -> name = xml.attribute("val").orEmpty().lowercase()
                "basedOn" -> base = xml.attribute("val")
                "pPr" -> paragraph = readParagraph(xml)
                "rPr" -> text = readText(xml)
            }
        }
        // Yerleşik stil adları her dilde İngilizce yazılır. LibreOffice "Heading 1"in düzeyini ayrıca yazmaz.
        val heading = HEADING.matchEntire(name)?.groupValues?.get(1)?.toInt()?.let { ParagraphFormat(outline = it - 1) }
        raw[id] = Raw(base, name == "title", if (heading == null) paragraph else paragraph.over(heading), text)
    }

    companion object {
        /** @param other bilinmeyen çocuklar (pStyle gibi) */
        fun readParagraph(xml: XmlPullParser, other: (String) -> Unit = {}): ParagraphFormat {
            var outline: Int? = null
            var align: String? = null
            var indent: Double? = null
            var list: String? = null
            var level: Int? = null
            xml.children { tag ->
                when (tag) {
                    "outlineLvl" -> outline = xml.attribute("val")?.toIntOrNull()
                    // İki yana yaslama okuyucunun kendi ayarıdır; dar ekranda belgeninki zorlanmaz.
                    "jc" -> align = when (xml.attribute("val")) {
                        "center" -> "center"
                        "right", "end" -> "right"
                        else -> "left"
                    }
                    "ind" -> (xml.attribute("left") ?: xml.attribute("start"))?.toDoubleOrNull()?.let { indent = it / TWIPS_PER_EM }
                    "numPr" -> xml.children {
                        if (it == "numId") list = xml.attribute("val")
                        if (it == "ilvl") level = xml.attribute("val")?.toIntOrNull()?.coerceIn(0, 8)
                    }
                    else -> other(tag)
                }
            }
            return ParagraphFormat(outline, align, indent, list, level)
        }

        fun readText(xml: XmlPullParser, other: (String) -> Unit = {}): TextFormat {
            var format = TextFormat()
            xml.children { tag ->
                when (tag) {
                    "b" -> format = format.copy(bold = xml.isOn())
                    "i" -> format = format.copy(italic = xml.isOn())
                    "u" -> format = format.copy(underline = xml.isOn())
                    "strike", "dstrike" -> format = format.copy(strike = xml.isOn())
                    "caps" -> format = format.copy(caps = xml.isOn())
                    "vanish" -> format = format.copy(hidden = xml.isOn())
                    "vertAlign" -> format = format.copy(
                        script = when (xml.attribute("val")) {
                            "superscript" -> "sup"
                            "subscript" -> "sub"
                            else -> ""
                        },
                    )
                    else -> other(tag)
                }
            }
            return format
        }

        private val HEADING = Regex("heading ([1-9])")
        private const val TWIPS_PER_EM = 240.0 // 12 punto
    }
}

/** word/numbering.xml: Word madde numaralarını dosyaya yazmaz, okurken sayılır. */
internal class DocxNumbering(office: OfficeFile, part: String?) {

    private class Level(var start: Int = 1, var kind: String = "decimal", var text: String = "", var style: String? = null)
    private class Scheme(val levels: Array<Level> = Array(9) { Level() }, var styleLink: String? = null)
    private class Numbering(val scheme: String?, val starts: Map<Int, Int>)

    private val schemes = HashMap<String, Scheme>()
    private val lists = HashMap<String, Numbering>()
    private val linked = HashMap<String, Scheme>() // liste stili -> asıl düzen
    private val counters = HashMap<String, Array<Int?>>()
    private val started = HashSet<String>()

    init {
        if (part != null) office.read(part) { xml ->
            xml.children { tag ->
                when (tag) {
                    "abstractNum" -> scheme(xml)
                    "num" -> numbering(xml)
                }
            }
        }
    }

    /** Sıradaki paragrafın numarası ya da imi; "numarasız" ise null. */
    fun next(list: String, level: Int?, style: String?): Mark? {
        val numbering = lists[list] ?: return null
        val name = numbering.scheme ?: return null
        val scheme = schemes[name]?.let { it.styleLink?.let(linked::get) ?: it } ?: return null
        // Başlık stillerinde düzey, listenin o stile bağlı düzeyidir.
        val at = level ?: scheme.levels.indexOfFirst { it.style != null && it.style == style }.coerceAtLeast(0)
        val counts = counters.getOrPut(name) { arrayOfNulls(9) }
        if (started.add(list)) numbering.starts.forEach { (i, start) -> counts[i] = start - 1 }
        counts[at] = (counts[at] ?: (scheme.levels[at].start - 1)) + 1
        for (deeper in at + 1..8) counts[deeper] = null
        val own = scheme.levels[at]
        if (own.kind == "none") return null
        if (own.kind == "bullet") return Mark(bullet(own.text), at)
        val text = PLACE.replace(own.text) { m ->
            val i = m.groupValues[1].toInt() - 1
            listNumber(counts[i] ?: scheme.levels[i].start, scheme.levels[i].kind)
        }
        return if (text.isBlank()) null else Mark(text, at)
    }

    class Mark(val text: String, val level: Int)

    private fun scheme(xml: XmlPullParser) {
        val id = xml.attribute("abstractNumId") ?: return
        val scheme = Scheme()
        xml.children { tag ->
            when (tag) {
                "numStyleLink" -> scheme.styleLink = xml.attribute("val")
                "styleLink" -> xml.attribute("val")?.let { link -> linked[link] = scheme }
                "lvl" -> {
                    val level = scheme.levels.getOrNull(xml.attribute("ilvl")?.toIntOrNull() ?: 0) ?: return@children
                    xml.children {
                        when (it) {
                            "start" -> level.start = xml.attribute("val")?.toIntOrNull() ?: 1
                            "numFmt" -> level.kind = xml.attribute("val") ?: "decimal"
                            "lvlText" -> level.text = xml.attribute("val").orEmpty()
                            "pStyle" -> level.style = xml.attribute("val")
                        }
                    }
                }
            }
        }
        schemes[id] = scheme
    }

    private fun numbering(xml: XmlPullParser) {
        val id = xml.attribute("numId") ?: return
        var scheme: String? = null
        val starts = HashMap<Int, Int>()
        xml.children { tag ->
            when (tag) {
                "abstractNumId" -> scheme = xml.attribute("val")
                "lvlOverride" -> {
                    val level = xml.attribute("ilvl")?.toIntOrNull()?.takeIf { it in 0..8 } ?: return@children
                    xml.children { if (it == "startOverride") xml.attribute("val")?.toIntOrNull()?.let { start -> starts[level] = start } }
                }
            }
        }
        lists[id] = Numbering(scheme, starts)
    }

    private companion object {
        val PLACE = Regex("%([1-9])")
    }
}
