/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.dp
import io.github.tekno5005.ecreader.settings.ReadingScreen

/** Sayfa ekranın kenarlarına kadar dolu. */
val NoBlank = PaddingValues(0.dp)

/**
 * Sayfa ve [screen] ile çevresinde açık bırakılanlar. Ölçüler çubukların o anda görünüp görünmediğine bakmaz;
 * menü açılıp kapanınca metin yerinden oynamaz.
 *
 * @param blank sayfanın üstte ve altta kendi bıraktığı boşluk; yer önce buradan alınır
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PageFrame(screen: ReadingScreen, blank: PaddingValues = NoBlank, page: @Composable () -> Unit) {
    val direction = LocalLayoutDirection.current
    val status = if (screen.statusBar) WindowInsets.statusBarsIgnoringVisibility.asPaddingValues() else NoBlank
    val navigation = if (screen.navigationBar) WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues() else NoBlank
    val top = status.calculateTopPadding()
    val bottom = navigation.calculateBottomPadding()
    // Düğmeli gezinme çubuğu yatay telefonda yan kenardadır.
    val left = navigation.calculateLeftPadding(direction)
    val right = navigation.calculateRightPadding(direction)

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().absolutePadding(
                left = left,
                top = (top - blank.calculateTopPadding()).coerceAtLeast(0.dp),
                right = right,
                bottom = (bottom - blank.calculateBottomPadding()).coerceAtLeast(0.dp),
            ),
        ) { page() }
        // Sistem simgelerinin rengi arayüz temasına göredir; arkaları sayfanın değil arayüzün renginde olmalı.
        val bar = Modifier.background(MaterialTheme.colorScheme.surface)
        Box(bar.align(Alignment.TopCenter).fillMaxWidth().height(top))
        Box(bar.align(Alignment.BottomCenter).fillMaxWidth().height(bottom))
        Box(bar.align(AbsoluteAlignment.CenterLeft).fillMaxHeight().width(left))
        Box(bar.align(AbsoluteAlignment.CenterRight).fillMaxHeight().width(right))
    }
}
