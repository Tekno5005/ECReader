/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugin.calis

import kotlin.math.exp
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/** Kullanıcının cevabı; [rating] FSRS'teki not (Again, Hard, Good). */
enum class Grade(val rating: Int) { FORGOT(1), HARD(2), KNEW(3) }

/**
 * Kelimenin bellekteki durumu.
 *
 * @param stability hatırlama ihtimalinin %90'a indiği gün sayısı
 * @param difficulty 1 (kolay) .. 10 (zor)
 */
data class Memory(val stability: Double, val difficulty: Double)

/**
 * FSRS-6 aralıklı tekrar hesabı; hazır parametreler, %90 hatırlama hedefi, gün içi öğrenme adımı ve rastgele oynama yok.
 * Formüller Open Spaced Repetition'ın py-fsrs kitaplığından (MIT): github.com/open-spaced-repetition/py-fsrs
 */
object Fsrs {
    private val W = doubleArrayOf(
        0.212, 1.2931, 2.3065, 8.2956, 6.4133, 0.8334, 3.0194, 0.001, 1.8722, 0.1666, 0.796,
        1.4835, 0.0614, 0.2629, 1.6483, 0.6014, 1.8729, 0.5425, 0.0912, 0.0658, 0.1542,
    )
    private const val RETENTION = 0.9
    private const val MIN_STABILITY = 0.001
    private const val MAX_INTERVAL = 36_500
    private const val EASY = 4

    private val decay = -W[20]
    private val factor = 0.9.pow(1 / decay) - 1

    /** İlk cevap. */
    fun first(grade: Grade) = Memory(W[grade.rating - 1], startDifficulty(grade.rating).coerceIn(1.0, 10.0))

    /** @param days önceki cevaptan bu yana geçen gün */
    fun next(memory: Memory, days: Int, grade: Grade): Memory {
        val stability = when {
            days < 1 -> sameDay(memory.stability, grade)
            grade == Grade.FORGOT -> afterForgetting(memory, recall(memory, days))
            else -> afterRecall(memory, recall(memory, days), grade)
        }
        return Memory(stability.coerceAtLeast(MIN_STABILITY), nextDifficulty(memory.difficulty, grade))
    }

    /** Hatırlama ihtimali [RETENTION]'a inene dek geçecek gün. */
    fun interval(memory: Memory): Int =
        (memory.stability / factor * (RETENTION.pow(1 / decay) - 1)).roundToInt().coerceIn(1, MAX_INTERVAL)

    private fun recall(memory: Memory, days: Int) = (1 + factor * days / memory.stability).pow(decay)

    private fun startDifficulty(rating: Int) = W[4] - exp(W[5] * (rating - 1)) + 1

    private fun nextDifficulty(difficulty: Double, grade: Grade): Double {
        val change = -W[6] * (grade.rating - 3)
        val damped = difficulty + (10 - difficulty) * change / 9
        return (W[7] * startDifficulty(EASY) + (1 - W[7]) * damped).coerceIn(1.0, 10.0)
    }

    private fun sameDay(stability: Double, grade: Grade): Double {
        val increase = exp(W[17] * (grade.rating - 3 + W[18])) * stability.pow(-W[19])
        return stability * if (grade == Grade.FORGOT) increase else increase.coerceAtLeast(1.0)
    }

    private fun afterRecall(memory: Memory, recall: Double, grade: Grade): Double {
        val penalty = if (grade == Grade.HARD) W[15] else 1.0
        return memory.stability * (1 + exp(W[8]) * (11 - memory.difficulty) * memory.stability.pow(-W[9]) *
            (exp((1 - recall) * W[10]) - 1) * penalty)
    }

    private fun afterForgetting(memory: Memory, recall: Double): Double = min(
        W[11] * memory.difficulty.pow(-W[12]) * ((memory.stability + 1).pow(W[13]) - 1) * exp((1 - recall) * W[14]),
        memory.stability / exp(W[17] * W[18]),
    )
}
