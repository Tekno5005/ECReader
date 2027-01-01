/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string

/**
 * Yazılana uyan bölümler, listedeki sıralarıyla. Sayı yazılırsa adında tam o sayı geçenler; yoksa listede o
 * sıradaki bölüm. Yazılan boşsa hepsi.
 */
internal fun findChapters(titles: List<String>, text: String): List<IndexedValue<String>> {
    val all = titles.withIndex().toList()
    val wanted = text.trim()
    if (wanted.isEmpty()) return all
    val digits = wanted.trimStart('0')
    if (digits.isNotEmpty() && digits.all { it in '0'..'9' }) {
        val whole = Regex("(?<![0-9])0*$digits(?![0-9])")
        all.filter { whole.containsMatchIn(it.value) }.ifEmpty { null }?.let { return it }
        digits.toIntOrNull()?.let { all.getOrNull(it - 1) }?.let { return listOf(it) }
    }
    return all.filter { it.value.contains(wanted, ignoreCase = true) }
}

/**
 * Kitabın bölüm listesi; [current] bölümünden açılır. Seçilince önce panel kapanır.
 *
 * @param depth alt başlığın düzeyi; 0 en üsttür
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChapterSheet(
    heading: String,
    titles: List<String>,
    current: Int?,
    onOpen: (Int) -> Unit,
    onDismiss: () -> Unit,
    depth: (Int) -> Int = { 0 },
) {
    // Birkaç bölüm yukarıdan başlar ki okunanın çevresi görünsün.
    val start = ((current ?: 0) - 3).coerceAtLeast(0)
    val list = rememberLazyListState(initialFirstVisibleItemIndex = start)
    var filter by rememberSaveable { mutableStateOf("") }
    val shown = remember(titles, filter) { findChapters(titles, filter) }
    var searched by remember { mutableStateOf(filter) }
    LaunchedEffect(filter) {
        if (filter == searched) return@LaunchedEffect
        searched = filter
        list.scrollToItem(if (filter.isBlank()) start else 0)
    }

    // Yarım açılmaz: klavye çıkınca listeye yer kalsın.
    val sheet = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Text(
            if (titles.isEmpty()) heading else "$heading (${titles.size})",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        if (titles.isEmpty()) {
            Text(string(R.string.no_contents), modifier = Modifier.padding(16.dp).navigationBarsPadding())
            return@ModalBottomSheet
        }
        OutlinedTextField(
            value = filter,
            onValueChange = { filter = it },
            label = { Text(string(R.string.find_chapter)) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        HorizontalDivider()
        // Yükseklik sabit kalır; yoksa arama sonuçları azaldıkça panel küçülüp kutu aşağı kayardı.
        LazyColumn(state = list, modifier = Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
            if (shown.isEmpty()) item { Text(string(R.string.chapter_not_found), modifier = Modifier.padding(16.dp)) }
            items(shown, key = { it.index }) { (index, title) ->
                ChapterRow(title, index == current, depth(index)) {
                    onDismiss()
                    onOpen(index)
                }
            }
        }
    }
}

@Composable
internal fun ChapterRow(title: String, current: Boolean, depth: Int = 0, onClick: () -> Unit) {
    Text(
        title,
        style = MaterialTheme.typography.bodyLarge,
        color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth()
            .background(if (current) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
            .semantics { selected = current }
            .clickable(onClick = onClick)
            .padding(start = (16 + depth * 16).dp, end = 16.dp, top = 14.dp, bottom = 14.dp),
    )
}
