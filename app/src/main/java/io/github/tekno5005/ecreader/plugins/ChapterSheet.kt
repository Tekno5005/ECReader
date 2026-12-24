/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugins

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
import io.github.tekno5005.ecreader.plugin.api.ChapterItem

/**
 * Yazılana uyan bölümler, listedeki sıralarıyla. Sayı yazılırsa adında tam o sayı geçenler; yoksa listede o
 * sıradaki bölüm. Yazılan boşsa hepsi.
 */
internal fun findChapters(chapters: List<ChapterItem>, text: String): List<IndexedValue<ChapterItem>> {
    val all = chapters.withIndex().toList()
    val wanted = text.trim()
    if (wanted.isEmpty()) return all
    val digits = wanted.trimStart('0')
    if (digits.isNotEmpty() && digits.all { it in '0'..'9' }) {
        val whole = Regex("(?<![0-9])0*$digits(?![0-9])")
        all.filter { whole.containsMatchIn(it.value.title) }.ifEmpty { null }?.let { return it }
        digits.toIntOrNull()?.let { all.getOrNull(it - 1) }?.let { return listOf(it) }
    }
    return all.filter { it.value.title.contains(wanted, ignoreCase = true) }
}

/** Kitabın bölüm listesi; [current] bölümünden açılır. Seçilince önce panel kapanır. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChapterSheet(chapters: List<ChapterItem>, current: Int?, onOpen: (Int) -> Unit, onDismiss: () -> Unit) {
    // Birkaç bölüm yukarıdan başlar ki okunanın çevresi görünsün.
    val start = ((current ?: 0) - 3).coerceAtLeast(0)
    val list = rememberLazyListState(initialFirstVisibleItemIndex = start)
    var filter by rememberSaveable { mutableStateOf("") }
    val shown = remember(chapters, filter) { findChapters(chapters, filter) }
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
            "Bölümler (${chapters.size})",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        OutlinedTextField(
            value = filter,
            onValueChange = { filter = it },
            label = { Text("Bölüm bul (numara veya ad)") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        HorizontalDivider()
        // Yükseklik sabit kalır; yoksa arama sonuçları azaldıkça panel küçülüp kutu aşağı kayardı.
        LazyColumn(state = list, modifier = Modifier.fillMaxSize().navigationBarsPadding().imePadding()) {
            if (shown.isEmpty()) item { Text("Bölüm bulunamadı.", modifier = Modifier.padding(16.dp)) }
            items(shown, key = { it.index }) { (index, chapter) ->
                ChapterRow(chapter.title, index == current) {
                    onDismiss()
                    onOpen(index)
                }
            }
        }
    }
}

@Composable
internal fun ChapterRow(title: String, current: Boolean, onClick: () -> Unit) {
    Text(
        title,
        style = MaterialTheme.typography.bodyLarge,
        color = if (current) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth()
            .background(if (current) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent)
            .semantics { selected = current }
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    )
}
