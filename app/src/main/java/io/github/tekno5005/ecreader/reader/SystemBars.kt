/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader

import android.app.Activity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import io.github.tekno5005.ecreader.settings.ReadingScreen

/** Okurken, [screen] açık bırakmıyorsa, sistem çubuklarını gizler; kenardan kaydırınca geçici olarak görünürler. */
@Composable
fun SystemBarsVisibility(visible: Boolean, screen: ReadingScreen) {
    val view = LocalView.current
    val shown = when {
        visible -> WindowInsetsCompat.Type.systemBars()
        else -> (if (screen.statusBar) WindowInsetsCompat.Type.statusBars() else 0) or
            (if (screen.navigationBar) WindowInsetsCompat.Type.navigationBars() else 0)
    }
    DisposableEffect(shown) {
        val window = (view.context as Activity).window
        val controller = WindowCompat.getInsetsController(window, view)
        controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.show(shown)
        controller.hide(WindowInsetsCompat.Type.systemBars() and shown.inv())
        onDispose { controller.show(WindowInsetsCompat.Type.systemBars()) }
    }
}
