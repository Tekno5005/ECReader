/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.convert

import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import org.xmlpull.v1.XmlPullParser

/** Yazının biçimi; null alan, bir üstteki stilden gelir. Renk ve boyut okuyucunun ayarına bırakılır. */
internal data class TextFormat(
    val bold: Boolean? = null,
    val italic: Boolean? = null,
    val underline: Boolean? = null,
    val strike: Boolean? = null,
    val caps: Boolean? = null,
    val hidden: Boolean? = null,
    /** "sup", "sub" ya da "" (satır hizasında). */
    val script: String? = null,
) {
    fun over(base: TextFormat) = TextFormat(
        bold ?: base.bold, italic ?: base.italic, underline ?: base.underline, strike ?: base.strike,
        caps ?: base.caps, hidden ?: base.hidden, script ?: base.script,
    )

    internal val tags: List<String>
        get() = listOfNotNull(
            "b".takeIf { bold == true },
            "i".takeIf { italic == true },
            "u".takeIf { underline == true },
            "del".takeIf { strike == true },
            "span class=\"caps\"".takeIf { caps == true },
            script?.takeIf { it.isNotEmpty() },
        )
}

/** Sekme; durakları bilinmediğinden sabit genişlikte bir boşluktur. */
internal const val TAB = "\u2003"

/** Bir paragrafın içi. Aynı biçimli komşu parçalar tek etikette birleşir. */
internal class Line {
    private val html = StringBuilder()
    private var open: List<String> = emptyList()

    /** Başlıkların içindekilerdeki adı için düz metin. */
    val plain = StringBuilder()

    /** Metin, resim ya da formül var mı. */
    var filled = false
        private set

    fun text(text: String, format: TextFormat) {
        if (text.isEmpty() || format.hidden == true) return
        format(format.tags)
        // Yan yana boşluklar (şıklar, elle hizalama) HTML'de teke inmesin.
        html.append(escapeXml(text).replace("  ", "\u00A0 "))
        plain.append(text)
        if (text.isNotBlank()) filled = true
    }

    /** Hazır HTML: resim, formül, dipnot numarası. */
    fun raw(markup: String) {
        if (markup.isEmpty()) return
        format(emptyList())
        html.append(markup)
        filled = true
    }

    fun lineBreak() {
        html.append("<br/>")
        plain.append(' ')
    }

    /** @param href null ise bağlantı yazılmaz, içerik yazılır */
    inline fun link(href: String?, content: () -> Unit) {
        if (href != null) begin(href)
        content()
        if (href != null) end()
    }

    fun begin(href: String) {
        format(emptyList())
        html.append("<a href=\"").append(escapeXml(href)).append("\">")
    }

    fun end() {
        // İçindekiler satırında sayfa numarasından önceki sekmenin altı çizili kalmasın.
        while (html.endsWith(TAB)) html.setLength(html.length - TAB.length)
        format(emptyList())
        html.append("</a>")
    }

    fun html(): String {
        format(emptyList())
        return html.toString()
    }

    private fun format(tags: List<String>) {
        if (tags == open) return
        open.asReversed().forEach { html.append("</").append(it.substringBefore(' ')).append('>') }
        tags.forEach { html.append('<').append(it).append('>') }
        open = tags
    }
}

/** Yalnızca web ve e-posta bağlantıları; dosya yolları ve makrolar telefonda bir şey açmaz. */
internal fun OfficeFile.Relation?.webAddress(): String? = this?.target?.takeIf { target ->
    external && listOf("http://", "https://", "mailto:").any { target.startsWith(it, ignoreCase = true) }
}

internal fun missing(what: String) = "<span class=\"none\">[${escapeXml(string(R.string.book_not_shown, what))}]</span>"

/** "1" / "true" / değersiz: açık. */
internal fun XmlPullParser.isOn(value: String? = attribute("val")): Boolean =
    value == null || value !in setOf("0", "false", "off", "none", "noStrike")

/** Liste numarası: 3 → "3", "c", "iii"... [kind] docx ve pptx adlarının ikisini de tanır. */
internal fun listNumber(value: Int, kind: String): String = when {
    kind.endsWith("Letter") || kind.startsWith("alpha") -> letters(value, upper = kind.startsWith("upper") || "Uc" in kind)
    kind.endsWith("Roman") || kind.startsWith("roman") -> roman(value, upper = kind.startsWith("upper") || "Uc" in kind)
    kind == "decimalZero" -> value.toString().padStart(2, '0')
    else -> value.toString()
}

// a..z, sonra aa, bb, cc: Word böyle sayar.
private fun letters(value: Int, upper: Boolean): String {
    if (value < 1) return value.toString()
    val letter = (if (upper) 'A' else 'a') + (value - 1) % 26
    return letter.toString().repeat(((value - 1) / 26 + 1).coerceAtMost(10))
}

private fun roman(value: Int, upper: Boolean): String {
    if (value !in 1..3999) return value.toString()
    var left = value
    val text = buildString {
        for ((number, sign) in ROMAN) {
            while (left >= number) {
                append(sign)
                left -= number
            }
        }
    }
    return if (upper) text.uppercase() else text
}

private val ROMAN = listOf(
    1000 to "m", 900 to "cm", 500 to "d", 400 to "cd", 100 to "c", 90 to "xc",
    50 to "l", 40 to "xl", 10 to "x", 9 to "ix", 5 to "v", 4 to "iv", 1 to "i",
)

/** Madde imi: simge yazı tiplerindeki karakterler telefonda yoktur, en yakın düz imle yazılır. */
internal fun bullet(sign: String): String {
    val c = sign.firstOrNull() ?: return "•"
    return when {
        c == 'o' -> "○"
        c == '§' || c == '\uF0A7' -> "▪"
        c == '\uF0D8' -> "➢"
        c == '\uF0FC' -> "✓"
        c in '\uE000'..'\uF8FF' || c.isLetterOrDigit() -> "•"
        else -> sign
    }
}

/** Office'ten çevrilen kitabın ek stilleri. */
internal const val OFFICE_CSS = ".doc{text-align:left}h4.doc{margin:1.2em 0 .5em}.caps{text-transform:uppercase}" +
    ".none{font-style:italic;opacity:.7}.li{text-indent:-1.5em}.no{display:inline-block;min-width:1.5em;text-indent:0}" +
    // Metin tablosu sayfaya sığdırılır: sayfalı görünümde taşan sütun görünmezdi.
    ".tb{border-collapse:collapse;width:100%;margin:1em 0}" +
    ".tb td,.sh td{border:1px solid;padding:.25em .35em;vertical-align:top;overflow-wrap:anywhere;word-break:break-word}" +
    // ReadiumCSS paragrafı 1rem yapar (!important); hücrede tablonun boyutu geçerlidir.
    "html:root table.tb p{margin:0 0 .3em;font-size:inherit!important}" +
    // Excel sayfası sığdırılmaz, yana kayar; sütun genişlikleri sayfanın her parçasında aynıdır.
    ".shw{overflow-x:auto;margin:0}table.sh{border-collapse:collapse;table-layout:fixed;max-width:none;font-size:.8em}" +
    ".sh td{text-align:left;line-height:1.3}.sh td.nu{text-align:right}" +
    // Formüller
    ".mb{display:block;text-align:center;margin:.6em 0}" +
    ".mf,.ml{display:inline-flex;flex-direction:column;align-items:center;vertical-align:middle;text-align:center;" +
    "text-indent:0;line-height:1.2;margin:0 .15em}.mf>span:first-child{border-bottom:1px solid;padding:0 .2em}" +
    ".mf>i.sl{font-size:0;height:0}.ml>span:last-child{font-size:.7em}.mr{border-top:1px solid;padding:0 .1em}" +
    ".mt{display:inline-table;vertical-align:middle;border-collapse:collapse;text-indent:0;margin:0 .15em}" +
    ".mt td{padding:.1em .4em;text-align:center}.mg{display:inline-block;vertical-align:middle;line-height:1;text-indent:0}"
