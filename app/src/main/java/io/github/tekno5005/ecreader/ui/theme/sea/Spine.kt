/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.ui.theme.sea

import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin

/**
 * Kıvrılan dalganın orta çizgisi: 0 dalganın dibi, 1 tepesi. Dipte dimdik başlar, yukarı çıktıkça ileri döner;
 * [bend] suyun her noktasını bu çizgiye göre taşır.
 */
internal class Spine {
    private val lineX = FloatArray(PARTS + 1)
    private val lineY = FloatArray(PARTS + 1)
    private val sines = FloatArray(PARTS + 1)
    private val cosines = FloatArray(PARTS + 1)

    /** Bükülme yarıçapının tersi. */
    private val curvature = FloatArray(PARTS + 1)

    /**
     * @param turn tepenin dikeyden ne kadar döndüğü, radyan
     * @param power büyüdükçe dönüş dipten tepeye kayar
     */
    fun shape(length: Float, turn: Float, power: Float) {
        val step = END / PARTS
        var x = 0f
        var y = 0f
        for (i in 0..PARTS) {
            val at = i * step
            val angle = turn * at.pow(power)
            lineX[i] = x * length
            lineY[i] = y * length
            sines[i] = sin(angle)
            cosines[i] = cos(angle)
            // Dibe yakın yerde sıkıştırma başlamaz; yüzey orada kırık durmaz.
            curvature[i] = turn * power * at.pow(power - 1) / length * ease(0f, 0.4f, at)
            val middle = turn * (at + step / 2).pow(power)
            x += sin(middle) * step
            y += cos(middle) * step
        }
    }

    /** [bend]'in sonucu, omurganın dibine göre. */
    var x = 0f
        private set
    var y = 0f
        private set

    /**
     * Bükülmeden önce [at] yüksekliğinde ve omurganın [aside] kadar ilerisinde duran noktanın yeni yeri.
     * Kıvrımın içinde kalan yan sıkışır, dışında kalan açılır; böylece su kendi üstüne katlanmaz.
     */
    fun bend(at: Float, aside: Float) {
        val place = at.coerceIn(0f, END) / END * PARTS
        val i = place.toInt().coerceAtMost(PARTS - 1)
        val t = place - i
        fun mix(values: FloatArray) = values[i] + (values[i + 1] - values[i]) * t
        val out = if (aside > 0) aside / (1 + aside * mix(curvature)) else aside
        x = mix(lineX) + out * mix(cosines)
        y = mix(lineY) - out * mix(sines)
    }

    private companion object {
        const val PARTS = 40

        /** Tepenin biraz üstü: parabolle bulunan tepe, en yüksek düğümün az altında kalabilir. */
        const val END = 1.05f
    }
}
