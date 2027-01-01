/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader

import android.text.format.DateFormat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.absolutePadding
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsIgnoringVisibility
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.max
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.settings.ReadingScreen
import io.github.tekno5005.ecreader.settings.ThemeMode
import kotlinx.coroutines.delay
import java.util.Date

private const val MINUTE_MS = 60_000L

/** Sayfa ekranın kenarlarına kadar dolu. */
val NoBlank = PaddingValues(0.dp)

/** Üst ve alt bilgide yazanlar; [page] 1'den başlar, [count] 0 ise sayfa sayısı bilinmiyor. */
class PageInfo(val title: String, val page: Int, val count: Int)

/**
 * Sayfa ve [screen] ile çevresinde açık bırakılanlar. Ölçüler çubukların o anda görünüp görünmediğine bakmaz;
 * menü açılıp kapanınca metin yerinden oynamaz.
 *
 * @param theme sayfanın teması; [paper] onun zemin rengi
 * @param blank sayfanın üstte ve altta kendi bıraktığı boşluk; yer önce buradan alınır
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PageFrame(
    screen: ReadingScreen,
    info: PageInfo,
    theme: ThemeMode,
    paper: Color,
    blank: PaddingValues = NoBlank,
    page: @Composable () -> Unit,
) {
    val direction = LocalLayoutDirection.current
    val cutout = WindowInsets.displayCutout.asPaddingValues()
    val status = if (screen.statusBar) WindowInsets.statusBarsIgnoringVisibility.asPaddingValues() else NoBlank
    val navigation = if (screen.navigationBar) WindowInsets.navigationBarsIgnoringVisibility.asPaddingValues() else NoBlank
    val top = status.calculateTopPadding()
    val bottom = navigation.calculateBottomPadding()
    // Düğmeli gezinme çubuğu yatay telefonda yan kenardadır.
    val left = navigation.calculateLeftPadding(direction)
    val right = navigation.calculateRightPadding(direction)

    // Bilgi satırları kameranın ve açık bırakılan çubukların iç yanında durur.
    val line = with(LocalDensity.current) { MaterialTheme.typography.labelMedium.lineHeight.toDp() } + 12.dp
    val headerBottom = if (screen.header) max(top, cutout.calculateTopPadding()) + line else top
    val footerTop = if (screen.footer) max(bottom, cutout.calculateBottomPadding()) + line else bottom
    val sides = Modifier.absolutePadding(
        left = max(left, cutout.calculateLeftPadding(direction)) + 24.dp,
        right = max(right, cutout.calculateRightPadding(direction)) + 24.dp,
    )

    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier.fillMaxSize().absolutePadding(
                left = left,
                top = (headerBottom - blank.calculateTopPadding()).coerceAtLeast(0.dp),
                right = right,
                bottom = (footerTop - blank.calculateBottomPadding()).coerceAtLeast(0.dp),
            ),
        ) { page() }

        if (screen.header) {
            Box(
                Modifier.align(Alignment.TopCenter).fillMaxWidth().height(headerBottom).background(paper),
                contentAlignment = Alignment.BottomCenter,
            ) {
                // Durum çubuğu açıkken saat zaten orada yazar.
                InfoLine(info.title, if (screen.statusBar) "" else clock(), pageInk(theme), sides.height(line))
            }
        }
        if (screen.footer) {
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(footerTop).background(paper)) {
                val known = info.count > 0
                InfoLine(
                    if (known) string(R.string.page_of, info.page, info.count) else "",
                    if (known) "%${info.page * 100 / info.count}" else "",
                    pageInk(theme),
                    sides.height(line),
                )
            }
        }

        // Sistem simgelerinin rengi arayüz temasına göredir; arkaları sayfanın değil arayüzün renginde olmalı.
        val bar = Modifier.background(MaterialTheme.colorScheme.surface)
        Box(bar.align(Alignment.TopCenter).fillMaxWidth().height(top))
        Box(bar.align(Alignment.BottomCenter).fillMaxWidth().height(bottom))
        Box(bar.align(AbsoluteAlignment.CenterLeft).fillMaxHeight().width(left))
        Box(bar.align(AbsoluteAlignment.CenterRight).fillMaxHeight().width(right))
    }
}

@Composable
private fun InfoLine(start: String, end: String, ink: Color, modifier: Modifier) {
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
        val style = MaterialTheme.typography.labelMedium
        Text(start, Modifier.weight(1f), color = ink, style = style, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(end, color = ink, style = style, maxLines = 1)
    }
}

/** Saat; her dakika başında ve ekran yeniden açılınca yenilenir. */
@Composable
private fun clock(): String {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val now by produceState(System.currentTimeMillis(), lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                value = System.currentTimeMillis()
                delay(MINUTE_MS - value % MINUTE_MS)
            }
        }
    }
    return DateFormat.getTimeFormat(LocalContext.current).format(Date(now))
}
