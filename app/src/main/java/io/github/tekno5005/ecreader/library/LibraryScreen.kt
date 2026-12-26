/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.library

import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Square
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.TravelExplore
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.tekno5005.ecreader.AppContainer
import io.github.tekno5005.ecreader.data.FolderEntity
import io.github.tekno5005.ecreader.data.LibraryBook
import io.github.tekno5005.ecreader.data.ShelfEntity
import io.github.tekno5005.ecreader.data.isOpenedFiles
import io.github.tekno5005.ecreader.data.treeRoot
import io.github.tekno5005.ecreader.plugins.PluginRepository
import io.github.tekno5005.ecreader.reader.ReadingScreenSheet
import io.github.tekno5005.ecreader.settings.AccentColor
import io.github.tekno5005.ecreader.settings.LibrarySort
import io.github.tekno5005.ecreader.settings.LibraryViewMode
import io.github.tekno5005.ecreader.settings.ThemeMode
import io.github.tekno5005.ecreader.themes.BuiltInLook
import io.github.tekno5005.ecreader.themes.Look
import io.github.tekno5005.ecreader.ui.components.AppMenu
import io.github.tekno5005.ecreader.ui.components.AppMenuItem
import io.github.tekno5005.ecreader.ui.components.AppScaffold
import io.github.tekno5005.ecreader.ui.components.ChoiceMenu
import io.github.tekno5005.ecreader.ui.components.ConfirmDialog
import io.github.tekno5005.ecreader.ui.components.FittingText
import io.github.tekno5005.ecreader.ui.components.dialogBorder
import io.github.tekno5005.ecreader.ui.theme.LocalUiTheme
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    container: AppContainer,
    onOpenBook: (Long) -> Unit,
    onOpenVocabulary: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenLeftovers: () -> Unit,
    onOpenPlugins: () -> Unit,
    onOpenSync: () -> Unit,
    onOpenThemes: () -> Unit,
    onOpenAppIcon: () -> Unit,
    onOpenLicenses: () -> Unit,
    onOpenNovels: () -> Unit,
    onOpenManga: () -> Unit,
) {
    val vm: LibraryViewModel = viewModel(factory = LibraryViewModel.factory(container))
    val state by vm.state.collectAsStateWithLifecycle()
    val theme by container.settings.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
    val accent by container.settings.accent.collectAsStateWithLifecycle(initialValue = AccentColor.GRAY)
    val themes by container.settings.themes.all.collectAsStateWithLifecycle()
    val installedTheme by container.settings.installedTheme.collectAsStateWithLifecycle(initialValue = null)
    val snackbar = remember { SnackbarHostState() }

    // Ekran her öne geldiğinde yeniden bakılır: eklenti kurulmuş, kaldırılmış veya kapatılmış olabilir.
    var novelsEnabled by rememberSaveable { mutableStateOf(false) }
    var mangaEnabled by rememberSaveable { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            launch { container.plugins.enabled(PluginRepository.LNCRAWL).collect { novelsEnabled = it } }
            launch { container.plugins.enabled(PluginRepository.MANGA).collect { mangaEnabled = it } }
        }
    }

    var searching by rememberSaveable { mutableStateOf(false) }
    var showFolders by remember { mutableStateOf(false) }
    var showScreen by remember { mutableStateOf(false) }
    var showMenuText by remember { mutableStateOf(false) }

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
    var shelfEditor by remember { mutableStateOf<ShelfEditorTarget?>(null) }
    var deleteShelf by remember { mutableStateOf<ShelfEntity?>(null) }
    val openShelf = state.openShelf

    LaunchedEffect(Unit) {
        vm.messages.collect { message ->
            val result = snackbar.showSnackbar(
                message.text,
                actionLabel = message.undo?.let { "Geri al" },
                duration = if (message.undo != null) SnackbarDuration.Long else SnackbarDuration.Short,
            )
            if (result == SnackbarResult.ActionPerformed) message.undo?.invoke()
        }
    }

    fun setSearching(on: Boolean) {
        searching = on
        if (!on) vm.setQuery("")
    }
    BackHandler(enabled = openShelf != null) { vm.setFilter(LibraryFilter.All) }
    BackHandler(enabled = searching) { setSearching(false) }
    // Raftan dönünce liste kaldığı yerdedir. Izgara ve liste ayrı kayar: görünüm değişince baştan başlar.
    val gridState = key(state.viewMode) { rememberLazyGridState() }
    // Satır listenin en üstüne eklenir; başa dönülmezse ekranın üstünde kalır ve görünmez.
    var rowShown by remember { mutableStateOf(state.showContinueReading) }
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

    shelfEditor?.let { target ->
        ShelfEditor(
            shelf = target.shelf,
            shelves = state.shelves,
            books = state.allBooks,
            onSave = { name, add, remove ->
                vm.saveShelf(target.shelf, name, add, remove)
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
                looks = ThemeMode.entries.map(::BuiltInLook) + themes.mapNotNull { it.look },
                look = installedTheme?.look ?: BuiltInLook(theme),
                accent = accent,
                searching = searching,
                onSearchChange = ::setSearching,
                onEditShelf = { shelfEditor = ShelfEditorTarget(it) },
                onDeleteShelf = { deleteShelf = it },
                onFolders = { showFolders = true },
                onVocabulary = onOpenVocabulary,
                onStats = onOpenStats,
                onLeftovers = onOpenLeftovers,
                onPlugins = onOpenPlugins,
                onSync = onOpenSync,
                onThemes = onOpenThemes,
                onMenuText = { showMenuText = true },
                onAppIcon = onOpenAppIcon,
                onScreen = { showScreen = true },
                onLicenses = onOpenLicenses,
            )
        },
        floatingActionButton = {
            if (!searching && openShelf == null) {
                ExtendedFloatingActionButton(
                    onClick = { pickFolder.launch(null) },
                    icon = { Icon(Icons.Filled.CreateNewFolder, contentDescription = null) },
                    text = { Text("Klasör ekle") },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            if ((novelsEnabled || mangaEnabled) && !searching && openShelf == null) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (novelsEnabled) SourceButton("Web romanlar", Icons.Filled.TravelExplore, onOpenNovels)
                    if (mangaEnabled) SourceButton("Manga", Icons.Filled.AutoStories, onOpenManga)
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
                        "Henüz klasör eklenmedi.\nKitaplarınızın (PDF, EPUB, TXT, FB2, CBZ, DOCX, XLSX, PPTX) olduğu bir klasör seçin.",
                        action = "Klasör seç",
                        onAction = { pickFolder.launch(null) },
                    )
                    state.entries.isEmpty() && state.query.isNotBlank() -> EmptyMessage("\"${state.query}\" için sonuç yok.")
                    state.entries.isEmpty() && state.filter != LibraryFilter.All -> EmptyMessage(state.filter.emptyText())
                    state.entries.isEmpty() -> EmptyMessage(
                        "Eklenen klasörlerde kitap bulunamadı.\nYenilemek için aşağı çekin.",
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
            onSave = { title, author, seriesIndex, toRead, coverHidden ->
                vm.editInfo(item, title, author, seriesIndex, toRead, coverHidden)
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
            title = "Silme izni gerekiyor",
            confirm = "Klasörü seç",
            onConfirm = { pickWriteFolder.launch(folderStartUri(request.folder)) },
            onDismiss = vm::cancelWriteRequest,
        ) {
            Text(
                "ECReader bu klasörü yalnızca okuyabiliyor. Açılacak ekranda aynı klasörü " +
                    "(\u201c${request.folder.displayName}\u201d) seçip izin verince dosya silinir.",
            )
        }
    }

    if (showScreen) {
        ReadingScreenSheet(settings = container.settings, kind = null, onDismiss = { showScreen = false })
    }

    if (showMenuText) MenuTextSheet(container.settings, onDismiss = { showMenuText = false })

    if (showFolders) {
        FoldersDialog(
            folders = state.folders,
            onRemove = vm::removeFolder,
            onAdd = {
                showFolders = false
                pickFolder.launch(null)
            },
            onDismiss = { showFolders = false },
        )
    }
}

/** Raf düzenleme ekranı; [shelf] null ise yeni raf. */
private class ShelfEditorTarget(val shelf: ShelfEntity?)

/** Seri düzenleme ekranı; [series] null ise [first] ile başlayan yeni seri. */
private class SeriesEditorTarget(val series: String?, val first: LibraryBook?)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryTopBar(
    vm: LibraryViewModel,
    state: LibraryUiState,
    looks: List<Look>,
    look: Look,
    accent: AccentColor,
    searching: Boolean,
    onSearchChange: (Boolean) -> Unit,
    /** null = yeni raf */
    onEditShelf: (ShelfEntity?) -> Unit,
    onDeleteShelf: (ShelfEntity) -> Unit,
    onFolders: () -> Unit,
    onVocabulary: () -> Unit,
    onStats: () -> Unit,
    onLeftovers: () -> Unit,
    onPlugins: () -> Unit,
    onSync: () -> Unit,
    onThemes: () -> Unit,
    onMenuText: () -> Unit,
    onAppIcon: () -> Unit,
    onScreen: () -> Unit,
    onLicenses: () -> Unit,
) {
    var sortMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var themeMenu by remember { mutableStateOf(false) }
    var accentMenu by remember { mutableStateOf(false) }
    val shelf = state.openShelf

    TopAppBar(
        navigationIcon = {
            if (searching) {
                IconButton(onClick = { onSearchChange(false) }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Aramayı kapat")
                }
            } else if (shelf != null) {
                IconButton(onClick = { vm.setFilter(LibraryFilter.All) }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Kütüphaneye dön")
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
                    placeholder = { FittingText("Başlık veya dosya adı") },
                    singleLine = true,
                    trailingIcon = {
                        if (text.isNotEmpty()) {
                            IconButton(onClick = { search("") }) {
                                Icon(Icons.Filled.Close, contentDescription = "Temizle")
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
                FittingText(shelf?.name ?: "Kütüphane")
            }
        },
        actions = {
            if (!searching) {
                IconButton(onClick = { onSearchChange(true) }) {
                    Icon(Icons.Filled.Search, contentDescription = "Ara")
                }
                IconButton(onClick = vm::toggleViewMode) {
                    if (state.viewMode == LibraryViewMode.GRID) {
                        Icon(Icons.AutoMirrored.Filled.ViewList, contentDescription = "Liste görünümü")
                    } else {
                        Icon(Icons.Filled.GridView, contentDescription = "Izgara görünümü")
                    }
                }
                if (shelf != null) {
                    IconButton(onClick = { onEditShelf(shelf) }) {
                        Icon(Icons.Filled.Edit, contentDescription = "Rafı düzenle")
                    }
                    IconButton(onClick = { onDeleteShelf(shelf) }) {
                        Icon(Icons.Filled.Delete, contentDescription = "Rafı sil")
                    }
                    return@TopAppBar
                }
                Box {
                    IconButton(onClick = { sortMenu = true }) {
                        Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Sırala")
                    }
                    ChoiceMenu(sortMenu, { sortMenu = false }, LibrarySort.entries, state.sort, { it.label }, onSelect = vm::setSort)
                }
                Box {
                    IconButton(onClick = { moreMenu = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Diğer")
                    }
                    AppMenu(expanded = moreMenu, onDismiss = { moreMenu = false }) {
                        @Composable
                        fun Item(text: String, icon: ImageVector, action: () -> Unit) = AppMenuItem(
                            text = text,
                            icon = icon,
                            onClick = {
                                moreMenu = false
                                action()
                            },
                        )
                        Item("Yeni raf", Icons.Outlined.CollectionsBookmark) { onEditShelf(null) }
                        Item("Klasörler", Icons.Filled.Folder, onFolders)
                        Item("Sözlüğüm", Icons.AutoMirrored.Filled.MenuBook, onVocabulary)
                        Item("Okuma istatistikleri", Icons.Filled.BarChart, onStats)
                        Item("Kalan notlar", Icons.Filled.DeleteSweep, onLeftovers)
                        Item("Eklentiler", Icons.Filled.Extension, onPlugins)
                        Item("Eşitleme", Icons.Filled.Sync, onSync)
                        Item("Tema", Icons.Filled.Contrast) { themeMenu = true }
                        // Kurulu tema vurgu rengini kendisi belirler.
                        if (look is BuiltInLook) Item("Arayüz rengi", Icons.Filled.Palette) { accentMenu = true }
                        Item("Tema kur", Icons.Filled.Brush, onThemes)
                        Item("Menü yazısı", Icons.Filled.TextFields, onMenuText)
                        Item("Uygulama simgesi", Icons.Filled.Apps, onAppIcon)
                        Item(
                            if (state.showContinueReading) "Son okunanları gizle" else "Son okunanları göster",
                            Icons.Filled.History,
                            vm::toggleContinueReading,
                        )
                        Item("Okuma ekranı", Icons.Filled.TouchApp, onScreen)
                        Item("Lisanslar", Icons.Filled.Info, onLicenses)
                    }
                    val night = LocalUiTheme.current == ThemeMode.NIGHT
                    ChoiceMenu(
                        accentMenu, { accentMenu = false }, AccentColor.entries, accent, { it.label },
                        icon = Icons.Filled.Square,
                        iconTint = { Color(if (night) it.dark else it.light) },
                        onSelect = vm::setAccent,
                    )
                    ChoiceMenu(themeMenu, { themeMenu = false }, looks, look, { it.label }, onSelect = vm::setLook)
                }
            }
        },
    )
}

/** Klasör seçici doğrudan ilgili klasörde açılsın diye. */
private fun folderStartUri(folder: FolderEntity): Uri = treeRoot(Uri.parse(folder.treeUri))

/** Etkin eklentinin kaynak ekranını açar; iki eklenti etkinse düğmeler yan yanadır. */
@Composable
private fun RowScope.SourceButton(label: String, icon: ImageVector, onClick: () -> Unit) {
    FilledTonalButton(onClick = onClick, shape = MaterialTheme.shapes.small, modifier = Modifier.weight(1f)) {
        Icon(icon, contentDescription = null)
        Spacer(Modifier.width(8.dp))
        FittingText(label)
    }
}

@Composable
private fun FilterRow(state: LibraryUiState, onFilter: (LibraryFilter) -> Unit) {
    val filters = buildList {
        add(LibraryFilter.All to "Tümü")
        add(LibraryFilter.Favorites to "Favoriler")
        add(LibraryFilter.ToRead to "Okunacaklar")
        add(LibraryFilter.Finished to "Okundu")
        if (state.hiddenCount > 0 || state.filter == LibraryFilter.Hidden) {
            add(LibraryFilter.Hidden to "Kaldırılanlar (${state.hiddenCount})")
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
    LibraryFilter.Favorites -> "Favori kitap yok.\nEklemek için kitap kartındaki yıldıza dokunun."
    LibraryFilter.ToRead -> "Okunacaklar listesi boş.\nEklemek için kitap kartındaki kaleme dokunup \u201cOkunacak\u201d kutusunu işaretleyin."
    LibraryFilter.Finished -> "Okundu işaretli kitap yok."
    is LibraryFilter.Shelf -> "Bu raf boş."
    LibraryFilter.Hidden -> "Kaldırılan kitap yok."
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
                SectionTitle("Tüm kitaplar (${state.allBooks.size})", Modifier.padding(start = inset, end = inset, top = 8.dp))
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
                        BookGridItem(book.book, onClick = { actions.open(book) }, onLongClick = { onLongPress(book) })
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
        SectionTitle("Okumaya devam et", Modifier.padding(horizontal = horizontalPadding, vertical = 8.dp))
        LazyRow(
            contentPadding = PaddingValues(horizontal = horizontalPadding),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(books, key = { "c" + it.id }) { book ->
                BookGridItem(
                    book.book,
                    onClick = { actions.open(book) },
                    onLongClick = { onLongPress(book) },
                    modifier = Modifier.width(96.dp),
                )
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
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

@Composable
private fun FoldersDialog(
    folders: List<FolderEntity>,
    onRemove: (FolderEntity) -> Unit,
    onAdd: () -> Unit,
    onDismiss: () -> Unit,
) {
    var confirm by remember { mutableStateOf<FolderEntity?>(null) }

    AlertDialog(
        modifier = Modifier.dialogBorder(),
        onDismissRequest = onDismiss,
        title = { Text("Klasörler") },
        text = {
            if (folders.isEmpty()) {
                Text("Henüz klasör yok.")
            } else {
                LazyColumn {
                    items(folders, key = { it.id }) { folder ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Folder, contentDescription = null)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                folder.displayName,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            // Uygulamanın kendi klasörü kalır; içindeki kitaplar tek tek silinebilir.
                            if (!folder.isOpenedFiles) {
                                IconButton(onClick = { confirm = folder }) {
                                    Icon(Icons.Filled.Delete, contentDescription = "Kaldır")
                                }
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Kapat") } },
        dismissButton = { TextButton(onClick = onAdd) { Text("Klasör ekle") } },
    )

    confirm?.let { folder ->
        ConfirmDialog(
            title = "Klasör kaldırılsın mı?",
            confirm = "Kaldır",
            onConfirm = {
                onRemove(folder)
                confirm = null
            },
            onDismiss = { confirm = null },
        ) {
            Text(
                "\"${folder.displayName}\" kütüphaneden kaldırılacak. " +
                    "Dosyalarınız silinmez, yalnızca listeden çıkar.",
            )
        }
    }
}
