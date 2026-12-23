/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugin.lncrawl

/** Sunucudan gelen bölüm HTML'ini düz metin paragraflara çevirir. */
object HtmlText {
    private val dropped = Regex("(?is)<(script|style|head)\\b.*?</\\1\\s*>|<!--.*?-->")
    private val rule = Regex("(?i)<hr\\b[^>]*>")
    private val breaks = Regex(
        "(?i)</?(?:p|div|br|h[1-6]|li|ul|ol|tr|table|blockquote|section|article|figure|figcaption|pre|dt|dd|dl)\\b[^>]*>",
    )
    private val tag = Regex("</?[a-zA-Z][^>]*>|<![^>]*>")
    private val entity = Regex("&(#[0-9]{1,7}|#[xX][0-9a-fA-F]{1,6}|[a-zA-Z][a-zA-Z0-9]{1,30});")
    private val spaces = Regex("[ \\t\\u00A0\\u200B\\uFEFF]+")
    private val whitespace = Regex("\\s+")

    private val named = mapOf(
        "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ",
        "hellip" to "…", "mdash" to "—", "ndash" to "–", "lsquo" to "‘", "rsquo" to "’",
        "ldquo" to "“", "rdquo" to "”", "sbquo" to "‚", "bdquo" to "„", "laquo" to "«", "raquo" to "»",
        "bull" to "•", "middot" to "·", "copy" to "©", "reg" to "®", "trade" to "™", "deg" to "°",
        "times" to "×", "shy" to "", "zwnj" to "", "zwj" to "", "ensp" to " ", "emsp" to " ", "thinsp" to " ",
        "eacute" to "é", "egrave" to "è", "agrave" to "à", "ccedil" to "ç", "ouml" to "ö", "uuml" to "ü",
        "auml" to "ä", "iuml" to "ï", "ecirc" to "ê", "acirc" to "â", "icirc" to "î", "ocirc" to "ô", "ntilde" to "ñ",
    )

    fun paragraphs(html: String): List<String> {
        val marked = if (tag.containsMatchIn(html)) {
            html.replace(dropped, " ").replace(whitespace, " ")
                .replace(rule, "\n* * *\n").replace(breaks, "\n").replace(tag, "")
        } else {
            html
        }
        return marked.split('\n', '\r')
            .map { decode(it).replace(spaces, " ").trim() }
            .filter { it.isNotEmpty() }
    }

    fun line(html: String): String = paragraphs(html).joinToString(" ")

    private fun decode(text: String): String = entity.replace(text) { m ->
        val name = m.groupValues[1]
        if (!name.startsWith("#")) return@replace named[name] ?: m.value
        val code = if (name[1] == 'x' || name[1] == 'X') name.drop(2).toInt(16) else name.drop(1).toInt()
        if (code in 1..0x10FFFF && code !in 0xD800..0xDFFF) String(Character.toChars(code)) else ""
    }
}
