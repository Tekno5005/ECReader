/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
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
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.AppContainer
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.data.AnnotationEntity
import io.github.tekno5005.ecreader.data.AnnotationKind
import io.github.tekno5005.ecreader.data.MarkPlace
import io.github.tekno5005.ecreader.data.ReadingPositionEntity
import io.github.tekno5005.ecreader.data.highlight
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.ui.components.dialogBorder
import io.github.tekno5005.ecreader.ui.theme.LocalUiTheme
import io.github.tekno5005.ecreader.ui.theme.OnPage
import io.github.tekno5005.ecreader.vocabulary.WordContext
import io.github.tekno5005.ecreader.vocabulary.WordService
import kotlinx.coroutines.launch

/** [ReaderPanels]'ın hangi pencerelerinin açık olduğu. */
class ReaderPanelState {
    var settings by mutableStateOf(false)
    var marks by mutableStateOf(false)

    /** Not yazılan yer. */
    var newNote by mutableStateOf<MarkPlace?>(null)

    /** Çevirisi gösterilen kelime. */
    var word by mutableStateOf<WordContext?>(null)

    /** Kitapta dokunulan vurgu. */
    var highlight by mutableStateOf<AnnotationEntity?>(null)
}

/** Kitap okuyucularının ortak pencereleri: ayarlar, yer imleri ve notlar, not yazma, kelime çevirisi, vurgu çubuğu. */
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
    state.highlight?.let { item ->
        HighlightBar(
            color = item.highlight ?: return@let,
            onRecolor = { color ->
                state.highlight = null
                scope.launch { annotations.recolor(item, color) }
            },
            onDelete = {
                state.highlight = null
                scope.launch { annotations.delete(item) }
            },
            onDismiss = { state.highlight = null },
        )
    }
    state.word?.let { word ->
        WordSheet(
            context = word,
            words = container.words,
            translation = container.translation,
            bookId = bookId,
            bookTitle = bookTitle,
            onDismiss = { state.word = null },
        )
    }
}

/** Kelimeyi "Sözlüğüm"den çıkarır ve söyler. */
suspend fun removeWord(context: Context, words: WordService, word: String) {
    words.remove(word)
    Toast.makeText(context, string(R.string.word_removed, word), Toast.LENGTH_SHORT).show()
}

/** Kelimeyi "Sözlüğüm"e ekler ve sonucu söyler. */
suspend fun addWord(context: Context, words: WordService, word: WordContext, bookId: Long, bookTitle: String) {
    val added = words.add(word, bookId, bookTitle)
    val text = if (added) string(R.string.word_added, word.word) else string(R.string.word_already_added, word.word)
    Toast.makeText(context, text, Toast.LENGTH_SHORT).show()
}

/**
 * Kitap açıkken diğer cihazdan daha yeni bir okuma yeri gelince nereden devam edileceğini sorar; sayfa kendiliğinden değişmez.
 *
 * @param onClose kitabı kapatır: gelen yer bu dosyada yoksa dosya ancak kitap kapalıyken yenilenir, kayıt o zamana kadar durur
 */
@Composable
fun ArrivedPosition(positions: PositionSaver, page: Int, pageCount: Int, onClose: () -> Unit, onGo: (ReadingPositionEntity) -> Unit) {
    val arrived = positions.arrived.collectAsStateWithLifecycle().value ?: return
    val arrivedPage = positions.pageOf(arrived, pageCount)
    AlertDialog(
        modifier = Modifier.dialogBorder(),
        // Yanlış dokunuş iki yerden birini sildirmesin: yalnızca düğmeler kapatır.
        onDismissRequest = {},
        title = { Text(string(R.string.position_arrived)) },
        text = {
            Text(
                if (arrivedPage == null) string(R.string.position_unwritten_text)
                else string(R.string.position_arrived_text, arrivedPage, page, pageCount),
            )
        },
        confirmButton = {
            if (arrivedPage == null) {
                TextButton(onClick = onClose) { Text(string(R.string.close_book)) }
            } else {
                TextButton(
                    onClick = {
                        positions.answer(go = true)
                        onGo(arrived)
                    },
                ) { Text(string(R.string.position_go)) }
            }
        },
        dismissButton = { TextButton(onClick = { positions.answer(go = false) }) { Text(string(R.string.position_stay)) } },
    )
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
                TextButton(onClick = onBack) { Text(string(R.string.back)) }
            }
        }
    }
}
