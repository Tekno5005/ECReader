/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.data.AnnotationEntity
import io.github.tekno5005.ecreader.data.AnnotationKind
import io.github.tekno5005.ecreader.data.PageProgress
import io.github.tekno5005.ecreader.data.highlight
import io.github.tekno5005.ecreader.data.shownPlace
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.ui.components.ConfirmDialog
import io.github.tekno5005.ecreader.ui.theme.LocalMenuTextSize

/** Kitabın yer imleri, notları ve vurguları; dokununca o konuma gidilir. */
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
    val highlights = items.filter { it.highlight != null }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        val tabs = @Composable {
            Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text(string(R.string.bookmarks_count, bookmarks.size)) })
            Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text(string(R.string.notes_count, notes.size)) })
            Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text(string(R.string.highlights_count, highlights.size)) })
        }
        // Büyütülen yazıda üç başlık dar ekrana sığmaz; sekmeler yana kayar.
        if (LocalMenuTextSize.current > 1f) {
            PrimaryScrollableTabRow(selectedTabIndex = tab, edgePadding = 0.dp, tabs = tabs)
        } else {
            PrimaryTabRow(selectedTabIndex = tab, tabs = tabs)
        }
        val list = listOf(bookmarks, notes, highlights)[tab]
        if (list.isEmpty()) {
            Text(
                when (tab) {
                    0 -> string(R.string.no_bookmarks)
                    1 -> string(R.string.no_notes)
                    else -> string(R.string.no_highlights)
                },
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
                        item.highlight?.let { color ->
                            Box(
                                Modifier.padding(end = 14.dp).size(16.dp).background(Color(color.argb), MaterialTheme.shapes.extraSmall)
                                    .semantics { contentDescription = color.label },
                            )
                        }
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
                            IconButton(onClick = { onEditNote(item) }) { Icon(Icons.Filled.Edit, contentDescription = string(R.string.edit)) }
                        }
                        IconButton(onClick = { onDelete(item) }) { Icon(Icons.Filled.Delete, contentDescription = string(R.string.delete)) }
                    }
                }
            }
        }
    }
}

private fun placeText(item: AnnotationEntity, pageCount: Int): String {
    // Eski sürüm başlıksız yer imine yüzde yazardı.
    val label = item.label?.takeIf { it.isNotBlank() && !it.startsWith("%") }?.let(::shownPlace)
    val page = string(R.string.page, PageProgress.pageAt(item.progress.toDouble(), pageCount)).takeIf { pageCount > 0 && it != label }
    return listOfNotNull(label, page).joinToString("  ·  ")
}

/** Not yazma/düzenleme penceresi. */
@Composable
fun NoteDialog(quote: String?, initial: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var text by remember { mutableStateOf(initial) }
    ConfirmDialog(
        title = if (initial.isEmpty()) string(R.string.take_note) else string(R.string.edit_note),
        confirm = string(R.string.save),
        enabled = text.isNotBlank(),
        onConfirm = { onSave(text.trim()) },
        onDismiss = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            quote?.takeIf { it.isNotBlank() }?.let {
                Text("“$it”", fontStyle = FontStyle.Italic, maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                label = { Text(string(R.string.note)) },
                minLines = 3,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
