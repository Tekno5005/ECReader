/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader.pdf

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.tekno5005.ecreader.AppContainer
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.data.LibraryRepository
import io.github.tekno5005.ecreader.data.PageProgress
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.reader.PositionSaver
import io.github.tekno5005.ecreader.reader.epub.EpubOpenException
import io.github.tekno5005.ecreader.reader.epub.ReadiumServices
import kotlinx.coroutines.CoroutineScope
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

/** Kayıtlı konum: "pdf:sayfa:oran". [fraction] sayfanın ne kadarının yukarıda kaldığı, 0..1. */
class PdfLocator(val page: Int, val fraction: Float) {
    override fun toString() = "pdf:$page:$fraction"

    companion object {
        fun parse(text: String): PdfLocator? {
            val parts = text.split(':').takeIf { it.size == 3 && it[0] == "pdf" } ?: return null
            return PdfLocator(parts[1].toIntOrNull() ?: return null, parts[2].toFloatOrNull() ?: 0f)
        }
    }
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

    /** Kitap açılırken kurulur. */
    var positions: PositionSaver? = null
        private set
    private var document: PagedDocument? = null

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val book = repo.book(bookId) ?: return fail(string(R.string.book_not_found_refresh))
        val saved = repo.loadPosition(book)
        val positions = PositionSaver(repo, appScope, book, saved)
        this.positions = positions
        viewModelScope.launch { positions.watch() }

        val doc = try {
            // Yarıda kesilmez: açılmış dosya sahipsiz kalmasın, aşağıda kapatılır.
            withContext(NonCancellable) { PagedDocument.open(context, readium, book) }
        } catch (e: SecurityException) {
            return fail(string(R.string.book_not_opened_locked))
        } catch (e: IOException) {
            return fail(string(R.string.book_not_opened_damaged))
        } catch (e: EpubOpenException) {
            return fail(string(R.string.comic_not_opened))
        }
        if (!viewModelScope.isActive) {
            appScope.launch { doc.close() }
            return
        }
        document = doc
        if (doc.pageCount == 0) return fail(string(R.string.pdf_no_pages))

        val at = saved?.locator?.let(PdfLocator::parse)
        val page = (at?.page ?: 0).coerceIn(0, doc.pageCount - 1)
        doc.primeAspects(page)
        doc.loadAllAspects(viewModelScope)
        _state.value = PdfUiState.Ready(book.title, doc, page, (at?.fraction ?: 0f).coerceIn(0f, 1f))
    }

    private fun fail(message: String) {
        _state.value = PdfUiState.Error(message)
    }

    fun savePosition(page: Int, fraction: Float, progress: Float) {
        val count = document?.pageCount ?: return
        // Sona gelindiğinde üstteki değil son sayfa okunmuş sayılır.
        val pages = PageProgress(if (progress >= 1f) count else page + 1, count)
        positions?.save(PdfLocator(page, fraction.coerceIn(0f, 1f)).toString(), progress, pages)
    }

    override fun onCleared() {
        document?.let { doc -> appScope.launch { doc.close() } }
        document = null
    }

    companion object {
        fun factory(bookId: Long, container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                PdfReaderViewModel(bookId, container.library, container.appScope, container.appContext, container.readium)
            }
        }
    }
}
