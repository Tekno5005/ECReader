/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.settings

enum class ThemeMode(val label: String) {
    /** Sistemin açık/koyu ayarını izler. */
    SYSTEM("Sistem"),
    LIGHT("Açık"),
    NIGHT("Gece"),
    SEPIA("Sepya"),
}
