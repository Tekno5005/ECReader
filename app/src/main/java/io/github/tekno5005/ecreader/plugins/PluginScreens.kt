/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugins

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.NavigateBefore
import androidx.compose.material.icons.automirrored.filled.NavigateNext
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import coil3.compose.AsyncImage
import io.github.tekno5005.ecreader.AppContainer
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.dictionary.TextTools
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.library.CheckRow
import io.github.tekno5005.ecreader.offline.OfflineBooks
import io.github.tekno5005.ecreader.offline.OfflinePanel
import io.github.tekno5005.ecreader.offline.OfflineState
import io.github.tekno5005.ecreader.offline.offlineSummary
import io.github.tekno5005.ecreader.plugin.api.ChapterContent
import io.github.tekno5005.ecreader.plugin.api.FilterOption
import io.github.tekno5005.ecreader.plugin.api.NovelDetails
import io.github.tekno5005.ecreader.plugin.api.NovelItem
import io.github.tekno5005.ecreader.plugin.api.PluginInfo
import io.github.tekno5005.ecreader.reader.ReaderKind
import io.github.tekno5005.ecreader.reader.ReaderSettingsSheet
import io.github.tekno5005.ecreader.reader.VolumeKeyPaging
import io.github.tekno5005.ecreader.reader.WordSheet
import io.github.tekno5005.ecreader.reader.keepScreenOnWhileReading
import io.github.tekno5005.ecreader.reader.family
import io.github.tekno5005.ecreader.reader.savedWordLine
import io.github.tekno5005.ecreader.settings.ReadingStyle
import io.github.tekno5005.ecreader.settings.SettingsRepository
import io.github.tekno5005.ecreader.settings.TextAlignment
import io.github.tekno5005.ecreader.settings.ThemeMode
import io.github.tekno5005.ecreader.speech.ReadAloud
import io.github.tekno5005.ecreader.speech.ReadAloudControls
import io.github.tekno5005.ecreader.speech.ReadAloudLifecycle
import io.github.tekno5005.ecreader.speech.SpeechTint
import io.github.tekno5005.ecreader.speech.stateFor
import io.github.tekno5005.ecreader.stats.CountReadingTime
import io.github.tekno5005.ecreader.stats.ReadingTimer
import io.github.tekno5005.ecreader.ui.components.AppScaffold
import io.github.tekno5005.ecreader.ui.components.BackButton
import io.github.tekno5005.ecreader.ui.components.ChapterRow
import io.github.tekno5005.ecreader.ui.components.ChapterSheet
import io.github.tekno5005.ecreader.ui.components.ConfirmDialog
import io.github.tekno5005.ecreader.ui.components.FittingText
import io.github.tekno5005.ecreader.ui.components.cardBorder
import io.github.tekno5005.ecreader.ui.components.findChapters
import io.github.tekno5005.ecreader.ui.theme.LocalPageColors
import io.github.tekno5005.ecreader.ui.theme.LocalPageTheme
import io.github.tekno5005.ecreader.ui.theme.NightBackground
import io.github.tekno5005.ecreader.ui.theme.NightOnSurface
import io.github.tekno5005.ecreader.ui.theme.OnPage
import io.github.tekno5005.ecreader.ui.theme.SepiaBackground
import io.github.tekno5005.ecreader.ui.theme.SepiaOnSurface
import io.github.tekno5005.ecreader.updates.PluginDownloads
import io.github.tekno5005.ecreader.updates.Updates
import io.github.tekno5005.ecreader.updates.rememberUpdateState
import io.github.tekno5005.ecreader.vocabulary.SavedWords
import io.github.tekno5005.ecreader.vocabulary.WordContext
import io.github.tekno5005.ecreader.translate.Translation
import io.github.tekno5005.ecreader.vocabulary.WordService
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import java.io.File

// ---------------------------------------------------------------- Eklenti listesi

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PluginsScreen(
    repo: PluginRepository,
    offline: OfflineBooks,
    updates: Updates,
    onOpenNovel: (pkg: String, url: String) -> Unit,
    onOpen: (String) -> Unit,
    onBack: () -> Unit,
) {
    LaunchedEffect(Unit) { offline.load() }
    val offlineBooks by offline.books.collectAsStateWithLifecycle()
    val downloads = remember(offlineBooks) { offlineBooks.values.sortedBy { it.book.title.lowercase() } }
    val scope = rememberCoroutineScope()
    val trusted by repo.trusted.collectAsStateWithLifecycle(initialValue = emptySet())
    var plugins by remember { mutableStateOf<List<InstalledPlugin>?>(null) }
    var refreshKey by remember { mutableIntStateOf(0) }
    var confirm by remember { mutableStateOf<InstalledPlugin?>(null) }
    val openStudy = studyLauncher(repo)
    val updateState = rememberUpdateState(updates)

    // Eklenti kurulup geri dönülünce liste yenilensin.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refreshKey++ }
    LaunchedEffect(refreshKey) { plugins = repo.discover() }

    AppScaffold(
        topBar = {
            TopAppBar(
                title = { FittingText(string(R.string.plugins)) },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    IconButton(onClick = { refreshKey++ }) { Icon(Icons.Filled.Refresh, contentDescription = string(R.string.refresh)) }
                },
            )
        },
    ) { padding ->
        val list = plugins
        when {
            list == null -> Centered(padding) { CircularProgressIndicator() }
            else -> LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize().padding(padding),
            ) {
                if (downloads.isNotEmpty()) {
                    item(key = "downloads") { Text(string(R.string.downloads), style = MaterialTheme.typography.titleSmall) }
                    items(downloads, key = { it.book.id }) { d -> DownloadCard(d) { onOpenNovel(d.book.pkg, d.book.url) } }
                    item(key = "plugins") {
                        Text(string(R.string.plugins), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
                    }
                }
                if (list.isEmpty()) {
                    item(key = "empty") { Text(string(R.string.no_plugins), color = MaterialTheme.colorScheme.onSurfaceVariant) }
                }
                items(list, key = { it.trustKey }) { plugin ->
                    val enabled = plugin.trustKey in trusted
                    Card(
                        border = cardBorder(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable(enabled = enabled && plugin.compatible) {
                                when (plugin.kind) {
                                    PluginKind.SOURCE -> onOpen(plugin.packageName)
                                    PluginKind.STUDY -> openStudy(plugin)
                                }
                            },
                    ) {
                        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(plugin.label, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    plugin.packageName + (plugin.versionName?.let { " · $it" } ?: ""),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (!plugin.compatible) {
                                    Text(
                                        string(R.string.plugin_incompatible_short, plugin.apiVersion),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                } else if (enabled) {
                                    Text(string(R.string.tap_to_enable), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                            Switch(
                                checked = enabled,
                                enabled = plugin.compatible || enabled,
                                onCheckedChange = { on ->
                                    if (on) confirm = plugin else scope.launch { repo.setTrusted(plugin, false) }
                                },
                            )
                        }
                    }
                }
                item(key = "available") { PluginDownloads(updateState) }
            }
        }
    }

    confirm?.let { plugin ->
        ConfirmDialog(
            title = string(R.string.enable_plugin_title),
            confirm = string(R.string.enable),
            onConfirm = {
                scope.launch { repo.setTrusted(plugin, true) }
                confirm = null
            },
            onDismiss = { confirm = null },
        ) {
            Text(
                when (plugin.kind) {
                    PluginKind.SOURCE -> string(R.string.enable_source_text, plugin.label, plugin.packageName)
                    PluginKind.STUDY -> string(R.string.enable_study_text, plugin.label, plugin.packageName)
                } + " " + string(R.string.enable_plugin_text, plugin.certSha256.take(16).chunked(4).joinToString(" ")),
                modifier = Modifier.verticalScroll(rememberScrollState()),
            )
        }
    }
}

@Composable
private fun DownloadCard(state: OfflineState, onClick: () -> Unit) {
    Card(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = onClick), border = cardBorder()) {
        Column(Modifier.padding(16.dp)) {
            Text(state.book.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                offlineSummary(state) + if (state.book.active) " " + string(R.string.downloading_suffix) else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

// ---------------------------------------------------------------- Kaynak: arama ve indirilenler

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SourceScreen(
    repo: PluginRepository,
    offline: OfflineBooks,
    pkg: String,
    onOpenNovel: (String) -> Unit,
    onBack: () -> Unit,
) {
    LaunchedEffect(Unit) { offline.load() }
    val offlineBooks by offline.books.collectAsStateWithLifecycle()
    val downloads = remember(offlineBooks, pkg) {
        offlineBooks.values.filter { it.book.pkg == pkg }.sortedBy { it.book.title.lowercase() }
    }
    // Kullanıcı dokunana dek (null): arama yapılmamışsa açık, sonuçlar varken kapalı.
    var downloadsToggled by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val context = LocalContext.current
    val focus = LocalFocusManager.current
    var info by remember { mutableStateOf<PluginInfo?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val search = remember(pkg) { repo.searchState(pkg) }
    val settings = remember(pkg) { repo.settingsIntent(pkg) }
    var filtersOpen by rememberSaveable { mutableStateOf(false) }
    var settingsOpened by rememberSaveable { mutableStateOf(false) }

    var infoKey by remember { mutableIntStateOf(0) }
    LaunchedEffect(pkg, infoKey) {
        info = try { repo.info(pkg) } catch (e: PluginException) { null }
        if (!search.started) search.search(query)
    }
    // Ayarlar değişmiş olabilir; dönünce filtreler yenilenir, baştan aranır.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (settingsOpened) {
            settingsOpened = false
            infoKey++
            search.search(query)
        }
    }

    val list = rememberLazyListState()
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val withDetails = info?.supportsDetails == true
    // Yalnızca ekrandaki sonuçların kapağı ve özeti istenir; uygulama arka plandayken sorulmaz.
    LaunchedEffect(search, withDetails, search.loading) {
        if (!withDetails || search.loading) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            snapshotFlow {
                val rows = list.layoutInfo.visibleItemsInfo.mapNotNull { (it.key as? String)?.substringBefore('|')?.toIntOrNull() }
                if (rows.isEmpty()) emptyList() else search.results.drop(rows.first()).take(rows.size + 2)
            }.collectLatest { visible ->
                delay(400)
                search.loadDetails(visible)
            }
        }
    }
    DisposableEffect(search) { onDispose { search.releaseDetails() } }

    if (filtersOpen) {
        info?.filters?.let { options ->
            FilterSheet(options, search.filters) { chosen ->
                filtersOpen = false
                if (chosen != search.filters) {
                    search.choose(chosen)
                    if (query.isNotBlank()) search.search(query)
                }
            }
        }
    }

    fun submit() {
        focus.clearFocus()
        downloadsToggled = null
        val text = query.trim()
        val link = text.startsWith("https://", ignoreCase = true) || text.startsWith("http://", ignoreCase = true)
        if (link && info?.supportsLinks == true) onOpenNovel(text) else search.search(text)
    }

    AppScaffold(
        topBar = {
            TopAppBar(
                title = { FittingText(info?.name ?: string(R.string.plugin_source)) },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    settings?.let {
                        IconButton(onClick = {
                            settingsOpened = true
                            context.startActivity(it)
                        }) { Icon(Icons.Filled.Settings, contentDescription = string(R.string.plugin_settings)) }
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(
            state = list,
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxSize().padding(padding),
        ) {
            item {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(if (info?.supportsLinks == true) string(R.string.search_name_or_link) else string(R.string.search)) },
                    singleLine = true,
                    trailingIcon = {
                        IconButton(onClick = { submit() }) { Icon(Icons.Filled.Search, contentDescription = string(R.string.search)) }
                    },
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { submit() }),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            val options = info?.filters.orEmpty()
            if (options.isNotEmpty()) {
                item {
                    val chosen = options.filter { it.id in search.filters }
                    FilterChip(
                        selected = chosen.isNotEmpty(),
                        onClick = {
                            focus.clearFocus()
                            filtersOpen = true
                        },
                        leadingIcon = { Icon(Icons.Filled.FilterList, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        label = {
                            Text(
                                when {
                                    chosen.isEmpty() -> string(R.string.filter)
                                    chosen.size <= 2 -> chosen.joinToString { it.label }
                                    else -> string(R.string.selected_count, chosen.size)
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                    )
                }
            }
            if (downloads.isNotEmpty()) {
                val open = downloadsToggled ?: search.shownQuery.isBlank()
                item(key = "downloads") {
                    Row(
                        Modifier.fillMaxWidth().clickable { downloadsToggled = !open }.padding(vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            string(R.string.downloads_count, downloads.size),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        Icon(
                            if (open) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore,
                            contentDescription = if (open) string(R.string.hide) else string(R.string.show),
                        )
                    }
                }
                if (open) items(downloads, key = { "d|${it.book.id}" }) { d -> DownloadCard(d) { onOpenNovel(d.book.url) } }
            }
            if (search.loading || search.message != null) {
                item {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        if (search.loading) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp)
                        Text(
                            search.message ?: string(R.string.loading),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f).padding(horizontal = 12.dp),
                        )
                        if (search.loading) TextButton(onClick = { search.stop() }) { Text(string(R.string.stop)) }
                    }
                }
            }
            search.error?.let { msg -> item { ErrorText(msg) } }
            itemsIndexed(search.results, key = { i, it -> "$i|${it.url}" }) { _, item ->
                ResultRow(repo, pkg, search.shown(item), withCover = withDetails || item.coverUrl != null) { onOpenNovel(item.url) }
            }
            if (search.finished && search.results.isEmpty()) {
                item { Text(string(R.string.no_results), color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            if (search.hasNext) {
                item {
                    Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                        OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { search.more() }) {
                            Text(search.nextLabel ?: string(R.string.more))
                        }
                    }
                }
            }
        }
    }
}

/** Gruplu, çoklu seçim. Seçim panel kapanırken uygulanır. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterSheet(options: List<FilterOption>, initial: Set<String>, onDone: (Set<String>) -> Unit) {
    val saved = remember(options) { options.map { it.id }.filter { it in initial } }
    var chosen by rememberSaveable { mutableStateOf(saved) }
    ModalBottomSheet(onDismissRequest = { onDone(chosen.toSet()) }) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (chosen.isEmpty()) string(R.string.no_filter) else string(R.string.selected_count, chosen.size),
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(enabled = chosen.isNotEmpty(), onClick = { chosen = emptyList() }) { Text(string(R.string.clear)) }
            TextButton(onClick = { onDone(chosen.toSet()) }) { Text(string(R.string.apply)) }
        }
        HorizontalDivider()
        LazyColumn(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), modifier = Modifier.navigationBarsPadding()) {
            options.groupBy { it.group }.forEach { (group, members) ->
                val ids = members.map { it.id }
                if (group != null) {
                    item(key = "g|$group") {
                        val all = chosen.containsAll(ids)
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(group, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f))
                            TextButton(onClick = { chosen = if (all) chosen - ids.toSet() else (chosen + ids).distinct() }) {
                                Text(if (all) string(R.string.select_none) else string(R.string.select_every))
                            }
                        }
                    }
                }
                items(members, key = { "o|${it.id}" }) { option ->
                    CheckRow(option.label, option.id in chosen) { on ->
                        chosen = if (on) chosen + option.id else chosen - option.id
                    }
                }
            }
        }
    }
}

/** Solda kapak; sağda ad, yazar, kısa özet ve not. */
@Composable
private fun ResultRow(repo: PluginRepository, pkg: String, item: NovelItem, withCover: Boolean, onClick: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Card(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable(onClick = onClick), border = cardBorder()) {
        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (withCover) ResultCover(repo, pkg, item.coverUrl, Modifier.width(80.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(item.title, style = MaterialTheme.typography.titleMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
                item.author?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                item.description?.let {
                    Text(it, style = MaterialTheme.typography.bodySmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
                item.note?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = muted) }
            }
        }
    }
}

@Composable
private fun ResultCover(repo: PluginRepository, pkg: String, url: String?, modifier: Modifier) {
    val file by produceState<File?>(null, pkg, url) { value = url?.let { repo.cover(pkg, it) } }
    Box(
        modifier.aspectRatio(2f / 3f).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
        file?.let {
            AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        }
    }
}

// ---------------------------------------------------------------- Kaynak: kitap ve bölümler

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovelScreen(
    repo: PluginRepository,
    offline: OfflineBooks,
    pkg: String,
    url: String,
    onOpenChapter: (Int) -> Unit,
    onBack: () -> Unit,
) {
    var loaded by remember { mutableStateOf<NovelDetails?>(null) }
    val offlineBooks by offline.books.collectAsStateWithLifecycle()
    val download = offlineBooks.values.firstOrNull { it.book.pkg == pkg && url in it.book.aliases }
    // İndirilen kitapta liste arka planda güncellenebilir.
    val novel = remember(loaded, download?.book) { loaded?.let { download?.book?.details() ?: it } }
    var error by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    var loading by remember { mutableStateOf(true) }
    var last by remember { mutableStateOf<Int?>(null) }
    var filter by rememberSaveable { mutableStateOf("") }
    // Resimli bölümler çevrimdışı indirilemez.
    var images by remember { mutableStateOf(false) }
    LaunchedEffect(pkg, url, refresh) {
        error = null
        loading = true
        try {
            val n = repo.novel(pkg, url, refresh = refresh > 0)
            last = repo.lastChapter(pkg, n.url)
            images = repo.imageChapters(pkg, url)
            loaded = n
        } catch (e: PluginException) {
            error = e.message
        } finally {
            loading = false
        }
    }
    val titles = remember(novel) { novel?.chapters.orEmpty().map { it.title } }
    val chapters = remember(titles, filter) { findChapters(titles, filter) }
    var showChapters by remember { mutableStateOf(false) }
    if (showChapters) {
        ChapterSheet(string(R.string.chapters), titles, last, onOpen = onOpenChapter, onDismiss = { showChapters = false })
    }

    AppScaffold(
        topBar = {
            TopAppBar(
                title = { FittingText(novel?.title ?: "") },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    if (loading && novel != null) {
                        CircularProgressIndicator(Modifier.padding(12.dp).size(20.dp), strokeWidth = 2.dp)
                    } else {
                        IconButton(enabled = !loading, onClick = { refresh++ }) {
                            Icon(Icons.Filled.Refresh, contentDescription = string(R.string.refresh))
                        }
                    }
                },
            )
        },
    ) { padding ->
        val n = novel
        when {
            n == null && error != null -> Centered(padding) { ErrorText(error!!) }
            n == null -> Centered(padding) { Waiting(string(R.string.novel_first_open)) }
            else -> LazyColumn(contentPadding = PaddingValues(vertical = 8.dp), modifier = Modifier.fillMaxSize().padding(padding)) {
                item {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(n.title, style = MaterialTheme.typography.headlineSmall)
                        n.author?.let { Text(it, style = MaterialTheme.typography.titleSmall) }
                        error?.let { ErrorText(it) }
                        last?.let { i ->
                            n.chapters.getOrNull(i)?.let { chapter ->
                                OutlinedButton(
                                    shape = MaterialTheme.shapes.small,
                                    onClick = { onOpenChapter(i) },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(string(R.string.continue_with, chapter.title), maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        if (n.chapters.isNotEmpty()) {
                            OutlinedButton(
                                shape = MaterialTheme.shapes.small,
                                onClick = { showChapters = true },
                                modifier = Modifier.fillMaxWidth(),
                            ) { Text(string(R.string.chapters_count, n.chapters.size)) }
                        }
                        n.description?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
                        if (!images) OfflinePanel(offline, pkg, url, n, download)
                        if (n.chapters.size > 30) {
                            OutlinedTextField(
                                value = filter,
                                onValueChange = { filter = it },
                                label = { Text(string(R.string.find_chapter)) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    HorizontalDivider()
                }
                items(chapters) { (index, title) ->
                    ChapterRow(title, index == last) { onOpenChapter(index) }
                }
            }
        }
    }
}

// ---------------------------------------------------------------- Bölüm okuma

/** Bölümü türüne göre resimli ya da metin okuyucusuyla açar. */
@Composable
fun ChapterScreen(
    container: AppContainer,
    pkg: String,
    novelUrl: String,
    index: Int,
    onNavigate: (Int) -> Unit,
    onBack: () -> Unit,
) {
    var images by remember { mutableStateOf<Boolean?>(null) } // null: henüz bilinmiyor
    LaunchedEffect(Unit) { images = container.plugins.imageChapters(pkg, novelUrl) }
    when (images) {
        null -> Centered(PaddingValues()) { CircularProgressIndicator() }
        true -> ImageChapterScreen(container, pkg, novelUrl, index, onText = { images = false }, onNavigate, onBack)
        false -> PluginChapterScreen(
            repo = container.plugins,
            settings = container.settings,
            words = container.words,
            translation = container.translation,
            readAloud = container.readAloud,
            readingTimer = container.readingTimer,
            pkg = pkg,
            novelUrl = novelUrl,
            index = index,
            onNavigate = onNavigate,
            onBack = onBack,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PluginChapterScreen(
    repo: PluginRepository,
    settings: SettingsRepository,
    words: WordService,
    translation: Translation,
    readAloud: ReadAloud,
    readingTimer: ReadingTimer,
    pkg: String,
    novelUrl: String,
    index: Int,
    onNavigate: (Int) -> Unit,
    onBack: () -> Unit,
) {
    var novel by remember { mutableStateOf<NovelDetails?>(null) }
    var content by remember { mutableStateOf<ChapterContent?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var wordContext by remember { mutableStateOf<WordContext?>(null) }
    val savedWords by remember(words) { words.observeSaved() }.collectAsStateWithLifecycle(initialValue = SavedWords.NONE)
    val listState = rememberLazyListState()
    val scroll = remember { ChapterScroll(listState, repo.positions) }
    var attempt by remember { mutableIntStateOf(0) }
    LaunchedEffect(pkg, novelUrl, index, attempt) {
        content = null
        error = null
        try {
            val n = repo.novel(pkg, novelUrl)
            novel = n
            val chapter = n.chapters.getOrNull(index) ?: throw PluginException(string(R.string.chapter_not_found))
            val text = repo.chapter(pkg, n.url, chapter)
            scroll.open(ChapterPositions.key(pkg, n, index))
            content = text
            repo.setLastChapter(pkg, n.url, index)
        } catch (e: PluginException) {
            error = e.message
        }
    }

    if (content != null) CountReadingTime(readingTimer)

    val style by settings.readingStyle.collectAsStateWithLifecycle(initialValue = ReadingStyle())
    val fontSize = style.fontSize
    val assets = LocalContext.current.assets
    val family = remember(assets, style.font) { style.font.family(assets, settings.userFonts) }
    val (bg, fg) = when (LocalPageTheme.current) {
        ThemeMode.NIGHT -> NightBackground to NightOnSurface
        ThemeMode.SEPIA -> SepiaBackground to SepiaOnSurface
        else -> LocalPageColors.current.background to LocalPageColors.current.onBackground
    }
    val count = novel?.chapters?.size ?: 0
    val scope = rememberCoroutineScope()
    val volumeKeys by settings.volumeKeys.collectAsStateWithLifecycle(initialValue = true)

    val speechKey = "plugin:$pkg:$novelUrl"
    // Sonraki bölüme okuma geçirdiyse bu ekran kapanırken okuma durmaz.
    val handOver = remember { booleanArrayOf(false) }
    ReadAloudLifecycle(readAloud, speechKey, keep = { handOver[0] })
    val speech = readAloud.stateFor(speechKey)
    val speechSpeed by settings.speechSpeed.collectAsStateWithLifecycle(initialValue = 1.0)
    val spoken = speech?.current?.takeIf { it.unit == index }?.sentence?.place as? ChapterPlace
    LaunchedEffect(speech?.current?.unit) {
        val unit = speech?.current?.unit ?: return@LaunchedEffect
        if (unit != index) {
            if (unit > index) scroll.leaveForNext(finished = true)
            handOver[0] = true
            onNavigate(unit)
        }
    }
    /** Kullanıcı bölüm değiştirince okuma durur; yoksa yeni ekran okunan bölüme geri dönerdi. */
    fun open(chapter: Int) {
        readAloud.stop(speechKey)
        if (chapter > index) scroll.leaveForNext()
        onNavigate(chapter)
    }
    // Metnin dizilişini değiştiren her şeyden sonra aynı metne dönülür.
    var width by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    LaunchedEffect(content, style, width, density.density, density.fontScale) {
        val c = content ?: return@LaunchedEffect
        if (width > 0) scroll.restore(c.paragraphs.size, spoken?.let { TextPlace(it.paragraph, it.range.first) })
    }
    LaunchedEffect(scroll) { scroll.track() }
    DisposableEffect(scroll) { onDispose { scroll.save() } }
    LaunchedEffect(spoken, scroll.ready) {
        val place = spoken ?: return@LaunchedEffect
        if (!scroll.ready) return@LaunchedEffect
        val height = listState.layoutInfo.viewportSize.height
        val item = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == place.paragraph }
        val y = item?.let { it.offset + it.size * place.part }
        if (y == null || y < 0f || y > height * 0.75f) {
            // Paragraf ekranda değilse boyu bilinmez; başına gidilir.
            val inside = item?.let { it.size * place.part } ?: 0f
            listState.animateScrollToItem(place.paragraph, (inside - height * 0.15f).toInt())
        }
    }

    VolumeKeyPaging(enabled = volumeKeys && speech?.playing != true) { forward ->
        val step = listState.layoutInfo.viewportSize.height * 0.9f
        scope.launch { listState.animateScrollBy(if (forward) step else -step) }
    }
    var showSettings by remember { mutableStateOf(false) }
    if (showSettings) {
        ReaderSettingsSheet(settings = settings, kind = ReaderKind.PLUGIN, onDismiss = { showSettings = false })
    }
    var showChapters by remember { mutableStateOf(false) }
    if (showChapters) {
        ChapterSheet(string(R.string.chapters), novel?.chapters.orEmpty().map { it.title }, index, onOpen = { if (it != index) open(it) }, onDismiss = { showChapters = false })
    }

    Scaffold(
        modifier = Modifier.keepScreenOnWhileReading(settings),
        topBar = {
            TopAppBar(
                title = { FittingText(content?.title ?: novel?.title ?: "") },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    IconButton(
                        enabled = content != null && speech == null,
                        onClick = {
                            val details = novel ?: return@IconButton
                            val first = listState.firstVisibleItemIndex
                            // Üstteki paragrafın çoğu geçilmişse sonrakinden başlanır.
                            val from = if (listState.firstVisibleItemScrollOffset > 0) first + 1 else first
                            readAloud.start(NovelSpeech(repo, pkg, details, speechKey), index) { sentences ->
                                sentences.indexOfFirst { (it.place as ChapterPlace).paragraph >= from }
                                    .let { if (it < 0) sentences.lastIndex else it }
                            }
                        },
                    ) {
                        Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = string(R.string.read_aloud_start))
                    }
                    IconButton(onClick = { showSettings = true }) {
                        Icon(Icons.Filled.FormatSize, contentDescription = string(R.string.look_settings))
                    }
                    IconButton(enabled = count > 0, onClick = { showChapters = true }) {
                        Icon(Icons.AutoMirrored.Filled.List, contentDescription = string(R.string.chapters))
                    }
                    IconButton(enabled = index > 0, onClick = { open(index - 1) }) {
                        Icon(Icons.AutoMirrored.Filled.NavigateBefore, contentDescription = string(R.string.previous_chapter))
                    }
                    IconButton(enabled = index + 1 < count, onClick = { open(index + 1) }) {
                        Icon(Icons.AutoMirrored.Filled.NavigateNext, contentDescription = string(R.string.next_chapter))
                    }
                },
            )
        },
        bottomBar = {
            if (speech != null) {
                Surface(tonalElevation = 3.dp) {
                    Box(Modifier.navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        ReadAloudControls(readAloud, speech, speechSpeed, onStart = {})
                    }
                }
            }
        },
    ) { padding ->
        val c = content
        Page(Modifier.padding(padding).background(bg)) {
            when {
                error != null -> Column(
                    Modifier.align(Alignment.Center).padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    ErrorText(error!!)
                    OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { attempt++ }) { Text(string(R.string.try_again)) }
                }
                c == null -> Box(Modifier.align(Alignment.Center).padding(32.dp)) {
                    Waiting(string(R.string.chapter_first_open), color = fg)
                }
                else -> LazyColumn(
                    state = listState,
                    contentPadding = PaddingValues(horizontal = if (style.margins) 20.dp else 6.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                        .onSizeChanged { width = it.width }
                        .graphicsLayer { alpha = if (scroll.ready) 1f else 0f },
                ) {
                    itemsIndexed(c.paragraphs) { i, paragraph ->
                        // Uzun basılan kelime, metin yerleşiminden bulunur ve sözlük paneli açılır.
                        var layout by remember { mutableStateOf<TextLayoutResult?>(null) }
                        val saved = remember(paragraph, savedWords) { savedWords.find(paragraph) }
                        val reading = spoken?.takeIf { it.paragraph == i && it.range.last < paragraph.length }?.range
                        Text(
                            buildAnnotatedString {
                                append(paragraph)
                                reading?.let {
                                    addStyle(SpanStyle(background = SpeechTint.copy(alpha = 0.45f)), it.first, it.last + 1)
                                }
                            },
                            color = fg,
                            fontSize = (18 * fontSize).sp,
                            lineHeight = (18 * fontSize * style.lineHeight).sp,
                            fontFamily = family,
                            fontWeight = FontWeight((400 * style.fontWeight).toInt().coerceIn(100, 900)),
                            textAlign = when (style.align) {
                                TextAlignment.ORIGINAL, TextAlignment.LEFT -> TextAlign.Start
                                TextAlignment.JUSTIFY -> TextAlign.Justify
                                TextAlignment.CENTER -> TextAlign.Center
                                TextAlignment.RIGHT -> TextAlign.End
                            },
                            style = LocalTextStyle.current.copy(hyphens = if (style.hyphens) Hyphens.Auto else Hyphens.None),
                            onTextLayout = {
                                layout = it
                                scroll.onLayout(i, it)
                            },
                            modifier = Modifier.drawBehind {
                                layout?.let { l -> saved.forEach { savedWordLine(l, it) } }
                            }.pointerInputLongPress(paragraph) { pos ->
                                val l = layout ?: return@pointerInputLongPress
                                val range: TextRange = l.getWordBoundary(l.getOffsetForPosition(pos))
                                val word = TextTools.cleanWord(paragraph.substring(range.start, range.end))
                                if (word.isNotEmpty()) {
                                    wordContext = WordContext(
                                        word = word,
                                        sentence = TextTools.sentenceAt(paragraph, range.start, range.length),
                                        location = c.title,
                                    )
                                }
                            },
                        )
                    }
                    item {
                        FlowRow(Modifier.fillMaxWidth().padding(top = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                            OutlinedButton(shape = MaterialTheme.shapes.small, enabled = index > 0, onClick = { open(index - 1) }) { Text(string(R.string.previous)) }
                            OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { showChapters = true }) { Text(string(R.string.chapters)) }
                            OutlinedButton(shape = MaterialTheme.shapes.small, enabled = index + 1 < count, onClick = { open(index + 1) }) { Text(string(R.string.next)) }
                        }
                    }
                }
            }
        }
    }

    wordContext?.let { ctx ->
        WordSheet(context = ctx, words = words, translation = translation, bookId = null, bookTitle = novel?.title ?: "", onDismiss = { wordContext = null })
    }
}

/** Uzun basma; [key] değişince (başka paragraf) yeniden kurulur. */
private fun Modifier.pointerInputLongPress(key: Any, onLongPress: (Offset) -> Unit): Modifier =
    this.then(Modifier.pointerInput(key) { detectTapGestures(onLongPress = onLongPress) })

// ---------------------------------------------------------------- Ortak parçalar

@Composable
private fun Centered(padding: PaddingValues, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize().padding(padding).padding(32.dp), contentAlignment = Alignment.Center) { content() }
}

@Composable
private fun Page(modifier: Modifier, content: @Composable BoxScope.() -> Unit) = OnPage {
    Box(modifier.fillMaxSize(), content = content)
}

/** Bekleme göstergesi; iş birkaç saniyeyi geçerse nedenini de yazar. */
@Composable
private fun Waiting(hint: String, color: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    var slow by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        delay(3000)
        slow = true
    }
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        CircularProgressIndicator()
        if (slow) Text(hint, color = color, textAlign = TextAlign.Center)
    }
}

@Composable
private fun ErrorText(message: String) {
    Text(message, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
}
