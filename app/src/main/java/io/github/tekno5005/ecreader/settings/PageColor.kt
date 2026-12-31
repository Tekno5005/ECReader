/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.settings

/**
 * Bir dosya türünün sayfa rengi.
 *
 * @param mode sayfanın teması; null = uygulamanınki
 */
enum class PageColor(val label: String, val mode: ThemeMode?) {
    THEME("Temaya göre", null),
    ORIGINAL("Kendi renginde", ThemeMode.LIGHT),
    NIGHT("Gece", ThemeMode.NIGHT),
    SEPIA("Sepya", ThemeMode.SEPIA),
}
