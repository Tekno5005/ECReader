/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader

import android.content.Context
import io.github.tekno5005.ecreader.settings.SettingsRepository

/**
 * Elle yazılmış basit bağımlılık kabı. Uygulama ömrü boyunca tek örnek.
 * Room, tarayıcı ve okuyucu bileşenleri sonraki aşamalarda buraya eklenecek.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val settings: SettingsRepository by lazy { SettingsRepository(appContext) }
}
