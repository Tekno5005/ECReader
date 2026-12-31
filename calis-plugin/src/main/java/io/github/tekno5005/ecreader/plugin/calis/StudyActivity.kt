/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugin.calis

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import io.github.tekno5005.ecreader.plugin.api.StudyColors

/** ECReader'daki "Çalış" düğmesiyle açılır. */
class StudyActivity : ComponentActivity() {
    private val vm: StudyViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        val colors = StudyColors.from(intent)
        // Çubuk simgeleri telefonun değil ECReader'ın temasına uyar.
        val bars = if (colors.isDark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.BLACK)
        enableEdgeToEdge(bars, bars)
        super.onCreate(savedInstanceState)
        window.setBackgroundDrawable(ColorDrawable(colors.background))
        setContent {
            StudyTheme(colors) {
                var settings by rememberSaveable { mutableStateOf(false) }
                if (settings) {
                    val close = {
                        settings = false
                        vm.load()
                    }
                    BackHandler(onBack = close)
                    SettingsScreen(vm.newPerDay, vm::changeNewPerDay, onBack = close)
                } else {
                    StudyScreen(vm, onOpenSettings = { settings = true }, onBack = ::finish)
                }
            }
        }
    }

    /** Gün değişmiş ya da kelimeler ECReader'da değişmiş olabilir. */
    override fun onStart() {
        super.onStart()
        vm.load()
    }
}
