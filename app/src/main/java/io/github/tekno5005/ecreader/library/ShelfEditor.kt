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
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.data.LibraryBook
import io.github.tekno5005.ecreader.data.ShelfEntity
import io.github.tekno5005.ecreader.language.plural
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.ui.components.AppScaffold
import io.github.tekno5005.ecreader.ui.components.FittingText
import java.text.Collator
import java.util.Locale

/**
 * Rafın adı ve kitapları tek ekranda seçilir; seri tek satırdır, bütün kitaplarıyla girer.
 *
 * @param shelf null = yeni raf
 */
@Composable
fun ShelfEditor(
    shelf: ShelfEntity?,
    shelves: List<ShelfEntity>,
    books: List<LibraryBook>,
    onSave: (name: String, add: Set<Long>, remove: Set<Long>) -> Unit,
    onClose: () -> Unit,
) {
    val before = remember { books.filter { shelf != null && shelf.id in it.shelfIds }.map { it.id }.toSet() }
    BookPicker(
        title = if (shelf == null) string(R.string.new_shelf) else string(R.string.edit_shelf),
        nameLabel = string(R.string.shelf_name),
        startName = shelf?.name.orEmpty(),
        nameProblem = { name ->
            string(R.string.shelf_name_taken).takeIf { shelves.any { it.id != shelf?.id && it.name.equals(name, ignoreCase = true) } }
        },
        choices = remember(books) { books.withSeries(books) },
        start = before,
        onSave = { name, chosen -> onSave(name, chosen - before, before - chosen) },
        onClose = onClose,
    )
}

/**
 * Serinin adı ve kitapları tek ekranda seçilir. Başka serideki kitap seçilirse o seriden çıkar.
 *
 * @param series null = yeni seri
 * @param first yeni seriyi başlatan kitap; dosyasında aynı seri yazan kitaplarla birlikte seçili gelir
 */
@Composable
fun SeriesEditor(
    series: String?,
    first: LibraryBook?,
    names: List<String>,
    books: List<LibraryBook>,
    onSave: (name: String, add: Set<Long>, remove: Set<Long>) -> Unit,
    onClose: () -> Unit,
) {
    val before = remember { books.filter { series != null && it.series == series }.map { it.id }.toSet() }
    val start = remember {
        val inFile = first?.book?.series
        val same = books.filter { inFile != null && it.series == null && it.book.series.equals(inFile, ignoreCase = true) }
        before + same.map { it.id } + listOfNotNull(first?.id)
    }
    BookPicker(
        title = if (series == null) string(R.string.new_series) else string(R.string.edit_series),
        nameLabel = string(R.string.series_name),
        startName = series ?: first?.book?.series.orEmpty(),
        nameProblem = { name ->
            string(R.string.series_name_taken).takeIf { names.any { it != series && it.equals(name, ignoreCase = true) } }
        },
        choices = remember(books) { books.map(LibraryEntry::Book) },
        start = start,
        onSave = { name, chosen -> onSave(name, chosen - before, before - chosen) },
        onClose = onClose,
    )
}

/** @param nameProblem ad kullanılamıyorsa nedeni */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BookPicker(
    title: String,
    nameLabel: String,
    startName: String,
    nameProblem: (String) -> String?,
    choices: List<LibraryEntry.Readable>,
    start: Set<Long>,
    onSave: (name: String, chosen: Set<Long>) -> Unit,
    onClose: () -> Unit,
) {
    var chosen by remember { mutableStateOf(start) }
    var name by remember { mutableStateOf(startName) }
    var query by remember { mutableStateOf("") }
    val problem = nameProblem(name.trim())
    fun Set<Long>.has(entry: LibraryEntry.Readable) = entry.books.first().id in this
    // Baştan seçili olanlar üsttedir; seçim değişince satırlar yer değiştirmez.
    val sorted = remember(choices) {
        val collator = Collator.getInstance(Locale.forLanguageTag("tr"))
        choices.sortedWith(compareByDescending<LibraryEntry.Readable> { start.has(it) }.thenBy(collator) { it.title })
    }

    BackHandler(onBack = onClose)
    AppScaffold(
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.Filled.Close, contentDescription = string(R.string.cancel)) }
                },
                title = { FittingText(title) },
                actions = {
                    TextButton(
                        enabled = name.isNotBlank() && problem == null && chosen.isNotEmpty(),
                        onClick = { onSave(name.trim(), chosen) },
                    ) { Text(string(R.string.save)) }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            OutlinedTextField(
                name, { name = it },
                label = { Text(nameLabel) },
                singleLine = true,
                isError = problem != null,
                supportingText = { Text(problem ?: plural(R.plurals.books_selected, chosen.size, chosen.size)) },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
            OutlinedTextField(
                query, { query = it },
                placeholder = { Text(string(R.string.search_books)) },
                leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            )
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 320.dp),
                contentPadding = PaddingValues(bottom = 16.dp),
                modifier = Modifier.weight(1f),
            ) {
                val shown = sorted.filter { entry -> entry.books.any { it.matches(query) } }
                items(shown, key = { it.books.first().id }) { entry ->
                    val ids = entry.books.map { it.id }.toSet()
                    BookChoice(entry, chosen.has(entry)) { on -> chosen = if (on) chosen + ids else chosen - ids }
                }
            }
        }
    }
}

@Composable
private fun BookChoice(entry: LibraryEntry.Readable, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).toggleable(checked, role = Role.Checkbox, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(entry.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val detail = when (entry) {
                is LibraryEntry.Book -> listOfNotNull(entry.item.book.author, entry.item.series?.let { string(R.string.in_series, it) }).joinToString(", ")
                is LibraryEntry.Series -> plural(R.plurals.series_book_count, entry.books.size, entry.books.size)
            }
            if (detail.isNotEmpty()) {
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
