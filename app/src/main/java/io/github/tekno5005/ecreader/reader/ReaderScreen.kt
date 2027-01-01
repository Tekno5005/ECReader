/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader

import androidx.activity.compose.BackHandler
import androidx.activity.compose.ReportDrawnWhen
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.tekno5005.ecreader.AppContainer
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.data.BookEntity
import io.github.tekno5005.ecreader.data.BookFormat
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.library.shareBook
import io.github.tekno5005.ecreader.reader.epub.EpubReaderScreen
import io.github.tekno5005.ecreader.reader.epub.EpubReaderViewModel
import io.github.tekno5005.ecreader.reader.pdf.PdfReaderScreen
import io.github.tekno5005.ecreader.reader.pdf.PdfReaderViewModel
import io.github.tekno5005.ecreader.ui.theme.LocalPageTheme

private sealed interface Lookup {
    data object Loading : Lookup
    data object Missing : Lookup
    data class Found(val book: BookEntity) : Lookup
}

/** Kitabın biçimine göre doğru okuyucuyu açar. */
@Composable
fun ReaderScreen(bookId: Long, container: AppContainer, onBack: () -> Unit) {
    val context = LocalContext.current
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
    // Kitabın kendi penceresinde, açılışta bekletilen arka plan işlerini başlatır (bkz. WindowActivity).
    ReportDrawnWhen { lookup != Lookup.Loading }
    val pageColors by container.settings.pageColors.collectAsStateWithLifecycle(initialValue = null)
    when (val l = lookup) {
        Lookup.Loading -> Box(Modifier.fillMaxSize()) {
            CircularProgressIndicator(Modifier.align(Alignment.Center))
        }
        Lookup.Missing -> ReaderMessage(string(R.string.book_not_found), onBack)
        is Lookup.Found -> {
            // Renk ayarı okunmadan kitap açılmaz; yoksa bir an başka renkte görünür.
            val pageColor = pageColors?.getValue(l.book.format) ?: return
            CompositionLocalProvider(LocalPageTheme provides (pageColor.mode ?: LocalPageTheme.current)) {
                when (l.book.format) {
                    BookFormat.PDF, BookFormat.CBZ -> PdfReaderScreen(
                        vm = viewModel(key = "pdf-$bookId", factory = PdfReaderViewModel.factory(bookId, container)),
                        bookId = bookId,
                        container = container,
                        onBack = onBack,
                        onShare = { shareBook(context, l.book) },
                    )
                    BookFormat.EPUB, BookFormat.TXT, BookFormat.FB2,
                    BookFormat.DOCX, BookFormat.XLSX, BookFormat.PPTX -> EpubReaderScreen(
                        vm = viewModel(key = "epub-$bookId", factory = EpubReaderViewModel.factory(bookId, container)),
                        bookId = bookId,
                        container = container,
                        onBack = onBack,
                        onShare = { shareBook(context, l.book) },
                    )
                }
            }
        }
    }
}
