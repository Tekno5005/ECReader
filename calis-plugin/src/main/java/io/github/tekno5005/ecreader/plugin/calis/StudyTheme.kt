/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugin.calis

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import io.github.tekno5005.ecreader.plugin.api.StudyColors

internal val StudyColors.isDark: Boolean get() = Color(background).luminance() < 0.5f

/** ECReader'ın renkleri ve keskin köşeleri. Tanımsız bırakılan rol Material'ın mor tonuna düşerdi. */
@Composable
internal fun StudyTheme(c: StudyColors, content: @Composable () -> Unit) {
    val accent = Color(c.accent)
    val onAccent = Color(c.onAccent)
    val background = Color(c.background)
    val surface = Color(c.surface)
    val text = Color(c.text)
    val muted = Color(c.mutedText)
    val border = Color(c.border)
    val selected = accent.copy(alpha = 0.18f).compositeOver(surface)
    val corner = RoundedCornerShape(0.dp)
    MaterialTheme(
        colorScheme = (if (c.isDark) darkColorScheme() else lightColorScheme()).copy(
            primary = accent,
            onPrimary = onAccent,
            primaryContainer = selected,
            onPrimaryContainer = text,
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
            surfaceTint = surface,
            surfaceContainer = surface,
            surfaceContainerHigh = surface,
            surfaceContainerHighest = selected,
            surfaceContainerLow = surface,
            surfaceContainerLowest = surface,
            outline = border,
            outlineVariant = border,
            error = Color(c.error),
        ),
        shapes = Shapes(corner, corner, corner, corner, corner),
        content = content,
    )
}
