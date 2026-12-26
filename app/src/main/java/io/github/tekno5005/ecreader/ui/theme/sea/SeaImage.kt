/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.ui.theme.sea

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import io.github.tekno5005.ecreader.themes.Sea
import kotlin.math.roundToInt

/**
 * Denizin ekrana basılacak resmi. Biri ekrandayken öbürüne çizilen iki resim dönüşümlü kullanılır.
 *
 * @param size çizim alanı, piksel
 * @param pixel piksel çizimde karenin kenarı; 0 = pürüzsüz
 */
internal class SeaImage(sea: Sea, size: Size, dp: Float, pixel: Int) {
    /** Resmin bir karesinin ekrandaki kenarı. Pürüzsüz çizim yaklaşık 1 dp'lik karelerle yapılıp yumuşakça büyütülür. */
    val cell = if (pixel > 0) pixel else (SMOOTH_CELL * dp).roundToInt().coerceAtLeast(1)

    private val picture = SeaPicture(sea, size.width / dp, size.height / dp, cell / dp, crisp = pixel > 0)

    /** Resmin üst kenarının ekrandaki yeri. */
    val top = picture.top * cell

    private val images = List(2) { ImageBitmap(picture.width, picture.height) }
    private var next = 0

    fun draw(seconds: Double): ImageBitmap {
        picture.draw(seconds)
        val image = images[next]
        next = 1 - next
        image.asAndroidBitmap().setPixels(picture.pixels, 0, picture.width, 0, 0, picture.width, picture.height)
        return image
    }

    private companion object {
        const val SMOOTH_CELL = 0.9f
    }
}
