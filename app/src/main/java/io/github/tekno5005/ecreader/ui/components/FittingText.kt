/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.ui.components

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import io.github.tekno5005.ecreader.ui.theme.LocalMenuTextSize

/**
 * Yeri büyüyemeyen tek satırlık yazı, ör. üst çubuğun başlığı. Menü yazısı büyütülünce sığmazsa özgün boyutuna kadar
 * küçülür; o boyutta da sığmıyorsa sonu kesilir.
 */
@Composable
fun FittingText(text: String, modifier: Modifier = Modifier, color: Color = Color.Unspecified, style: TextStyle = LocalTextStyle.current) {
    val size = LocalMenuTextSize.current
    Text(
        text,
        modifier = modifier,
        color = color,
        style = style,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        autoSize = if (size > 1f) TextAutoSize.StepBased(minFontSize = style.fontSize / size, maxFontSize = style.fontSize) else null,
    )
}
