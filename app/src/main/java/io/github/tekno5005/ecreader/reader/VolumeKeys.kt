/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader

import android.view.KeyEvent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.staticCompositionLocalOf

/**
 * Bir pencerede ses tuşlarıyla sayfa çevirme. Açık okuyucu bir işleyici kaydeder; WindowActivity tuşları
 * önce buraya sorar. İşleyici yoksa (kütüphane ekranı vb.) tuşlar sesi değiştirir.
 */
class VolumeKeys {
    private var handler: ((forward: Boolean) -> Unit)? = null

    /** @return tuş tüketildiyse true */
    fun dispatch(event: KeyEvent): Boolean {
        val forward = when (event.keyCode) {
            KeyEvent.KEYCODE_VOLUME_DOWN -> true
            KeyEvent.KEYCODE_VOLUME_UP -> false
            else -> return false
        }
        val h = handler ?: return false
        // Basılı tutunca tekrar eder; bırakma olayı da tüketilir ki ses değişmesin.
        if (event.action == KeyEvent.ACTION_DOWN) h(forward)
        return true
    }

    internal fun set(h: (Boolean) -> Unit) {
        handler = h
    }

    /** Yalnızca hâlâ kayıtlı olan işleyiciyi kaldırır (ekran geçişlerinde sıra karışabilir). */
    internal fun clear(h: (Boolean) -> Unit) {
        if (handler === h) handler = null
    }
}

/** Ekranın penceresininki. */
val LocalVolumeKeys = staticCompositionLocalOf<VolumeKeys> { error("WindowActivity dışında") }

/** Okuyucu ekranındayken ve ayar açıkken ses tuşlarını [onTurn]'a yönlendirir (aşağı = ileri). */
@Composable
fun VolumeKeyPaging(enabled: Boolean, onTurn: (forward: Boolean) -> Unit) {
    val keys = LocalVolumeKeys.current
    val current by rememberUpdatedState(onTurn)
    DisposableEffect(enabled) {
        if (!enabled) return@DisposableEffect onDispose { }
        val h: (Boolean) -> Unit = { forward -> current(forward) }
        keys.set(h)
        onDispose { keys.clear(h) }
    }
}
