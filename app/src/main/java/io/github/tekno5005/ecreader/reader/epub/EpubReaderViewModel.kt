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
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication

sealed interface EpubUiState {
    data object Loading : EpubUiState
    data class Error(val message: String) : EpubUiState
    data class Ready(
        val title: String,
        val publication: Publication,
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
        book = current

        val pub = try {
            readium.open(Uri.parse(current.documentUri))
        } catch (e: EpubOpenException) {
            _state.value = EpubUiState.Error("EPUB açılamadı: ${e.message}")
            return
        } catch (e: SecurityException) {
            _state.value = EpubUiState.Error("EPUB açılamadı. Klasör izni kaldırılmış olabilir.")
            return
        }
        if (!viewModelScope.isActive) {
            pub.close()
            return
        }
        publication = pub

        val locator = saved
            ?.takeIf { it.startsWith("{") }
            ?.let { runCatching { Locator.fromJSON(JSONObject(it)) }.getOrNull() }
        val title = pub.metadata.title?.takeIf { it.isNotBlank() } ?: current.title
        _state.value = EpubUiState.Ready(title, pub, locator)
    }

    fun savePosition(locator: Locator) {
        val b = book ?: return
        val json = locator.toJSON().toString()
        if (json == lastSaved) return
        lastSaved = json
        val progress = (locator.locations.totalProgression ?: 0.0).toFloat()
        appScope.launch { repo.savePosition(b, json, progress) }
    }

    override fun onCleared() {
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
