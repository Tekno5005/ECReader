/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.ui.theme

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import io.github.tekno5005.ecreader.themes.ParticleMotion
import io.github.tekno5005.ecreader.themes.Particles
import io.github.tekno5005.ecreader.themes.Scene
import io.github.tekno5005.ecreader.themes.Sea
import io.github.tekno5005.ecreader.themes.Sprite
import io.github.tekno5005.ecreader.themes.Waves
import io.github.tekno5005.ecreader.ui.theme.sea.SeaImage
import kotlin.math.PI
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/**
 * [scene]'i [size] büyüklüğünde bir alana çizer. [prepare] uzun sürebilen hesabı ekranı bekletmeden, başka iş parçacığında
 * yapabilir; [draw] hazırlanan anı çizer.
 */
class ScenePainter(private val scene: Scene, private val size: Size, density: Density) {
    /** Dp'yi piksele çevirir. */
    private val dp = density.density

    /** Karenin kenarı; 0 = pürüzsüz. */
    private val pixel = (scene.pixel * dp).roundToInt()

    private val images = scene.layers.filterIsInstance<Sprite>().associateWith(::image)
    private val seeds = scene.layers.mapIndexed { i, layer ->
        val random = Random(i)
        if (layer is Particles) List(layer.count) { Seed(random.nextFloat(), random.nextFloat(), random.nextFloat()) } else emptyList()
    }

    /** Parçacığın yeri ve ayrı düşen zamanlaması, 0-1. */
    private class Seed(val x: Float, val y: Float, val phase: Float)

    /** Sahnenin bir anı. Yalnızca son hazırlanan ile bir önceki çizilebilir: deniz resimlerinin yeri sırayla kullanılır. */
    class Frame internal constructor(internal val seconds: Double, internal val sea: ImageBitmap?)

    private val sea = scene.layers.filterIsInstance<Sea>().singleOrNull()?.let { SeaImage(it, size, dp, pixel) }

    fun prepare(seconds: Double) = Frame(seconds, sea?.draw(seconds))

    fun draw(to: DrawScope, frame: Frame) = with(to) {
        val seconds = frame.seconds
        drawSky()
        scene.layers.forEachIndexed { i, layer ->
            when (layer) {
                is Waves -> drawWaves(layer, seconds)
                is Particles -> seeds[i].forEach { drawParticle(layer, it, seconds) }
                is Sprite -> drawSprite(layer, images.getValue(layer), seconds)
                is Sea -> drawSea(checkNotNull(sea), checkNotNull(frame.sea))
            }
        }
    }

    private fun DrawScope.drawSky() {
        val sky = scene.sky
        when {
            sky.size == 1 -> drawRect(sky[0])
            pixel == 0 -> drawRect(Brush.verticalGradient(sky))
            else -> {
                // Piksel çizimde renkler yumuşamaz, kuşak kuşak geçer.
                val bands = (sky.size - 1) * SKY_BANDS + 1
                val height = ceil(size.height / bands)
                for (band in 0 until bands) {
                    val at = band.toFloat() / SKY_BANDS
                    val from = at.toInt().coerceAtMost(sky.size - 2)
                    drawRect(lerp(sky[from], sky[from + 1], at - from), Offset(0f, band * height), Size(size.width, height))
                }
            }
        }
    }

    private fun DrawScope.drawWaves(waves: Waves, seconds: Double) {
        val middle = size.height * (1 - waves.level)
        val height = waves.height * dp
        val length = waves.length * dp
        val shift = wrap(seconds * waves.speed * dp, length)
        fun surface(x: Float) = snap(middle - height / 2 * sin(2 * PI * (x - shift) / length).toFloat())
        if (pixel > 0) {
            // Aynı yükseklikteki komşu sütunlar tek dikdörtgendir.
            var from = 0f
            var top = surface(0f)
            var x = pixel.toFloat()
            while (from < size.width) {
                val next = if (x < size.width) surface(x) else Float.NaN
                if (next != top) {
                    drawDown(waves.color, from, top, x - from)
                    from = x
                    top = next
                }
                x += pixel
            }
            return
        }
        // Tepeler yol, altı düz dikdörtgen: her karede çizilen yol küçük kalır.
        val bottom = middle + height / 2
        if (height > 0f) {
            val crest = Path()
            crest.moveTo(0f, bottom)
            var x = 0f
            while (x < size.width + CREST_STEP * dp) {
                crest.lineTo(x, surface(x))
                x += CREST_STEP * dp
            }
            crest.lineTo(x, bottom)
            crest.close()
            drawPath(crest, waves.color)
        }
        drawDown(waves.color, 0f, bottom - 0.5f, size.width)
    }

    /** [top]'tan ekranın altına kadar; yüzey ekranın altında kalıyorsa çizilecek bir şey yoktur. */
    private fun DrawScope.drawDown(color: Color, left: Float, top: Float, width: Float) {
        if (top < size.height) drawRect(color, Offset(left, top), Size(width, size.height - top))
    }

    private fun DrawScope.drawParticle(particles: Particles, seed: Seed, seconds: Double) {
        val width = particles.size * dp
        val height = width * particles.stretch
        // Hepsi aynı hızda gitmez.
        val travelled = seconds * particles.speed * dp * (0.6 + 0.4 * seed.phase)
        val sway = particles.sway * dp * sin(seconds * 0.8 + seed.phase * 2 * PI).toFloat()
        val x = seed.x * size.width + sway
        val room = size.height + height
        val y = when (particles.motion) {
            ParticleMotion.TWINKLE -> seed.y * size.height + particles.sway * dp * sin(seconds * 0.5 + seed.x * 2 * PI).toFloat()
            ParticleMotion.FALL -> wrap(seed.y * room + travelled, room) - height
            ParticleMotion.RISE -> size.height - wrap(seed.y * room + travelled, room)
        }
        val alpha = if (particles.motion == ParticleMotion.TWINKLE) {
            0.55f + 0.45f * sin(seconds * (1 + seed.phase) + seed.phase * 2 * PI).toFloat()
        } else {
            1f
        }
        val at = Offset(snap(x), snap(y))
        if (pixel > 0 || particles.stretch > 1f) {
            drawRect(particles.color, at, Size(width, height), alpha)
        } else {
            drawCircle(particles.color, width / 2, at, alpha)
        }
    }

    private fun DrawScope.drawSprite(sprite: Sprite, image: ImageBitmap, seconds: Double) {
        val square = (sprite.scale * dp).roundToInt().coerceAtLeast(1)
        val shown = IntSize(image.width * square, image.height * square)
        sprite.at.forEachIndexed { i, (atX, atY) ->
            val bob = sprite.bob * dp * sin(2 * PI * seconds / BOB_SECONDS + i).toFloat()
            val top = snap(atY * size.height - shown.height + bob).roundToInt()
            val left = atX * size.width - shown.width / 2f + seconds * sprite.drift * dp
            fun drawAt(x: Float) = drawImage(
                image,
                dstOffset = IntOffset(snap(x).roundToInt(), top),
                dstSize = shown,
                filterQuality = FilterQuality.None,
            )
            if (sprite.repeat) {
                var x = snap(wrap(left, shown.width.toFloat())) - shown.width
                while (x < size.width) {
                    drawAt(x)
                    x += shown.width
                }
            } else {
                // Bir kenardan çıkan resim öbür kenardan girer.
                drawAt(if (sprite.drift == 0f) left.toFloat() else wrap(left + shown.width, size.width + shown.width) - shown.width)
            }
        }
    }

    private fun DrawScope.drawSea(sea: SeaImage, image: ImageBitmap) = drawImage(
        image,
        dstOffset = IntOffset(0, sea.top),
        dstSize = IntSize(image.width * sea.cell, image.height * sea.cell),
        filterQuality = if (pixel > 0) FilterQuality.None else FilterQuality.Low,
    )

    private fun image(sprite: Sprite): ImageBitmap {
        val image = ImageBitmap(sprite.rows.maxOf { it.length }, sprite.rows.size)
        val canvas = Canvas(image)
        sprite.rows.forEachIndexed { y, row ->
            row.forEachIndexed { x, letter ->
                val color = sprite.palette[letter] ?: return@forEachIndexed
                canvas.drawRect(Rect(Offset(x.toFloat(), y.toFloat()), Size(1f, 1f)), Paint().apply { this.color = color })
            }
        }
        return image
    }

    private fun snap(value: Float): Float = if (pixel == 0) value else floor(value / pixel) * pixel

    /** [value]'nun 0 ile [length] arasındaki karşılığı; negatifte de. */
    private fun wrap(value: Double, length: Float): Float = value.mod(length.toDouble()).toFloat()

    private companion object {
        const val SKY_BANDS = 8

        /** Pürüzsüz dalganın kaç dp'de bir hesaplandığı. */
        const val CREST_STEP = 6
        const val BOB_SECONDS = 4
    }
}
