/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.library

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.reader.FontSetting
import io.github.tekno5005.ecreader.reader.NumberSetting
import io.github.tekno5005.ecreader.reader.Percent
import io.github.tekno5005.ecreader.settings.MenuText
import io.github.tekno5005.ecreader.settings.SettingsRepository
import kotlinx.coroutines.launch

/** Menü yazısının tipi ve boyutu; değişiklik panelin kendisinde de hemen görünür. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MenuTextSheet(settings: SettingsRepository, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val text by settings.menuText.collectAsStateWithLifecycle(initialValue = MenuText())

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Text(string(R.string.menu_text), style = MaterialTheme.typography.titleMedium)
            Text(
                string(R.string.menu_text_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            FontSetting(
                settings.userFonts, MenuText.FONTS, text.font,
                hint = string(R.string.menu_font_hint),
                first = true,
            ) { scope.launch { settings.setMenuFont(it) } }
            NumberSetting(string(R.string.font_size_percent), text.size, MenuText.MIN_SIZE..MenuText.MAX_SIZE, 0.05, Percent) {
                scope.launch { settings.setMenuTextSize(it) }
            }
        }
    }
}
