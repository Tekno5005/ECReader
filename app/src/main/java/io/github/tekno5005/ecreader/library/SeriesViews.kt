/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.library

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tekno5005.ecreader.data.LibraryBook
import io.github.tekno5005.ecreader.ui.components.ConfirmDialog
import io.github.tekno5005.ecreader.ui.components.dialogBorder

/** Seriye dokununca açılır: okunacak kitap seçilir. Uzun basınca kitabın kartı (işlemleri) gösterilir. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SeriesSheet(
    series: LibraryEntry.Series,
    onOpen: (LibraryBook) -> Unit,
    onLongPress: (LibraryBook) -> Unit,
    onDismiss: () -> Unit,
) {
    // Yarım açılmaz: uzun seride bütün kitaplar hemen görünsün.
    val sheet = rememberBottomSheetState(SheetValue.Hidden, setOf(SheetValue.Hidden, SheetValue.Expanded))
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheet) {
        Text(
            series.name,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        )
        LazyColumn(Modifier.navigationBarsPadding()) {
            items(series.books, key = { it.id }) { item ->
                Row(
                    Modifier.fillMaxWidth()
                        .combinedClickable(
                            onClickLabel = "Kitabı aç",
                            onLongClickLabel = "Kitap işlemleri",
                            onLongClick = { onLongPress(item) },
                            onClick = { onOpen(item) },
                        )
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BookCover(item.book, Modifier.width(48.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(item.book.title, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        DottedProgress(item.book)
                    }
                }
            }
        }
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
        title = { Text("Seri") },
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
        confirmButton = { TextButton(onClick = onNew) { Text("Yeni seri") } },
        dismissButton = {
            if (item.series != null) TextButton(onClick = { onRemove(item.series) }) { Text("Seriden çıkar") }
        },
    )
}

@Composable
fun DissolveSeriesDialog(series: LibraryEntry.Series, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    ConfirmDialog(title = "Seri dağıtılsın mı?", confirm = "Dağıt", onConfirm = onConfirm, onDismiss = onDismiss) {
        Text("\u201c${series.name}\u201d serisi kalkar. İçindeki ${series.books.size} kitap silinmez, kütüphanede tek tek görünür.")
    }
}
