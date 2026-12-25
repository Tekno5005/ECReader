/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp

/** Yarı saydam gri; açık, gece ve sepya sayfada seçilir. words.js'teki renkle aynı. */
private val LineColor = Color(0xD9808080)

/** Sözlükteki kelimenin altındaki kesik, yarı saydam çizgi; EPUB'daki karşılığı words.js'tedir. */
internal fun DrawScope.savedWordLine(left: Float, right: Float, y: Float) = drawLine(
    color = LineColor,
    start = Offset(left, y),
    end = Offset(right, y),
    strokeWidth = 1.5.dp.toPx(),
    pathEffect = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 2.dp.toPx())),
)

/** Metnin [place] aralığının altını çizer; satır sonunda bölünen kelimede her satırdaki parçayı. */
internal fun DrawScope.savedWordLine(text: TextLayoutResult, place: IntRange) {
    for (line in text.getLineForOffset(place.first)..text.getLineForOffset(place.last)) {
        val first = text.getBoundingBox(maxOf(place.first, text.getLineStart(line)))
        val last = text.getBoundingBox(minOf(place.last, text.getLineEnd(line, visibleEnd = true) - 1))
        savedWordLine(minOf(first.left, last.left), maxOf(first.right, last.right), text.getLineBaseline(line) + 4.dp.toPx())
    }
}
