/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.settings

import androidx.annotation.StringRes
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string

enum class ThemeMode(@param:StringRes private val labelId: Int) {
    /** Sistemin açık/koyu ayarını izler. */
    SYSTEM(R.string.theme_system),
    LIGHT(R.string.theme_light),
    NIGHT(R.string.theme_night),
    SEPIA(R.string.theme_sepia),
    ;

    val label: String get() = string(labelId)
}
