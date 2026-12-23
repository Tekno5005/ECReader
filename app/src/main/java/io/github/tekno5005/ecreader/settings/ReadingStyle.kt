/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.settings

import org.json.JSONObject

/** Kayıtlı adın karşılığı; tanınmıyorsa (eski ya da yeni sürüm) [default]. */
internal inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E =
    enumValues<E>().firstOrNull { it.name == name } ?: default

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

/**
 * Sayfa çevirme: yatay = sayfa sayfa, dikey = bölüm içinde kaydırma, devamlı = bölümler de
 * arka arkaya. PDF'te dikey zaten kesintisizdir, devamlı seçeneği gösterilmez.
 */
enum class PageTurn(val label: String) {
    HORIZONTAL("Yatay"),
    VERTICAL("Dikey"),
    CONTINUOUS("Dikey (devamlı)"),
}

/** Yeniden akan metnin (EPUB, eklenti bölümleri) görünümü. */
data class ReadingStyle(
    val font: ReadingFont = ReadingFont.LITERATA,
    /** Çarpan; 1.0 = yayıncının varsayılanı. */
    val fontSize: Double = 1.0,
    /** 1.0 = normal. */
    val fontWeight: Double = 1.0,
    /** Satır yüksekliği, yazı boyutunun katı. */
    val lineHeight: Double = DEFAULT_LINE,
    val align: TextAlignment = TextAlignment.ORIGINAL,
    val hyphens: Boolean = false,
    val margins: Boolean = true,
) {
    fun toJson(): JSONObject = JSONObject()
        .put("font", font.name).put("fontSize", fontSize).put("fontWeight", fontWeight)
        .put("lineHeight", lineHeight).put("align", align.name)
        .put("hyphens", hyphens).put("margins", margins)

    companion object {
        const val MIN_SIZE = 0.5
        const val MAX_SIZE = 3.0
        const val MIN_WEIGHT = 0.5
        const val MAX_WEIGHT = 2.0
        const val DEFAULT_LINE = 1.5
        const val MIN_LINE = 1.0
        const val MAX_LINE = 2.5

        fun fromJson(o: JSONObject) = ReadingStyle(
            font = enumOr(o.optString("font"), ReadingFont.LITERATA),
            fontSize = o.optDouble("fontSize", 1.0).coerceIn(MIN_SIZE, MAX_SIZE),
            fontWeight = o.optDouble("fontWeight", 1.0).coerceIn(MIN_WEIGHT, MAX_WEIGHT),
            // Önceki sürümde null "özgün" demekti; artık her zaman bir sayı var.
            lineHeight = o.optDouble("lineHeight", DEFAULT_LINE).takeIf { !it.isNaN() }?.coerceIn(MIN_LINE, MAX_LINE) ?: DEFAULT_LINE,
            align = enumOr(o.optString("align"), TextAlignment.ORIGINAL),
            hyphens = o.optBoolean("hyphens", false),
            margins = o.optBoolean("margins", true),
        )
    }
}
