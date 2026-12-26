/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.ui.theme.sea

import androidx.compose.ui.graphics.toArgb
import io.github.tekno5005.ecreader.themes.Sea
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * Denizi verilen andaki hâliyle [pixels]'e çizer; ekrana büyütülerek basılır.
 *
 * @param screenWidth ekranın genişliği, dp
 * @param screenHeight ekranın yüksekliği, dp
 * @param cell resmin bir karesinin kenarı, dp
 * @param crisp piksel çizim: kenarlar yumuşatılmaz, en ince çizgi bir karedir
 */
internal class SeaPicture(sea: Sea, screenWidth: Float, screenHeight: Float, private val cell: Float, private val crisp: Boolean) {
    /** Resmin üst kenarının ekrandaki yeri, kare sayısıyla. */
    val top: Int

    val width = ceil(screenWidth / cell).toInt()
    val height: Int

    private val rows: List<SeaRow>
    private val tones = sea.rows.map { row -> IntArray(row.water.size) { row.water[it].toArgb() } }
    private val foams = sea.rows.map { it.foam.toArgb() }
    private val grid: CoverageGrid

    /** Akış çizgilerinin en az aralığı, kare. Piksel çizimde kare iri olduğundan çizgiler daha seyrek durur. */
    private val lineGap = if (crisp) 5f else 3.2f

    /** ARGB; denizin dışı saydamdır. */
    val pixels: IntArray

    init {
        val horizon = screenHeight * (1 - sea.level)
        val bases = sea.rows.map { horizon + (screenHeight - horizon) * 0.95f * it.scale }
        // Büyük dalga kabarırken adındaki yükseklikten biraz taşar, damlalar daha da yukarı çıkar.
        val highest = bases.zip(sea.rows) { base, row -> base - 1.7f * sea.height * row.scale }.min()
        top = max(0, floor(highest / cell).toInt())
        height = max(1, ceil(screenHeight / cell).toInt() - top)
        val swells = SeaRow.swells(sea)
        rows = List(Sea.ROWS) { SeaRow(it, sea, swells, screenWidth, bases[it] - top * cell, screenHeight - horizon, cell) }
        grid = CoverageGrid(width, height, mirrored = sea.wind < 0)
        pixels = IntArray(width * height)
    }

    fun draw(time: Double) {
        pixels.fill(0)
        rows.forEach { it.moveTo(time) }
        rows.forEachIndexed { i, row ->
            grid.visible = rows.getOrNull(i + 1)?.let { ceil(it.y[0].max()).toInt() + 1 } ?: height
            for (layer in 0 until row.tones) addWater(row, layer)
            addLines(row, i)
            addFoam(row)
            row.breakers.forEach { if (it.curling) addSplash(row, it) }
            grid.paint(pixels, tones[i], foams[i], crisp)
        }
    }

    /** dp'yi kareye çevirir; [scale] sıranın büyüklüğüdür. Piksel çizimde bir kareden ince olmaz. */
    private fun thickness(dp: Float, scale: Float) = (dp * scale / cell).let { if (crisp) max(1f, it) else it }

    // ------------------------------------------------------------------ su

    private fun addWater(row: SeaRow, layer: Int) {
        val x = row.x[layer]
        val y = row.y[layer]
        for (m in 1 until row.columns) grid.edge(grid.water, x[m - 1], y[m - 1], x[m], y[m])
    }

    /** Yüzey çizgisi ile katmanların arasında, yer yer incelip kaybolan akış çizgileri. */
    private fun addLines(row: SeaRow, index: Int) {
        addLine(row, 0) { thickness(2.2f, row.scale) }
        val widest = thickness(1.2f, row.scale)
        var above = 0
        for (layer in 1 until row.tones) {
            // Uzaktaki sıralarda ve sıkışan ön yüzde çizgiler birbirine yapışmasın.
            if (row.restDepth(layer) - row.restDepth(above) < lineGap) continue
            val upper = above
            addLine(row, layer) { m ->
                val gap = hypot(row.x[layer][m] - row.x[upper][m], row.y[layer][m] - row.y[upper][m])
                widest * ease(0.3f, 0.42f, noise(row.rest(m) / LINE_LENGTH + layer * 17.3f, index * 13 + layer)) *
                    ease(0.6f * lineGap, lineGap, gap)
            }
            above = layer
        }
    }

    private inline fun addLine(row: SeaRow, layer: Int, width: (Int) -> Float) {
        val x = row.x[layer]
        val y = row.y[layer]
        var upX = 0f
        var upY = 0f
        var downX = 0f
        var downY = 0f
        var wasVisible = false
        for (m in 0 until row.columns) {
            val before = max(m - 1, 0)
            val after = (m + 1).coerceAtMost(row.columns - 1)
            val alongX = x[after] - x[before]
            val alongY = y[after] - y[before]
            val thickness = width(m)
            val half = thickness / 2 / max(hypot(alongX, alongY), 1e-4f)
            val nextUpX = x[m] + alongY * half
            val nextUpY = y[m] - alongX * half
            val nextDownX = x[m] - alongY * half
            val nextDownY = y[m] + alongX * half
            val visible = thickness > 0f
            if (m > 0 && (visible || wasVisible)) {
                grid.edge(grid.foam, upX, upY, nextUpX, nextUpY)
                grid.edge(grid.foam, downX, downY, nextDownX, nextDownY, -1f)
            }
            wasVisible = visible
            upX = nextUpX
            upY = nextUpY
            downX = nextDownX
            downY = nextDownY
        }
    }

    // ------------------------------------------------------------------ köpük

    private fun addFoam(row: SeaRow) {
        val x = row.x[0]
        val y = row.y[0]
        for (m in 1 until row.columns) {
            if (row.foam[m - 1] == 0f && row.foam[m] == 0f) continue
            val from = row.layerAt(row.foam[m - 1])
            val to = row.layerAt(row.foam[m])
            grid.edge(grid.foam, x[m - 1], y[m - 1], x[m], y[m])
            grid.edge(
                grid.foam,
                row.between(row.x, m - 1, from), row.between(row.y, m - 1, from),
                row.between(row.x, m, to), row.between(row.y, m, to),
                -1f,
            )
        }
    }

    private fun addSplash(row: SeaRow, breaker: Breaker) {
        val size = breaker.height * row.scale / cell
        if (size * cell > SMALLEST_CLAW) addClaws(row, breaker, size)
        addBubbles(row, breaker, size)
        for (drop in breaker.drops) {
            val age = breaker.secondsSince(drop.born)
            if (age < 0) continue
            val y = drop.y + drop.speedY * age - GRAVITY * age * age / 2
            if (y < -0.1f * breaker.height) continue
            addDrop(row.gridX(drop.x + drop.speedX * age), row.gridY(y), drop.size * row.scale / cell)
        }
    }

    /** Kıvrılan dudağın kenarından uzanan köpük parmakları. */
    private fun addClaws(row: SeaRow, breaker: Breaker, size: Float) {
        val grown = ease(-0.12f, 0.3f, breaker.age) * (1 - ease(0.6f, 0.85f, breaker.age))
        if (grown == 0f) return
        for (i in 0 until CLAWS) {
            val a = scatter(breaker.seed + i * 3)
            val b = scatter(breaker.seed + i * 3 + 1)
            val c = scatter(breaker.seed + i * 3 + 2)
            // 0 dudağın ucu, 1 dalganın sırtı; sırta doğru kısalırlar.
            val back = (i + 0.7f * a) / CLAWS
            val length = size * (0.1f + 0.13f * c) * (1 - 0.6f * back) * grown
            val place = breaker.crest + breaker.length * (0.025f - 0.2f * back)
            addClaw(row, place, breaker.length * 0.006f, -0.75f + 0.35f * b, 1.7f + 0.8f * a, length)
            if (b > 0.35f) addClaw(row, place, breaker.length * 0.006f, -0.1f + 0.4f * a, 1.2f, length * 0.7f)
        }
    }

    /**
     * @param turn yüzeyden ayrıldığı açı, eksi = dışarı doğru
     * @param curl ucuna varana kadar ne kadar kıvrıldığı
     */
    private fun addClaw(row: SeaRow, place: Float, halfWidth: Float, turn: Float, curl: Float, length: Float) {
        val from = surface(row, place - halfWidth) ?: return
        val to = surface(row, place + halfWidth) ?: return
        val start = atan2(to.second - from.second, to.first - from.first) + turn
        val end = start + curl
        val kneeX = (from.first + to.first) / 2 + cos(start) * length * 0.7f
        val kneeY = (from.second + to.second) / 2 + sin(start) * length * 0.7f
        val tipX = kneeX + cos(end) * length * 0.6f
        val tipY = kneeY + sin(end) * length * 0.6f
        val half = max(if (crisp) 0.5f else 0f, length * 0.11f)
        val outX = sin((start + end) / 2) * half
        val outY = -cos((start + end) / 2) * half
        addCurve(from.first, from.second, kneeX + outX, kneeY + outY, tipX, tipY)
        addCurve(tipX, tipY, kneeX - outX, kneeY - outY, to.first, to.second)
        grid.edge(grid.foam, to.first, to.second, from.first, from.second)
        addDrop(tipX, tipY, length * 0.09f)
    }

    private fun addCurve(x0: Float, y0: Float, controlX: Float, controlY: Float, x1: Float, y1: Float) {
        var x = x0
        var y = y0
        for (i in 1..CURVE_PARTS) {
            val t = i.toFloat() / CURVE_PARTS
            val nextX = (1 - t) * ((1 - t) * x0 + 2 * t * controlX) + t * t * x1
            val nextY = (1 - t) * ((1 - t) * y0 + 2 * t * controlY) + t * t * y1
            grid.edge(grid.foam, x, y, nextX, nextY)
            x = nextX
            y = nextY
        }
    }

    /** Dudağın çarptığı yerde, yüz ile dudak arasını dolduran köpük. */
    private fun addBubbles(row: SeaRow, breaker: Breaker, size: Float) {
        val lip = surface(row, breaker.crest + 0.012f * breaker.length) ?: return
        for (bubble in breaker.bubbles) {
            val grown = ease(bubble.born, bubble.born + 0.12f, breaker.age) * (1 - ease(bubble.born + 0.3f, bubble.born + 0.75f, breaker.age))
            if (grown == 0f) continue
            val face = surface(row, breaker.crest + breaker.length * (0.1f + 0.2f * bubble.place)) ?: continue
            val radius = bubble.size * size * grown
            val x = face.first + (lip.first - face.first) * bubble.reach
            val y = face.second + (lip.second - face.second) * bubble.reach
            addDrop(x, y - 0.3f * radius, radius)
        }
    }

    /** Yuvarlak damla; piksel çizimde bir kareye kadar küçülenler karenin tam üstüne oturur. */
    private fun addDrop(x: Float, y: Float, radius: Float) {
        if (crisp && radius < 1f) {
            val left = floor(x)
            val top = floor(y)
            grid.edge(grid.foam, left, top, left + 1, top)
            grid.edge(grid.foam, left + 1, top + 1, left, top + 1)
            return
        }
        for (i in 0 until CIRCLE.size - 1) {
            val (fromX, fromY) = CIRCLE[i]
            val (toX, toY) = CIRCLE[i + 1]
            grid.edge(grid.foam, x + fromX * radius, y + fromY * radius, x + toX * radius, y + toY * radius)
        }
    }

    /** Durgunken [place]'te duran yüzey suyunun ızgaradaki yeri; hesaplanan alanın dışındaysa null. */
    private fun surface(row: SeaRow, place: Float): Pair<Float, Float>? {
        val column = row.columnAt(place)
        val m = column.toInt()
        if (column < 0 || m >= row.columns - 1) return null
        val t = column - m
        val x = row.x[0]
        val y = row.y[0]
        return x[m] + (x[m + 1] - x[m]) * t to y[m] + (y[m + 1] - y[m]) * t
    }

    private companion object {
        /** Akış çizgilerinin yaklaşık boyu, en öndeki sıranın dp'si. */
        const val LINE_LENGTH = 105f

        const val CLAWS = 15

        /** Bundan alçak dalgada parmaklar seçilmez, dp. */
        const val SMALLEST_CLAW = 30f

        const val CURVE_PARTS = 5
        val CIRCLE = List(13) { sin(it * TWO_PI / 12) to -cos(it * TWO_PI / 12) }
    }
}
