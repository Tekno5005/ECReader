/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader.epub

import android.os.SystemClock
import android.util.Log

/**
 * EPUB açılış adımlarının süresini loglar. Kitap adı veya yolu yazılmaz.
 * Görmek için: adb logcat -s ECReaderAcilis
 */
class OpenTiming {
    private val start = SystemClock.elapsedRealtime()
    private var last = start
    private var finished = false

    @Synchronized
    fun mark(step: String) {
        if (finished) return
        val now = SystemClock.elapsedRealtime()
        Log.i(TAG, "$step: ${now - last} ms")
        last = now
    }

    /** Son adım; sonraki çağrılar yok sayılır (sayfa yüklendi olayı her bölümde gelir). */
    @Synchronized
    fun finish(step: String) {
        if (finished) return
        mark(step)
        finished = true
        Log.i(TAG, "TOPLAM: ${last - start} ms")
    }

    private companion object {
        const val TAG = "ECReaderAcilis"
    }
}
