/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.ui.theme

import android.animation.ValueAnimator
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.tekno5005.ecreader.themes.Scene
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Kurulu temanın arka plan resmi; hareket yalnızca çizimi yeniler, ekranın geri kalanına dokunmaz. */
@Composable
fun SceneBackground(scene: Scene, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier) {
        val density = LocalDensity.current
        val painter = remember(scene, constraints, density) {
            ScenePainter(scene, Size(constraints.maxWidth.toFloat(), constraints.maxHeight.toFloat()), density)
        }
        val frame = sceneFrame(scene, painter)
        Spacer(Modifier.fillMaxSize().graphicsLayer().drawBehind { painter.draw(this, frame.value) })
    }
}

private const val SMOOTH_FRAME_MS = 33L
private const val PIXEL_FRAME_MS = 83L

/**
 * Sahnenin çizilecek anı. Ekran görünmezken ve Android'de animasyonlar kapalıyken (ayar ya da pil tasarrufu) ilerlemez;
 * kareler oturan piksel çiziminde saniyede 12, pürüzsüz çizimde 30 kare yeter.
 */
@Composable
private fun sceneFrame(scene: Scene, painter: ScenePainter): State<ScenePainter.Frame> {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val moving = scene.layers.any { it.moving }
    val frame = remember(painter) {
        // Sistem saati: ekranlar arasında geçerken sahne baştan başlamaz.
        val now = if (moving && ValueAnimator.areAnimatorsEnabled()) System.nanoTime() / 1e9 else 0.0
        run { val start = System.nanoTime(); mutableStateOf(painter.prepare(now)).also { android.util.Log.i("DENIZ", "ilk ${(System.nanoTime() - start) / 1000}") } }
    }
    LaunchedEffect(lifecycle, painter) {
        if (!moving) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (ValueAnimator.areAnimatorsEnabled()) {
                val seconds = withFrameNanos { it / 1e9 }
                frame.value = withContext(Dispatchers.Default) {
                    val start = System.nanoTime(); val cpu = android.os.Debug.threadCpuTimeNanos()
                    painter.prepare(seconds).also { android.util.Log.i("DENIZ", "kare ${(System.nanoTime() - start) / 1000} ${(android.os.Debug.threadCpuTimeNanos() - cpu) / 1000}") }
                }
                delay(if (scene.pixel > 0f) PIXEL_FRAME_MS else SMOOTH_FRAME_MS)
            }
        }
    }
    return frame
}
