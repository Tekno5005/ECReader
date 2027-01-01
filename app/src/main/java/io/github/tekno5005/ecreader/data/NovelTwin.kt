/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.data

import io.github.tekno5005.ecreader.convert.EpubWriter
import org.json.JSONException
import org.json.JSONObject

/**
 * Bu cihazda da diğerinde de indirilmiş kitap.
 *
 * @property own bu cihazın dosyasının anahtarı
 * @property others diğer cihazın dosyasının şimdiki ve önceki anahtarları
 * @property complete diğer dosyadaki her bölüm bu cihazın dosyasında da var
 * @property chapters diğer dosyadaki bölüm numarası -> buradaki
 */
class NovelTwin(val own: String, val others: Set<String>, val complete: Boolean, private val chapters: Map<Int, Int>) {

    /** Diğer dosyadaki yerin buradaki karşılığı; o bölüm burada yoksa null. */
    fun place(locator: String): String? {
        val json = try {
            JSONObject(locator)
        } catch (e: JSONException) {
            return locator // içeriği silinmiş kayıt
        }
        val href = json.optString("href")
        val file = href.substringBefore('#')
        // İçindekiler sayfası iki dosyada da aynı yerdedir.
        val number = EpubWriter.chapterNumber(file) ?: return locator
        val here = chapters[number] ?: return null
        if (here == number) return locator
        return json.put("href", EpubWriter.chapterAddress(here) + href.removePrefix(file)).toString()
    }
}
