/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.settings

import androidx.annotation.StringRes
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string

/**
 * Bir dosya türünün sayfa rengi.
 *
 * @param mode sayfanın teması; null = uygulamanınki
 */
enum class PageColor(@param:StringRes private val labelId: Int, val mode: ThemeMode?) {
    THEME(R.string.page_color_theme, null),
    ORIGINAL(R.string.page_color_original, ThemeMode.LIGHT),
    NIGHT(R.string.theme_night, ThemeMode.NIGHT),
    SEPIA(R.string.theme_sepia, ThemeMode.SEPIA),
    ;

    val label: String get() = string(labelId)
}
