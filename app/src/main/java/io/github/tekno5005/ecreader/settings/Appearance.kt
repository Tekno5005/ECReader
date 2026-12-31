/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.settings

import io.github.tekno5005.ecreader.themes.AppTheme

/** İlk ekranın çizilmesi için gereken ayarların hepsi. */
data class Appearance(
    val themeMode: ThemeMode,
    val accent: AccentColor,
    /** Kurulu tema; null = uygulamanın kendi görünümü. */
    val theme: AppTheme?,
    val menuText: MenuText,
    val orientation: ScreenOrientation,
)
