/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader.epub

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.tekno5005.ecreader.AppContainer
import io.github.tekno5005.ecreader.data.BookEntity
import io.github.tekno5005.ecreader.data.LibraryRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.PositionsService

sealed interface EpubUiState {
    data object Loading : EpubUiState
    data class Error(val message: String) : EpubUiState
    data class Ready(
        val title: String,
        val publication: Publication,
        val toc: List<Link>,
        val initialLocator: Locator?,
    ) : EpubUiState
}

class EpubReaderViewModel(
    private val bookId: Long,
    private val repo: LibraryRepository,
    private val readium: ReadiumServices,
    private val appScope: CoroutineScope,
) : ViewModel() {

    private val _state = MutableStateFlow<EpubUiState>(EpubUiState.Loading)
    val state: StateFlow<EpubUiState> = _state

    private var book: BookEntity? = null
    private var publication: Publication? = null
    private var cleared = false

    /** Açılış adımlarının süre logu; ekran son adımları işaretler. */
    val timing = OpenTiming()
    private var lastSaved: String? = null

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        val initial = repo.book(bookId)
        if (initial == null) {
            _state.value = EpubUiState.Error("Kitap bulunamadı. Kütüphaneyi yenileyin.")
            return
        }
        val saved = repo.loadPosition(initial)
        val current = repo.book(bookId) ?: initial
        val customTitle = repo.customTitle(current)
        book = current
        timing.mark("veritabanı ve kayıtlı konum")

        val opened = try {
            withContext(Dispatchers.IO) { openPublication(current) }
        } catch (e: EpubOpenException) {
            _state.value = EpubUiState.Error("EPUB açılamadı: ${e.message}")
            return
        } catch (e: SecurityException) {
            _state.value = EpubUiState.Error("EPUB açılamadı. Klasör izni kaldırılmış olabilir.")
            return
        }

        val locator = saved
            ?.takeIf { it.startsWith("{") }
            ?.let { runCatching { Locator.fromJSON(JSONObject(it)) }.getOrNull() }
        val title = customTitle ?: opened.publication.metadata.title?.takeIf { it.isNotBlank() } ?: current.title
        _state.value = EpubUiState.Ready(title, opened.publication, opened.toc, locator)
    }

    private suspend fun openPublication(book: BookEntity): OpenedEpub {
        val opened = readium.open(
            Uri.parse(book.documentUri),
            positionsKey = book.fingerprint?.takeIf { it.isNotEmpty() },
            timing = timing,
        )
        keepOrClose(opened.publication)
        // Navigator bu listeyi ana iş parçacığında bekler; burada önceden hazırlanır.
        val service = opened.publication.findService(PositionsService::class)
        val count = service?.positions()?.size ?: 0
        val source = if ((service as? StoredPositionsService)?.fromDisk == true) "diskten" else "hesaplandı"
        timing.mark("konum listesi ($count konum, $source)")
        return opened
    }

    /** Ekran, kitap açılırken kapandıysa dosya açık kalmasın. */
    @Synchronized
    private fun keepOrClose(pub: Publication) {
        if (cleared) pub.close() else publication = pub
    }

    fun savePosition(locator: Locator) {
        val b = book ?: return
        val json = locator.toJSON().toString()
        if (json == lastSaved) return
        lastSaved = json
        val progress = (locator.locations.totalProgression ?: 0.0).toFloat()
        appScope.launch { repo.savePosition(b, json, progress) }
    }

    @Synchronized
    override fun onCleared() {
        cleared = true
        publication?.close()
        publication = null
    }

    companion object {
        fun factory(bookId: Long, container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                EpubReaderViewModel(bookId, container.library, container.readium, container.appScope)
            }
        }
    }
}
