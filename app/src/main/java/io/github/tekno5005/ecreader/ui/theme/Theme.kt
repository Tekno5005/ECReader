/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.ui.theme

import android.app.Activity
import android.content.res.AssetManager
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toDrawable
import androidx.core.view.WindowCompat
import io.github.tekno5005.ecreader.reader.family
import io.github.tekno5005.ecreader.settings.AccentColor
import io.github.tekno5005.ecreader.settings.BuiltInFont
import io.github.tekno5005.ecreader.settings.MenuText
import io.github.tekno5005.ecreader.settings.ReadingFont
import io.github.tekno5005.ecreader.settings.ThemeMode
import io.github.tekno5005.ecreader.settings.UserFont
import io.github.tekno5005.ecreader.settings.UserFonts
import io.github.tekno5005.ecreader.themes.AppTheme
import io.github.tekno5005.ecreader.themes.ThemeColors
import io.github.tekno5005.ecreader.themes.ThemeCorners
import io.github.tekno5005.ecreader.themes.ThemeFont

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
    selected: Color = accent.copy(alpha = 0.18f).compositeOver(surface),
    text: Color,
    muted: Color,
    line: Color,
    lineSoft: Color,
): ColorScheme {
    return copy(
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
}

private fun lightColors(accent: AccentColor) = lightColorScheme().withPalette(
    accent = Color(accent.light),
    onAccent = Color.White,
    background = LightBackground,
    surface = LightSurface,
    text = LightOnSurface,
    muted = Color(0xFF5E5E5E),
    line = Color(0xFF7D7D7D),
    lineSoft = Color(0xFFD6D6D6),
)

private fun nightColors(accent: AccentColor) = darkColorScheme().withPalette(
    accent = Color(accent.dark),
    onAccent = Color(0xFF1A1A1A),
    background = NightBackground,
    surface = NightSurface,
    text = NightOnSurface,
    muted = Color(0xFFA3A3A3),
    line = Color(0xFF7A7A7A),
    lineSoft = Color(0xFF383838),
)

/** Kâğıt rengi temanın kendisidir; vurgu rengi diğer temalardaki gibi ayardan gelir. */
private fun sepiaColors(accent: AccentColor) = lightColorScheme().withPalette(
    accent = Color(accent.light),
    onAccent = Color.White,
    background = SepiaBackground,
    surface = SepiaSurface,
    text = SepiaOnSurface,
    muted = Color(0xFF76604E),
    line = Color(0xFF94795F),
    lineSoft = Color(0xFFDDCDB0),
)

private fun themeColors(c: ThemeColors) = (if (c.text.isLight()) darkColorScheme() else lightColorScheme()).withPalette(
    accent = c.accent,
    onAccent = c.onAccent,
    background = c.background,
    surface = c.surface,
    selected = c.selected,
    text = c.text,
    muted = c.mutedText,
    line = c.border,
    lineSoft = lerp(c.surface, c.border, 0.5f),
).copy(
    error = c.danger,
    // Kartların zemini; hazır görünümde seçim rengindedir.
    surfaceContainerHighest = c.surface,
)

private fun Color.isLight() = luminance() > 0.5f

private fun shapes(corner: CornerBasedShape) = Shapes(
    extraSmall = corner,
    small = corner,
    medium = corner,
    large = corner,
    extraLarge = corner,
)

/** Keskin köşeler: menü, panel, pencere, kart, çip ve metin kutuları. */
private val SharpShapes = shapes(RoundedCornerShape(0.dp))

private fun shapesOf(theme: AppTheme): Shapes {
    val size = CornerSize(theme.cornerSize.dp)
    return shapes(
        when (theme.corners) {
            ThemeCorners.ROUND -> RoundedCornerShape(size)
            ThemeCorners.CUT -> CutCornerShape(size)
            ThemeCorners.PIXEL -> PixelCornerShape(size)
        },
    )
}

/** Dosyası olan yazı tipleri değişkendir; her kalınlık dosyanın kendi ekseninden gelir. */
@OptIn(ExperimentalTextApi::class)
private fun ThemeFont.family(assets: AssetManager): FontFamily = when (this) {
    ThemeFont.SANS -> FontFamily.SansSerif
    ThemeFont.SERIF -> FontFamily.Serif
    ThemeFont.MONO -> FontFamily.Monospace
    ThemeFont.ROUNDED, ThemeFont.PIXEL -> weights { weight, axis -> Font(file!!, assets, weight, variationSettings = axis) }
}

/** Kullanıcının menüler için seçtiği yazı tipi; null = temanınki. */
@OptIn(ExperimentalTextApi::class)
private fun ReadingFont.menuFamily(assets: AssetManager, userFonts: UserFonts): FontFamily? = when {
    this is BuiltInFont && regular != null -> weights { weight, axis -> Font(regular, assets, weight, variationSettings = axis) }
    this is UserFont && userFonts.hasWeights(this) ->
        weights { weight, axis -> Font(userFonts.file(this), weight, variationSettings = axis) }
    else -> family(assets, userFonts)
}

private fun weights(font: (FontWeight, FontVariation.Settings) -> Font) = FontFamily(
    listOf(FontWeight.Normal, FontWeight.Medium, FontWeight.Bold).map { font(it, FontVariation.Settings(FontVariation.weight(it.weight))) },
)

/** @param family null = telefonun yazı tipi */
private fun Typography.with(family: FontFamily?, size: Float): Typography {
    fun TextStyle.adjusted() = copy(fontFamily = family ?: fontFamily, fontSize = fontSize * size, lineHeight = lineHeight * size)
    return copy(
        displayLarge = displayLarge.adjusted(),
        displayMedium = displayMedium.adjusted(),
        displaySmall = displaySmall.adjusted(),
        headlineLarge = headlineLarge.adjusted(),
        headlineMedium = headlineMedium.adjusted(),
        headlineSmall = headlineSmall.adjusted(),
        titleLarge = titleLarge.adjusted(),
        titleMedium = titleMedium.adjusted(),
        titleSmall = titleSmall.adjusted(),
        bodyLarge = bodyLarge.adjusted(),
        bodyMedium = bodyMedium.adjusted(),
        bodySmall = bodySmall.adjusted(),
        labelLarge = labelLarge.adjusted(),
        labelMedium = labelMedium.adjusted(),
        labelSmall = labelSmall.adjusted(),
    )
}

/**
 * Arayüzün çözülmüş teması (SYSTEM -> LIGHT/NIGHT). Okuyucuda sayfa çevresindeki
 * boşluk gibi arayüz renkleri için kullanılır.
 */
val LocalUiTheme = staticCompositionLocalOf { ThemeMode.LIGHT }

/**
 * Sayfa içeriğine uygulanacak tema. Yalnızca kullanıcı Gece veya Sepya'yı açıkça
 * seçtiyse onu verir; SYSTEM ve LIGHT'ta LIGHT verir, yani sayfa orijinal renkleriyle
 * gösterilir. Sistem karanlık moddayken arayüz koyu olur ama PDF ters çevrilmez.
 * Okuyucuda dosya türünün kendi sayfa rengi seçildiyse onu verir.
 */
val LocalPageTheme = staticCompositionLocalOf { ThemeMode.LIGHT }

/** Kurulu tema; null = uygulamanın kendi görünümü. */
val LocalAppTheme = staticCompositionLocalOf<AppTheme?> { null }

/** Menü yazısının büyütme oranı; [MaterialTheme.typography] buna göre büyütülmüştür. */
val LocalMenuTextSize = staticCompositionLocalOf { 1f }

/** Uygulamanın kendi renkleri. Kurulu tema kitap sayfasına ve çevresine karışmaz; orada bunlar geçerlidir (bkz. [OnPage]). */
val LocalPageColors = staticCompositionLocalOf { lightColors(AccentColor.GRAY) }

/** Kitap sayfasının yerinde duran yazı ve düğmeler, ör. "Kitap açılamadı". */
@Composable
fun OnPage(content: @Composable () -> Unit) = MaterialTheme(colorScheme = LocalPageColors.current, content = content)

/** Ayar değerinden sayfa temasını çıkarır (bkz. [LocalPageTheme]). */
fun pageThemeFor(themeMode: ThemeMode): ThemeMode = when (themeMode) {
    ThemeMode.NIGHT, ThemeMode.SEPIA -> themeMode
    ThemeMode.SYSTEM, ThemeMode.LIGHT -> ThemeMode.LIGHT
}

/** Gezinme düğmelerinin arkasındaki perde; enableEdgeToEdge'in renkleriyle aynıdır. */
private val LightBarScrim = Color(0xE6FFFFFF).toArgb()
private val DarkBarScrim = Color(0x801B1B1B).toArgb()

@Composable
fun ECReaderTheme(
    themeMode: ThemeMode,
    accent: AccentColor,
    theme: AppTheme?,
    menuText: MenuText,
    userFonts: UserFonts,
    /** Arkadaki uygulama görünür kalır. */
    transparentWindow: Boolean = false,
    content: @Composable () -> Unit,
) {
    val resolved = when (themeMode) {
        ThemeMode.SYSTEM -> if (isSystemInDarkTheme()) ThemeMode.NIGHT else ThemeMode.LIGHT
        else -> themeMode
    }
    val pageColors: ColorScheme = remember(resolved, accent) {
        when (resolved) {
            ThemeMode.NIGHT -> nightColors(accent)
            ThemeMode.SEPIA -> sepiaColors(accent)
            else -> lightColors(accent)
        }
    }
    val colors = remember(pageColors, theme) { theme?.let { themeColors(it.colors) } ?: pageColors }
    val shapes = remember(theme) { theme?.let(::shapesOf) ?: SharpShapes }
    val assets = LocalContext.current.assets
    val typography = remember(assets, theme, menuText) {
        Typography().with(menuText.font.menuFamily(assets, userFonts) ?: theme?.font?.family(assets), menuText.size.toFloat())
    }
    val darkIcons = if (theme != null) !theme.colors.text.isLight() else resolved != ThemeMode.NIGHT

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as Activity).window
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = darkIcons
                isAppearanceLightNavigationBars = darkIcons
            }
            // Android 10'dan önce düğmelerin arkasındaki perdeyi sistem ayarlamaz; enableEdgeToEdge rengini telefonun
            // açık/koyu ayarına göre bir kez koyar, uygulamanın teması ondan farklı olabilir.
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                @Suppress("DEPRECATION")
                window.navigationBarColor = if (darkIcons) LightBarScrim else DarkBarScrim
            }
            // Ekranlar arasında geçerken altta pencerenin rengi görünür.
            if (!transparentWindow) window.setBackgroundDrawable(colors.background.toArgb().toDrawable())
        }
    }

    androidx.compose.runtime.CompositionLocalProvider(
        LocalUiTheme provides resolved,
        LocalPageTheme provides pageThemeFor(themeMode),
        LocalAppTheme provides theme,
        LocalPageColors provides pageColors,
        LocalMenuTextSize provides menuText.size.toFloat(),
    ) {
        MaterialTheme(colorScheme = colors, shapes = shapes, typography = typography, content = content)
    }
}
