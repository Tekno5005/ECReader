/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.library

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.ReportDrawnWhen
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.tekno5005.ecreader.AppContainer
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.data.FolderEntity
import io.github.tekno5005.ecreader.data.LibraryBook
import io.github.tekno5005.ecreader.data.ShelfEntity
import io.github.tekno5005.ecreader.data.treeRoot
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.plugins.PluginKind
import io.github.tekno5005.ecreader.plugins.PluginRepository
import io.github.tekno5005.ecreader.plugins.studyLauncher
import io.github.tekno5005.ecreader.settings.LibrarySort
import io.github.tekno5005.ecreader.settings.LibraryViewMode
import io.github.tekno5005.ecreader.ui.components.AppScaffold
import io.github.tekno5005.ecreader.ui.components.ChoiceMenu
import io.github.tekno5005.ecreader.ui.components.ConfirmDialog
import io.github.tekno5005.ecreader.ui.components.FittingText
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    container: AppContainer,
    onOpenBook: (Long) -> Unit,
    onOpenSettings: () -> Unit,
    onOpenNovels: () -> Unit,
    onOpenManga: () -> Unit,
) {
    val vm: LibraryViewModel = viewModel(factory = LibraryViewModel.factory(container))
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    // Açılışta bekletilen arka plan işlerini başlatır (bkz. WindowActivity).
    ReportDrawnWhen { state.loaded }

    // Ekran her öne geldiğinde yeniden bakılır: eklenti kurulmuş, kaldırılmış veya kapatılmış olabilir.
    var novelsEnabled by rememberSaveable { mutableStateOf(false) }
    var mangaEnabled by rememberSaveable { mutableStateOf(false) }
    var studyEnabled by rememberSaveable { mutableStateOf(false) }
    val openStudy = studyLauncher(container.plugins)
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            container.plugins.enabled.collect { plugins ->
                val sources = plugins.filter { it.kind == PluginKind.SOURCE }.map { it.packageName }
                novelsEnabled = PluginRepository.LNCRAWL in sources
                mangaEnabled = PluginRepository.MANGA in sources
                studyEnabled = plugins.any { it.kind == PluginKind.STUDY }
            }
        }
    }

    var searching by rememberSaveable { mutableStateOf(false) }

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.addFolder(uri)
    }

    val pickWriteFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        vm.onWriteFolderPicked(uri)
    }
    val writeRequest by vm.writeRequest.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // Diyaloglar kimlikle tutulur; içerik her zaman güncel durumdan okunur.
    var sheetFor by remember { mutableStateOf<Long?>(null) }
    var shelvesFor by remember { mutableStateOf<Long?>(null) }
    var seriesFor by remember { mutableStateOf<Long?>(null) }
    /** Kitapları gösterilen seri. */
    var openSeries by remember { mutableStateOf<String?>(null) }
    var seriesSheetFor by remember { mutableStateOf<String?>(null) }
    var seriesEditor by remember { mutableStateOf<SeriesEditorTarget?>(null) }
    var dissolveSeries by remember { mutableStateOf<LibraryEntry.Series?>(null) }
    var removeFor by remember { mutableStateOf<LibraryBook?>(null) }
    var editFor by remember { mutableStateOf<LibraryBook?>(null) }
    var shelfEditor by remember { mutableStateOf<ShelfEntity?>(null) }
    var deleteShelf by remember { mutableStateOf<ShelfEntity?>(null) }
    val openShelf = state.openShelf

    LibraryMessages(vm, snackbar)

    fun setSearching(on: Boolean) {
        searching = on
        if (!on) vm.setQuery("")
    }
    BackHandler(enabled = openShelf != null) { vm.setFilter(LibraryFilter.All) }
    BackHandler(enabled = searching) { setSearching(false) }
    // Raftan dönünce liste kaldığı yerdedir. Izgara ve liste ayrı kayar: görünüm değişince baştan başlar.
    val gridState = key(state.viewMode) { rememberLazyGridState() }
    // Satır listenin en üstüne eklenir; başa dönülmezse ekranın üstünde kalır ve görünmez. Ayarlardan dönünce de bakılır.
    var rowShown by rememberSaveable { mutableStateOf(state.showContinueReading) }
    LaunchedEffect(state.showContinueReading) {
        if (rowShown != state.showContinueReading) {
            rowShown = state.showContinueReading
            gridState.scrollToItem(0)
        }
    }

    fun editSeries(series: String?, first: LibraryBook?) {
        sheetFor = null
        seriesSheetFor = null
        seriesFor = null
        seriesEditor = SeriesEditorTarget(series, first)
    }

    val actions = remember(vm, context) {
        BookActions(
            open = { item ->
                sheetFor = null
                openSeries = null
                vm.markOpened(item.id)
                onOpenBook(item.id)
            },
            toggleFavorite = vm::toggleFavorite,
            toggleFinished = vm::toggleFinished,
            shelves = { shelvesFor = it.id },
            series = { if (vm.state.value.series.isEmpty()) editSeries(null, it) else seriesFor = it.id },
            openSeries = {
                seriesSheetFor = null
                openSeries = it.name
            },
            editSeries = { editSeries(it.name, null) },
            dissolveSeries = { dissolveSeries = it },
            shareSeries = { scope.launch { shareSeries(context, it) } },
            share = { shareBook(context, it.book) },
            remove = { removeFor = it },
            restore = vm::restore,
            edit = { editFor = it },
        )
    }

    shelfEditor?.let { shelf ->
        ShelfEditor(
            shelf = shelf,
            shelves = state.shelves,
            books = state.allBooks,
            onSave = { name, add, remove ->
                vm.saveShelf(shelf, name, add, remove)
                shelfEditor = null
            },
            onClose = { shelfEditor = null },
        )
        return
    }
    seriesEditor?.let { target ->
        SeriesEditor(
            series = target.series,
            first = target.first,
            names = state.series,
            books = state.allBooks,
            onSave = { name, add, remove ->
                vm.saveSeries(target.series, name, add, remove)
                seriesEditor = null
            },
            onClose = { seriesEditor = null },
        )
        return
    }

    AppScaffold(
        topBar = {
            LibraryTopBar(
                vm = vm,
                state = state,
                searching = searching,
                onSearchChange = ::setSearching,
                onEditShelf = { shelfEditor = it },
                onDeleteShelf = { deleteShelf = it },
                onSettings = onOpenSettings,
            )
        },
        floatingActionButton = {
            if (!searching && openShelf == null) {
                ExtendedFloatingActionButton(
                    onClick = { pickFolder.launch(null) },
                    icon = { Icon(Icons.Filled.CreateNewFolder, contentDescription = null) },
                    text = { Text(string(R.string.add_folder)) },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if ((novelsEnabled || mangaEnabled || studyEnabled) && !searching && openShelf == null) {
                // Üç düğme dar ekrana simgesiz sığar.
                val icons = !(novelsEnabled && mangaEnabled && studyEnabled)
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (novelsEnabled) PluginButton(string(R.string.web_novels), Icons.Filled.TravelExplore.takeIf { icons }, onOpenNovels)
                    if (mangaEnabled) PluginButton(string(R.string.manga), Icons.Filled.AutoStories.takeIf { icons }, onOpenManga)
                    if (studyEnabled) {
                        PluginButton(string(R.string.study), Icons.Filled.School.takeIf { icons }) {
                            scope.launch { container.plugins.studyPlugin()?.let(openStudy) }
                        }
                    }
                }
            }
            if (state.folders.isNotEmpty() && openShelf == null) FilterRow(state, vm::setFilter)
            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = { vm.refresh() },
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) {
                when {
                    !state.loaded -> Unit
                    state.folders.isEmpty() -> EmptyMessage(
                        string(R.string.library_no_folders),
                        action = string(R.string.choose_folder),
                        onAction = { pickFolder.launch(null) },
                    )
                    state.entries.isEmpty() && state.query.isNotBlank() -> EmptyMessage(string(R.string.no_results_for, state.query))
                    state.entries.isEmpty() && state.filter != LibraryFilter.All -> EmptyMessage(state.filter.emptyText())
                    state.entries.isEmpty() -> EmptyMessage(
                        string(R.string.library_no_books),
                    )
                    else -> Books(
                        state = state,
                        gridState = if (openShelf == null) gridState else key(state.viewMode, openShelf.id) { rememberLazyGridState() },
                        actions = actions,
                        onLongPress = { sheetFor = it.id },
                        onSeriesLongPress = { seriesSheetFor = it.name },
                        onOpenShelf = { vm.setFilter(LibraryFilter.Shelf(it.id)) },
                    )
                }
            }
        }
    }

    // Kitap işlem sırasında listeden çıkarsa (ör. filtre) panel de kapanır.
    val current = state.entries.filterIsInstance<LibraryEntry.Readable>().flatMap { it.books } + state.continueReading
    val shownSeries = state.entries.filterIsInstance<LibraryEntry.Series>()
    // Kapanan panel, kitap ya da seri başka bir listede yeniden görününce kendiliğinden açılmaz.
    LaunchedEffect(state.entries) {
        if (current.none { it.id == sheetFor }) sheetFor = null
        if (shownSeries.none { it.name == openSeries }) openSeries = null
        if (shownSeries.none { it.name == seriesSheetFor }) seriesSheetFor = null
    }
    sheetFor?.let { id -> current.firstOrNull { it.id == id } }?.let { item ->
        ModalBottomSheet(onDismissRequest = { sheetFor = null }) {
            BookCard(item, actions, Modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 16.dp))
        }
    }
    openSeries?.let { name -> shownSeries.firstOrNull { it.name == name } }?.let { series ->
        SeriesSheet(
            series = series,
            onOpen = actions.open,
            onLongPress = {
                openSeries = null
                sheetFor = it.id
            },
            onToggleFinished = { actions.toggleFinished(LibraryEntry.Book(it)) },
            onReorder = vm::orderSeries,
            onDismiss = { openSeries = null },
        )
    }
    seriesSheetFor?.let { name -> shownSeries.firstOrNull { it.name == name } }?.let { series ->
        ModalBottomSheet(onDismissRequest = { seriesSheetFor = null }) {
            SeriesCard(series, actions, Modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 16.dp))
        }
    }
    seriesFor?.let { id -> state.allBooks.firstOrNull { it.id == id } }?.let { item ->
        SeriesDialog(
            item = item,
            series = state.series,
            onChoose = { name ->
                if (name != item.series) vm.addToSeries(item, name)
                seriesFor = null
            },
            onNew = { editSeries(null, item) },
            onRemove = { name ->
                vm.removeFromSeries(item, name)
                seriesFor = null
            },
            onDismiss = { seriesFor = null },
        )
    }
    dissolveSeries?.let { series ->
        DissolveSeriesDialog(
            series = series,
            onConfirm = {
                vm.dissolveSeries(series.name)
                dissolveSeries = null
            },
            onDismiss = { dissolveSeries = null },
        )
    }
    // Rafa konan kitap ana listeden çıkar; pencere açık kalır ki başka raf da seçilebilsin.
    shelvesFor?.let { id -> state.allBooks.firstOrNull { it.id == id } }?.let { item ->
        ShelvesDialog(
            item = item,
            shelves = state.shelves,
            onToggle = { shelf, on -> vm.setOnShelf(item, shelf, on) },
            onCreate = { name -> vm.addToNewShelf(item, name) },
            onDeleteShelf = vm::deleteShelf,
            onDismiss = { shelvesFor = null },
        )
    }
    removeFor?.let { item ->
        RemoveBookDialog(
            item = item,
            onConfirm = { deleteFile ->
                removeFor = null
                sheetFor = null
                if (deleteFile) vm.deleteFile(item.id) else vm.hide(item)
            },
            onDismiss = { removeFor = null },
        )
    }
    editFor?.let { item ->
        EditBookDialog(
            item = item,
            online = container.onlineBooks,
            onSave = { title, author, seriesIndex, toRead, coverHidden, cover ->
                vm.editInfo(item, title, author, seriesIndex, toRead, coverHidden, cover)
                editFor = null
            },
            onDismiss = { editFor = null },
        )
    }
    deleteShelf?.let { shelf ->
        DeleteShelfDialog(
            shelf = shelf,
            onConfirm = {
                vm.deleteShelf(shelf)
                deleteShelf = null
            },
            onDismiss = { deleteShelf = null },
        )
    }
    writeRequest?.let { request ->
        ConfirmDialog(
            title = string(R.string.delete_permission_title),
            confirm = string(R.string.choose_the_folder),
            onConfirm = { pickWriteFolder.launch(folderStartUri(request.folder)) },
            onDismiss = vm::cancelWriteRequest,
        ) {
            Text(
                string(R.string.delete_permission_text, request.folder.displayName),
            )
        }
    }
}

/** Kütüphane işlerinin bildirimleri; hangi ekran açıksa onda gösterilir. */
@Composable
fun LibraryMessages(vm: LibraryViewModel, snackbar: SnackbarHostState) {
    LaunchedEffect(Unit) {
        vm.messages.collect { message ->
            val result = snackbar.showSnackbar(
                message.text,
                actionLabel = message.undo?.let { string(R.string.undo) },
                duration = if (message.undo != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) message.undo?.invoke()
        }
    }
}

/** Seri düzenleme ekranı; [series] null ise [first] ile başlayan yeni seri. */
private class SeriesEditorTarget(val series: String?, val first: LibraryBook?)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryTopBar(
    vm: LibraryViewModel,
    state: LibraryUiState,
    searching: Boolean,
    onSearchChange: (Boolean) -> Unit,
    onEditShelf: (ShelfEntity) -> Unit,
    onDeleteShelf: (ShelfEntity) -> Unit,
    onSettings: () -> Unit,
) {
    var sortMenu by remember { mutableStateOf(false) }
    val shelf = state.openShelf

    TopAppBar(
        navigationIcon = {
            if (searching) {
                IconButton(onClick = { onSearchChange(false) }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = string(R.string.close_search))
                }
            } else if (shelf != null) {
                IconButton(onClick = { vm.setFilter(LibraryFilter.All) }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = string(R.string.back_to_library))
                }
            }
        },
        title = {
            if (searching) {
                // Kutu kendi metnini tutar: durum arka planda hesaplanıp geç geldiğinden hızlı yazarken harf kaybolurdu.
                var text by rememberSaveable { mutableStateOf("") }
                fun search(query: String) {
                    text = query
                    vm.setQuery(query)
                }
                TextField(
                    value = text,
                    onValueChange = ::search,
                    placeholder = { FittingText(string(R.string.search_hint)) },
                    singleLine = true,
                    trailingIcon = {
                        if (text.isNotEmpty()) {
                            IconButton(onClick = { search("") }) {
                                Icon(Icons.Filled.Close, contentDescription = string(R.string.clear))
                            }
                        }
                    },
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                FittingText(shelf?.name ?: string(R.string.library))
            }
        },
        actions = {
            if (!searching) {
                IconButton(onClick = { onSearchChange(true) }) {
                    Icon(Icons.Filled.Search, contentDescription = string(R.string.search))
                }
                IconButton(onClick = vm::toggleViewMode) {
                    if (state.viewMode == LibraryViewMode.GRID) {
                        Icon(Icons.AutoMirrored.Filled.ViewList, contentDescription = string(R.string.list_view))
                    } else {
                        Icon(Icons.Filled.GridView, contentDescription = string(R.string.grid_view))
                    }
                }
                if (shelf != null) {
                    IconButton(onClick = { onEditShelf(shelf) }) {
                        Icon(Icons.Filled.Edit, contentDescription = string(R.string.edit_shelf))
                    }
                    IconButton(onClick = { onDeleteShelf(shelf) }) {
                        Icon(Icons.Filled.Delete, contentDescription = string(R.string.delete_shelf))
                    }
                    return@TopAppBar
                }
                Box {
                    IconButton(onClick = { sortMenu = true }) {
                        Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = string(R.string.sort))
                    }
                    ChoiceMenu(sortMenu, { sortMenu = false }, LibrarySort.entries, state.sort, { it.label }, onSelect = vm::setSort)
                }
                IconButton(onClick = onSettings) {
                    Icon(Icons.Filled.Settings, contentDescription = string(R.string.settings))
                }
            }
        },
    )
}

/** Klasör seçici doğrudan ilgili klasörde açılsın diye. */
private fun folderStartUri(folder: FolderEntity): Uri = treeRoot(Uri.parse(folder.treeUri))

/** Etkin eklentinin ekranını açar; düğmeler yan yanadır, yazısı uzun olan daha geniştir. */
@Composable
private fun RowScope.PluginButton(label: String, icon: ImageVector?, onClick: () -> Unit) {
    FilledTonalButton(
        onClick = onClick,
        shape = MaterialTheme.shapes.small,
        contentPadding = PaddingValues(horizontal = 12.dp),
        modifier = Modifier.weight(label.length + 4f),
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null)
            Spacer(Modifier.width(8.dp))
        }
        FittingText(label)
    }
}

@Composable
private fun FilterRow(state: LibraryUiState, onFilter: (LibraryFilter) -> Unit) {
    val filters = buildList {
        add(LibraryFilter.All to string(R.string.filter_all))
        add(LibraryFilter.Favorites to string(R.string.filter_favorites))
        add(LibraryFilter.ToRead to string(R.string.filter_to_read))
        add(LibraryFilter.Finished to string(R.string.finished))
        if (state.hiddenCount > 0 || state.filter == LibraryFilter.Hidden) {
            add(LibraryFilter.Hidden to string(R.string.filter_removed, state.hiddenCount))
        }
    }
    LazyRow(
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        items(filters, key = { it.first.toString() }) { (filter, label) ->
            FilterChip(
                selected = state.filter == filter,
                onClick = { onFilter(filter) },
                label = { Text(label, maxLines = 1) },
            )
        }
    }
}

private fun LibraryFilter.emptyText() = when (this) {
    LibraryFilter.All -> ""
    LibraryFilter.Favorites -> string(R.string.no_favorites)
    LibraryFilter.ToRead -> string(R.string.no_to_read)
    LibraryFilter.Finished -> string(R.string.no_finished)
    is LibraryFilter.Shelf -> string(R.string.shelf_empty)
    LibraryFilter.Hidden -> string(R.string.no_removed)
}

/** Kapaklar (ızgara) ya da kartlar (liste); kartlar geniş ekranda (açık katlanabilir, tablet) iki sütundur. */
@Composable
private fun Books(
    state: LibraryUiState,
    gridState: LazyGridState,
    actions: BookActions,
    onLongPress: (LibraryBook) -> Unit,
    onSeriesLongPress: (LibraryEntry.Series) -> Unit,
    onOpenShelf: (ShelfEntity) -> Unit,
) {
    val grid = state.viewMode == LibraryViewMode.GRID
    // Kartlar kenara daha yakın durur; başlıklar iki görünümde de aynı hizadadır.
    val side = if (grid) 16.dp else 12.dp
    val inset = 16.dp - side
    LazyVerticalGrid(
        state = gridState,
        columns = GridCells.Adaptive(minSize = if (grid) 108.dp else 320.dp),
        contentPadding = PaddingValues(start = side, end = side, top = 8.dp, bottom = 96.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(if (grid) 16.dp else 12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (state.continueReading.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, contentType = "continue") {
                ContinueReadingRow(state.continueReading, actions, onLongPress, horizontalPadding = inset)
            }
            item(span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                SectionTitle(string(R.string.all_books, state.allBooks.size), Modifier.padding(start = inset, end = inset, top = 8.dp))
            }
        }
        items(state.entries, key = { it.key }, contentType = { it::class }) { entry ->
            when (entry) {
                is LibraryEntry.Shelf -> {
                    val open = { onOpenShelf(entry.shelf) }
                    if (grid) ShelfGridItem(entry, open) else ShelfCard(entry, open)
                }
                is LibraryEntry.Series -> if (grid) {
                    SeriesGridItem(entry, onClick = { actions.openSeries(entry) }, onLongClick = { onSeriesLongPress(entry) })
                } else {
                    SeriesCard(entry, actions)
                }
                is LibraryEntry.Book -> {
                    val book = entry.item
                    if (grid) {
                        BookGridItem(book, onClick = { actions.open(book) }, onLongClick = { onLongPress(book) })
                    } else {
                        BookCard(book, actions)
                    }
                }
            }
        }
    }
}

private val LibraryEntry.key: String
    get() = when (this) {
        is LibraryEntry.Book -> "b${item.id}"
        is LibraryEntry.Shelf -> "s${shelf.id}"
        is LibraryEntry.Series -> "p$name"
    }

@Composable
private fun ContinueReadingRow(
    books: List<LibraryBook>,
    actions: BookActions,
    onLongPress: (LibraryBook) -> Unit,
    horizontalPadding: Dp,
) {
    Column {
        SectionTitle(string(R.string.continue_reading), Modifier.padding(horizontal = horizontalPadding, vertical = 8.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(books, key = { "c" + it.id }) { book ->
                BookGridItem(
                    book,
                    onClick = { actions.open(book) },
                    onLongClick = { onLongPress(book) },
                    modifier = Modifier.width(96.dp),
                )
            }
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary, modifier = modifier)
}

@Composable
private fun EmptyMessage(text: String, action: String? = null, onAction: () -> Unit = {}) {
    // PullToRefresh'in çalışması için kaydırılabilir olmalı.
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(120.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        if (action != null) {
            Spacer(Modifier.height(16.dp))
            FilledTonalButton(onClick = onAction, shape = MaterialTheme.shapes.small) { Text(action) }
        }
    }
}
