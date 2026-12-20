/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import io.github.tekno5005.ecreader.settings.SettingsRepository
import io.github.tekno5005.ecreader.settings.ThemeMode
import kotlin.math.roundToInt

/**
 * Okuyucu ayarları: tema (her iki okuyucu) ve yazı boyutu (yalnızca EPUB;
 * [fontSize] null ise gösterilmez).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderSettingsSheet(
    themeMode: ThemeMode,
    onThemeChange: (ThemeMode) -> Unit,
    fontSize: Double?,
    onFontSizeChange: (Double) -> Unit,
    onDismiss: () -> Unit,
) {
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Tema", style = MaterialTheme.typography.titleSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ThemeMode.entries.forEach { mode ->
                    FilterChip(
                        selected = mode == themeMode,
                        onClick = { onThemeChange(mode) },
                        label = { Text(mode.readerLabel()) },
                    )
                }
            }
            Text(
                "Sistem ve Açık temada sayfalar orijinal renkleriyle gösterilir.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (fontSize != null) {
                // Kaydırırken yalnızca yerel değer değişir; bırakınca kaydedilir (her adımda
                // yeniden sayfalama yapılmasın).
                var local by remember(fontSize) { mutableFloatStateOf(fontSize.toFloat()) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Yazı boyutu", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                    Text("%${(local * 100).roundToInt()}", style = MaterialTheme.typography.labelLarge)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { onFontSizeChange((fontSize - 0.1).coerceAtLeast(SettingsRepository.MIN_FONT_SIZE)) }) {
                        Text("A−")
                    }
                    Slider(
                        value = local,
                        onValueChange = { local = it },
                        onValueChangeFinished = { onFontSizeChange(local.toDouble()) },
                        valueRange = SettingsRepository.MIN_FONT_SIZE.toFloat()..SettingsRepository.MAX_FONT_SIZE.toFloat(),
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = { onFontSizeChange((fontSize + 0.1).coerceAtMost(SettingsRepository.MAX_FONT_SIZE)) }) {
                        Text("A+")
                    }
                }
            }
        }
    }
}

private fun ThemeMode.readerLabel() = when (this) {
    ThemeMode.SYSTEM -> "Sistem"
    ThemeMode.LIGHT -> "Açık"
    ThemeMode.NIGHT -> "Gece"
    ThemeMode.SEPIA -> "Sepya"
}
