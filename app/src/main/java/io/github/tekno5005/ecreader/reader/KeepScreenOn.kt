/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.keepScreenOn
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.settings.SettingsRepository

/** Ayar açıksa bu ekran göründükçe telefon ekranı kendiliğinden kapatmaz. */
@Composable
fun Modifier.keepScreenOnWhileReading(settings: SettingsRepository): Modifier {
    val on by settings.keepScreenOn.collectAsStateWithLifecycle(initialValue = false)
    return if (on) keepScreenOn() else this
}
