/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.convert

import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import java.nio.ByteBuffer
import java.nio.charset.CharacterCodingException
import java.nio.charset.Charset

/** Düz metin: kodlamayı, bölüm başlıklarını ve elle bölünmüş satırları tanır. */
internal object TxtParser {
    private const val MAX_CHAPTER = 150_000
    private const val PART_WITHOUT_HEADINGS = 40_000

    private const val WORDS = "bölüm|kısım|cilt|chapter|part|volume|book"
    private const val NUMBER = "(?:\\d+|[ivxlcdm]+|bir|iki|üç|dört|beş|altı|yedi|sekiz|dokuz|on|one|two|three|four|five|" +
        "six|seven|eight|nine|ten)"
    private val HEADING = Regex(
        "(?:(?:$WORDS)\\s+$NUMBER(?:\\s*[-–—:.)].*|\\s+\\p{Lu}.*)?" +
            "|\\d+\\s*\\.?\\s*(?:$WORDS)(?:\\s*[-–—:.)].*|\\s+\\p{Lu}.*)?" +
            "|(?:birinci|ikinci|üçüncü|dördüncü|beşinci|altıncı|yedinci|sekizinci|dokuzuncu|onuncu)\\s+(?:bölüm|kısım)" +
            "(?:\\s*[-–—:.)].*)?" +
            "|(?:prolog|prologue|epilog|epilogue|önsöz|sonsöz)(?:\\s*[-–—:.].*)?)",
    )

    fun parse(bytes: ByteArray, title: String): DraftBook {
        val text = decode(bytes)
        val lines = text.replace("\r\n", "\n").replace('\r', '\n').split('\n')
        val wrapped = isHardWrapped(lines)
        val chapters = mutableListOf(DraftChapter())
        val paragraph = StringBuilder()
        var headings = 0

        fun flush() {
            if (paragraph.isEmpty()) return
            val limit = if (headings == 0) PART_WITHOUT_HEADINGS else MAX_CHAPTER
            if (chapters.last().body.length > limit) chapters += DraftChapter()
            chapters.last().body.append("<p>").append(escapeXml(paragraph)).append("</p>\n")
            paragraph.setLength(0)
        }

        var previousBlank = true
        var previousHeading = false
        for (line in lines) {
            val clean = line.trim { it.isWhitespace() || it == '\u000C' || it == '\uFEFF' }
            if (clean.isEmpty()) {
                flush()
                previousBlank = true
                continue
            }
            if ((previousBlank || !wrapped || previousHeading) && isHeading(clean)) {
                flush()
                chapters += DraftChapter(title = clean)
                headings++
                previousHeading = true
            } else {
                val indented = line.startsWith("  ") || line.startsWith("\t")
                if (!wrapped || indented) flush()
                if (paragraph.isNotEmpty()) paragraph.append(' ')
                paragraph.append(clean)
                previousHeading = false
            }
            previousBlank = false
        }
        flush()

        val result = mergeContents(chapters).filter { it.title != null || it.body.isNotEmpty() }
        if (result.isEmpty()) throw ConvertException(string(R.string.file_no_text))
        for (c in result) c.title?.let { c.body.insert(0, "<h2>${escapeXml(it)}</h2>\n") }
        return DraftBook(title, null, guessLanguage(text), result)
    }

    private fun isHeading(line: String): Boolean {
        if (line.length > 100) return false
        // Türkçe "I/İ" küçültmesi iki dilde de eşleşsin.
        val lower = line.replace('İ', 'i').lowercase(java.util.Locale.ROOT)
        val turkish = line.lowercase(java.util.Locale.forLanguageTag("tr"))
        // Büyük harf koşulu özgün satırda aranır: "Part of the ..." ya da "bölüm iki kişi" başlık değildir.
        // İkisi çoğu satırda aynıdır; aynı arama iki kez yapılmaz.
        return matches(line, lower) || (turkish != lower && matches(line, turkish))
    }

    private fun matches(line: String, lower: String): Boolean {
        if (lower.length != line.length) return HEADING.matches(lower)
        // Anahtar sözcük küçük harfli hâlden, geri kalanı özgün satırdan.
        val words = lower.split(' ', limit = 3)
        val head = words.take(2).joinToString(" ").length
        return HEADING.matches(lower.substring(0, head) + line.substring(head))
    }

    /** Satırları ~70 karakterde kesilmiş metinlerde (ör. Project Gutenberg) satırlar birleştirilir. */
    private fun isHardWrapped(lines: List<String>): Boolean {
        val sample = lines.take(20_000)
        val lengths = sample.map { it.trim().length }.filter { it > 0 }.sorted()
        if (lengths.size < 20) return false
        var blocks = 0
        var blank = true
        for (l in sample) {
            val b = l.isBlank()
            if (blank && !b) blocks++
            blank = b
        }
        val long = lengths[(lengths.size * 0.95).toInt().coerceAtMost(lengths.size - 1)]
        // Hiç boş satır yoksa paragrafların nerede bittiği bilinemez; satırlar olduğu gibi kalır.
        return long in 40..95 && lengths.size in blocks * 2..blocks * 40
    }

    /** Dosyanın başındaki içindekiler listesi boş bölümler üretir; tek sayfada toplanır. */
    private fun mergeContents(chapters: List<DraftChapter>): List<DraftChapter> {
        val result = mutableListOf<DraftChapter>()
        var i = 0
        while (i < chapters.size) {
            var end = i
            while (end < chapters.size && chapters[end].title != null && chapters[end].body.isEmpty()) end++
            if (end - i >= 3) {
                val list = DraftChapter()
                for (k in i until end) list.body.append("<p>").append(escapeXml(chapters[k].title!!)).append("</p>\n")
                result += list
                i = end
            } else {
                result += chapters[i++]
            }
        }
        return result
    }

    fun decode(bytes: ByteArray): String {
        fun starts(vararg b: Int) = bytes.size >= b.size && b.indices.all { bytes[it] == b[it].toByte() }
        return when {
            starts(0xEF, 0xBB, 0xBF) -> String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
            starts(0xFF, 0xFE) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16LE)
            starts(0xFE, 0xFF) -> String(bytes, 2, bytes.size - 2, Charsets.UTF_16BE)
            else -> try {
                Charsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString()
            } catch (e: CharacterCodingException) {
                String(bytes, Charset.forName(guessLegacyCharset(bytes)))
            }
        }
    }

    /** UTF-8 değilse: harflerin çoğu ASCII dışındaysa Kiril, değilse Türkçe (Batı dillerini de kapsar). */
    private fun guessLegacyCharset(bytes: ByteArray): String {
        var high = 0
        var ascii = 0
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            if (v >= 0xC0) high++ else if (v in 0x41..0x5A || v in 0x61..0x7A) ascii++
        }
        return if (high > ascii) "windows-1251" else "windows-1254"
    }

    /** Yalnızca belirgin durumlar; emin değilse null. Tireleme ve sesli okuma için. */
    fun guessLanguage(text: String): String? {
        val sample = text.take(60_000)
        val letters = sample.count { it.isLetter() }
        if (letters < 200) return null
        val turkish = sample.count { it in "ğĞışŞİ" }
        val cyrillic = sample.count { it in '\u0400'..'\u04FF' }
        val the = Regex("\\b(?:the|and|of|to)\\b", RegexOption.IGNORE_CASE).findAll(sample).count()
        return when {
            cyrillic > letters / 2 -> "ru"
            turkish > letters / 50 -> "tr"
            the > letters / 150 -> "en"
            else -> null
        }
    }
}
