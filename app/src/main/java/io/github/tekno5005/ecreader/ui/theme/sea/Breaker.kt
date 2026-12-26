/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.ui.theme.sea

import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/**
 * Kabaran, dikleşen, kıvrılıp kırılan tek bir büyük dalga. Uzunluklar en öndeki sıranın dp'si, y yukarı doğrudur.
 *
 * Dalga, boyları farklı [PARTS] parçanın toplamıdır. Her biri kendi hızıyla gider (uzun olan hızlı); hepsinin tepesi
 * [focusTime] anında [focusX]'te buluşur ve su orada kabarır. Kıvrılma, tepeyi ileri bükülen bir omurga ([spine]) boyunca eğer.
 * Hiçbir şey adım adım biriktirilmez: dalganın her anı doğrudan zamandan hesaplanır.
 *
 * @property power 0 = kırılmadan geçer, 1 = en güçlü kırılma
 */
internal class Breaker(
    val key: Long,
    private val focusX: Float,
    private val focusTime: Double,
    val length: Float,
    val height: Float,
    val power: Float,
) {
    private val random = Random(key)
    val seed = random.nextInt()

    private val period = period(length)

    val waveNumbers = FloatArray(PARTS) { TWO_PI / length * (0.72f + 0.62f * it / (PARTS - 1)) }
    private val frequencies = FloatArray(PARTS) { sqrt(GRAVITY * waveNumbers[it]) }
    val amplitudes: FloatArray

    /** Suyun yana gidip gelmesinin yukarı inip çıkmasına oranı; büyüdükçe tepe sivrilir, çukur yayılır. */
    val sharpness: Float

    /** Tepenin hızı; dalga grubunun kendisi yarı hızla gider. */
    val crestSpeed: Float
    private val groupSpeed = sqrt(GRAVITY * length / TWO_PI) / 2

    // Kıvrılmanın biçimi: en çok ne kadar döner, nereden bükülmeye başlar, dudak ne kadar uzar.
    private val fullTurn = 2.2f + power + 0.5f * random.nextFloat()
    private val turnShape = 1.35f + 0.6f * random.nextFloat()
    private val lipGrowth = 0.55f + 0.45f * random.nextFloat()
    val spine = Spine()

    init {
        val weights = FloatArray(PARTS) { exp(-((it - (PARTS - 1) / 2f) / 1.7f).pow(2)) * (0.8f + 0.4f * random.nextFloat()) }
        // Tepe, çukurdan yaklaşık height kadar yüksek olur.
        val unit = height / 1.45f / weights.sum()
        amplitudes = FloatArray(PARTS) { unit * weights[it] }
        var steepness = 0f
        var slope = 0f
        var curvature = 0f
        for (i in 0 until PARTS) {
            steepness += amplitudes[i] * waveNumbers[i]
            slope += amplitudes[i] * waveNumbers[i] * frequencies[i]
            curvature += amplitudes[i] * waveNumbers[i] * waveNumbers[i]
        }
        // 1'e ulaşsa tepe kendi içinden geçerdi.
        sharpness = (0.5f + 0.25f * random.nextFloat()) / steepness
        crestSpeed = slope / curvature
    }

    /** Dudaktan kopan ya da çarpınca sıçrayan damla; yeri ve hızı koptuğu andakidir. */
    class Drop(val born: Float, val x: Float, val y: Float, val speedX: Float, val speedY: Float, val size: Float)

    /** Dudağın çarptığı yerde köpüren kabarcık; [reach] 0 = dalganın yüzünde, 1 = dudağın ucunda. */
    class Bubble(val born: Float, val place: Float, val reach: Float, val size: Float)

    // Hesabı uzun sürer; yalnızca kırılmaya başlayan dalgada yapılır.
    val drops: List<Drop> by lazy(LazyThreadSafetyMode.NONE) {
        val random = Random(seed)
        // Damlanın koptuğu andaki dudak; dalganın şu anki omurgası bozulmaz.
        val spineThen = Spine()
        List(DROPS) { drop(it, random, spineThen) }
    }
    val bubbles: List<Bubble> by lazy(LazyThreadSafetyMode.NONE) {
        val random = Random(seed + 1)
        List(BUBBLES) {
            val place = random.nextFloat()
            Bubble(
                born = LANDING - 0.04f + 0.1f * place + 0.1f * random.nextFloat(),
                place = place,
                reach = random.nextFloat() * random.nextFloat(),
                size = 0.024f + 0.06f * random.nextFloat() * (1 - 0.5f * place),
            )
        }
    }

    // ---- Şu anki hâli; [moveTo] değiştirir.

    /** Buluşma anına göre yaş, dalganın kendi süresi (periyot) cinsinden. */
    var age = 0f
        private set

    /** Büyüme ve kırıldıktan sonraki sönme, 0-1. */
    var energy = 0f
        private set

    /** Dalga grubunun ortası. */
    var middle = 0f
        private set
    private var seconds = 0f

    /** Tepenin suyun hangi noktasında olduğu; [SeaRow] yüzeyi hesaplayınca kesinleştirir. */
    var crest = 0f

    /** Tepe bu karede kıvrılıyor mu. */
    var curling = false

    fun moveTo(time: Double) {
        seconds = (time - focusTime).toFloat()
        age = seconds / period
        energy = ease(BIRTH, -0.45f, age) * (1 - 0.7f * ease(LANDING - 0.04f, 1f, age)) * (1 - ease(0.8f, DEATH, age))
        middle = focusX + groupSpeed * seconds
        crest = focusX + crestSpeed * seconds
        curling = false
    }

    /** [part]'ın [x] noktasındaki evresi; 0'da tepe, π'de çukur vardır. */
    fun phase(part: Int, x: Float): Float = waveNumbers[part] * (x - focusX) - frequencies[part] * seconds

    /** Tepenin [x] noktasından kaç periyot önce geçtiği. */
    fun passed(x: Float): Float = (crest - x) / crestSpeed / period

    fun secondsSince(born: Float): Float = (age - born) * period

    private fun turnAt(age: Float) = 0.6f * ease(-0.4f, -0.05f, age) + (fullTurn - 0.6f) * ease(-0.14f, 0.45f, age)

    private fun lipAt(age: Float) = 1 + lipGrowth * ease(-0.1f, 0.45f, age)

    /** @param rise tepenin omurganın dibinden yüksekliği; alçalan dalga giderek doğrulur */
    fun shapeSpine(rise: Float) = spine.shape(rise * lipAt(age), turnAt(age) * ease(0.08f, 0.3f, rise / height), turnShape)

    private fun drop(i: Int, random: Random, spine: Spine): Drop {
        val launch = sqrt(GRAVITY * height)
        val splash = i >= SPRAY
        val born = if (splash) LANDING + 0.1f * random.nextFloat() else -0.02f + 0.44f * random.nextFloat()
        spine.shape(height * 0.72f * lipAt(born), turnAt(born), turnShape)
        spine.bend(1f, 0f)
        return Drop(
            born = born,
            x = focusX + crestSpeed * born * period + spine.x,
            y = if (splash) 0.15f * height else spine.y,
            speedX = crestSpeed * if (splash) 0.5f + 0.9f * random.nextFloat() else 0.9f + 0.6f * random.nextFloat(),
            speedY = launch * if (splash) 0.35f + 0.6f * random.nextFloat() else 0.05f + 0.4f * random.nextFloat(),
            size = height * (0.007f + 0.014f * random.nextFloat()),
        )
    }

    companion object {
        const val PARTS = 6
        private const val BIRTH = -1.3f
        private const val DEATH = 1.45f

        /** Dudağın suya çarptığı yaş. */
        const val LANDING = 0.42f

        /** [length] boyundaki dalganın bir tepesinden öbürüne geçen süre. */
        fun period(length: Float) = sqrt(TWO_PI * length / GRAVITY)

        /** Buluşma anından [seconds] sonra dalga doğmuş ve daha sönmemiş mi. */
        fun alive(length: Float, seconds: Double) = seconds / period(length) in BIRTH.toDouble()..DEATH.toDouble()

        private const val SPRAY = 26
        private const val DROPS = 46
        private const val BUBBLES = 34
    }
}
