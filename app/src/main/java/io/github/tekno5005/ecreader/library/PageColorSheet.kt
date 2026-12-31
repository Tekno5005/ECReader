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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.reader.OptionSetting
import io.github.tekno5005.ecreader.settings.PageColor
import io.github.tekno5005.ecreader.settings.SettingsRepository
import kotlinx.coroutines.launch

/** Her dosya türünün sayfa rengi. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageColorSheet(settings: SettingsRepository, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val colors = settings.pageColors.collectAsStateWithLifecycle(initialValue = null).value ?: return

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            Text("Sayfa rengi", style = MaterialTheme.typography.titleMedium)
            Text(
                "Kitap, dosya türünün renginde açılır. “Temaya göre” seçiliyse sayfa Gece ve Sepya temasında o renge döner, " +
                    "Açık ve Sistem'de kendi renginde kalır.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
            colors.entries.forEachIndexed { index, (format, color) ->
                OptionSetting(format.label, PageColor.entries, color, { it.label }, first = index == 0) {
                    scope.launch { settings.setPageColor(format, it) }
                }
            }
        }
    }
}
