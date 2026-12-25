/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.ui.theme

import android.animation.ValueAnimator
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.graphicsLayer
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.tekno5005.ecreader.themes.Scene
import kotlinx.coroutines.delay

/** Kurulu temanın arka plan resmi; hareket yalnızca çizimi yeniler, ekranın geri kalanına dokunmaz. */
@Composable
fun SceneBackground(scene: Scene, modifier: Modifier = Modifier) {
    val seconds = sceneClock(scene)
    Spacer(
        modifier.graphicsLayer().drawWithCache {
            val painter = ScenePainter(scene, size, this)
            onDrawBehind { painter.draw(this, seconds.value) }
        },
    )
}

private const val SMOOTH_FRAME_MS = 33L
private const val PIXEL_FRAME_MS = 83L

/**
 * Sahnenin saati. Ekran görünmezken ve Android'de animasyonlar kapalıyken (ayar ya da pil tasarrufu) durur;
 * kareler oturan piksel çiziminde saniyede 12, pürüzsüz çizimde 30 kare yeter.
 */
@Composable
private fun sceneClock(scene: Scene): State<Double> {
    val seconds = remember { mutableDoubleStateOf(0.0) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val moving = scene.layers.any { it.moving }
    LaunchedEffect(lifecycle, scene) {
        if (!moving) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (ValueAnimator.areAnimatorsEnabled()) {
                // Sistem saati: ekranlar arasında geçerken sahne baştan başlamaz.
                withFrameNanos { seconds.doubleValue = it / 1e9 }
                delay(if (scene.pixel > 0f) PIXEL_FRAME_MS else SMOOTH_FRAME_MS)
            }
        }
    }
    return seconds
}
