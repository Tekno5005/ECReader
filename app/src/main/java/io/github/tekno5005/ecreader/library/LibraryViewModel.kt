/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.tekno5005.ecreader.AppContainer
import io.github.tekno5005.ecreader.data.BookEntity
import io.github.tekno5005.ecreader.data.FolderEntity
import io.github.tekno5005.ecreader.data.LibraryRepository
import io.github.tekno5005.ecreader.data.ScanReport
import io.github.tekno5005.ecreader.settings.LibrarySort
import io.github.tekno5005.ecreader.settings.LibraryViewMode
import io.github.tekno5005.ecreader.settings.SettingsRepository
import io.github.tekno5005.ecreader.settings.ThemeMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.Collator
import java.util.Locale

data class LibraryUiState(
    val loaded: Boolean = false,
    val books: List<BookEntity> = emptyList(),
    val continueReading: List<BookEntity> = emptyList(),
    val folders: List<FolderEntity> = emptyList(),
    val query: String = "",
    val sort: LibrarySort = LibrarySort.TITLE,
    val viewMode: LibraryViewMode = LibraryViewMode.GRID,
    val isRefreshing: Boolean = false,
)

class LibraryViewModel(
    private val repo: LibraryRepository,
    private val settings: SettingsRepository,
) : ViewModel() {

    private val query = MutableStateFlow("")
    private val refreshing = MutableStateFlow(false)
    private val messageChannel = Channel<String>(Channel.BUFFERED)
    val messages: Flow<String> = messageChannel.receiveAsFlow()

    private val turkish = Locale.forLanguageTag("tr")
    private val collator = Collator.getInstance(turkish)

    val state: StateFlow<LibraryUiState> =
        combine(repo.books, repo.folders, query, settings.librarySort, settings.libraryViewMode) {
                books, folders, q, sort, mode ->
            // Aynı dosya iki klasörden görünüyorsa (iç içe klasör eklenmiş) tek göster.
            val unique = books.distinctBy { it.fingerprint?.takeIf(String::isNotEmpty) ?: it.documentUri }
            val needle = q.trim().lowercase(turkish)
            val filtered = if (needle.isEmpty()) unique else unique.filter { b ->
                b.title.lowercase(turkish).contains(needle) ||
                    b.fileName.lowercase(turkish).contains(needle) ||
                    b.author?.lowercase(turkish)?.contains(needle) == true
            }
            val sorted = when (sort) {
                LibrarySort.TITLE -> filtered.sortedWith(compareBy(collator) { it.title })
                LibrarySort.RECENT -> filtered.sortedWith(
                    compareByDescending<BookEntity> { it.lastOpenedAt ?: 0L }.thenBy(collator) { it.title },
                )
                LibrarySort.ADDED -> filtered.sortedByDescending { it.addedAt }
            }
            val continueReading = if (needle.isEmpty()) {
                unique.filter { it.lastOpenedAt != null }.sortedByDescending { it.lastOpenedAt }.take(10)
            } else {
                emptyList()
            }
            LibraryUiState(
                loaded = true,
                books = sorted,
                continueReading = continueReading,
                folders = folders,
                query = q,
                sort = sort,
                viewMode = mode,
            )
        }
            .combine(refreshing) { s, r -> s.copy(isRefreshing = r) }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    init {
        // Liste Room'dan hemen çizilir; değişiklikler sessizce arka planda taranır.
        refresh(userInitiated = false)
    }

    fun refresh(userInitiated: Boolean = true) {
        if (refreshing.value) return
        viewModelScope.launch {
            if (userInitiated) refreshing.value = true
            try {
                val report = repo.rescanAll()
                if (userInitiated || report.failedFolders.isNotEmpty()) {
                    messageChannel.send(report.describe())
                }
            } finally {
                refreshing.value = false
            }
        }
    }

    fun addFolder(treeUri: Uri) {
        viewModelScope.launch {
            val added = try {
                repo.addFolder(treeUri)
            } catch (e: SecurityException) {
                messageChannel.send("Klasöre erişim izni alınamadı.")
                return@launch
            }
            if (added) refresh() else messageChannel.send("Bu klasör zaten ekli.")
        }
    }

    fun removeFolder(folder: FolderEntity) {
        viewModelScope.launch {
            repo.removeFolder(folder)
            messageChannel.send("\"${folder.displayName}\" kütüphaneden kaldırıldı.")
        }
    }

    fun setQuery(value: String) {
        query.value = value
    }

    fun setSort(sort: LibrarySort) {
        viewModelScope.launch { settings.setLibrarySort(sort) }
    }

    fun toggleViewMode() {
        val next = if (state.value.viewMode == LibraryViewMode.GRID) LibraryViewMode.LIST else LibraryViewMode.GRID
        viewModelScope.launch { settings.setLibraryViewMode(next) }
    }

    fun setTheme(mode: ThemeMode) {
        viewModelScope.launch { settings.setThemeMode(mode) }
    }

    fun markOpened(bookId: Long) {
        viewModelScope.launch { repo.markOpened(bookId) }
    }

    private fun ScanReport.describe(): String = buildString {
        when {
            added == 0 && removed == 0 -> append("Kütüphane güncel.")
            else -> {
                if (added > 0) append("$added yeni kitap")
                if (added > 0 && removed > 0) append(", ")
                if (removed > 0) append("$removed kitap kaldırıldı")
                append('.')
            }
        }
        if (failedFolders.isNotEmpty()) {
            append(" Erişilemeyen klasör: ")
            append(failedFolders.joinToString())
            append(" (izin kaldırılmış olabilir).")
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { LibraryViewModel(container.library, container.settings) }
        }
    }
}
