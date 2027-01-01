/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.stats

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.lifecycle.compose.LifecycleStartEffect
import io.github.tekno5005.ecreader.data.ReadingDayEntity
import io.github.tekno5005.ecreader.data.ReadingDaysDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZoneId

/**
 * Okuma süresini sayar.
 *
 * Kural: kitabın sayfası ekrandayken geçen süre okuma süresidir. Ekrana [IDLE_MS] boyunca dokunulmazsa sayaç durur,
 * sonraki dokunuşta yeniden başlar. Sesli okuma kuralı değiştirmez: ekran kapalıyken dinlemek sayılmaz.
 *
 * Süre dakikada bir ve kitap ekrandan çıkınca yazılır; Android uygulamayı birden kapatırsa en çok son dakika kaybolur.
 * Bütün çağrılar ana iş parçacığındandır.
 *
 * @param scope uygulama kapsamı; ekran kapanırken başlayan kayıt da tamamlansın
 */
class ReadingTimer(private val dao: ReadingDaysDao, private val scope: CoroutineScope) {
    /** Ekrandaki kitap sayısı. Yan yana iki pencerede ya da bölümden bölüme geçerken ikidir; süre yine bir kez sayılır. */
    private var open = 0
    private var countedUntil = 0L
    private var activeUntil = 0L
    private var saving: Job? = null

    fun enter() {
        if (open++ > 0) return
        countedUntil = SystemClock.elapsedRealtime()
        activeUntil = countedUntil + IDLE_MS
        saving = scope.launch(Dispatchers.Main) {
            while (true) {
                delay(SAVE_MS)
                save()
            }
        }
    }

    fun leave() {
        if (--open > 0) return
        saving?.cancel()
        save()
    }

    /** Ekrana dokunuldu ya da tuşa basıldı. */
    fun touch() {
        if (open == 0) return
        val now = SystemClock.elapsedRealtime()
        if (now > activeUntil) {
            save()
            countedUntil = now
        }
        activeUntil = now + IDLE_MS
    }

    private fun save() {
        val now = SystemClock.elapsedRealtime()
        val until = minOf(now, activeUntil)
        val millis = until - countedUntil
        if (millis <= 0) return
        countedUntil = until
        val end = System.currentTimeMillis() - (now - until)
        val days = splitByDay(end - millis, end, ZoneId.systemDefault()).map { (day, part) -> ReadingDayEntity(day = day.toEpochDay(), millis = part) }
        scope.launch { dao.add(days) }
    }

    companion object {
        const val IDLE_MS = 5 * 60_000L
        private const val SAVE_MS = 60_000L
    }
}

/** Kitabın sayfası gösterilirken çağrılır; ekranda kaldığı süre okuma süresine eklenir. */
@Composable
fun CountReadingTime(timer: ReadingTimer) {
    LifecycleStartEffect(timer) {
        timer.enter()
        onStopOrDispose { timer.leave() }
    }
}
