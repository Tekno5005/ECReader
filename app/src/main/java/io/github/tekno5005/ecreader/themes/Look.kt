/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.themes

import io.github.tekno5005.ecreader.settings.ThemeMode

/** Kütüphanedeki "Tema" menüsünün bir satırı. */
sealed interface Look {
    val label: String
}

data class BuiltInLook(val mode: ThemeMode) : Look {
    override val label get() = mode.label
}

data class ThemeLook(val id: String, override val label: String) : Look
