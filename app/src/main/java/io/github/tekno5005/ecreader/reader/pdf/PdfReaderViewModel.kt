/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader.pdf

import android.content.Context
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.tekno5005.ecreader.AppContainer
import io.github.tekno5005.ecreader.data.BookEntity
import io.github.tekno5005.ecreader.data.BookFormat
import io.github.tekno5005.ecreader.data.LibraryRepository
import io.github.tekno5005.ecreader.data.PageProgress
import io.github.tekno5005.ecreader.reader.PositionSaver
import io.github.tekno5005.ecreader.reader.epub.EpubOpenException
import io.github.tekno5005.ecreader.reader.epub.ReadiumServices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

sealed interface PdfUiState {
    data object Loading : PdfUiState
    data class Error(val message: String) : PdfUiState
    data class Ready(
        val title: String,
        val document: PagedDocument,
        val initialPage: Int,
        /** İlk sayfanın ne kadarının yukarıda kaldığı, 0..1. */
        val initialFraction: Float,
    ) : PdfUiState
}

class PdfReaderViewModel(
    private val bookId: Long,
    private val repo: LibraryRepository,
    private val appScope: CoroutineScope,
    private val context: Context,
    private val readium: ReadiumServices,
) : ViewModel() {

    private val _state = MutableStateFlow<PdfUiState>(PdfUiState.Loading)
    val state: StateFlow<PdfUiState> = _state

    private var positions: PositionSaver? = null
    private var document: PagedDocument? = null

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val book = repo.book(bookId)
        if (book == null) {
            _state.value = PdfUiState.Error("Kitap bulunamadı. Kütüphaneyi yenileyin.")
            return
        }
        val saved = repo.loadPosition(book)
        positions = PositionSaver(repo, appScope, book, saved)

        val doc = try {
            // Yarıda kesilmez: açılmış dosya sahipsiz kalmasın, aşağıda kapatılır.
            withContext(NonCancellable) { open(book) }
        } catch (e: SecurityException) {
            _state.value = PdfUiState.Error(
                "Kitap açılamadı. Dosya parola korumalı olabilir ya da klasör izni kaldırılmış olabilir.",
            )
            return
        } catch (e: IOException) {
            _state.value = PdfUiState.Error("Kitap açılamadı. Dosya bozuk veya taşınmış olabilir.")
            return
        } catch (e: EpubOpenException) {
            _state.value = PdfUiState.Error("Çizgi roman açılamadı. Dosya bozuk ya da zip biçiminde değil.")
            return
        }
        if (!viewModelScope.isActive) {
            appScope.launch { doc.close() }
            return
        }
        document = doc
        if (doc.pageCount == 0) {
            _state.value = PdfUiState.Error("Bu PDF'te sayfa yok.")
            return
        }

        val (page, fraction) = parseLocator(saved?.locator, doc.pageCount)
        doc.primeAspects(page)
        doc.loadAllAspects(viewModelScope)
        _state.value = PdfUiState.Ready(book.title, doc, page, fraction)
    }

    private suspend fun open(book: BookEntity): PagedDocument {
        val uri = Uri.parse(book.documentUri)
        return if (book.format == BookFormat.CBZ) {
            withContext(Dispatchers.IO) { CbzDocument.of(readium.openZip(uri)) }
        } else {
            PdfDocument.open(context, uri)
        }
    }

    fun savePosition(page: Int, fraction: Float, progress: Float) {
        val count = document?.pageCount ?: return
        // Sona gelindiğinde üstteki değil son sayfa okunmuş sayılır.
        val pages = PageProgress(if (progress >= 1f) count else page + 1, count)
        positions?.save("pdf:$page:${fraction.coerceIn(0f, 1f)}", progress, pages)
    }

    override fun onCleared() {
        document?.let { doc -> appScope.launch { doc.close() } }
        document = null
    }

    private fun parseLocator(locator: String?, pageCount: Int): Pair<Int, Float> {
        val parts = locator?.split(':') ?: return 0 to 0f
        if (parts.size != 3 || parts[0] != "pdf") return 0 to 0f
        val page = parts[1].toIntOrNull()?.coerceIn(0, pageCount - 1) ?: 0
        val fraction = parts[2].toFloatOrNull()?.coerceIn(0f, 1f) ?: 0f
        return page to fraction
    }

    companion object {
        fun factory(bookId: Long, container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                PdfReaderViewModel(bookId, container.library, container.appScope, container.appContext, container.readium)
            }
        }
    }
}
