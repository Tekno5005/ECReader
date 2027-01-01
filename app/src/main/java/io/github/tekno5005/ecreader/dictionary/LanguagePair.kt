/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.dictionary

import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.AppLanguage
import io.github.tekno5005.ecreader.language.string
import java.util.Locale

/** WikDict sözlüğünün dilleri: [from] dilindeki kelimenin [to] dilindeki karşılığı. */
data class LanguagePair(val from: DictionaryLanguage, val to: DictionaryLanguage) {
    val title: String get() = string(R.string.wikdict_title, from.label, to.label)

    /** WikDict'teki ve bu cihazdaki dosya adı: "deu-tur". */
    override fun toString() = "${from.code}-${to.code}"

    companion object {
        /** Bilinmeyen bir dil varsa null. */
        fun parse(text: String): LanguagePair? {
            val (from, to) = text.split('-').takeIf { it.size == 2 } ?: return null
            return LanguagePair(DictionaryLanguage.of(from) ?: return null, DictionaryLanguage.of(to) ?: return null)
        }
    }
}

/** WikDict'in dilleri. [tag] Android'in, [code] WikDict'in dosya adlarında kullandığı koddur. */
enum class DictionaryLanguage(private val tag: String, val code: String) {
    BULGARIAN("bg", "bul"),
    CATALAN("ca", "cat"),
    CHINESE("zh", "zho"),
    CZECH("cs", "ces"),
    DANISH("da", "dan"),
    DUTCH("nl", "nld"),
    ENGLISH("en", "eng"),
    ESTONIAN("et", "est"),
    FINNISH("fi", "fin"),
    FRENCH("fr", "fra"),
    GERMAN("de", "deu"),
    GREEK("el", "ell"),
    INDONESIAN("id", "ind"),
    IRISH("ga", "gle"),
    ITALIAN("it", "ita"),
    JAPANESE("ja", "jpn"),
    KURDISH("ku", "kur"),
    LATIN("la", "lat"),
    LITHUANIAN("lt", "lit"),
    MALAGASY("mg", "mlg"),
    NORWEGIAN("no", "nor"),
    POLISH("pl", "pol"),
    PORTUGUESE("pt", "por"),
    RUSSIAN("ru", "rus"),
    SPANISH("es", "spa"),
    SWEDISH("sv", "swe"),
    TURKISH("tr", "tur"),
    ;

    val locale: Locale get() = Locale.forLanguageTag(tag)

    /** Arayüz dilindeki adı. */
    val label: String get() = locale.getDisplayLanguage(AppLanguage.locale).replaceFirstChar { it.titlecase(AppLanguage.locale) }

    companion object {
        fun of(code: String): DictionaryLanguage? = entries.firstOrNull { it.code == code }

        /** Arayüzün dili; WikDict'te yoksa null. */
        val ofApp: DictionaryLanguage? get() = entries.firstOrNull { it.tag == AppLanguage.locale.language }
    }
}
