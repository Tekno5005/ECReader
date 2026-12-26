/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.ui.theme.sea

import io.github.tekno5005.ecreader.themes.Sea
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/** Sıradan dalga; [forward] ve [away] yönündedir, gittiği yer sıraları keser. */
internal class Swell(val forward: Float, val away: Float, val amplitude: Float, val phase: Float) {
    val number = sqrt(forward * forward + away * away)
    val frequency = sqrt(GRAVITY * number)
}

/**
 * Denizin aynı uzaklıktaki bir sırası: her karede suyun yüzeyini ve altındaki katmanları hesaplar.
 *
 * Su, yanlamasına [columns] sütun ve derinlemesine [tones] katmandan oluşan bir ağdır. Ağın her düğümü bir su parçasıdır;
 * dalga geçerken yerinde daire çizer (Gerstner dalgası), derindekiler daha az oynar. Renk katmanları, akış çizgileri ve
 * köpük suya bağlı olduğundan dalgayla birlikte kabarır, kıvrılırken de onunla bükülür.
 *
 * @param width ekranın genişliği, dp
 * @param base durgun suyun ekrandaki yüksekliği, dp
 * @param room ufuktan alt kenara, dp
 * @param cell çizilen karenin kenarı, dp; [x] ve [y] bu birimdedir
 */
internal class SeaRow(
    private val index: Int,
    sea: Sea,
    private val swells: List<Swell>,
    private val width: Float,
    private val base: Float,
    room: Float,
    private val cell: Float,
) {
    private val row = sea.rows[index]
    private val storm = abs(sea.wind) / STRONGEST_WIND

    /** En büyük dalganın en öndeki sıradaki karşılığı. */
    private val tallest = sea.height / sea.rows[HERO_ROW].scale
    private val power = POWERS.getOrElse(Sea.ROWS - 1 - index) { FAR_POWER }

    val scale = row.scale
    val tones = row.water.size

    /** Renk katmanlarının derinliği. Alçak dalgalı denizde de sıranın görünen yerini doldururlar. */
    private val depths = FloatArray(tones) { 0.62f * max(tallest, 0.55f * room) * (it / (tones - 1f)).pow(1.5f) }

    // Kıvrılan tepe ekranın dışında başlayıp içine uzanabilir.
    private val left = -(width / 2 + sea.height * 1.6f) / scale
    private val step = COLUMN / scale
    val columns = ceil(-2 * left / step).toInt() + 1

    /** Katman katman düğümlerin ızgaradaki yeri. */
    val x = Array(tones) { FloatArray(columns) }
    val y = Array(tones) { FloatArray(columns) }

    /** Köpüğün her sütunda yüzeyden ne kadar derine indiği; 0 = köpük yok. */
    val foam = FloatArray(columns)

    var breakers: List<Breaker> = emptyList()
        private set

    /** Sütunun taşıdığı suyun durgunken durduğu yer. */
    fun rest(column: Int) = left + column * step

    /** Durgunken [x]'te duran suyun sütunu; arada kalan yerler kesirlidir. */
    fun columnAt(x: Float) = (x - left) / step

    /** [layer]. katmanın durgun suda yüzeyden derinliği, kare. */
    fun restDepth(layer: Int) = depths[layer] * scale / cell

    fun gridX(x: Float) = (width / 2 + x * scale) / cell

    fun gridY(y: Float) = (base - y * scale) / cell

    fun moveTo(time: Double) {
        breakers = breakersAt(time)
        for (j in 0 until tones) {
            for (m in 0 until columns) {
                x[j][m] = rest(m)
                y[j][m] = -depths[j]
            }
        }
        foam.fill(0f)
        swells.forEach { addSwell(it, time) }
        breakers.forEach(::addGroup)
        for (breaker in breakers) if (breaker.power > 0f && curl(breaker)) addFoam(breaker)
        for (j in 0 until tones) {
            for (m in 0 until columns) {
                x[j][m] = gridX(x[j][m])
                y[j][m] = gridY(y[j][m])
            }
        }
    }

    // ------------------------------------------------------------------ dalgalar

    private fun addSwell(swell: Swell, time: Double) {
        // Uzaktaki sıra aynı denizin daha gerisidir: dalga ona başka evrede varır.
        val start = swell.forward.toDouble() * left + swell.away * (EYE_DISTANCE / scale) - swell.frequency * time + swell.phase
        turn(0 until columns, start.mod(2 * PI), swell.forward * step)
        move(0 until columns, swell.number, swell.amplitude * swell.forward / swell.number, swell.amplitude)
    }

    private fun addGroup(breaker: Breaker) {
        val columns = columnsNear(breaker.middle, 2f * breaker.length)
        if (columns.isEmpty()) return
        for (m in columns) {
            val aside = (rest(m) - breaker.middle) / (0.74f * breaker.length)
            envelope[m] = breaker.energy * exp(-aside * aside)
        }
        for (part in 0 until Breaker.PARTS) {
            val number = breaker.waveNumbers[part]
            turn(columns, breaker.phase(part, rest(columns.first)).toDouble(), number * step)
            for (m in columns) {
                sines[m] *= envelope[m]
                cosines[m] *= envelope[m]
            }
            move(columns, number, breaker.amplitudes[part] * breaker.sharpness, breaker.amplitudes[part])
        }
    }

    private val envelope = FloatArray(columns)
    private val sines = FloatArray(columns)
    private val cosines = FloatArray(columns)

    /**
     * [start]'tan başlayıp her sütunda [step] kadar artan açının sinüs ve kosinüsü. Sütunlar eşit aralıklı olduğundan
     * sonraki açınınki öncekinden dört çarpmayla çıkar.
     */
    private fun turn(columns: IntRange, start: Double, step: Float) {
        val stepSine = sin(step)
        val stepCosine = cos(step)
        var s = sin(start).toFloat()
        var c = cos(start).toFloat()
        for (m in columns) {
            sines[m] = s
            cosines[m] = c
            val next = c * stepCosine - s * stepSine
            s = s * stepCosine + c * stepSine
            c = next
        }
    }

    /** Suyu [turn]'un açılarına göre yana ve yukarı oynatır; derine indikçe hareket söner, kısa dalgada daha çabuk. */
    private fun move(columns: IntRange, number: Float, aside: Float, up: Float) {
        for (j in 0 until tones) {
            val fade = exp(-number * depths[j])
            val layerX = x[j]
            val layerY = y[j]
            for (m in columns) {
                layerX[m] -= aside * fade * sines[m]
                layerY[m] += up * fade * cosines[m]
            }
        }
    }

    private fun columnsNear(place: Float, distance: Float) =
        max(0, ceil((place - distance - left) / step).toInt())..min(columns - 1, floor((place + distance - left) / step).toInt())

    // ------------------------------------------------------------------ kırılma

    /** Tepeyi ileri büker. @return bu karede kıvrılacak bir tepe var mı */
    private fun curl(breaker: Breaker): Boolean {
        val near = columnsNear(breaker.crest, 0.2f * breaker.length).let { max(1, it.first)..min(columns - 2, it.last) }
        if (near.isEmpty()) return false
        // Öbür dalgalar tepeyi biraz kaydırır; en yüksek sütun ile iki komşusundan geçen parabolün tepesi alınır.
        val expected = breaker.crest
        val top = near.maxBy { y[0][it] - breaker.height * 0.5f * ((rest(it) - expected) / (0.2f * breaker.length)).pow(2) }
        val before = y[0][top - 1]
        val after = y[0][top + 1]
        val sag = before - 2 * y[0][top] + after
        val shift = if (sag < 0) (0.5f * (before - after) / sag).coerceIn(-0.5f, 0.5f) else 0f
        val crestY = y[0][top] - 0.25f * (before - after) * shift
        val crestX = x[0][top] + shift * (x[0][top + 1] - x[0][top - 1]) / 2
        if (crestY < 0.08f * breaker.height) return false
        breaker.crest = rest(top) + shift * step
        breaker.curling = true

        tightenFace(breaker)
        val root = 0.1f * crestY
        breaker.shapeSpine(crestY - root)
        for (m in columnsNear(breaker.crest, 0.8f * breaker.length)) {
            for (j in 0 until tones) {
                val aside = x[j][m] - crestX
                val up = y[j][m]
                val strength = 1 - ease(0.3f, 0.55f, abs(aside) / breaker.length)
                if (up <= root || strength == 0f) continue
                breaker.spine.bend((up - root) / (crestY - root), aside)
                x[j][m] += strength * (crestX + breaker.spine.x - x[j][m])
                y[j][m] += strength * (root + breaker.spine.y - y[j][m])
            }
        }
        return true
    }

    /** Dalganın ön yüzünde katmanlar yüzeye sokulur: altı erken koyulaşır, akış çizgileri yüz boyunca sıklaşır. */
    private fun tightenFace(breaker: Breaker) {
        val strength = 0.62f * ease(-0.35f, 0.05f, breaker.age) * (1 - ease(0.45f, 0.95f, breaker.age))
        if (strength == 0f) return
        for (m in columnsNear(breaker.crest, 0.62f * breaker.length)) {
            val ahead = (rest(m) - breaker.crest) / breaker.length
            val squeeze = 1 - strength * ease(-0.12f, 0.12f, ahead) * (1 - ease(0.25f, 0.62f, ahead))
            // Derinden yüzeye: her katman, daha değişmemiş olan üsttekilerin arasına taşınır.
            for (j in tones - 1 downTo 1) {
                val layer = layerAt(depths[j] * squeeze)
                val newX = between(x, m, layer)
                y[j][m] = between(y, m, layer)
                x[j][m] = newX
            }
        }
    }

    /** [depth]'in katmanlar arasındaki yeri; 1.5 = ikinci ile üçüncünün ortası. */
    fun layerAt(depth: Float): Float {
        val next = (1 until tones).firstOrNull { depth < depths[it] } ?: return tones - 1f
        return next - 1 + (depth - depths[next - 1]) / (depths[next] - depths[next - 1])
    }

    /** [values]'un [column]. sütunda, [layer]'a düşen değeri. */
    fun between(values: Array<FloatArray>, column: Int, layer: Float): Float {
        val i = layer.toInt().coerceAtMost(tones - 2)
        return values[i][column] + (values[i + 1][column] - values[i][column]) * (layer - i)
    }

    /** Tepenin geçtiği suda köpük kalır ve zamanla söner; dudağın ucunda köpük kırılma boyunca durur. */
    private fun addFoam(breaker: Breaker) {
        for (m in 0 until columns) {
            val place = rest(m)
            val passed = breaker.passed(place)
            val left = if (passed >= 0) {
                val then = breaker.age - passed
                ease(-0.3f, 0f, then) * (1 - ease(0.8f, 1.5f, then)) * exp(-passed / 0.3f) *
                    (0.45f + 0.75f * noise(place / (0.06f * breaker.length), index + 50))
            } else {
                ease(-0.3f, 0f, breaker.age) * (1 - ease(0f, 0.055f, (place - breaker.crest) / breaker.length))
            }
            if (left < 0.02f) continue
            // Alt kenarı yuvarlak öbekler hâlinde sarkar.
            val lump = 0.35f + 0.65f * abs(sin(place / (0.032f * breaker.length) + 2.5f * noise(place / (0.09f * breaker.length), index)))
            foam[m] = max(foam[m], 0.1f * breaker.height * left * lump - 0.006f * tallest)
        }
    }

    // ------------------------------------------------------------------ büyük dalgaların sırası

    /**
     * Büyük dalgalar, tepelerle aynı hızda giden kulvarlarda art arda doğar; böylece ikisi üst üste binmez. Kulvarın ve
     * sıranın numarası dalganın bütün özelliklerini belirler, o yüzden hiçbiri öbürüne benzemez ve ekran genişledikçe
     * yeni kulvarlar görünür.
     */
    private fun breakersAt(time: Double): List<Breaker> {
        val longest = tallest * 2.3f
        val speed = sqrt(GRAVITY * longest * 0.85f / TWO_PI)
        val lane = longest * 1.45f
        val turn = 2.7f * Breaker.period(longest)
        val travelled = speed * time
        val from = floor((left - lane - travelled) / lane).toLong()
        val to = ceil((-left + lane - travelled) / lane).toLong()
        val shown = ArrayList<Breaker>()
        for (number in from..to) {
            val hero = index == HERO_ROW && number == 0L
            val shift = if (hero) 0f else turn * scatter((number * 977 + index * 31).toInt())
            val current = floor((time - shift) / turn).toLong()
            for (round in current - 1..current + 1) {
                val key = (number * 1_000_003 + round) * Sea.ROWS + index
                val random = Random(key * 31 + 7)
                // Saatin sıfırındaki dalga: animasyonlar kapalıyken deniz bu anda durur, o yüzden yeri ve gücü seçilidir.
                // Ekranın ortasının solunda, kıvrılmış hâldedir.
                val first = hero && round == 0L
                val size = if (first) 1f else random.nextFloat().pow(0.6f)
                val breaks = if (first) storm > 0f else random.nextFloat() < storm
                val length = longest * (0.62f + 0.45f * size)
                val focusTime = if (first) -0.26 * Breaker.period(length) else shift + (round + 0.14 * (random.nextDouble() - 0.5)) * turn
                if (!Breaker.alive(length, time - focusTime)) continue
                val focusX = if (first) -0.16f * width / scale else ((number + 0.28 * random.nextDouble()) * lane + speed * focusTime).toFloat()
                shown += breakers.firstOrNull { it.key == key }
                    ?: Breaker(key, focusX, focusTime, length, tallest * power * (0.4f + 0.6f * size), if (breaks) size else 0f)
            }
        }
        shown.forEach { it.moveTo(time) }
        return shown
    }

    companion object {
        /** En büyük dalgaların sırası; önündeki iki sıra alçaktır ve onu kapatmaz. */
        const val HERO_ROW = Sea.ROWS - 3
        const val STRONGEST_WIND = 10f

        /** Önden arkaya, sıradaki büyük dalgaların boyu. */
        private val POWERS = floatArrayOf(0.34f, 0.5f, 1f, 0.62f, 0.95f)
        private const val FAR_POWER = 0.7f

        /** Sütunların ekrandaki aralığı, dp. */
        private const val COLUMN = 4f

        /** En öndeki sıranın göze uzaklığı. */
        private const val EYE_DISTANCE = 520f

        /** Bütün sıraların paylaştığı, rüzgârın yönüne göre biraz sağa sola açılan dalgalar. */
        fun swells(sea: Sea): List<Swell> {
            val random = Random(7)
            val tallest = sea.height / sea.rows[HERO_ROW].scale
            val steepness = 0.02f + 0.045f * abs(sea.wind) / STRONGEST_WIND
            return List(SWELLS) { i ->
                val length = tallest * 0.4f * 9f.pow((i + random.nextFloat()) / SWELLS)
                val number = TWO_PI / length
                val direction = (random.nextFloat() - 0.5f) * 1.7f
                Swell(
                    forward = number * cos(direction),
                    away = number * sin(direction),
                    amplitude = steepness * (0.6f + 0.8f * random.nextFloat()) / number,
                    phase = random.nextFloat() * TWO_PI,
                )
            }
        }

        private const val SWELLS = 11
    }
}
