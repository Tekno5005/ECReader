/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.ui.theme

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import io.github.tekno5005.ecreader.settings.ThemeMode

private val LightColors = lightColorScheme(
    primary = LightPrimary,
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
)

private val NightColors = darkColorScheme(
    primary = NightPrimary,
    background = NightBackground,
    onBackground = NightOnSurface,
    surface = NightSurface,
    onSurface = NightOnSurface,
)

private val SepiaColors = lightColorScheme(
    primary = SepiaPrimary,
    background = SepiaBackground,
    onBackground = SepiaOnSurface,
    surface = SepiaSurface,
    onSurface = SepiaOnSurface,
    surfaceVariant = SepiaSurface,
    onSurfaceVariant = SepiaOnSurface,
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
        MaterialTheme(colorScheme = colors, content = content)
    }
}
