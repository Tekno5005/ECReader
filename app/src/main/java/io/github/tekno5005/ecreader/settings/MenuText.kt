/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.settings

import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string

/** Menülerin, kütüphanenin, panellerin ve pencerelerin yazısı. Kitap sayfasınınki [ReadingStyle] ile ayrıca seçilir. */
data class MenuText(
    /** [ThemeOwnFont] dışındaki her seçim kurulu temanın yazı tipinin yerine geçer. */
    val font: ReadingFont = ThemeOwnFont,
    /** Çarpan; 1.0 = özgün boyut. */
    val size: Double = 1.0,
) {
    companion object {
        const val MIN_SIZE = 0.8
        const val MAX_SIZE = 1.5

        /** Kullanıcının eklediklerinden önce listelenenler. Readium ile gelenler yalnızca kitap sayfasında çizilebilir. */
        val FONTS: List<ReadingFont> = listOf(
            ThemeOwnFont,
            BuiltInFont.LITERATA,
            BuiltInFont.LORA,
            BuiltInFont.SOURCE_SERIF,
            BuiltInFont.ATKINSON,
            BuiltInFont.COMFORTAA,
            BuiltInFont.SERIF,
            BuiltInFont.SANS,
            BuiltInFont.MONO,
        )
    }
}

/** Kurulu temanın yazı tipi; uygulamanın kendi görünümünde telefonunki. Kitap sayfası için seçilmez. */
data object ThemeOwnFont : ReadingFont {
    override val id get() = "theme"
    override val label get() = string(R.string.default_choice)
    override val css get() = null
}
