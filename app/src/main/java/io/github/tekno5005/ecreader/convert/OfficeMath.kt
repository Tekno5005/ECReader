/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.convert

import org.xmlpull.v1.XmlPullParser

/**
 * Word formülleri (OMML) -> HTML. MathML kullanılmaz: eski WebView'da kesir ve üsler sessizce düz
 * metne dönerdi. Kesir çizgisi, kök ve tablo düz CSS ile çizilir.
 */
internal object OfficeMath {

    /** [xml] oMath etiketinde. */
    fun html(xml: XmlPullParser): String = buildString { xml.children { append(node(xml, it)) } }

    private fun node(xml: XmlPullParser, tag: String): String = when (tag) {
        "r" -> run(xml)
        "f" -> fraction(xml)
        "sSup", "sSub", "sSubSup", "sPre" -> scripts(xml, before = tag == "sPre")
        "rad" -> radical(xml)
        "nary" -> nary(xml)
        "d" -> delimiters(xml)
        "func" -> parts(xml).let { it["fName"].orEmpty() + "\u2009" + it["e"].orEmpty() }
        "limLow", "limUpp" -> parts(xml).let { "<span class=\"ml\"><span>${it["e"].orEmpty()}</span><span>${it["lim"].orEmpty()}</span></span>" }
        "acc" -> accent(xml)
        "bar" -> parts(xml).let { "<span style=\"text-decoration:${if (it["pos"] == "bot") "underline" else "overline"}\">${it["e"].orEmpty()}</span>" }
        "m" -> table(xml, rows = "mr")
        "eqArr" -> table(xml, rows = "e")
        "t" -> escapeXml(xml.text())
        // Özellik etiketleri (rPr, ctrlPr, fPr...) metin taşımaz.
        else -> if (tag.endsWith("Pr")) "" else html(xml)
    }

    /** Parçaların HTML'i; özellikler (…Pr) düz değer olarak: chr, pos, type, begChr... */
    private fun parts(xml: XmlPullParser): Map<String, String> {
        val found = HashMap<String, String>()
        xml.children { tag ->
            if (tag.endsWith("Pr")) {
                xml.children { found[it] = xml.attribute("val") ?: "1" }
            } else {
                found[tag] = html(xml)
            }
        }
        return found
    }

    // Harfler italiktir; "düz" işaretlenen (sin, birimler) değildir.
    private fun run(xml: XmlPullParser): String {
        var upright = false
        val text = StringBuilder()
        xml.children { tag ->
            when (tag) {
                "rPr" -> xml.children { if (it == "nor" || (it == "sty" && xml.attribute("val") in listOf("p", "b"))) upright = true }
                "t" -> text.append(xml.text())
            }
        }
        val html = escapeXml(text)
        return if (upright || text.none { it.isLetter() }) html else "<i>$html</i>"
    }

    // Aradaki "/" görünmez; seçilen ve sesli okunan metinde "1/2" olur.
    private fun fraction(xml: XmlPullParser): String = parts(xml).let {
        val top = it["num"].orEmpty()
        val bottom = it["den"].orEmpty()
        if (it["type"] == "lin") "$top/$bottom" else "<span class=\"mf\"><span>$top</span><i class=\"sl\">/</i><span>$bottom</span></span>"
    }

    private fun scripts(xml: XmlPullParser, before: Boolean): String = parts(xml).let {
        val marks = it["sub"]?.let { sub -> "<sub>$sub</sub>" }.orEmpty() + it["sup"]?.let { sup -> "<sup>$sup</sup>" }.orEmpty()
        if (before) marks + it["e"].orEmpty() else it["e"].orEmpty() + marks
    }

    private fun radical(xml: XmlPullParser): String = parts(xml).let {
        val degree = it["deg"].orEmpty()
        (if (degree.isEmpty()) "" else "<sup>$degree</sup>") + "√<span class=\"mr\">${it["e"].orEmpty()}</span>"
    }

    private fun nary(xml: XmlPullParser): String = parts(xml).let {
        fun mark(tag: String) = it[tag]?.takeIf(String::isNotEmpty)?.let { html -> "<$tag>$html</$tag>" }.orEmpty()
        escapeXml(it["chr"] ?: "∫") + mark("sub") + mark("sup") + it["e"].orEmpty()
    }

    private fun delimiters(xml: XmlPullParser): String {
        var open = "("
        var close = ")"
        var separator = "|"
        val items = mutableListOf<String>()
        xml.children { tag ->
            when (tag) {
                "dPr" -> xml.children {
                    when (it) {
                        "begChr" -> open = xml.attribute("val").orEmpty()
                        "endChr" -> close = xml.attribute("val").orEmpty()
                        "sepChr" -> separator = xml.attribute("val").orEmpty()
                    }
                }
                "e" -> items += html(xml)
            }
        }
        val inside = items.joinToString(escapeXml(separator))
        // Tabloyu ya da denklem sistemini saran ayraç satır sayısı kadar büyür.
        val rows = Regex("<tr>").findAll(inside).count()
        fun sign(c: String) = if (rows > 1 && c.isNotEmpty()) "<span class=\"mg\" style=\"font-size:${rows * 1.2}em\">${escapeXml(c)}</span>" else escapeXml(c)
        return sign(open) + inside + sign(close)
    }

    private fun accent(xml: XmlPullParser): String = parts(xml).let { it["e"].orEmpty() + escapeXml(it["chr"] ?: "\u0302") }

    private fun table(xml: XmlPullParser, rows: String): String = buildString {
        append("<table class=\"mt\">")
        xml.children { tag ->
            if (tag != rows) return@children
            append("<tr>")
            if (rows == "e") {
                append("<td>").append(html(xml)).append("</td>")
            } else {
                xml.children { if (it == "e") append("<td>").append(html(xml)).append("</td>") }
            }
            append("</tr>")
        }
        append("</table>")
    }
}
