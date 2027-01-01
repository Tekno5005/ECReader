/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.library

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.verticalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.data.LibraryBook
import io.github.tekno5005.ecreader.language.plural
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.ui.components.ConfirmDialog
import io.github.tekno5005.ecreader.ui.components.dialogBorder

/**
 * Seriye dokununca açılır: okunacak kitap seçilir. Uzun basınca kitabın kartı (işlemleri) gösterilir, satırdaki düğme
 * kitabı okundu yapar, sağdaki tutamak sürüklenince kitapların sırası değişir.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeriesSheet(
    series: LibraryEntry.Series,
    onOpen: (LibraryBook) -> Unit,
    onLongPress: (LibraryBook) -> Unit,
    onToggleFinished: (LibraryBook) -> Unit,
    onReorder: (List<Long>) -> Unit,
    onDismiss: () -> Unit,
) {
    // Yarım açılmaz: uzun seride bütün kitaplar hemen görünsün.
    val sheet = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    val list = rememberLazyListState()
    val saved = series.books.map { it.id }
    val order = remember { DragOrder(list, saved, onReorder) }
    LaunchedEffect(saved) { order.ids = saved }
    LaunchedEffect(order.dragged) { if (order.dragged != null) order.scrollAtEdges() }
    // Yeni sıra, veritabanı güncellenene kadar buradan gelir.
    val books = series.books.sortedBy { order.ids.indexOf(it.id) }

    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Text(
            series.name,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        )
        LazyColumn(Modifier.navigationBarsPadding(), state = list) {
            items(books, key = { it.id }) { item ->
                val place = if (order.dragged == item.id) {
                    Modifier.zIndex(1f).graphicsLayer { translationY = order.shift() }
                        .background(MaterialTheme.colorScheme.surface)
                        .border(1.dp, MaterialTheme.colorScheme.outline)
                } else {
                    Modifier.animateItem()
                }
                Row(
                    place.fillMaxWidth()
                        .semantics { customActions = moveActions(order, item.id) }
                        .combinedClickable(
                            onClickLabel = string(R.string.open_book),
                            onLongClickLabel = string(R.string.book_actions),
                            onLongClick = { onLongPress(item) },
                            onClick = { onOpen(item) },
                        )
                        .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BookCover(item.book, Modifier.width(48.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(item.book.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        DottedProgress(item)
                    }
                    Toggle(item.finished, Icons.Filled.DoneAll, string(R.string.finished), Modifier) { onToggleFinished(item) }
                    if (books.size > 1) DragHandle(order, item.id)
                }
            }
        }
    }
}

/** Ekran okuyucuda sürüklemenin yerini tutan işlemler. */
private fun moveActions(order: DragOrder, id: Long): List<CustomAccessibilityAction> {
    val index = order.ids.indexOf(id)
    fun action(label: String, to: Int) = CustomAccessibilityAction(label) {
        order.move(id, to)
        true
    }
    return buildList {
        if (index > 0) add(action(string(R.string.move_up), index - 1))
        if (index in 0 until order.ids.lastIndex) add(action(string(R.string.move_down), index + 1))
    }
}

@Composable
private fun DragHandle(order: DragOrder, id: Long) {
    Box(
        Modifier.size(48.dp).pointerInput(order, id) {
            awaitEachGesture {
                // Dokunuş burada kalır: satır kitabı açmaz, basılı tutunca kitabın kartını göstermez.
                val down = awaitFirstDown()
                down.consume()
                order.start(id)
                val released = verticalDrag(down.id) { change ->
                    order.drag(change.positionChange().y)
                    change.consume()
                }
                if (released) order.drop() else order.cancel()
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Filled.DragHandle, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Kitabın serisi: var olanlardan biri seçilir, yeni seri açılır ya da kitap seriden çıkarılır. */
@Composable
fun SeriesDialog(
    item: LibraryBook,
    series: List<String>,
    onChoose: (String) -> Unit,
    onNew: () -> Unit,
    onRemove: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        modifier = Modifier.dialogBorder(),
        onDismissRequest = onDismiss,
        title = { Text(string(R.string.series)) },
        text = {
            LazyColumn(Modifier.heightIn(max = 280.dp)) {
                items(series, key = { it }) { name ->
                    val selected = name == item.series
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            .selectable(selected, role = Role.RadioButton) { onChoose(name) },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selected, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text(name, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onNew) { Text(string(R.string.new_series)) } },
        dismissButton = {
            if (item.series != null) TextButton(onClick = { onRemove(item.series) }) { Text(string(R.string.remove_from_series)) }
        },
    )
}

@Composable
fun DissolveSeriesDialog(series: LibraryEntry.Series, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    ConfirmDialog(title = string(R.string.dissolve_series_title), confirm = string(R.string.dissolve), onConfirm = onConfirm, onDismiss = onDismiss) {
        Text(plural(R.plurals.dissolve_series_text, series.books.size, series.name, series.books.size))
    }
}
