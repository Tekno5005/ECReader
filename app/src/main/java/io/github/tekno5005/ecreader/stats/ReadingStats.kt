/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.stats

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

private const val MINUTE_MS = 60_000L

/** [start]..[end] aralığını (epoch, ms) gece yarılarından böler: her günün payı. */
fun splitByDay(start: Long, end: Long, zone: ZoneId): List<Pair<LocalDate, Long>> {
    val parts = mutableListOf<Pair<LocalDate, Long>>()
    var from = start
    while (from < end) {
        val day = Instant.ofEpochMilli(from).atZone(zone).toLocalDate()
        val until = minOf(end, day.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli())
        parts += day to until - from
        from = until
    }
    return parts
}

/**
 * İstatistik sayfasındaki sayılar.
 *
 * Okunan gün, en az bir dakika okunan gündür. Bugün daha bitmediği için okunana kadar hesaba katılmaz:
 * seriyi bozmaz, ortalamayı düşürmez.
 *
 * @param days gün -> okunan süre (ms)
 */
class ReadingStats(private val days: Map<LocalDate, Long>, val today: LocalDate, val finishedBooks: Int) {
    /** Kaydın başladığı gün; null = henüz hiç kayıt yok. */
    val firstDay: LocalDate? = days.keys.minOrNull()

    private val lastDay: LocalDate = if (isRead(today)) today else today.minusDays(1)

    val totalMinutes: Long = days.values.sum() / MINUTE_MS

    /** Kaydın başladığı günden beri, okunmayan günler de dahil. */
    val averageMinutes: Long =
        if (firstDay == null) 0 else totalMinutes / (ChronoUnit.DAYS.between(firstDay, lastDay) + 1).coerceAtLeast(1)

    /** Art arda okunan gün sayısı. */
    val streak: Int = generateSequence(lastDay) { it.minusDays(1) }.takeWhile(::isRead).count()

    /** null = o gün kayıt daha başlamamıştı. */
    fun minutes(day: LocalDate): Long? =
        if (firstDay == null || day < firstDay) null else days.getOrDefault(day, 0L) / MINUTE_MS

    private fun isRead(day: LocalDate) = (minutes(day) ?: 0) > 0
}
