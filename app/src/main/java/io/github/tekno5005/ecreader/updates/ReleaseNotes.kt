/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.updates

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle

private val LINK = Regex("""\[([^]]+)]\([^)]*\)""")

/** Sürüm notunun (docs/surum-notlari) ekranda gösterilen hâli: başlık, madde ve kalın yazı; öbür Markdown işaretleri atılır. */
fun releaseNotes(markdown: String): AnnotatedString = buildAnnotatedString {
    paragraphs(markdown).forEachIndexed { index, paragraph ->
        if (index > 0) append("\n")
        when {
            paragraph.startsWith("#") -> {
                if (index > 0) append("\n")
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(paragraph.trimStart('#', ' ')) }
            }
            paragraph.startsWith("- ") -> bold("• " + paragraph.drop(2))
            else -> bold(paragraph)
        }
    }
}

/** Dosyada birkaç satıra bölünmüş paragrafı ve maddeyi tek satır yapar; satırı ekran kendisi böler. */
private fun paragraphs(markdown: String): List<String> {
    val found = mutableListOf<String>()
    var joins = false
    markdown.lines().map { it.trim() }.forEach { line ->
        when {
            line.isEmpty() -> joins = false
            joins && !line.startsWith("#") && !line.startsWith("- ") -> found[found.lastIndex] += " $line"
            else -> {
                found += line
                joins = !line.startsWith("#")
            }
        }
    }
    return found
}

private fun AnnotatedString.Builder.bold(text: String) {
    LINK.replace(text, "$1").replace("`", "").split("**").forEachIndexed { index, part ->
        if (index % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(part) } else append(part)
    }
}
