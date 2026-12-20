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

/**
 * Ses tuşlarıyla sayfa çevirme. Açık okuyucu bir işleyici kaydeder; MainActivity tuşları
 * önce buraya sorar. İşleyici yoksa (kütüphane ekranı vb.) tuşlar sesi değiştirir.
 */
object VolumeKeys {
    @Volatile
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

/** Okuyucu ekranındayken ve ayar açıkken ses tuşlarını [onTurn]'a yönlendirir (aşağı = ileri). */
@Composable
fun VolumeKeyPaging(enabled: Boolean, onTurn: (forward: Boolean) -> Unit) {
    val current by rememberUpdatedState(onTurn)
    DisposableEffect(enabled) {
        if (!enabled) return@DisposableEffect onDispose { }
        val h: (Boolean) -> Unit = { forward -> current(forward) }
        VolumeKeys.set(h)
        onDispose { VolumeKeys.clear(h) }
    }
}
