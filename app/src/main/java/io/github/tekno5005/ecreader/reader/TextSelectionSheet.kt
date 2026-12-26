/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.data.HighlightColor
import io.github.tekno5005.ecreader.settings.SettingsRepository
import io.github.tekno5005.ecreader.settings.TextAction
import io.github.tekno5005.ecreader.settings.TextMenu
import io.github.tekno5005.ecreader.ui.components.BackButton
import io.github.tekno5005.ecreader.ui.components.menuBorder
import kotlinx.coroutines.launch

/** Metin seçmenin ayarları: seçilince ne olacağı ve menünün düğmeleri. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TextSelectionSheet(settings: SettingsRepository, kind: ReaderKind, onDismiss: () -> Unit, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val direct by settings.textAction.collectAsStateWithLifecycle(initialValue = null)
    val quick by settings.quickHighlight.collectAsStateWithLifecycle(initialValue = HighlightColor.YELLOW)
    val menu by settings.textMenu.collectAsStateWithLifecycle(initialValue = TextMenu())

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Row(Modifier.heightIn(min = 48.dp).padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            BackButton(onBack)
            Text("Metin seçme", style = MaterialTheme.typography.titleMedium)
        }
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            OptionSetting(
                "Metin seçilince", listOf(null) + TextAction.entries, direct,
                { action ->
                    when (action) {
                        null -> "Menüyü aç"
                        TextAction.HIGHLIGHT -> "Hemen vurgula (hızlı vurgu)"
                        else -> action.label
                    }
                },
                hint = listOfNotNull(
                    if (direct == null) null else
                        "Menü açılmaz, parmağınızı kaldırınca bu iş yapılır. Birden çok kelime için uzun basıp kaldırmadan sürükleyin.",
                    if (kind != ReaderKind.PDF) null else
                        "PDF'te metin seçmek Android 15 ve üstünü gerektirir. " +
                            if (direct == null) "Tek kelimeye uzun basmak çevirisini, sürükleyerek seçmek menüyü açar." else "",
                ).joinToString(" ").trim().ifEmpty { null },
                first = true,
                below = {
                    if (direct == TextAction.HIGHLIGHT) {
                        Row {
                            HighlightColor.entries.forEach { color ->
                                Swatch(color, selected = color == quick) { scope.launch { settings.setQuickHighlight(color) } }
                            }
                        }
                    }
                },
            ) { scope.launch { settings.setTextAction(it) } }
            TextMenuSetting(menu) { scope.launch { settings.setTextMenu(it) } }
        }
    }
}

/** Menünün düğmeleri alt alta: dokununca gizlenir ya da gösterilir, oklar sırasını değiştirir. */
@Composable
private fun TextMenuSetting(menu: TextMenu, onChange: (TextMenu) -> Unit) {
    Setting("Menünün düğmeleri", hint = "Dokunduğunuz düğme gizlenir ya da gösterilir, oklar sırasını değiştirir. En az biri görünür kalır.") {
        Column(Modifier.fillMaxWidth().border(menuBorder(), MaterialTheme.shapes.extraSmall)) {
            menu.order.forEachIndexed { index, action ->
                if (index > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                val shown = action !in menu.hidden
                Row(
                    Modifier.fillMaxWidth()
                        .toggleable(shown, enabled = !menu.isOnlyVisible(action), role = Role.Checkbox) { onChange(menu.toggled(action)) }
                        .padding(start = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(20.dp)) { if (shown) Icon(Icons.Filled.Check, contentDescription = null) }
                    Text(
                        action.label,
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (shown) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f).padding(horizontal = 14.dp),
                    )
                    IconButton(onClick = { onChange(menu.moved(action, -1)) }, enabled = index > 0) {
                        Icon(Icons.Filled.KeyboardArrowUp, contentDescription = "${action.label}: yukarı")
                    }
                    IconButton(onClick = { onChange(menu.moved(action, 1)) }, enabled = index < menu.order.lastIndex) {
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = "${action.label}: aşağı")
                    }
                }
            }
        }
        if (menu != TextMenu()) {
            OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { onChange(TextMenu()) }) { Text("Varsayılana dön") }
        }
    }
}
