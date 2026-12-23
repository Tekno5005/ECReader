/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.tekno5005.ecreader.AppContainer
import io.github.tekno5005.ecreader.data.BookEntity
import io.github.tekno5005.ecreader.data.BookFormat
import io.github.tekno5005.ecreader.reader.epub.EpubReaderScreen
import io.github.tekno5005.ecreader.reader.epub.EpubReaderViewModel
import io.github.tekno5005.ecreader.reader.pdf.PdfReaderScreen
import io.github.tekno5005.ecreader.reader.pdf.PdfReaderViewModel
import io.github.tekno5005.ecreader.settings.ThemeMode
import io.github.tekno5005.ecreader.ui.theme.LocalPageTheme

private sealed interface Lookup {
    data object Loading : Lookup
    data object Missing : Lookup
    data class Found(val book: BookEntity) : Lookup
}

/** Kitabın biçimine göre doğru okuyucuyu açar. */
@Composable
fun ReaderScreen(bookId: Long, container: AppContainer, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    DisposableEffect(bookId) {
        container.library.setOpened(bookId, true)
        onDispose {
            container.library.setOpened(bookId, false)
            container.offline.onReaderClosed()
        }
    }
    val lookup by produceState<Lookup>(Lookup.Loading, bookId) {
        value = container.library.book(bookId)?.let { Lookup.Found(it) } ?: Lookup.Missing
    }
    when (val l = lookup) {
        Lookup.Loading -> Box(Modifier.fillMaxSize()) {
            CircularProgressIndicator(Modifier.align(Alignment.Center))
        }
        Lookup.Missing -> Message("Kitap bulunamadı.", onBack)
        is Lookup.Found -> when (l.book.format) {
            BookFormat.PDF, BookFormat.CBZ -> {
                // Çizgi romanda gece/sepya resimlerin renklerini ters çevirmesin; yalnızca arayüz koyulaşır.
                val pageTheme = if (l.book.format == BookFormat.CBZ) ThemeMode.LIGHT else LocalPageTheme.current
                CompositionLocalProvider(LocalPageTheme provides pageTheme) {
                    PdfReaderScreen(
                        vm = viewModel(key = "pdf-$bookId", factory = PdfReaderViewModel.factory(bookId, container)),
                        bookId = bookId,
                        settings = container.settings,
                        words = container.words,
                        annotations = container.annotations,
                        readAloud = container.readAloud,
                        onBack = onBack,
                    )
                }
            }
            BookFormat.EPUB, BookFormat.TXT, BookFormat.FB2 -> EpubReaderScreen(
                vm = viewModel(key = "epub-$bookId", factory = EpubReaderViewModel.factory(bookId, container)),
                bookId = bookId,
                settings = container.settings,
                words = container.words,
                annotations = container.annotations,
                readAloud = container.readAloud,
                onBack = onBack,
            )
        }
    }
}

@Composable
private fun Message(text: String, onBack: () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.align(Alignment.Center).padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(text, textAlign = TextAlign.Center)
            TextButton(onClick = onBack) { Text("Kütüphaneye dön") }
        }
    }
}
