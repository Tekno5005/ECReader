/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.settings

import androidx.annotation.StringRes
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string

/** Düğme, seçim ve bağlantıların rengi. [light] açık ve sepya, [dark] gece temasında (ARGB). */
enum class AccentColor(@param:StringRes private val labelId: Int, val light: Long, val dark: Long) {
    GRAY(R.string.color_gray, 0xFF5F5F5F, 0xFFBDBDBD),
    BROWN(R.string.color_brown, 0xFF7A4E2D, 0xFFE0B48C),
    BLUE(R.string.color_blue, 0xFF2F5D8A, 0xFF9CC3E8),
    GREEN(R.string.color_green, 0xFF3F6B3A, 0xFFA5CF9E),
    RED(R.string.color_red, 0xFF9A3434, 0xFFEBA3A0),
    PURPLE(R.string.color_purple, 0xFF67478F, 0xFFC9B0EA),
    ;

    val label: String get() = string(labelId)
}
