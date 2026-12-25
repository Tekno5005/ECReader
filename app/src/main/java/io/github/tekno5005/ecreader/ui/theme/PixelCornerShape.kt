/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.ui.theme

import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.toRect
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.unit.LayoutDirection

/** Köşesi basamak basamak kesilen dikdörtgen: piksel çizimlerindeki yuvarlak köşe. */
class PixelCornerShape(
    topStart: CornerSize,
    topEnd: CornerSize,
    bottomEnd: CornerSize,
    bottomStart: CornerSize,
) : CornerBasedShape(topStart, topEnd, bottomEnd, bottomStart) {
    constructor(size: CornerSize) : this(size, size, size, size)

    override fun copy(topStart: CornerSize, topEnd: CornerSize, bottomEnd: CornerSize, bottomStart: CornerSize) =
        PixelCornerShape(topStart, topEnd, bottomEnd, bottomStart)

    override fun createOutline(
        size: Size,
        topStart: Float,
        topEnd: Float,
        bottomEnd: Float,
        bottomStart: Float,
        layoutDirection: LayoutDirection,
    ): Outline {
        if (topStart + topEnd + bottomEnd + bottomStart == 0f) return Outline.Rectangle(size.toRect())
        val ltr = layoutDirection == LayoutDirection.Ltr
        val path = Path()
        path.step(0f, 0f, if (ltr) topStart else topEnd, right = 1, down = 1, first = true)
        path.step(size.width, 0f, if (ltr) topEnd else topStart, right = -1, down = 1)
        path.step(size.width, size.height, if (ltr) bottomEnd else bottomStart, right = -1, down = -1)
        path.step(0f, size.height, if (ltr) bottomStart else bottomEnd, right = 1, down = -1)
        path.close()
        return Outline.Generic(path)
    }

    /** ([x], [y]) köşesini üç kare boyunda iki basamakla döner; yön saat yönüdür. */
    private fun Path.step(x: Float, y: Float, radius: Float, right: Int, down: Int, first: Boolean = false) {
        val square = radius / 3
        val points = listOf(0f to 3f, 1f to 3f, 1f to 1f, 3f to 1f, 3f to 0f)
            .map { (dx, dy) -> x + dx * square * right to y + dy * square * down }
        // Köşeye soldan ya da sağdan girildiğine göre sıra ters döner.
        val ordered = if (right == down) points else points.reversed()
        ordered.forEachIndexed { i, (px, py) -> if (first && i == 0) moveTo(px, py) else lineTo(px, py) }
    }

    override fun equals(other: Any?): Boolean = other is PixelCornerShape && topStart == other.topStart &&
        topEnd == other.topEnd && bottomEnd == other.bottomEnd && bottomStart == other.bottomStart

    override fun hashCode(): Int = listOf(topStart, topEnd, bottomEnd, bottomStart).hashCode()
}
