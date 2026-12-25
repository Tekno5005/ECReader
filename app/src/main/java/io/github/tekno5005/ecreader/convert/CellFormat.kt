/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.convert

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode
import java.text.DecimalFormatSymbols
import java.time.LocalDateTime
import java.time.chrono.IsoChronology
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeFormatterBuilder
import java.time.format.FormatStyle
import java.util.Locale

/**
 * Excel sayı biçimi ("#,##0.00 ₺", "dd.mm.yyyy", "0%;[Red]-0%"...). Hücrede yalnızca ham sayı durur; ekranda
 * görünen bu koddan üretilir. Ayraçlar ve ay adları Excel'deki gibi cihazın diline uyar.
 */
internal class CellFormat(code: String, private val date1904: Boolean, private val locale: Locale) {

    private enum class Kind { TEXT, DIGIT, POINT, COMMA, PERCENT, EXPONENT, DATE, ELAPSED, GENERAL }

    private class Token(val kind: Kind, val text: String)

    private class Section(val tokens: List<Token>, val condition: ((Double) -> Boolean)?) {
        val isDate = tokens.any { it.kind == Kind.DATE || it.kind == Kind.ELAPSED }
    }

    private val symbols = DecimalFormatSymbols.getInstance(locale)
    private val sections = split(code).map(::section)

    fun format(raw: String): String {
        val number = raw.toBigDecimalOrNull() ?: return raw
        val value = number.toDouble()
        val at = pick(value)
        val section = sections.getOrNull(at) ?: return general(number)
        if (section.isDate) return date(value, section.tokens) ?: general(number)
        // İkinci bölüm eksi sayılar içindir ve işareti kendi yazar.
        val sign = if (value < 0 && (at == 0 || section.condition != null)) "-" else ""
        val abs = number.abs()
        return when {
            section.tokens.any { it.kind == Kind.GENERAL } ->
                sign + section.tokens.joinToString("") { if (it.kind == Kind.GENERAL) general(abs) else it.text }
            section.tokens.any { it.kind == Kind.EXPONENT } -> sign + scientific(abs, section.tokens)
            section.tokens.none { it.kind == Kind.DIGIT } -> sign + section.tokens.joinToString("") { it.text }
            else -> sign + decimal(abs, section.tokens)
        }
    }

    private fun pick(value: Double): Int {
        if (sections.any { it.condition != null }) {
            val matching = sections.indexOfFirst { it.condition?.invoke(value) == true }
            return if (matching >= 0) matching else sections.indexOfLast { it.condition == null }
        }
        return when {
            value < 0 && sections.size > 1 -> 1
            value == 0.0 && sections.size > 2 -> 2
            else -> 0
        }
    }

    // ---------------------------------------------------------------- sayılar

    private fun general(value: BigDecimal): String {
        if (value.signum() == 0) return "0"
        val rounded = value.round(MathContext(10, RoundingMode.HALF_UP)).stripTrailingZeros()
        val exponent = rounded.precision() - rounded.scale() - 1
        val text = if (exponent !in -9..10) {
            val digits = rounded.movePointLeft(exponent).round(MathContext(6, RoundingMode.HALF_UP)).stripTrailingZeros().toPlainString()
            digits + "E" + (if (exponent < 0) "-" else "+") + Math.abs(exponent).toString().padStart(2, '0')
        } else {
            rounded.toPlainString()
        }
        return text.replace('.', symbols.decimalSeparator)
    }

    private fun decimal(value: BigDecimal, tokens: List<Token>): String {
        val point = tokens.indexOfFirst { it.kind == Kind.POINT }.let { if (it < 0) tokens.size else it }
        val lastDigit = tokens.indexOfLast { it.kind == Kind.DIGIT }
        val firstDigit = tokens.indexOfFirst { it.kind == Kind.DIGIT }
        // Sondaki virgül binde birini gösterir ("0,"), aradaki binlik ayracıdır.
        val thousandths = tokens.withIndex().count { (i, t) -> t.kind == Kind.COMMA && i > lastDigit }
        val grouped = tokens.withIndex().any { (i, t) -> t.kind == Kind.COMMA && i in firstDigit..minOf(lastDigit, point) }
        val places = tokens.withIndex().count { (i, t) -> t.kind == Kind.DIGIT && i > point }
        val scaled = value.movePointRight(2 * tokens.count { it.kind == Kind.PERCENT }).movePointLeft(3 * thousandths)
            .setScale(places, RoundingMode.HALF_UP).toPlainString()
        return whole(scaled.substringBefore('.'), tokens.subList(0, point), grouped) +
            fraction(scaled.substringAfter('.', ""), tokens.subList(point, tokens.size))
    }

    /** Basamaklar sağdan yerleşir; artan basamakların hepsi en soldaki yere yazılır. */
    private fun whole(number: String, tokens: List<Token>, grouped: Boolean): String {
        var left = number.trimStart('0')
        var written = 0
        val first = tokens.indexOfFirst { it.kind == Kind.DIGIT }
        val out = StringBuilder() // tersten
        fun digit(c: Char) {
            if (grouped && written > 0 && written % 3 == 0) out.append(symbols.groupingSeparator)
            out.append(c)
            written++
        }
        for (i in tokens.indices.reversed()) {
            val token = tokens[i]
            when (token.kind) {
                Kind.DIGIT -> {
                    if (left.isNotEmpty()) {
                        digit(left.last())
                        left = left.dropLast(1)
                    } else if (token.text == "0") {
                        digit('0')
                    } else if (token.text == "?") {
                        out.append('\u2007')
                    }
                    if (i == first) while (left.isNotEmpty()) {
                        digit(left.last())
                        left = left.dropLast(1)
                    }
                }
                Kind.COMMA -> Unit
                else -> out.append(token.text.reversed())
            }
        }
        return out.reverse().toString()
    }

    private fun fraction(number: String, tokens: List<Token>): String {
        val out = StringBuilder()
        var used = 0
        for (token in tokens) {
            when (token.kind) {
                Kind.DIGIT -> {
                    val c = number[used++]
                    val rest = number.substring(used - 1).any { it != '0' }
                    if (token.text == "0" || rest) out.append(c) else if (token.text == "?") out.append('\u2007')
                }
                Kind.POINT -> out.append(symbols.decimalSeparator)
                Kind.COMMA -> Unit
                else -> out.append(token.text)
            }
        }
        return out.toString()
    }

    private fun scientific(value: BigDecimal, tokens: List<Token>): String {
        val places = tokens.dropWhile { it.kind != Kind.POINT }.takeWhile { it.kind != Kind.EXPONENT }.count { it.kind == Kind.DIGIT }
        return String.format(locale, "%.${places}E", value)
    }

    // ---------------------------------------------------------------- tarih ve saat

    /** Tarih aralığı dışındaki sayıda null. */
    private fun date(value: Double, tokens: List<Token>): String? {
        if (value < 0 || value >= 2_958_466) return null
        // Kesirli saniye gösterilmiyorsa Excel de en yakın saniyeye yuvarlar.
        val seconds = Math.round(value * 86_400)
        val days = seconds / 86_400
        // Excel 1900'ü artık yıl sayar; 1 Mart 1900'den önceki günler bir kayar.
        val start = if (date1904) LocalDateTime.of(1904, 1, 1, 0, 0) else LocalDateTime.of(1899, 12, if (days < 60) 31 else 30, 0, 0)
        val time = start.plusSeconds(seconds)
        val half = tokens.any { it.kind == Kind.DATE && it.text.startsWith("a") }
        return buildString {
            tokens.forEachIndexed { i, token ->
                when (token.kind) {
                    Kind.DATE -> append(datePart(time, token.text, isMinute(tokens, i), half))
                    Kind.ELAPSED -> append(
                        when (token.text.first()) {
                            'h' -> seconds / 3600
                            'm' -> seconds / 60
                            else -> seconds
                        }.toString().padStart(token.text.length, '0'),
                    )
                    Kind.DIGIT -> Unit // "ss.0": saniyenin kesri gösterilmez
                    Kind.POINT -> if (tokens.getOrNull(i + 1)?.kind != Kind.DIGIT) append('.')
                    Kind.COMMA -> append(',')
                    else -> append(token.text)
                }
            }
        }
    }

    /** "m" saatten sonra ya da saniyeden önce geliyorsa dakikadır. */
    private fun isMinute(tokens: List<Token>, at: Int): Boolean {
        fun time(token: Token?) = token?.takeIf { it.kind == Kind.DATE || it.kind == Kind.ELAPSED }?.text?.first()
        val before = tokens.subList(0, at).lastOrNull { time(it) != null }
        val after = tokens.subList(at + 1, tokens.size).firstOrNull { time(it) != null }
        return time(before) == 'h' || time(after) == 's'
    }

    private fun datePart(time: LocalDateTime, part: String, minute: Boolean, half: Boolean): String {
        val pattern = when (part.first()) {
            'y' -> if (part.length == 2) "yy" else "yyyy"
            'm' -> when {
                minute -> if (part.length == 1) "m" else "mm"
                part.length <= 2 -> part.uppercase()
                part.length == 3 -> "LLL"
                part.length == 5 -> "LLLLL"
                else -> "LLLL"
            }
            'd' -> when (part.length) {
                1, 2 -> part
                3 -> "EEE"
                else -> "EEEE"
            }
            'h' -> (if (half) "h" else "H").repeat(part.length.coerceAtMost(2))
            's' -> "s".repeat(part.length.coerceAtMost(2))
            else -> "a"
        }
        return DateTimeFormatter.ofPattern(pattern, locale).format(time)
    }

    // ---------------------------------------------------------------- biçim kodu

    /** ";" ile ayrılan bölümler; tırnak içindeki ve "\" sonrasındaki ayırmaz. */
    private fun split(code: String): List<String> {
        val parts = mutableListOf(StringBuilder())
        var quoted = false
        var i = 0
        while (i < code.length) {
            val c = code[i]
            when {
                c == '\\' && !quoted && i + 1 < code.length -> parts.last().append(c).append(code[++i])
                c == ';' && !quoted -> parts += StringBuilder()
                else -> {
                    if (c == '"') quoted = !quoted
                    parts.last().append(c)
                }
            }
            i++
        }
        return parts.map { it.toString() }
    }

    private fun section(code: String): Section {
        val tokens = mutableListOf<Token>()
        var condition: ((Double) -> Boolean)? = null
        var i = 0
        while (i < code.length) {
            val c = code[i]
            when {
                c == '"' -> {
                    val end = code.indexOf('"', i + 1).let { if (it < 0) code.length else it }
                    tokens += Token(Kind.TEXT, code.substring(i + 1, end))
                    i = end
                }
                c == '\\' -> tokens += Token(Kind.TEXT, code.getOrNull(++i)?.toString().orEmpty())
                c == '_' -> {
                    tokens += Token(Kind.TEXT, " ")
                    i++
                }
                c == '*' -> i++ // sütunu dolduran karakter
                c == '[' -> {
                    val end = code.indexOf(']', i).let { if (it < 0) code.length else it }
                    val inside = code.substring(i + 1, end)
                    if (inside.isNotEmpty() && inside.lowercase().let { t -> t.all { it == t[0] } && t[0] in "hms" }) {
                        tokens += Token(Kind.ELAPSED, inside.lowercase())
                    } else if (inside.startsWith("$")) {
                        tokens += Token(Kind.TEXT, inside.drop(1).substringBefore('-'))
                    } else {
                        condition(inside)?.let { condition = it } // renk adları atlanır
                    }
                    i = end
                }
                code.startsWith("General", i, ignoreCase = true) -> {
                    tokens += Token(Kind.GENERAL, "")
                    i += 6
                }
                code.startsWith("AM/PM", i, ignoreCase = true) || code.startsWith("A/P", i, ignoreCase = true) -> {
                    tokens += Token(Kind.DATE, "a")
                    i += if (code[i + 1] == '/') 2 else 4
                }
                (c == 'E' || c == 'e') && code.getOrNull(i + 1).let { it == '+' || it == '-' } -> {
                    tokens += Token(Kind.EXPONENT, "")
                    i++
                }
                c.lowercaseChar() in "ymdhs" -> {
                    var end = i
                    while (end < code.length && code[end].equals(c, ignoreCase = true)) end++
                    tokens += Token(Kind.DATE, code.substring(i, end).lowercase())
                    i = end - 1
                }
                c in "0#?" -> tokens += Token(Kind.DIGIT, c.toString())
                c == '.' -> tokens += Token(if (tokens.any { it.kind == Kind.POINT }) Kind.TEXT else Kind.POINT, ".")
                c == ',' -> tokens += Token(Kind.COMMA, ",")
                c == '%' -> tokens += Token(Kind.PERCENT, "%")
                else -> tokens += Token(Kind.TEXT, c.toString())
            }
            i++
        }
        // Kesirli gösterim ("# ?/?") desteklenmez, sayı ondalık yazılır.
        val isFraction = tokens.any { it.text == "/" } && tokens.any { it.text == "?" || it.kind == Kind.DIGIT } &&
            tokens.none { it.kind == Kind.DATE }
        return Section(if (isFraction || tokens.any { it.text == "@" }) listOf(Token(Kind.GENERAL, "")) else tokens, condition)
    }

    private fun condition(text: String): ((Double) -> Boolean)? {
        val (_, sign, number) = CONDITION.matchEntire(text)?.groupValues ?: return null
        val limit = number.toDoubleOrNull() ?: return null
        return when (sign) {
            "<" -> { v -> v < limit }
            "<=" -> { v -> v <= limit }
            ">" -> { v -> v > limit }
            ">=" -> { v -> v >= limit }
            "<>" -> { v -> v != limit }
            else -> { v -> v == limit }
        }
    }

    companion object {
        private val CONDITION = Regex("(<=|>=|<>|<|>|=)(-?[0-9.]+)")

        /** Dosyada yazmayan yerleşik biçimler (ECMA-376, 18.8.30). */
        fun builtIn(id: Int, locale: Locale): String {
            val shortDate = DateTimeFormatterBuilder
                .getLocalizedDateTimePattern(FormatStyle.SHORT, null, IsoChronology.INSTANCE, locale).lowercase(Locale.ROOT)
            return when (id) {
                1 -> "0"
                2 -> "0.00"
                3, 37, 38, 41, 42 -> "#,##0"
                4, 39, 40, 43, 44 -> "#,##0.00"
                9 -> "0%"
                10 -> "0.00%"
                11 -> "0.00E+00"
                14 -> shortDate
                15 -> "d-mmm-yy"
                16 -> "d-mmm"
                17 -> "mmm-yy"
                18 -> "h:mm AM/PM"
                19 -> "h:mm:ss AM/PM"
                20 -> "h:mm"
                21 -> "h:mm:ss"
                22 -> "$shortDate h:mm"
                45 -> "mm:ss"
                46 -> "[h]:mm:ss"
                47 -> "mm:ss.0"
                48 -> "##0.0E+0"
                else -> "General"
            }
        }
    }
}
