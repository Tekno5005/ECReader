/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import io.github.tekno5005.ecreader.AppContainer
import io.github.tekno5005.ecreader.data.AnnotationEntity
import io.github.tekno5005.ecreader.data.AnnotationKind
import io.github.tekno5005.ecreader.data.MarkPlace
import io.github.tekno5005.ecreader.ui.theme.LocalUiTheme
import io.github.tekno5005.ecreader.ui.theme.OnPage
import io.github.tekno5005.ecreader.vocabulary.WordContext
import kotlinx.coroutines.launch

/** [ReaderPanels]'ın hangi pencerelerinin açık olduğu. */
class ReaderPanelState {
    var settings by mutableStateOf(false)
    var marks by mutableStateOf(false)

    /** Not yazılan yer. */
    var newNote by mutableStateOf<MarkPlace?>(null)

    /** Çevirisi gösterilen kelime. */
    var word by mutableStateOf<WordContext?>(null)
}

/** Kitap okuyucularının ortak pencereleri: ayarlar, yer imleri ve notlar, not yazma, kelime çevirisi. */
@Composable
fun ReaderPanels(
    state: ReaderPanelState,
    container: AppContainer,
    kind: ReaderKind,
    bookId: Long,
    bookTitle: String,
    marks: List<AnnotationEntity>,
    onOpenMark: (AnnotationEntity) -> Unit,
    /** Bkz. [AnnotationsSheet]. */
    pageCount: Int = 0,
) {
    val annotations = container.annotations
    val scope = rememberCoroutineScope()
    var editNote by remember { mutableStateOf<AnnotationEntity?>(null) }

    if (state.settings) {
        ReaderSettingsSheet(settings = container.settings, kind = kind, onDismiss = { state.settings = false })
    }
    if (state.marks) {
        AnnotationsSheet(
            items = marks,
            pageCount = pageCount,
            onOpen = {
                state.marks = false
                onOpenMark(it)
            },
            onDelete = { scope.launch { annotations.delete(it) } },
            onEditNote = { editNote = it },
            onDismiss = { state.marks = false },
        )
    }
    state.newNote?.let { place ->
        NoteDialog(
            quote = place.quote,
            initial = "",
            onSave = { note ->
                scope.launch { annotations.add(bookId, AnnotationKind.NOTE, place, note) }
                state.newNote = null
            },
            onDismiss = { state.newNote = null },
        )
    }
    editNote?.let { item ->
        NoteDialog(
            quote = item.quote,
            initial = item.note.orEmpty(),
            onSave = { note ->
                scope.launch { annotations.editNote(item, note) }
                editNote = null
            },
            onDismiss = { editNote = null },
        )
    }
    state.word?.let { word ->
        WordSheet(
            context = word,
            words = container.words,
            bookId = bookId,
            bookTitle = bookTitle,
            onDismiss = { state.word = null },
        )
    }
}

/** Kitap açılamadığında ekranın ortasındaki açıklama. */
@Composable
fun ReaderMessage(text: String, onBack: () -> Unit) {
    OnPage {
        Box(
            Modifier.fillMaxSize().background(readerBackground(LocalUiTheme.current)).padding(32.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(text, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onBackground)
                TextButton(onClick = onBack) { Text("Kütüphaneye dön") }
            }
        }
    }
}
