/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.tekno5005.ecreader.ui.theme.LocalAppTheme

/** Menü ve ayar kutularının çerçevesi; uygulamanın kendi görünümünde incedir. */
@Composable
fun menuBorder(): BorderStroke = cardBorder() ?: BorderStroke(1.dp, MaterialTheme.colorScheme.outline)

/** Kart ve pencerelerin çerçevesi; uygulamanın kendi görünümünde yoktur (null). */
@Composable
fun cardBorder(): BorderStroke? {
    val width = LocalAppTheme.current?.borderWidth ?: 0f
    // Compose 0 genişliği "en ince çizgi" sayar.
    return if (width > 0f) BorderStroke(width.dp, MaterialTheme.colorScheme.outline) else null
}

@Composable
fun Modifier.dialogBorder(): Modifier = cardBorder()?.let { border(it, MaterialTheme.shapes.extraLarge) } ?: this
