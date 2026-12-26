/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.ui.theme.sea

import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

/**
 * Şekilleri kenarlarından boyayan ızgara. Her kenar, altında kalan karelere kapladığı alan kadar işaretli değer bırakır;
 * sütunlar yukarıdan aşağı toplanınca karenin ne kadarının kaç şeklin içinde olduğu çıkar.
 *
 * Bir sıradaki bütün su katmanları tek toplamda birleşir: toplam 3 ise nokta üçüncü katmanın içindedir. Bu yüzden katman
 * sayısı arttıkça yalnızca kenarlar çoğalır, boyama bir kez yapılır; aynı işin `Path` ile çizimi birkaç kat uzun sürüyordu.
 *
 * @param mirrored sağı solu değişmiş çizim
 */
internal class CoverageGrid(val width: Int, val height: Int, private val mirrored: Boolean) {
    val water = FloatArray(width * (height + 2))
    val foam = FloatArray(width * (height + 2))

    /** Bu satırdan sonrası görünmez; öndeki sıra nasılsa örtecek. Yeni şekillerden önce ayarlanır. */
    var visible = height
        set(value) {
            field = value.coerceIn(0, height)
        }

    /** Kenar değen satırlar. */
    private var first = height
    private var last = -1

    /**
     * Sağa giden kenar altını doldurur, sola giden boşaltır; ekranda saat yönünde dönen kapalı şeklin içi 1 olur.
     * Izgaranın yanlarından taşan bölüm atılır, üstünden ve altından taşan kenara çekilir.
     */
    fun edge(to: FloatArray, x0: Float, y0: Float, x1: Float, y1: Float, weight: Float = 1f) {
        // Aynada kenarın uçları da yer değiştirir; sağa giden yine sağa gider.
        if (mirrored) addEdge(to, width - x1, y1, width - x0, y0, weight) else addEdge(to, x0, y0, x1, y1, weight)
    }

    private fun addEdge(to: FloatArray, x0: Float, y0: Float, x1: Float, y1: Float, weight: Float) {
        if (x0 == x1) return
        val right = x1 > x0
        val fromX = if (right) x0 else x1
        val toX = if (right) x1 else x0
        val top = min(y0, y1)
        if (toX <= 0f || fromX >= width || top >= visible) return
        val bottom = max(y0, y1)
        first = min(first, top.toInt().coerceAtLeast(0))
        last = max(last, min(bottom.toInt(), height) + 1)
        val slope = (y1 - y0) / (x1 - x0)
        val direction = if (right) weight else -weight
        var x = max(fromX, 0f)
        var y = (if (right) y0 else y1) + slope * (x - fromX)
        val end = min(toX, width.toFloat())
        val inside = top >= 0f && bottom <= height
        var column = x.toInt()
        while (x < end) {
            val nextX = min(column + 1f, end)
            val nextY = y + slope * (nextX - x)
            if (inside) {
                column(to, column, y, nextY, (nextX - x) * direction)
            } else {
                column(to, column, y.coerceIn(0f, height.toFloat()), nextY.coerceIn(0f, height.toFloat()), (nextX - x) * direction)
            }
            x = nextX
            y = nextY
            column++
        }
    }

    /** Kenarın tek sütun içindeki parçası; [amount] sütunun kapladığı genişliğidir. */
    private fun column(to: FloatArray, x: Int, y0: Float, y1: Float, amount: Float) {
        val top = min(y0, y1)
        val bottom = max(y0, y1)
        val from = top.toInt()
        var at = from * width + x
        if (bottom <= from + 1) {
            val below = (top + bottom) / 2 - from
            to[at] += amount * (1 - below)
            to[at + width] += amount * below
            return
        }
        // Birden çok satırı kesen parça: her satıra, o satırın sonuna kadar biriken alanın farkı yazılır.
        val perRow = 1 / (bottom - top)
        var covered = 0f
        for (row in from until ceil(bottom).toInt()) {
            val enter = max(top, row.toFloat()) - row
            val leave = min(bottom, row + 1f) - row
            val before = (row + enter - top) * perRow
            val after = (row + leave - top) * perRow
            // Satırın içinde kenarın üstünde kalan pay azalır, bittiği yerden sonrası bütünüyle içeridedir.
            val filled = (before + after) / 2 * (leave - enter) + after * (1 - leave)
            to[at] += amount * (filled - covered)
            covered = filled
            at += width
        }
        to[at] += amount * (1 - covered)
    }

    /**
     * Biriken şekilleri [pixels]'in üstüne boyar ve ızgarayı boşaltır.
     *
     * @param tones su katmanlarının renkleri, ARGB
     * @param crisp kenarlar yumuşatılmaz, her kare tek renk olur
     */
    fun paint(pixels: IntArray, tones: IntArray, foamColor: Int, crisp: Boolean) {
        waterSum.fill(0f)
        foamSum.fill(0f)
        settled.fill(false)
        for (y in first until visible) paintRow(y, pixels, tones, foamColor, crisp)
        if (last >= first) {
            water.fill(0f, first * width, (last + 1) * width)
            foam.fill(0f, first * width, (last + 1) * width)
        }
        first = height
        last = -1
    }

    // Sütunların o satıra kadarki toplamı.
    private val waterSum = FloatArray(width)
    private val foamSum = FloatArray(width)

    /** Sütunun son boyanan karesi bütünüyle suyun ya da köpüğün içindeydi; altında kenar yoksa sonraki de aynı renktir. */
    private val settled = BooleanArray(width)

    private fun paintRow(y: Int, pixels: IntArray, tones: IntArray, foamColor: Int, crisp: Boolean) {
        val water = water
        val foam = foam
        val settled = settled
        var at = y * width
        for (x in 0 until width) {
            val moreWater = water[at]
            val moreFoam = foam[at]
            if (settled[x] && moreWater == 0f && moreFoam == 0f) {
                pixels[at] = pixels[at - width]
                at++
                continue
            }
            waterSum[x] += moreWater
            foamSum[x] += moreFoam
            val depth = waterSum[x]
            val white = foamSum[x]
            settled[x] = depth >= 1 - EMPTY
            if (depth > EMPTY || white > EMPTY) {
                pixels[at] = if (crisp) crispColor(pixels[at], tones, foamColor, depth, white) else smoothColor(pixels[at], tones, foamColor, depth, white)
            }
            at++
        }
    }

    private fun crispColor(under: Int, tones: IntArray, foamColor: Int, depth: Float, white: Float) = when {
        white >= 0.5f -> foamColor
        depth >= 0.5f -> tones[(depth - 0.5f).toInt().coerceAtMost(tones.size - 1)]
        else -> under
    }

    private fun smoothColor(under: Int, tones: IntArray, foamColor: Int, depth: Float, white: Float): Int {
        val body = if (depth < 1 - EMPTY) {
            if (depth <= EMPTY) under else over(under, tones[0], depth)
        } else {
            val tone = (depth - 1).coerceIn(0f, tones.size - 1f)
            val i = tone.toInt()
            if (tone - i < EMPTY) tones[i] else mix(tones[i], tones[i + 1], tone - i)
        }
        return if (white <= EMPTY) body else over(body, foamColor, min(white, 1f))
    }

    /** Opak [color], [alpha] kadar örterek [under]'ın üstüne gelir; altı boşsa sonuç yarı saydam kalır. */
    private fun over(under: Int, color: Int, alpha: Float): Int {
        val underAlpha = (under ushr 24) / 255f
        if (underAlpha == 1f) return mix(under, color, alpha)
        val total = alpha + underAlpha * (1 - alpha)
        val share = alpha / total
        return ((total * 255 + 0.5f).toInt() shl 24) or (mix(under, color, share) and 0xFFFFFF)
    }

    private fun mix(a: Int, b: Int, t: Float): Int {
        val f = (t * 256).toInt()
        val redBlue = (a and 0xFF00FF) + ((((b and 0xFF00FF) - (a and 0xFF00FF)) * f) shr 8) and 0xFF00FF
        val green = (a and 0x00FF00) + ((((b and 0x00FF00) - (a and 0x00FF00)) * f) shr 8) and 0x00FF00
        return 0xFF000000.toInt() or redBlue or green
    }

    private companion object {
        /** Toplama yuvarlamasından kalanlar bunun altındadır. */
        const val EMPTY = 1 / 256f
    }
}
