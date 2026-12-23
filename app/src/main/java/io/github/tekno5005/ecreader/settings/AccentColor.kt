/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.settings

/** Düğme, seçim ve bağlantıların rengi. [light] açık ve sepya, [dark] gece temasında (ARGB). */
enum class AccentColor(val label: String, val light: Long, val dark: Long) {
    GRAY("Gri", 0xFF5F5F5F, 0xFFBDBDBD),
    BROWN("Kahverengi", 0xFF7A4E2D, 0xFFE0B48C),
    BLUE("Mavi", 0xFF2F5D8A, 0xFF9CC3E8),
    GREEN("Yeşil", 0xFF3F6B3A, 0xFFA5CF9E),
    RED("Kırmızı", 0xFF9A3434, 0xFFEBA3A0),
    PURPLE("Mor", 0xFF67478F, 0xFFC9B0EA),
}
