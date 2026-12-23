/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import io.github.tekno5005.ecreader.settings.ThemeMode

/**
 * Material'ın bütün renk rollerini temanın birkaç rengine bağlar. Tanımsız bırakılan her rol
 * Material'ın hazır mor tonuna düşer; menü ve panellerin farklı renkte görünmesinin nedeni buydu.
 * Cihazın dinamik renkleri bilerek kullanılmaz.
 */
private fun ColorScheme.withPalette(
    accent: Color,
    onAccent: Color,
    background: Color,
    surface: Color,
    text: Color,
    muted: Color,
    line: Color,
    lineSoft: Color,
    selected: Color,
): ColorScheme = copy(
    primary = accent,
    onPrimary = onAccent,
    primaryContainer = selected,
    onPrimaryContainer = text,
    inversePrimary = selected,
    secondary = accent,
    onSecondary = onAccent,
    secondaryContainer = selected,
    onSecondaryContainer = text,
    tertiary = accent,
    onTertiary = onAccent,
    tertiaryContainer = selected,
    onTertiaryContainer = text,
    background = background,
    onBackground = text,
    surface = surface,
    onSurface = text,
    surfaceVariant = selected,
    onSurfaceVariant = muted,
    // Yükseklik rengi değiştirmez: düz yüzeyler.
    surfaceTint = surface,
    inverseSurface = text,
    inverseOnSurface = surface,
    outline = line,
    outlineVariant = lineSoft,
    surfaceBright = surface,
    surfaceDim = background,
    surfaceContainer = surface,
    surfaceContainerHigh = surface,
    surfaceContainerHighest = selected,
    surfaceContainerLow = surface,
    surfaceContainerLowest = surface,
)

private val LightColors = lightColorScheme().withPalette(
    accent = LightPrimary,
    onAccent = Color.White,
    background = LightBackground,
    surface = LightSurface,
    text = LightOnSurface,
    muted = Color(0xFF665D55),
    line = Color(0xFF85796E),
    lineSoft = Color(0xFFDCD3CA),
    selected = Color(0xFFEFE3D8),
)

private val NightColors = darkColorScheme().withPalette(
    accent = NightPrimary,
    onAccent = Color(0xFF2B1A0C),
    background = NightBackground,
    surface = NightSurface,
    text = NightOnSurface,
    muted = Color(0xFFA79F97),
    line = Color(0xFF7D756E),
    lineSoft = Color(0xFF3A3633),
    selected = Color(0xFF3B3028),
)

private val SepiaColors = lightColorScheme().withPalette(
    accent = SepiaPrimary,
    onAccent = Color.White,
    background = SepiaBackground,
    surface = SepiaSurface,
    text = SepiaOnSurface,
    muted = Color(0xFF76604E),
    line = Color(0xFF94795F),
    lineSoft = Color(0xFFDDCDB0),
    selected = Color(0xFFEBDCBD),
)

/** Keskin köşeler: menü, panel, pencere, kart, çip ve metin kutuları. */
private val Square = RoundedCornerShape(0.dp)
private val SharpShapes = Shapes(
    extraSmall = Square,
    small = Square,
    medium = Square,
    large = Square,
    extraLarge = Square,
)

/**
 * Arayüzün çözülmüş teması (SYSTEM -> LIGHT/NIGHT). Okuyucuda sayfa çevresindeki
 * boşluk gibi arayüz renkleri için kullanılır.
 */
val LocalUiTheme = staticCompositionLocalOf { ThemeMode.LIGHT }

/**
 * Sayfa içeriğine uygulanacak tema. Yalnızca kullanıcı Gece veya Sepya'yı açıkça
 * seçtiyse onu verir; SYSTEM ve LIGHT'ta LIGHT verir, yani sayfa orijinal renkleriyle
 * gösterilir. Sistem karanlık moddayken arayüz koyu olur ama PDF ters çevrilmez.
 */
val LocalPageTheme = staticCompositionLocalOf { ThemeMode.LIGHT }

/** Ayar değerinden sayfa temasını çıkarır (bkz. [LocalPageTheme]). */
fun pageThemeFor(themeMode: ThemeMode): ThemeMode = when (themeMode) {
    ThemeMode.NIGHT, ThemeMode.SEPIA -> themeMode
    ThemeMode.SYSTEM, ThemeMode.LIGHT -> ThemeMode.LIGHT
}

@Composable
fun ECReaderTheme(themeMode: ThemeMode, content: @Composable () -> Unit) {
    val resolved = when (themeMode) {
        ThemeMode.SYSTEM -> if (isSystemInDarkTheme()) ThemeMode.NIGHT else ThemeMode.LIGHT
        else -> themeMode
    }
    val colors: ColorScheme = when (resolved) {
        ThemeMode.NIGHT -> NightColors
        ThemeMode.SEPIA -> SepiaColors
        else -> LightColors
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = resolved != ThemeMode.NIGHT
                isAppearanceLightNavigationBars = resolved != ThemeMode.NIGHT
            }
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(
        LocalUiTheme provides resolved,
        LocalPageTheme provides pageThemeFor(themeMode),
    ) {
        MaterialTheme(colorScheme = colors, shapes = SharpShapes, content = content)
    }
}
