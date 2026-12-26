/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.ui.theme.sea

import kotlin.math.floor

/** Denizin yerçekimi, dp/sn². Dalganın hızı da damlanın düşüşü de bundan çıkar; küçük olması dalgaları iri gösterir. */
internal const val GRAVITY = 55f

internal const val TWO_PI = 6.2831855f

/** [from]'dan önce 0, [to]'dan sonra 1; arada yumuşak geçiş. */
internal fun ease(from: Float, to: Float, x: Float): Float {
    val t = ((x - from) / (to - from)).coerceIn(0f, 1f)
    return t * t * (3 - 2 * t)
}

/** [n]'den türeyen, 0 ile 1 arasında hep aynı kalan rastgele sayı. */
internal fun scatter(n: Int): Float {
    var h = n * 374761393
    h = (h xor (h ushr 13)) * 1274126177
    return ((h xor (h ushr 16)) and 0xFFFFFF) / 16777216f
}

/** Bir birimde bir yeni değere yumuşakça geçen gürültü, 0-1. */
internal fun noise(x: Float, seed: Int): Float {
    val cell = floor(x)
    val n = cell.toInt() + seed * 7919
    val t = ease(0f, 1f, x - cell)
    return scatter(n) * (1 - t) + scatter(n + 1) * t
}
