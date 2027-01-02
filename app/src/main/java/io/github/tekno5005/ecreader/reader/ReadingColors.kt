/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import io.github.tekno5005.ecreader.settings.ThemeMode
import io.github.tekno5005.ecreader.ui.theme.NightBackground
import io.github.tekno5005.ecreader.ui.theme.SepiaBackground

/**
 * PDF sayfalarına çizim sırasında uygulanan renk filtresi. Bitmap'ler yeniden
 * render edilmez, bu yüzden tema anında değişir.
 *
 * Gece: ters çevirme; beyaz -> #181818, siyah -> #D9D4CE (saf siyah/beyaz göz yorar).
 * Sepya: her kanal doğrusal eşlenir; beyaz -> #F4ECD8, siyah -> #5B4636.
 */
fun pageColorFilter(mode: ThemeMode): ColorFilter? = when (mode) {
    ThemeMode.NIGHT -> NightFilter
    ThemeMode.SEPIA -> SepiaFilter
    else -> null
}

/** Kendi rengindeki sayfanın çevresi arayüzü izler (sistem karanlıksa koyu), Gece ve Sepya sayfanınki sayfayı. */
fun themeAroundPage(page: ThemeMode, ui: ThemeMode): ThemeMode = if (page == ThemeMode.LIGHT) ui else page

/** Sayfalar arasındaki boşluğun ve henüz render edilmemiş sayfanın rengi. */
fun readerBackground(mode: ThemeMode): Color = when (mode) {
    ThemeMode.NIGHT -> NightBackground
    ThemeMode.SEPIA -> SepiaBackground.copy(red = SepiaBackground.red * 0.94f, green = SepiaBackground.green * 0.94f, blue = SepiaBackground.blue * 0.94f)
    else -> Color(0xFFE6E4E1)
}

fun pagePlaceholder(mode: ThemeMode): Color = when (mode) {
    ThemeMode.NIGHT -> Color(0xFF181818)
    ThemeMode.SEPIA -> SepiaBackground
    else -> Color.White
}

/** Sayfanın kenarındaki küçük yazıların rengi. */
fun pageInk(mode: ThemeMode): Color = when (mode) {
    ThemeMode.NIGHT -> Color(0xFFA3A3A3)
    ThemeMode.SEPIA -> Color(0xFF76604E)
    else -> Color(0xFF5E5E5E)
}

private fun linearFilter(dark: Triple<Float, Float, Float>, light: Triple<Float, Float, Float>): ColorFilter {
    // out = in * (light - dark) / 255 + dark
    fun a(d: Float, l: Float) = (l - d) / 255f
    return ColorFilter.colorMatrix(
        ColorMatrix(
            floatArrayOf(
                a(dark.first, light.first), 0f, 0f, 0f, dark.first,
                0f, a(dark.second, light.second), 0f, 0f, dark.second,
                0f, 0f, a(dark.third, light.third), 0f, dark.third,
                0f, 0f, 0f, 1f, 0f,
            ),
        ),
    )
}

// Gece için "koyu" uç beyaza karşılık gelir: siyah metin açık renge döner.
private val NightFilter = linearFilter(
    dark = Triple(217f, 212f, 206f),
    light = Triple(24f, 24f, 24f),
)

private val SepiaFilter = linearFilter(
    dark = Triple(91f, 70f, 54f),
    light = Triple(244f, 236f, 216f),
)
