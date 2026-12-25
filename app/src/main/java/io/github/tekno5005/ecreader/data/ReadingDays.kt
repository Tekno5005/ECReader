/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** Bir günde okunan süre. [day], okunduğu andaki saat dilimine göre 1 Ocak 1970'ten beri geçen gün (LocalDate.toEpochDay). */
@Entity(tableName = "reading_days")
data class ReadingDayEntity(
    @PrimaryKey val day: Long,
    val millis: Long,
)

@Dao
interface ReadingDaysDao {
    @Query("SELECT * FROM reading_days")
    fun observeDays(): Flow<List<ReadingDayEntity>>

    @Query("INSERT OR IGNORE INTO reading_days (day, millis) VALUES (:day, 0)")
    suspend fun createDay(day: Long)

    @Query("UPDATE reading_days SET millis = millis + :millis WHERE day = :day")
    suspend fun increase(day: Long, millis: Long)

    /** Süreleri günlerin kaydına ekler. */
    @Transaction
    suspend fun add(days: List<ReadingDayEntity>) {
        for (item in days) {
            createDay(item.day)
            increase(item.day, item.millis)
        }
    }
}
