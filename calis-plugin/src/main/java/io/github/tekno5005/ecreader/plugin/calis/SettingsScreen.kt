/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugin.calis

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
internal fun SettingsScreen(newPerDay: Int, onChange: (Int) -> Unit, onBack: () -> Unit) {
    var licenses by rememberSaveable { mutableStateOf(false) }
    if (licenses) {
        BackHandler { licenses = false }
        Screen(title = "Lisanslar", onBack = { licenses = false }) { Licenses() }
        return
    }
    Screen(title = "Çalış ayarları", onBack = onBack) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text("Günlük yeni kelime", style = MaterialTheme.typography.bodyLarge)
            Row(
                Modifier.fillMaxWidth().height(48.dp).border(1.dp, MaterialTheme.colorScheme.outline),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { onChange(newPerDay - 1) }, enabled = newPerDay > 1) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "Azalt")
                }
                Text("$newPerDay", textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                IconButton(onClick = { onChange(newPerDay + 1) }, enabled = newPerDay < StudyViewModel.MAX_NEW) {
                    Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "Artır")
                }
            }
            Hint(
                "Tekrarlarla birlikte bir günde en çok ${newPerDay * CARDS_PER_NEW_WORD} kart sorulur, kalanı sonraki güne " +
                    "geçer. Bu ayar yalnızca bu cihaz içindir; ilerlemeniz ECReader ile eşitlenir.",
            )
            Hint("Tekrar aralığı $LEARNED_DAYS günü geçen kelime öğrenildi sayılır ve kitaplarda altı çizilmez.")
            HorizontalDivider()
            Text(
                "Lisanslar",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.fillMaxWidth().clickable(role = Role.Button) { licenses = true }.padding(vertical = 14.dp),
            )
        }
    }
}

@Composable
private fun Hint(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

/** Uzun metin tek parça çizilmesin diye boş satırlardan bölünür. */
@Composable
private fun Licenses() {
    val assets = LocalContext.current.assets
    val paragraphs by produceState(emptyList<String>()) {
        value = withContext(Dispatchers.IO) {
            assets.open("licenses.txt").bufferedReader().use { it.readText() }.split(Regex("\\R\\s*\\R"))
        }
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), modifier = Modifier.fillMaxSize()) {
        items(paragraphs) { Text(it.trimEnd(), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 12.dp)) }
    }
}
