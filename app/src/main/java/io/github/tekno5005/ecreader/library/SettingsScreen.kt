/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Brush
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.InvertColors
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Square
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.BuildConfig
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.data.FolderEntity
import io.github.tekno5005.ecreader.data.isOpenedFiles
import io.github.tekno5005.ecreader.data.shownName
import io.github.tekno5005.ecreader.language.AppLanguage
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.reader.ReadingScreenSheet
import io.github.tekno5005.ecreader.settings.AccentColor
import io.github.tekno5005.ecreader.settings.SettingsRepository
import io.github.tekno5005.ecreader.settings.ThemeMode
import io.github.tekno5005.ecreader.themes.BuiltInLook
import io.github.tekno5005.ecreader.themes.Look
import io.github.tekno5005.ecreader.ui.components.AppScaffold
import io.github.tekno5005.ecreader.ui.components.BackButton
import io.github.tekno5005.ecreader.ui.components.ChoiceMenu
import io.github.tekno5005.ecreader.ui.components.ConfirmDialog
import io.github.tekno5005.ecreader.ui.components.FittingText
import io.github.tekno5005.ecreader.ui.components.cardBorder
import io.github.tekno5005.ecreader.ui.components.dialogBorder
import io.github.tekno5005.ecreader.ui.theme.LocalUiTheme

/**
 * Kütüphanenin üst çubuğundaki dişliyle açılır; uygulamanın kitap dışındaki bütün işleri buradadır.
 *
 * @param vm açık duran kütüphaneninki
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    vm: LibraryViewModel,
    settings: SettingsRepository,
    onOpenVocabulary: () -> Unit,
    onOpenDictionary: () -> Unit,
    onOpenVoices: () -> Unit,
    onOpenStats: () -> Unit,
    onOpenLeftovers: () -> Unit,
    onOpenPlugins: () -> Unit,
    onOpenUpdate: () -> Unit,
    onOpenSync: () -> Unit,
    onOpenThemes: () -> Unit,
    onOpenAppIcon: () -> Unit,
    onOpenLicenses: () -> Unit,
    onBack: () -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val theme by settings.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
    val accent by settings.accent.collectAsStateWithLifecycle(initialValue = AccentColor.GRAY)
    val themes by settings.themes.all.collectAsStateWithLifecycle()
    val installedTheme by settings.installedTheme.collectAsStateWithLifecycle(initialValue = null)
    val looks: List<Look> = ThemeMode.entries.map(::BuiltInLook) + themes.mapNotNull { it.look }
    val look: Look = installedTheme?.look ?: BuiltInLook(theme)
    val snackbar = remember { SnackbarHostState() }
    val scroll = rememberScrollState()

    var newShelf by remember { mutableStateOf(false) }
    var showFolders by remember { mutableStateOf(false) }
    var showScreen by remember { mutableStateOf(false) }
    var showPageColor by remember { mutableStateOf(false) }
    var showMenuText by remember { mutableStateOf(false) }
    var themeMenu by remember { mutableStateOf(false) }
    var accentMenu by remember { mutableStateOf(false) }
    var languageMenu by remember { mutableStateOf(false) }

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) vm.addFolder(uri)
    }
    LibraryMessages(vm, snackbar)

    if (newShelf) {
        ShelfEditor(
            shelf = null,
            shelves = state.shelves,
            books = state.allBooks,
            onSave = { name, add, remove ->
                vm.saveShelf(null, name, add, remove)
                // Yeni raf kütüphanede görünür.
                onBack()
            },
            onClose = { newShelf = false },
        )
        return
    }

    AppScaffold(
        topBar = { TopAppBar(title = { FittingText(string(R.string.settings)) }, navigationIcon = { BackButton(onBack) }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(scroll).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Group(string(R.string.library)) {
                Item(string(R.string.folders), Icons.Filled.Folder, value = if (state.isRefreshing) string(R.string.scanning) else null) { showFolders = true }
                Item(string(R.string.new_shelf), Icons.Outlined.CollectionsBookmark) { newShelf = true }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        .toggleable(state.showContinueReading, role = Role.Switch) { vm.toggleContinueReading() }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Filled.History, contentDescription = null, modifier = Modifier.size(20.dp))
                    Text(string(R.string.show_recent), modifier = Modifier.weight(1f).padding(horizontal = 14.dp))
                    Switch(checked = state.showContinueReading, onCheckedChange = null)
                }
                Item(string(R.string.leftover_notes), Icons.Filled.DeleteSweep, onClick = onOpenLeftovers)
            }
            Group(string(R.string.settings_reading)) {
                Item(string(R.string.vocabulary), Icons.AutoMirrored.Filled.MenuBook, onClick = onOpenVocabulary)
                Item(string(R.string.dictionary_settings), Icons.Filled.Translate, onClick = onOpenDictionary)
                Item(string(R.string.read_aloud), Icons.AutoMirrored.Filled.VolumeUp, onClick = onOpenVoices)
                Item(string(R.string.stats), Icons.Filled.BarChart, onClick = onOpenStats)
                Item(string(R.string.reading_screen), Icons.Filled.TouchApp) { showScreen = true }
            }
            Group(string(R.string.settings_look)) {
                Box {
                    Item(string(R.string.theme), Icons.Filled.Contrast, value = look.label) { themeMenu = true }
                    ChoiceMenu(themeMenu, { themeMenu = false }, looks, look, { it.label }, onSelect = vm::setLook)
                }
                // Kurulu tema vurgu rengini kendisi belirler.
                if (look is BuiltInLook) {
                    val night = LocalUiTheme.current == ThemeMode.NIGHT
                    Box {
                        Item(string(R.string.interface_color), Icons.Filled.Palette, value = accent.label) { accentMenu = true }
                        ChoiceMenu(
                            accentMenu, { accentMenu = false }, AccentColor.entries, accent, { it.label },
                            icon = Icons.Filled.Square,
                            iconTint = { Color(if (night) it.dark else it.light) },
                            onSelect = vm::setAccent,
                        )
                    }
                }
                Item(string(R.string.page_color), Icons.Filled.InvertColors) { showPageColor = true }
                Item(string(R.string.install_theme), Icons.Filled.Brush, onClick = onOpenThemes)
                Item(string(R.string.menu_text), Icons.Filled.TextFields) { showMenuText = true }
                Item(string(R.string.app_icon), Icons.Filled.Apps, onClick = onOpenAppIcon)
                Box {
                    val name = { language: String? -> language?.let(AppLanguage::nameOf) ?: string(R.string.language_device) }
                    Item(string(R.string.language), Icons.Filled.Language, value = name(AppLanguage.selected)) { languageMenu = true }
                    ChoiceMenu(
                        languageMenu, { languageMenu = false }, listOf(null) + AppLanguage.all, AppLanguage.selected, name,
                        onSelect = AppLanguage::select,
                    )
                }
            }
            Group(string(R.string.settings_other)) {
                Item(string(R.string.sync), Icons.Filled.Sync, onClick = onOpenSync)
                Item(string(R.string.plugins), Icons.Filled.Extension, onClick = onOpenPlugins)
                Item(string(R.string.app_update), Icons.Filled.SystemUpdate, value = BuildConfig.VERSION_NAME, onClick = onOpenUpdate)
                Item(string(R.string.licenses), Icons.Filled.Info, onClick = onOpenLicenses)
            }
        }
    }

    if (showScreen) ReadingScreenSheet(settings, kind = null, onDismiss = { showScreen = false })
    if (showPageColor) PageColorSheet(settings, onDismiss = { showPageColor = false })
    if (showMenuText) MenuTextSheet(settings, onDismiss = { showMenuText = false })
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

@Composable
private fun Group(title: String, rows: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(title)
        Card(border = cardBorder()) { Column(Modifier.fillMaxWidth().padding(vertical = 8.dp), content = rows) }
    }
}

/** @param value ayarın şimdiki değeri */
@Composable
private fun Item(label: String, icon: ImageVector, value: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Column(Modifier.weight(1f).padding(start = 14.dp)) {
            Text(label)
            if (value != null) {
                Text(value, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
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
        title = { Text(string(R.string.folders)) },
        text = {
            if (folders.isEmpty()) {
                Text(string(R.string.no_folders))
            } else {
                LazyColumn {
                    items(folders, key = { it.id }) { folder ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Filled.Folder, contentDescription = null)
                            Spacer(Modifier.width(12.dp))
                            Text(
                                folder.shownName,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            // Uygulamanın kendi klasörü kalır; içindeki kitaplar tek tek silinebilir.
                            if (!folder.isOpenedFiles) {
                                IconButton(onClick = { confirm = folder }) {
                                    Icon(Icons.Filled.Delete, contentDescription = string(R.string.remove))
                                }
                            }
                        }
                        HorizontalDivider()
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(string(R.string.close)) } },
        dismissButton = { TextButton(onClick = onAdd) { Text(string(R.string.add_folder)) } },
    )

    confirm?.let { folder ->
        ConfirmDialog(
            title = string(R.string.remove_folder_title),
            confirm = string(R.string.remove),
            onConfirm = {
                onRemove(folder)
                confirm = null
            },
            onDismiss = { confirm = null },
        ) {
            Text(
                string(R.string.remove_folder_text, folder.displayName),
            )
        }
    }
}
