/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.data

import org.json.JSONException
import org.json.JSONObject
import kotlin.math.roundToInt

/**
 * Okunan yer, sayfa olarak. PDF'te gerçek sayfalar; EPUB'da Readium'un konumlarıdır (yaklaşık
 * 1024 karakter), ekran boyutundan ve yazı ayarlarından bağımsız olduğu için sayı değişmez.
 */
data class PageProgress(val page: Int, val count: Int) {
    companion object {
        /**
         * Sayfa sayısı saklanmadan önceki kayıtlar ve eski sürümlü cihazlardan eşitlenenler için
         * konum ile orandan geri hesaplar. Baştaki veya sondaki kayıtta toplam bulunamaz: null.
         */
        fun derive(locator: String, progress: Float): PageProgress? {
            if (locator.startsWith("pdf:")) {
                val parts = locator.split(':')
                val index = parts.getOrNull(1)?.toIntOrNull() ?: return null
                val fraction = parts.getOrNull(2)?.toDoubleOrNull() ?: 0.0
                if (progress <= 0f || progress >= 1f) return null
                return of(index + 1, (index + fraction) / progress)
            }
            return try {
                val locations = JSONObject(locator).optJSONObject("locations") ?: return null
                val position = locations.optInt("position", 0)
                val total = locations.optDouble("totalProgression", 0.0)
                if (position < 2 || total <= 0.0) null else of(position, (position - 1) / total)
            } catch (e: JSONException) {
                null
            }
        }

        private fun of(page: Int, count: Double): PageProgress? =
            count.takeIf { it.isFinite() && it < 10_000_000 }?.roundToInt()
                ?.takeIf { page in 1..it }?.let { PageProgress(page, it) }

        /** Konum listesinden gelen oranın, (sayfa - 1) / toplam, sayfası. */
        fun pageAt(progress: Double, count: Int): Int =
            ((progress * count).roundToInt() + 1).coerceIn(1, count.coerceAtLeast(1))
    }
}
