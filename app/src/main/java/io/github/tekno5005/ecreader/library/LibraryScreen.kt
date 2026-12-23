/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.library

import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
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
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.automirrored.filled.ViewList
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Square
import androidx.compose.material.icons.filled.TravelExplore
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
import androidx.compose.material3.Scaffold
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.tekno5005.ecreader.AppContainer
import io.github.tekno5005.ecreader.data.FolderEntity
import io.github.tekno5005.ecreader.data.LibraryBook
import io.github.tekno5005.ecreader.plugins.PluginRepository
import io.github.tekno5005.ecreader.settings.AccentColor
import io.github.tekno5005.ecreader.settings.LibrarySort
import io.github.tekno5005.ecreader.settings.LibraryViewMode
import io.github.tekno5005.ecreader.settings.ThemeMode
import io.github.tekno5005.ecreader.ui.components.AppMenu
import io.github.tekno5005.ecreader.ui.components.AppMenuItem
import io.github.tekno5005.ecreader.ui.theme.LocalUiTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LibraryScreen(
    container: AppContainer,
    onOpenBook: (Long) -> Unit,
    onOpenVocabulary: () -> Unit,
    onOpenPlugins: () -> Unit,
    onOpenSync: () -> Unit,
    onOpenNovels: () -> Unit,
) {
    val vm: LibraryViewModel = viewModel(factory = LibraryViewModel.factory(container))
    val state by vm.state.collectAsStateWithLifecycle()
    val theme by container.settings.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
    val accent by container.settings.accent.collectAsStateWithLifecycle(initialValue = AccentColor.GRAY)
    val snackbar = remember { SnackbarHostState() }

    // Ekran her öne geldiğinde yeniden bakılır: eklenti kurulmuş, kaldırılmış veya kapatılmış olabilir.
    var novelsEnabled by rememberSaveable { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            container.plugins.enabled(PluginRepository.LNCRAWL).collect { novelsEnabled = it }
        }
    }

    var searching by remember { mutableStateOf(false) }
    var showFolders by remember { mutableStateOf(false) }

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.addFolder(uri)
    }

    val pickWriteFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        vm.onWriteFolderPicked(uri)
    }
    val writeRequest by vm.writeRequest.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Diyaloglar kimlikle tutulur; içerik her zaman güncel durumdan okunur.
    var sheetFor by remember { mutableStateOf<Long?>(null) }
    var shelvesFor by remember { mutableStateOf<Long?>(null) }
    var removeFor by remember { mutableStateOf<LibraryBook?>(null) }
    var editFor by remember { mutableStateOf<LibraryBook?>(null) }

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

    BackHandler(enabled = searching) {
        searching = false
        vm.setQuery("")
    }

    val actions = remember(vm, context) {
        BookActions(
            open = { item ->
                sheetFor = null
                vm.markOpened(item.id)
                onOpenBook(item.id)
            },
            toggleFavorite = vm::toggleFavorite,
            toggleToRead = vm::toggleToRead,
            toggleFinished = vm::toggleFinished,
            shelves = { shelvesFor = it.id },
            share = { shareBook(context, it.book) },
            remove = { removeFor = it },
            restore = vm::restore,
            edit = { editFor = it },
        )
    }

    Scaffold(
        topBar = {
            LibraryTopBar(
                state = state,
                theme = theme,
                accent = accent,
                searching = searching,
                onSearchChange = { active ->
                    searching = active
                    if (!active) vm.setQuery("")
                },
                onQueryChange = vm::setQuery,
                onToggleView = vm::toggleViewMode,
                onSort = vm::setSort,
                onTheme = vm::setTheme,
                onAccent = vm::setAccent,
                onFolders = { showFolders = true },
                onVocabulary = onOpenVocabulary,
                onPlugins = onOpenPlugins,
                onSync = onOpenSync,
            )
        },
        floatingActionButton = {
            if (!searching) {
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
            if (novelsEnabled && !searching) {
                FilledTonalButton(
                    onClick = onOpenNovels,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp),
                ) {
                    Icon(Icons.Filled.TravelExplore, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Web romanlar", maxLines = 1)
                }
            }
            if (state.folders.isNotEmpty()) FilterRow(state, vm::setFilter)
            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = { vm.refresh() },
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) {
                when {
                    !state.loaded -> Unit
                    state.folders.isEmpty() -> EmptyMessage(
                        "Henüz klasör eklenmedi.\nKitaplarınızın (PDF, EPUB, TXT, FB2, CBZ) olduğu bir klasör seçin.",
                        action = "Klasör seç",
                        onAction = { pickFolder.launch(null) },
                    )
                    state.books.isEmpty() && state.query.isNotBlank() -> EmptyMessage("\"${state.query}\" için sonuç yok.")
                    state.books.isEmpty() && state.filter != LibraryFilter.All -> EmptyMessage(state.filter.emptyText())
                    state.books.isEmpty() -> EmptyMessage(
                        "Eklenen klasörlerde PDF veya EPUB bulunamadı.\nYenilemek için aşağı çekin.",
                    )
                    state.viewMode == LibraryViewMode.GRID -> BookGrid(state, actions, onLongPress = { sheetFor = it.id })
                    else -> BookList(state, actions, onLongPress = { sheetFor = it.id })
                }
            }
        }
    }

    // Kitap işlem sırasında listeden çıkarsa (ör. filtre) panel de kapanır.
    val current = state.books + state.continueReading
    sheetFor?.let { id -> current.firstOrNull { it.id == id } }?.let { item ->
        ModalBottomSheet(onDismissRequest = { sheetFor = null }) {
            BookCard(item, actions, Modifier.navigationBarsPadding().padding(start = 16.dp, end = 16.dp, bottom = 16.dp))
        }
    }
    shelvesFor?.let { id -> current.firstOrNull { it.id == id } }?.let { item ->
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
            onSave = { title, author ->
                vm.editInfo(item, title, author)
                editFor = null
            },
            onDismiss = { editFor = null },
        )
    }
    writeRequest?.let { request ->
        AlertDialog(
            onDismissRequest = vm::cancelWriteRequest,
            title = { Text("Silme izni gerekiyor") },
            text = {
                Text(
                    "ECReader bu klasörü yalnızca okuyabiliyor. Açılacak ekranda aynı klasörü " +
                        "(\u201c${request.folder.displayName}\u201d) seçip izin verince dosya silinir.",
                )
            },
            confirmButton = {
                TextButton(onClick = { pickWriteFolder.launch(folderStartUri(request.folder)) }) { Text("Klasörü seç") }
            },
            dismissButton = { TextButton(onClick = vm::cancelWriteRequest) { Text("Vazgeç") } },
        )
    }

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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LibraryTopBar(
    state: LibraryUiState,
    theme: ThemeMode,
    accent: AccentColor,
    searching: Boolean,
    onSearchChange: (Boolean) -> Unit,
    onQueryChange: (String) -> Unit,
    onToggleView: () -> Unit,
    onSort: (LibrarySort) -> Unit,
    onTheme: (ThemeMode) -> Unit,
    onAccent: (AccentColor) -> Unit,
    onFolders: () -> Unit,
    onVocabulary: () -> Unit,
    onPlugins: () -> Unit,
    onSync: () -> Unit,
) {
    var sortMenu by remember { mutableStateOf(false) }
    var moreMenu by remember { mutableStateOf(false) }
    var themeMenu by remember { mutableStateOf(false) }
    var accentMenu by remember { mutableStateOf(false) }

    TopAppBar(
        navigationIcon = {
            if (searching) {
                IconButton(onClick = { onSearchChange(false) }) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Aramayı kapat")
                }
            }
        },
        title = {
            if (searching) {
                TextField(
                    value = state.query,
                    onValueChange = onQueryChange,
                    placeholder = { Text("Başlık veya dosya adı") },
                    singleLine = true,
                    trailingIcon = {
                        if (state.query.isNotEmpty()) {
                            IconButton(onClick = { onQueryChange("") }) {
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
                Text("Kütüphane")
            }
        },
        actions = {
            if (!searching) {
                IconButton(onClick = { onSearchChange(true) }) {
                    Icon(Icons.Filled.Search, contentDescription = "Ara")
                }
                IconButton(onClick = onToggleView) {
                    if (state.viewMode == LibraryViewMode.GRID) {
                        Icon(Icons.AutoMirrored.Filled.ViewList, contentDescription = "Liste görünümü")
                    } else {
                        Icon(Icons.Filled.GridView, contentDescription = "Izgara görünümü")
                    }
                }
                Box {
                    IconButton(onClick = { sortMenu = true }) {
                        Icon(Icons.AutoMirrored.Filled.Sort, contentDescription = "Sırala")
                    }
                    AppMenu(expanded = sortMenu, onDismiss = { sortMenu = false }) {
                        LibrarySort.entries.forEach { sort ->
                            AppMenuItem(
                                text = sort.label(),
                                selected = sort == state.sort,
                                onClick = {
                                    sortMenu = false
                                    onSort(sort)
                                },
                            )
                        }
                    }
                }
                Box {
                    IconButton(onClick = { moreMenu = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "Diğer")
                    }
                    AppMenu(expanded = moreMenu, onDismiss = { moreMenu = false }) {
                        AppMenuItem(
                            text = "Klasörler",
                            icon = Icons.Filled.Folder,
                            onClick = {
                                moreMenu = false
                                onFolders()
                            },
                        )
                        AppMenuItem(
                            text = "Sözlüğüm",
                            icon = Icons.AutoMirrored.Filled.MenuBook,
                            onClick = {
                                moreMenu = false
                                onVocabulary()
                            },
                        )
                        AppMenuItem(
                            text = "Eklentiler",
                            icon = Icons.Filled.Extension,
                            onClick = {
                                moreMenu = false
                                onPlugins()
                            },
                        )
                        AppMenuItem(
                            text = "Eşitleme",
                            icon = Icons.Filled.Sync,
                            onClick = {
                                moreMenu = false
                                onSync()
                            },
                        )
                        AppMenuItem(
                            text = "Tema",
                            icon = Icons.Filled.Contrast,
                            onClick = {
                                moreMenu = false
                                themeMenu = true
                            },
                        )
                        AppMenuItem(
                            text = "Vurgu rengi",
                            icon = Icons.Filled.Palette,
                            onClick = {
                                moreMenu = false
                                accentMenu = true
                            },
                        )
                    }
                    AppMenu(expanded = accentMenu, onDismiss = { accentMenu = false }) {
                        AccentColor.entries.forEach { color ->
                            AppMenuItem(
                                text = color.label,
                                icon = Icons.Filled.Square,
                                iconTint = Color(if (LocalUiTheme.current == ThemeMode.NIGHT) color.dark else color.light),
                                selected = color == accent,
                                onClick = {
                                    accentMenu = false
                                    onAccent(color)
                                },
                            )
                        }
                    }
                    AppMenu(expanded = themeMenu, onDismiss = { themeMenu = false }) {
                        ThemeMode.entries.forEach { mode ->
                            AppMenuItem(
                                text = mode.label(),
                                selected = mode == theme,
                                onClick = {
                                    themeMenu = false
                                    onTheme(mode)
                                },
                            )
                        }
                    }
                }
            }
        },
    )
}

/** Klasör seçici doğrudan ilgili klasörde açılsın diye. */
private fun folderStartUri(folder: FolderEntity): Uri {
    val tree = Uri.parse(folder.treeUri)
    return DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
}

@Composable
private fun FilterRow(state: LibraryUiState, onFilter: (LibraryFilter) -> Unit) {
    val filters = buildList {
        add(LibraryFilter.All to "Tümü")
        add(LibraryFilter.Favorites to "Favoriler")
        add(LibraryFilter.ToRead to "Okunacaklar")
        add(LibraryFilter.Finished to "Okundu")
        state.shelves.forEach { add(LibraryFilter.Shelf(it.id) to it.name) }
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
    LibraryFilter.ToRead -> "Okunacaklar listesi boş.\nEklemek için kitap kartındaki saate dokunun."
    LibraryFilter.Finished -> "Okundu işaretli kitap yok."
    is LibraryFilter.Shelf -> "Bu raf boş."
    LibraryFilter.Hidden -> "Kaldırılan kitap yok."
}

@Composable
private fun BookGrid(state: LibraryUiState, actions: BookActions, onLongPress: (LibraryBook) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 108.dp),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (state.continueReading.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, contentType = "continue") {
                ContinueReadingRow(state.continueReading, actions, onLongPress, horizontalPadding = 0.dp)
            }
            item(span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                SectionTitle("Tüm kitaplar (${state.books.size})", Modifier.padding(top = 8.dp))
            }
        }
        items(state.books, key = { it.id }, contentType = { "book" }) { book ->
            BookGridItem(book.book, onClick = { actions.open(book) }, onLongClick = { onLongPress(book) })
        }
    }
}

/** Kartlar; geniş ekranda (açık katlanabilir, tablet) yan yana iki sütun. */
@Composable
private fun BookList(state: LibraryUiState, actions: BookActions, onLongPress: (LibraryBook) -> Unit) {
    LazyVerticalGrid(
        columns = GridCells.Adaptive(minSize = 320.dp),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 96.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize(),
    ) {
        if (state.continueReading.isNotEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, contentType = "continue") {
                ContinueReadingRow(state.continueReading, actions, onLongPress, horizontalPadding = 4.dp)
            }
            item(span = { GridItemSpan(maxLineSpan) }, contentType = "header") {
                SectionTitle("Tüm kitaplar (${state.books.size})", Modifier.padding(start = 4.dp, end = 4.dp, top = 8.dp))
            }
        }
        items(state.books, key = { it.id }, contentType = { "book" }) { book ->
            BookCard(book, actions)
        }
    }
}

@Composable
private fun ContinueReadingRow(
    books: List<LibraryBook>,
    actions: BookActions,
    onLongPress: (LibraryBook) -> Unit,
    horizontalPadding: androidx.compose.ui.unit.Dp,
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
                            IconButton(onClick = { confirm = folder }) {
                                Icon(Icons.Filled.Delete, contentDescription = "Kaldır")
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
        AlertDialog(
            onDismissRequest = { confirm = null },
            title = { Text("Klasör kaldırılsın mı?") },
            text = {
                Text(
                    "\"${folder.displayName}\" kütüphaneden kaldırılacak. " +
                        "Dosyalarınız silinmez, yalnızca listeden çıkar.",
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onRemove(folder)
                    confirm = null
                }) { Text("Kaldır") }
            },
            dismissButton = { TextButton(onClick = { confirm = null }) { Text("Vazgeç") } },
        )
    }
}

private fun LibrarySort.label() = when (this) {
    LibrarySort.TITLE -> "Başlık (A-Z)"
    LibrarySort.RECENT -> "Son okunan"
    LibrarySort.ADDED -> "Son eklenen"
}

private fun ThemeMode.label() = when (this) {
    ThemeMode.SYSTEM -> "Sistem"
    ThemeMode.LIGHT -> "Açık"
    ThemeMode.NIGHT -> "Gece"
    ThemeMode.SEPIA -> "Sepya"
}
