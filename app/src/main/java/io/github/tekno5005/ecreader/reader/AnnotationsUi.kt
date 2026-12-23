/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tekno5005.ecreader.data.AnnotationEntity
import io.github.tekno5005.ecreader.data.AnnotationKind
import io.github.tekno5005.ecreader.data.PageProgress

/** Kitabın yer imleri ve notları; dokununca o konuma gidilir. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AnnotationsSheet(
    items: List<AnnotationEntity>,
    onOpen: (AnnotationEntity) -> Unit,
    onDelete: (AnnotationEntity) -> Unit,
    onEditNote: (AnnotationEntity) -> Unit,
    onDismiss: () -> Unit,
    /** Etiketinde sayfa yazmayan kitaplarda (EPUB) sayfa numarası bundan bulunur. */
    pageCount: Int = 0,
) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    val bookmarks = items.filter { it.kind == AnnotationKind.BOOKMARK }
    val notes = items.filter { it.kind == AnnotationKind.NOTE }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        PrimaryTabRow(selectedTabIndex = tab) {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Yer imleri (${bookmarks.size})") })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Notlar (${notes.size})") })
        }
        val list = if (tab == 0) bookmarks else notes
        if (list.isEmpty()) {
            Text(
                if (tab == 0) "Yer imi yok. Üst çubuktaki yer imi düğmesiyle bu sayfayı işaretleyin."
                else "Not yok. Metni seçip \"Not al\"ı veya üst çubuktaki not düğmesini kullanın.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(24.dp),
            )
        } else {
            LazyColumn(Modifier.navigationBarsPadding().heightIn(max = 520.dp)) {
                items(list, key = { it.uid }) { item ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onOpen(item) }.padding(start = 20.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                placeText(item, pageCount),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            item.quote?.takeIf { it.isNotBlank() }?.let {
                                Text("“$it”", style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic, maxLines = 3, overflow = TextOverflow.Ellipsis)
                            }
                            item.note?.takeIf { it.isNotBlank() }?.let {
                                Text(it, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                        if (item.kind == AnnotationKind.NOTE) {
                            IconButton(onClick = { onEditNote(item) }) { Icon(Icons.Filled.Edit, contentDescription = "Düzenle") }
                        }
                        IconButton(onClick = { onDelete(item) }) { Icon(Icons.Filled.Delete, contentDescription = "Sil") }
                    }
                }
            }
        }
    }
}

private fun placeText(item: AnnotationEntity, pageCount: Int): String {
    // Eski sürüm başlıksız yer imine yüzde yazardı.
    val label = item.label?.takeIf { it.isNotBlank() && !it.startsWith("%") }
    val page = "Sayfa ${PageProgress.pageAt(item.progress.toDouble(), pageCount)}".takeIf { pageCount > 0 && it != label }
    return listOfNotNull(label, page).joinToString("  ·  ")
}

/** Not yazma/düzenleme penceresi. */
@Composable
fun NoteDialog(quote: String?, initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial.isEmpty()) "Not al" else "Notu düzenle") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                quote?.takeIf { it.isNotBlank() }?.let {
                    Text("“$it”", fontStyle = FontStyle.Italic, maxLines = 4, overflow = TextOverflow.Ellipsis)
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Not") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = { TextButton(enabled = text.isNotBlank(), onClick = { onSave(text.trim()) }) { Text("Kaydet") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
}
