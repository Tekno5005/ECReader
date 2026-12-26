/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.appicon

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import io.github.tekno5005.ecreader.ui.components.AppScaffold
import io.github.tekno5005.ecreader.ui.components.BackButton
import io.github.tekno5005.ecreader.ui.components.FittingText
import io.github.tekno5005.ecreader.ui.components.cardBorder

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppIconScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var selected by remember { mutableStateOf(AppIcon.current(context)) }
    AppScaffold(
        topBar = { TopAppBar(title = { FittingText("Uygulama simgesi") }, navigationIcon = { BackButton(onBack) }) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Card(border = cardBorder()) {
                Text(
                    "Simgeyi seçince ECReader kapanabilir; ana ekrandan yeniden açın. Yeni simgenin ana ekrana gelmesi birkaç " +
                        "saniye sürebilir. Gelmezse simgeyi uygulamalar listesinden ana ekrana sürükleyin.",
                    modifier = Modifier.padding(16.dp),
                )
            }
            Card(border = cardBorder()) {
                Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    AppIcon.entries.forEachIndexed { index, icon ->
                        if (index > 0) HorizontalDivider()
                        IconRow(icon, icon == selected) {
                            selected = icon
                            AppIcon.select(context, icon)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun IconRow(icon: AppIcon, selected: Boolean, onSelect: () -> Unit) {
    val context = LocalContext.current
    val size = with(LocalDensity.current) { 56.dp.roundToPx() }
    // Android simgeyi telefonun kendi simge biçiminde (daire, yuvarlak kare) çizer.
    val image = remember(icon, size) { requireNotNull(context.getDrawable(icon.icon)).toBitmap(size, size).asImageBitmap() }
    Row(
        // Seçili simgeye dokunmak hiçbir şeyi değiştirmez.
        Modifier.fillMaxWidth().selectable(selected, role = Role.RadioButton) { if (!selected) onSelect() }
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Image(image, contentDescription = null, modifier = Modifier.padding(horizontal = 16.dp).size(56.dp))
        Text(icon.label)
    }
}
