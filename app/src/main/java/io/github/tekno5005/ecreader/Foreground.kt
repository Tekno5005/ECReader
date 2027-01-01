/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader

import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Uygulama ekrana gelince ve ekrandan tamamen çıkınca yapılan işler. Pencereler birlikte sayılır: birinden diğerine
 * geçmek ya da yan yana duran ikisinden birini kapatmak uygulamadan çıkmak değildir.
 *
 * Bütün çağrılar ana iş parçacığındandır.
 */
class Foreground(private val container: AppContainer) {
    private var windows = 0
    private var arriving: Job? = null

    /** @param drawn pencerenin ilk ekranı çizildi; buradaki işler onu geciktirmesin */
    fun enter(drawn: Deferred<Unit>) {
        if (windows++ > 0) return
        arriving = container.appScope.launch(Dispatchers.Main) {
            drawn.await()
            // Kütüphane Readium'u beklemez, ilk açılan kitap da beklemesin.
            container.appScope.launch { container.readium }
            // Diğer cihazların değişiklikleri alınır. Klasör seçilmediyse ve cihaz eşleştirilmediyse işlem yok.
            container.sync.syncInBackground()
            container.directSync.onForeground()
            container.offline.onForeground()
            container.appScope.launch { container.updates.deleteInstalled() }
        }
    }

    /** Okuyucular konumu kaydettikten sonra bu cihazın durumu yazılır. */
    fun leave() {
        if (--windows > 0) return
        arriving?.cancel()
        container.sync.syncInBackground(delayMs = 1500)
        container.directSync.onBackground()
    }
}
