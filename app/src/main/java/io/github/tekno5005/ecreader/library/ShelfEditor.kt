/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.library

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tekno5005.ecreader.data.LibraryBook
import io.github.tekno5005.ecreader.data.ShelfEntity
import io.github.tekno5005.ecreader.ui.components.AppScaffold
import java.text.Collator
import java.util.Locale

/**
 * Rafın adı ve kitapları tek ekranda seçilir.
 *
 * @param shelf null = yeni raf
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShelfEditor(
    shelf: ShelfEntity?,
    shelves: List<ShelfEntity>,
    books: List<LibraryBook>,
    onSave: (name: String, add: Set<Long>, remove: Set<Long>) -> Unit,
    onClose: () -> Unit,
) {
    val before = remember { books.filter { shelf != null && shelf.id in it.shelfIds }.map { it.id }.toSet() }
    var chosen by remember { mutableStateOf(before) }
    var name by remember { mutableStateOf(shelf?.name.orEmpty()) }
    var query by remember { mutableStateOf("") }
    val nameTaken = shelves.any { it.id != shelf?.id && it.name.equals(name.trim(), ignoreCase = true) }
    // Raftakiler üsttedir; seçim değişince satırlar yer değiştirmez.
    val sorted = remember(books) {
        val collator = Collator.getInstance(Locale.forLanguageTag("tr"))
        books.sortedWith(compareByDescending<LibraryBook> { it.id in before }.thenBy(collator) { it.book.title })
    }

    BackHandler(onBack = onClose)
    AppScaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = "Vazgeç") }
                },
                title = { Text(if (shelf == null) "Yeni raf" else "Rafı düzenle") },
                actions = {
                    TextButton(
                        enabled = name.isNotBlank() && !nameTaken && chosen.isNotEmpty(),
                        onClick = { onSave(name.trim(), chosen - before, before - chosen) },
                    ) { Text("Kaydet") }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            OutlinedTextField(
                name, { name = it },
                label = { Text("Raf adı") },
                singleLine = true,
                isError = nameTaken,
                supportingText = { Text(if (nameTaken) "Bu adda bir raf var." else "${chosen.size} kitap seçildi") },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
            OutlinedTextField(
                query, { query = it },
                placeholder = { Text("Kitap ara") },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 320.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                modifier = Modifier.weight(1f),
            ) {
                items(sorted.filter { it.matches(query) }, key = { it.id }) { item ->
                    BookChoice(item, item.id in chosen) { on -> chosen = if (on) chosen + item.id else chosen - item.id }
                }
            }
        }
    }
}

@Composable
private fun BookChoice(item: LibraryBook, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(checked, role = Role.Checkbox, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(item.book.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
            item.book.author?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
