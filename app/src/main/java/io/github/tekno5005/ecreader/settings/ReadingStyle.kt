/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.settings

import org.json.JSONArray
import org.json.JSONObject

/**
 * Okuma yazı tipleri. [css] Readium'a verilen aile adı (null = kitabın kendi yazı tipi);
 * [regular]/[italic] assets içindeki dosyalar (null = sistem ya da Readium'un gömülü yazı tipi).
 */
enum class ReadingFont(
    val label: String,
    val css: String?,
    val regular: String? = null,
    val italic: String? = null,
) {
    PUBLISHER("Kitabın kendi", null),
    LITERATA("Literata", "Literata", "fonts/Literata-Variable.ttf", "fonts/Literata-Italic-Variable.ttf"),
    LORA("Lora", "Lora", "fonts/Lora-Variable.ttf", "fonts/Lora-Italic-Variable.ttf"),
    SOURCE_SERIF("Source Serif 4", "Source Serif 4", "fonts/SourceSerif4-Variable.ttf", "fonts/SourceSerif4-Italic-Variable.ttf"),
    ATKINSON(
        "Atkinson Hyperlegible",
        "Atkinson Hyperlegible Next",
        "fonts/AtkinsonHyperlegibleNext-Variable.ttf",
        "fonts/AtkinsonHyperlegibleNext-Italic-Variable.ttf",
    ),
    SERIF("Serif (sistem)", "serif"),
    SANS("Sans (sistem)", "sans-serif"),
    MONO("Daktilo (sistem)", "monospace"),
    // Readium ile gömülü gelen erişilebilirlik yazı tipleri.
    OPEN_DYSLEXIC("OpenDyslexic", "OpenDyslexic"),
    ACCESSIBLE_DFA("AccessibleDfA", "AccessibleDfA"),
    DUOSPACE("iA Writer Duospace", "IA Writer Duospace"),
}

enum class TextAlignment(val label: String) {
    ORIGINAL("Özgün"),
    JUSTIFY("İki yana yasla"),
    LEFT("Sol"),
    CENTER("Ortala"),
    RIGHT("Sağ"),
}

/** Sayfa çevirme yönü: yatay = sayfa sayfa, dikey = kesintisiz kaydırma. */
enum class PageTurn(val label: String) { HORIZONTAL("Yatay"), VERTICAL("Dikey") }

/** Yeniden akan metnin (EPUB, eklenti bölümleri) görünümü. */
data class ReadingStyle(
    val font: ReadingFont = ReadingFont.LITERATA,
    /** Çarpan; 1.0 = yayıncının varsayılanı. */
    val fontSize: Double = 1.0,
    /** 1.0 = normal. */
    val fontWeight: Double = 1.0,
    /** null = özgün satır aralığı. */
    val lineHeight: Double? = null,
    val align: TextAlignment = TextAlignment.ORIGINAL,
    val hyphens: Boolean = false,
    val margins: Boolean = true,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("font", font.name).put("fontSize", fontSize).put("fontWeight", fontWeight)
        .put("lineHeight", lineHeight ?: JSONObject.NULL).put("align", align.name)
        .put("hyphens", hyphens).put("margins", margins)

    companion object {
        const val MIN_SIZE = 0.5
        const val MAX_SIZE = 3.0
        const val MIN_WEIGHT = 0.5
        const val MAX_WEIGHT = 2.0
        const val MIN_LINE = 1.0
        const val MAX_LINE = 2.5

        fun fromJson(o: JSONObject) = ReadingStyle(
            font = enumOr(o.optString("font"), ReadingFont.LITERATA),
            fontSize = o.optDouble("fontSize", 1.0).coerceIn(MIN_SIZE, MAX_SIZE),
            fontWeight = o.optDouble("fontWeight", 1.0).coerceIn(MIN_WEIGHT, MAX_WEIGHT),
            lineHeight = if (o.isNull("lineHeight")) null else o.optDouble("lineHeight").takeIf { !it.isNaN() },
            align = enumOr(o.optString("align"), TextAlignment.ORIGINAL),
            hyphens = o.optBoolean("hyphens", false),
            margins = o.optBoolean("margins", true),
        )

        private inline fun <reified E : Enum<E>> enumOr(name: String, default: E): E =
            enumValues<E>().firstOrNull { it.name == name } ?: default
    }
}

/** Adlandırılmış metin tarzı. [theme] verilirse tarz seçilince renk düzeni de değişir. */
data class NamedStyle(
    val id: String,
    val name: String,
    val style: ReadingStyle,
    val theme: ThemeMode? = null,
    val builtIn: Boolean = false,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("id", id).put("name", name).put("style", style.toJson()).put("theme", theme?.name ?: JSONObject.NULL)

    companion object {
        fun fromJson(o: JSONObject) = NamedStyle(
            id = o.getString("id"),
            name = o.getString("name"),
            style = ReadingStyle.fromJson(o.getJSONObject("style")),
            theme = if (o.isNull("theme")) null else ThemeMode.entries.firstOrNull { it.name == o.optString("theme") },
        )

        fun listToJson(list: List<NamedStyle>): String = JSONArray(list.map { it.toJson() }).toString()

        fun listFromJson(json: String?): List<NamedStyle> {
            if (json.isNullOrBlank()) return emptyList()
            return try {
                val arr = JSONArray(json)
                List(arr.length()) { fromJson(arr.getJSONObject(it)) }
            } catch (e: org.json.JSONException) {
                emptyList()
            }
        }
    }
}

/** Hazır metin tarzları. */
val BuiltInStyles: List<NamedStyle> = listOf(
    NamedStyle("b-original", "Özgün", ReadingStyle(font = ReadingFont.PUBLISHER), builtIn = true),
    NamedStyle(
        "b-classic", "Klasik",
        ReadingStyle(ReadingFont.LITERATA, 1.0, 1.0, 1.5, TextAlignment.JUSTIFY, hyphens = true),
        builtIn = true,
    ),
    NamedStyle(
        "b-novel", "Roman",
        ReadingStyle(ReadingFont.LORA, 1.05, 1.0, 1.6, TextAlignment.JUSTIFY, hyphens = true),
        builtIn = true,
    ),
    NamedStyle(
        "b-comfort", "Rahat okuma",
        ReadingStyle(ReadingFont.SOURCE_SERIF, 1.15, 1.0, 1.75, TextAlignment.LEFT),
        builtIn = true,
    ),
    NamedStyle(
        "b-compact", "Sıkı",
        ReadingStyle(ReadingFont.SOURCE_SERIF, 0.9, 1.0, 1.3, TextAlignment.JUSTIFY, hyphens = true, margins = false),
        builtIn = true,
    ),
    NamedStyle(
        "b-legible", "Kolay okunur",
        ReadingStyle(ReadingFont.ATKINSON, 1.1, 1.1, 1.7, TextAlignment.LEFT),
        builtIn = true,
    ),
    NamedStyle(
        "b-dyslexia", "Disleksi dostu",
        ReadingStyle(ReadingFont.OPEN_DYSLEXIC, 1.0, 1.0, 1.9, TextAlignment.LEFT),
        builtIn = true,
    ),
    NamedStyle(
        "b-typewriter", "Daktilo",
        ReadingStyle(ReadingFont.DUOSPACE, 0.95, 1.0, 1.6, TextAlignment.LEFT),
        builtIn = true,
    ),
    NamedStyle(
        "b-night", "Gece kitabı",
        ReadingStyle(ReadingFont.LITERATA, 1.05, 0.9, 1.6, TextAlignment.LEFT),
        theme = ThemeMode.NIGHT,
        builtIn = true,
    ),
    NamedStyle(
        "b-paper", "Eski kâğıt",
        ReadingStyle(ReadingFont.LORA, 1.0, 1.1, 1.55, TextAlignment.JUSTIFY, hyphens = true),
        theme = ThemeMode.SEPIA,
        builtIn = true,
    ),
)
