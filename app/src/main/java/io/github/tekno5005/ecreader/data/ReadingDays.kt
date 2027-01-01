/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.data

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

/** Bir günde okunan süre. [day], okunduğu andaki saat dilimine göre 1 Ocak 1970'ten beri geçen gün (LocalDate.toEpochDay). */
@Entity(tableName = "reading_days", primaryKeys = ["device", "day"])
data class ReadingDayEntity(
    /** Sürenin okunduğu cihaz; iki cihazın süresi birbirini ezmeden toplansın diye ayrı durur. "" = bu cihaz, henüz eşitlenmedi. */
    @ColumnInfo(defaultValue = "") val device: String = "",
    val day: Long,
    val millis: Long,
)

/** Bütün cihazlarda o gün okunan süre. */
data class ReadingDay(val day: Long, val millis: Long)

@Dao
interface ReadingDaysDao {
    @Query("SELECT day, SUM(millis) AS millis FROM reading_days GROUP BY day")
    fun observeDays(): Flow<List<ReadingDay>>

    @Query("INSERT OR IGNORE INTO reading_days (device, day, millis) VALUES (:device, :day, 0)")
    suspend fun createDay(device: String, day: Long)

    @Query("UPDATE reading_days SET millis = millis + :millis WHERE device = :device AND day = :day")
    suspend fun increase(device: String, day: Long, millis: Long)

    /** Süreleri günlerin kaydına ekler. */
    @Transaction
    suspend fun add(days: List<ReadingDayEntity>) {
        for (item in days) {
            createDay(item.device, item.day)
            increase(item.device, item.day, item.millis)
        }
    }

    // --- Eşitleme ---

    @Query("SELECT * FROM reading_days WHERE device = :device")
    suspend fun daysOf(device: String): List<ReadingDayEntity>

    @Query("DELETE FROM reading_days WHERE device = :device")
    suspend fun deleteDaysOf(device: String)

    /** Gönderilecek günler; bu cihazınkiler [ownDevice] adını alır. */
    @Transaction
    suspend fun allForSync(ownDevice: String): List<ReadingDayEntity> {
        val new = daysOf("")
        add(new.map { it.copy(device = ownDevice) })
        deleteDaysOf("")
        return all()
    }

    @Query("SELECT * FROM reading_days")
    suspend fun all(): List<ReadingDayEntity>

    @Query("UPDATE reading_days SET millis = MAX(millis, :millis) WHERE device = :device AND day = :day")
    suspend fun raise(device: String, day: Long, millis: Long)

    /** Başka cihazın günü; süre yalnızca artar, eski dosyadan gelen değer yenisini azaltmaz. */
    @Transaction
    suspend fun merge(item: ReadingDayEntity) {
        createDay(item.device, item.day)
        raise(item.device, item.day, item.millis)
    }
}
