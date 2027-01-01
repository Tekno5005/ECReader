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
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.data.DeleteFileResult
import io.github.tekno5005.ecreader.data.FolderEntity
import io.github.tekno5005.ecreader.data.LibraryBook
import io.github.tekno5005.ecreader.data.LibraryRepository
import io.github.tekno5005.ecreader.data.ScanReport
import io.github.tekno5005.ecreader.data.ShelfEntity
import io.github.tekno5005.ecreader.language.plural
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.settings.AccentColor
import io.github.tekno5005.ecreader.settings.LibrarySort
import io.github.tekno5005.ecreader.settings.LibraryViewMode
import io.github.tekno5005.ecreader.settings.SettingsRepository
import io.github.tekno5005.ecreader.themes.BuiltInLook
import io.github.tekno5005.ecreader.themes.Look
import io.github.tekno5005.ecreader.themes.ThemeLook
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.text.Collator
import java.util.Locale

sealed interface LibraryFilter {
    data object All : LibraryFilter
    data object Favorites : LibraryFilter
    data object ToRead : LibraryFilter
    data object Finished : LibraryFilter
    data class Shelf(val id: Long) : LibraryFilter

    /** Kütüphaneden kaldırılan, dosyası duran kitaplar. */
    data object Hidden : LibraryFilter
}

/** Ekranın altında gösterilen bildirim; [undo] varsa "Geri al" düğmesi çıkar. */
class LibraryMessage(val text: String, val undo: (() -> Unit)? = null)

/** Dosya silmek için klasöre yazma izni gerekiyor; ekran klasör seçiciyi açar. */
data class WriteRequest(val bookId: Long, val folder: FolderEntity)

data class LibraryUiState(
    val loaded: Boolean = false,
    /** Listede görünen kitaplar, seriler ve raflar. */
    val entries: List<LibraryEntry> = emptyList(),
    /** Kütüphanedeki bütün kitaplar, raflardakiler ve serilerdekiler dahil. */
    val allBooks: List<LibraryBook> = emptyList(),
    val continueReading: List<LibraryBook> = emptyList(),
    val showContinueReading: Boolean = true,
    val shelves: List<ShelfEntity> = emptyList(),
    /** Serilerin adları, alfabetik. */
    val series: List<String> = emptyList(),
    val filter: LibraryFilter = LibraryFilter.All,
    val hiddenCount: Int = 0,
    val folders: List<FolderEntity> = emptyList(),
    val query: String = "",
    val sort: LibrarySort = LibrarySort.TITLE,
    val viewMode: LibraryViewMode = LibraryViewMode.GRID,
    val isRefreshing: Boolean = false,
) {
    /** İçine girilen raf. */
    val openShelf: ShelfEntity? get() = (filter as? LibraryFilter.Shelf)?.let { open -> shelves.first { it.id == open.id } }
}

class LibraryViewModel(
    private val repo: LibraryRepository,
    private val settings: SettingsRepository,
) : ViewModel() {

    private data class ViewOptions(
        val query: String,
        val filter: LibraryFilter,
        val sort: LibrarySort,
        val mode: LibraryViewMode,
        val showContinueReading: Boolean,
    )

    private val query = MutableStateFlow("")
    private val filter = MutableStateFlow<LibraryFilter>(LibraryFilter.All)
    /** Süren taramalardan kullanıcının beklediklerinin sayısı. */
    private val refreshing = MutableStateFlow(0)
    private val messageChannel = Channel<LibraryMessage>(Channel.BUFFERED)
    val messages: Flow<LibraryMessage> = messageChannel.receiveAsFlow()

    private val _writeRequest = MutableStateFlow<WriteRequest?>(null)
    val writeRequest: StateFlow<WriteRequest?> = _writeRequest

    /** Yüklenmesi uzun sürebilir; ilk kez arka planda, liste sıralanırken istenir. */
    private val collator by lazy { Collator.getInstance(Locale.forLanguageTag("tr")) }

    val state: StateFlow<LibraryUiState> =
        combine(
            repo.books,
            repo.folders,
            repo.shelves,
            combine(query, filter, settings.librarySort, settings.libraryViewMode, settings.showContinueReading, ::ViewOptions),
        ) { books, folders, shelves, options ->
            val (q, wanted, sort, mode, showContinueReading) = options
            // Seçili raf silinmişse tüm kitaplara dönülür.
            val active = if (wanted is LibraryFilter.Shelf && shelves.none { it.id == wanted.id }) LibraryFilter.All else wanted
            // Aynı dosya iki klasörden görünüyorsa (iç içe klasör eklenmiş) tek göster.
            val unique = books.distinctBy { it.book.fingerprint?.takeIf(String::isNotEmpty) ?: it.book.documentUri }
            val visible = unique.filterNot { it.hidden }
            val hidden = unique.filter { it.hidden }
            val inFilter = when (active) {
                LibraryFilter.All -> visible
                LibraryFilter.Favorites -> visible.filter { it.favorite }
                LibraryFilter.ToRead -> visible.filter { it.toRead }
                LibraryFilter.Finished -> visible.filter { it.finished }
                is LibraryFilter.Shelf -> visible.filter { active.id in it.shelfIds }
                LibraryFilter.Hidden -> hidden
            }
            // Raflar yalnızca "Tümü"nde tek satırdır; aramada ve diğer filtrelerde kitaplar tek tek çıkar.
            val home = q.isBlank() && active == LibraryFilter.All
            val entries = when {
                home -> sorted(withShelves(visible, shelves), sort)
                active is LibraryFilter.Shelf -> inFilter.filter { it.matches(q) }.withSeries(visible).inOrder()
                active == LibraryFilter.Hidden -> sorted(inFilter.filter { it.matches(q) }.map(LibraryEntry::Book), sort)
                else -> sorted(inFilter.filter { it.matches(q) }.withSeries(visible), sort)
            }
            val continueReading = if (home && showContinueReading) {
                visible.filter { it.book.lastOpenedAt != null }.sortedByDescending { it.book.lastOpenedAt }.take(10)
            } else {
                emptyList()
            }
            LibraryUiState(
                loaded = true,
                entries = entries,
                allBooks = visible,
                continueReading = continueReading,
                showContinueReading = showContinueReading,
                shelves = shelves,
                series = visible.mapNotNull { it.series }.distinct().sortedWith(collator),
                filter = active,
                hiddenCount = hidden.size,
                folders = folders,
                query = q,
                sort = sort,
                viewMode = mode,
            )
        }
            .combine(refreshing) { s, r -> s.copy(isRefreshing = r > 0) }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), LibraryUiState())

    /** Rafta olmayan kitaplar, seriler ve boş olmayan raflar. */
    private fun withShelves(books: List<LibraryBook>, shelves: List<ShelfEntity>): List<LibraryEntry> {
        val rows = shelves.map { shelf ->
            LibraryEntry.Shelf(shelf, books.filter { shelf.id in it.shelfIds }.withSeries(books).inOrder())
        }
        return rows.filter { it.items.isNotEmpty() } + books.filter { it.shelfIds.isEmpty() }.withSeries(books)
    }

    private fun sorted(entries: List<LibraryEntry>, sort: LibrarySort): List<LibraryEntry> = when (sort) {
        LibrarySort.TITLE -> entries.sortedWith(compareBy(collator) { it.title })
        LibrarySort.RECENT -> entries.sortedWith(
            compareByDescending<LibraryEntry> { it.lastOpenedAt }.thenBy(collator) { it.title },
        )
        LibrarySort.ADDED -> entries.sortedByDescending { it.addedAt }
    }

    init {
        // Liste önce Room'dan çizilir; değişiklikler ardından sessizce arka planda taranır.
        viewModelScope.launch {
            state.first { it.loaded }
            scan(announce = false)
        }
    }

    fun refresh() {
        if (refreshing.value == 0) viewModelScope.launch { scan(announce = true) }
    }

    /** @param announce kullanıcı bekliyor: gösterge döner ve sonuç her durumda bildirilir */
    private suspend fun scan(announce: Boolean) {
        if (announce) refreshing.update { it + 1 }
        try {
            val report = repo.rescanAll()
            if (announce || report.failedFolders.isNotEmpty()) notify(report.describe())
        } finally {
            if (announce) refreshing.update { it - 1 }
        }
    }

    fun addFolder(treeUri: Uri) {
        viewModelScope.launch {
            val added = try {
                repo.addFolder(treeUri)
            } catch (e: SecurityException) {
                notify(string(R.string.folder_permission_failed))
                return@launch
            }
            if (!added) notify(string(R.string.folder_already_added))
            // Ekli klasörün izni yenilenmiş olabilir; o da yeniden taranır.
            scan(announce = added)
        }
    }

    fun removeFolder(folder: FolderEntity) {
        viewModelScope.launch {
            repo.removeFolder(folder)
            notify(string(R.string.folder_removed, folder.displayName))
        }
    }

    fun setQuery(value: String) {
        query.value = value
    }

    fun setFilter(value: LibraryFilter) {
        filter.value = value
    }

    private suspend fun notify(text: String, undo: (() -> Unit)? = null) =
        messageChannel.send(LibraryMessage(text, undo))

    /** Seride bütün kitaplar birlikte işaretlenir. */
    fun toggleFavorite(entry: LibraryEntry.Readable) {
        val favorite = !entry.favorite
        viewModelScope.launch { entry.books.forEach { book -> repo.updateMarks(book.id) { it.copy(favorite = favorite) } } }
    }

    /** Okundu işaretlenen kitap okunacaklar listesinden çıkar. */
    fun toggleFinished(entry: LibraryEntry.Readable) {
        val finished = !entry.finished
        viewModelScope.launch {
            entry.books.forEach { book ->
                repo.updateMarks(book.id) { it.copy(finished = finished, toRead = it.toRead && !finished) }
            }
        }
    }

    /** Dosyadaki bilgiyle aynı olan alan özel değer olarak saklanmaz. */
    fun editInfo(
        item: LibraryBook,
        title: String,
        author: String,
        seriesIndex: Double?,
        toRead: Boolean,
        coverHidden: Boolean,
        cover: CoverChange,
    ) {
        viewModelScope.launch {
            repo.updateInfo(item.id) {
                it.copy(
                    customTitle = title.takeIf { t -> t.isNotEmpty() && t != item.originalTitle },
                    customAuthor = author.takeIf { a -> a != item.originalAuthor.orEmpty() },
                    // Değiştirilmeyen sıra, dosyadakiyle aynı olsa da verilmiş kalır (bkz. orderSeries).
                    customSeriesIndex = if (seriesIndex == item.book.seriesIndex) {
                        it.customSeriesIndex
                    } else {
                        seriesIndex.takeIf { i -> i != item.originalSeriesIndex }
                    },
                    toRead = toRead,
                    coverHidden = coverHidden,
                )
            }
            try {
                when (cover) {
                    CoverChange.Keep -> Unit
                    CoverChange.FromFile -> repo.chooseCover(item.id, null)
                    is CoverChange.Chosen -> repo.chooseCover(item.id, cover.image)
                }
            } catch (e: IOException) {
                notify(string(R.string.cover_not_saved_reason, e.message))
            }
        }
    }

    fun setOnShelf(item: LibraryBook, shelf: ShelfEntity, on: Boolean) {
        viewModelScope.launch { repo.setOnShelf(item.id, shelf.id, on) }
    }

    fun addToNewShelf(item: LibraryBook, name: String) {
        viewModelScope.launch { repo.addToNewShelf(item.id, name) }
    }

    /** @param shelf null = yeni raf */
    fun saveShelf(shelf: ShelfEntity?, name: String, add: Set<Long>, remove: Set<Long>) {
        viewModelScope.launch { repo.saveShelf(shelf?.id, name, add, remove) }
    }

    fun deleteShelf(shelf: ShelfEntity) {
        viewModelScope.launch { repo.deleteShelf(shelf.id) }
    }

    /** @param series null = yeni seri */
    fun saveSeries(series: String?, name: String, add: Set<Long>, remove: Set<Long>) {
        viewModelScope.launch {
            val shelves = repo.saveSeries(series, name, add, remove)
            if (shelves.isNotEmpty()) notify(string(R.string.shelf_replaced_by_series, shelves.joinToString()))
        }
    }

    fun addToSeries(item: LibraryBook, series: String) = saveSeries(series, series, add = setOf(item.id), remove = emptySet())

    fun removeFromSeries(item: LibraryBook, series: String) =
        saveSeries(series, series, add = emptySet(), remove = setOf(item.id))

    /** @param bookIds serinin görünen kitapları, yeni sırasıyla */
    fun orderSeries(bookIds: List<Long>) {
        viewModelScope.launch { repo.orderSeries(bookIds) }
    }

    fun dissolveSeries(series: String) {
        viewModelScope.launch { repo.dissolveSeries(series) }
    }

    /** Dosyaya dokunmadan kütüphaneden kaldırır. */
    fun hide(item: LibraryBook) {
        viewModelScope.launch {
            repo.updateMarks(item.id) { it.copy(hidden = true) }
            notify(string(R.string.book_removed, item.book.title), undo = { restore(item) })
        }
    }

    fun restore(item: LibraryBook) {
        viewModelScope.launch { repo.updateMarks(item.id) { it.copy(hidden = false) } }
    }

    /** Kullanıcı onayladıktan sonra çağrılır: dosyayı kalıcı olarak siler. */
    fun deleteFile(bookId: Long) {
        viewModelScope.launch {
            when (repo.deleteFile(bookId)) {
                DeleteFileResult.DELETED -> notify(string(R.string.file_deleted))
                DeleteFileResult.FAILED -> notify(string(R.string.file_not_deleted))
                DeleteFileResult.NEEDS_PERMISSION ->
                    repo.folderOf(bookId)?.let { _writeRequest.value = WriteRequest(bookId, it) }
            }
        }
    }

    fun cancelWriteRequest() {
        _writeRequest.value = null
    }

    /** Klasör seçici sonucu; yalnızca kitabın kendi klasörü seçildiyse silinir. */
    fun onWriteFolderPicked(treeUri: Uri?) {
        val request = _writeRequest.value ?: return
        _writeRequest.value = null
        viewModelScope.launch {
            if (treeUri == null) {
                notify(string(R.string.permission_denied_not_deleted))
            } else if (treeUri.toString() != request.folder.treeUri) {
                notify(string(R.string.other_folder_not_deleted, request.folder.displayName))
            } else {
                try {
                    repo.grantWrite(treeUri)
                } catch (e: SecurityException) {
                    notify(string(R.string.write_permission_not_deleted))
                    return@launch
                }
                deleteFile(request.bookId)
            }
        }
    }

    fun setSort(sort: LibrarySort) {
        viewModelScope.launch { settings.setLibrarySort(sort) }
    }

    fun toggleViewMode() {
        val next = if (state.value.viewMode == LibraryViewMode.GRID) LibraryViewMode.LIST else LibraryViewMode.GRID
        viewModelScope.launch { settings.setLibraryViewMode(next) }
    }

    fun toggleContinueReading() {
        val next = !state.value.showContinueReading
        viewModelScope.launch { settings.setShowContinueReading(next) }
    }

    fun setLook(look: Look) {
        viewModelScope.launch {
            when (look) {
                is BuiltInLook -> settings.setBuiltInLook(look.mode)
                is ThemeLook -> settings.setInstalledTheme(look.id)
            }
        }
    }

    fun setAccent(accent: AccentColor) {
        viewModelScope.launch { settings.setAccent(accent) }
    }

    fun markOpened(bookId: Long) {
        viewModelScope.launch { repo.markOpened(bookId) }
    }

    private fun ScanReport.describe(): String = buildString {
        when {
            added == 0 && removed == 0 -> append(string(R.string.library_up_to_date))
            else -> {
                if (added > 0) append(plural(R.plurals.new_books, added, added))
                if (added > 0 && removed > 0) append(", ")
                if (removed > 0) append(plural(R.plurals.books_removed, removed, removed))
                append('.')
            }
        }
        if (failedFolders.isNotEmpty()) {
            append(' ')
            append(string(R.string.folders_unreachable, failedFolders.joinToString()))
        }
    }

    companion object {
        fun factory(container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer { LibraryViewModel(container.library, container.settings) }
        }
    }
}
