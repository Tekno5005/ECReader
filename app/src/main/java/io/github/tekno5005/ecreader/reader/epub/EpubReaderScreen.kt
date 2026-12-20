/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader.epub

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.widget.Toast
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.fragment.compose.AndroidFragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.reader.ReaderSettingsSheet
import io.github.tekno5005.ecreader.reader.SystemBarsVisibility
import io.github.tekno5005.ecreader.reader.WordSheet
import io.github.tekno5005.ecreader.dictionary.TextTools
import io.github.tekno5005.ecreader.reader.readerBackground
import io.github.tekno5005.ecreader.settings.ReadingFont
import io.github.tekno5005.ecreader.settings.SettingsRepository
import io.github.tekno5005.ecreader.settings.ThemeMode
import io.github.tekno5005.ecreader.ui.theme.LocalPageTheme
import io.github.tekno5005.ecreader.ui.theme.LocalUiTheme
import io.github.tekno5005.ecreader.vocabulary.WordContext
import io.github.tekno5005.ecreader.vocabulary.WordService
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import org.readium.r2.navigator.epub.EpubDefaults
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.epub.css.FontStyle
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.navigator.preferences.Theme
import org.readium.r2.navigator.util.DirectionalNavigationAdapter
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.util.AbsoluteUrl
import kotlin.math.roundToInt

@Composable
fun EpubReaderScreen(
    vm: EpubReaderViewModel,
    bookId: Long,
    settings: SettingsRepository,
    words: WordService,
    onBack: () -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize().background(readerBackground(LocalUiTheme.current))) {
        when (val s = state) {
            EpubUiState.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            is EpubUiState.Error -> Column(
                Modifier.align(Alignment.Center).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(s.message, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onBackground)
                TextButton(onClick = onBack) { Text("Kütüphaneye dön") }
            }
            is EpubUiState.Ready -> EpubContent(s, vm, bookId, settings, words, onBack)
        }
    }
}

@OptIn(ExperimentalReadiumApi::class)
private fun epubPreferences(pageTheme: ThemeMode, fontSize: Double, font: ReadingFont) = EpubPreferences(
    theme = when (pageTheme) {
        ThemeMode.NIGHT -> Theme.DARK
        ThemeMode.SEPIA -> Theme.SEPIA
        else -> Theme.LIGHT
    },
    fontSize = fontSize,
    fontFamily = if (font == ReadingFont.LITERATA) LiterataFamily else null,
)

/** assets/fonts içindeki Literata (SIL OFL 1.1). */
private val LiterataFamily = FontFamily("Literata")

@OptIn(ExperimentalReadiumApi::class, FlowPreview::class, ExperimentalMaterial3Api::class)
@Composable
private fun EpubContent(
    ready: EpubUiState.Ready,
    vm: EpubReaderViewModel,
    bookId: Long,
    settings: SettingsRepository,
    words: WordService,
    onBack: () -> Unit,
) {
    val activity = LocalActivity.current as FragmentActivity
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pageTheme = LocalPageTheme.current
    val themeMode by settings.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
    val fontSize by settings.epubFontSize.collectAsStateWithLifecycle(initialValue = 1.0)
    val readingFont by settings.readingFont.collectAsStateWithLifecycle(initialValue = ReadingFont.LITERATA)

    var navigator by remember { mutableStateOf<EpubNavigatorFragment?>(null) }
    var locator by remember { mutableStateOf(ready.initialLocator) }
    var chromeVisible by rememberSaveable { mutableStateOf(false) }
    var showToc by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var wordContext by remember { mutableStateOf<WordContext?>(null) }
    // Uzun basınca çıkan seçim menüsünden gelen istekler.
    val selectionRequests = remember { MutableSharedFlow<SelectionRequest>(extraBufferCapacity = 4) }

    SystemBarsVisibility(chromeVisible)

    // Fabrika, AndroidFragment fragment'ı oluşturmadan (ilk kompozisyondan sonra) kurulmalı.
    remember(ready.publication) {
        activity.supportFragmentManager.fragmentFactory =
            EpubNavigatorFactory(
                publication = ready.publication,
                configuration = EpubNavigatorFactory.Configuration(
                    defaults = EpubDefaults(pageMargins = 1.4),
                ),
            ).createFragmentFactory(
                initialLocator = ready.initialLocator,
                initialPreferences = epubPreferences(pageTheme, fontSize, readingFont),
                configuration = EpubNavigatorFragment.Configuration {
                    servedAssets = servedAssets + "fonts/.*"
                    selectionActionModeCallback = WordSelectionCallback { selectionRequests.tryEmit(it) }
                    addFontFamilyDeclaration(LiterataFamily) {
                        addFontFace {
                            addSource("fonts/Literata-Variable.ttf")
                            setFontStyle(FontStyle.NORMAL)
                            setFontWeight(200..900)
                        }
                        addFontFace {
                            addSource("fonts/Literata-Italic-Variable.ttf")
                            setFontStyle(FontStyle.ITALIC)
                            setFontWeight(200..900)
                        }
                    }
                },
                listener = object : EpubNavigatorFragment.Listener {
                    override fun onExternalLinkActivated(url: AbsoluteUrl) {
                        try {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url.toString())))
                        } catch (e: ActivityNotFoundException) {
                            // Bağlantıyı açacak uygulama yok.
                        }
                    }
                },
            )
        Unit
    }

    AndroidFragment(
        clazz = EpubNavigatorFragment::class.java,
        modifier = Modifier.fillMaxSize(),
        onUpdate = { navigator = it },
    )

    // Kenarlara dokunma sayfa çevirir, ortaya dokunma menüyü açar/kapatır.
    DisposableEffect(navigator) {
        val nav = navigator ?: return@DisposableEffect onDispose { }
        val edges = DirectionalNavigationAdapter(nav)
        val toggle = object : InputListener {
            override fun onTap(event: TapEvent): Boolean {
                chromeVisible = !chromeVisible
                return true
            }
        }
        nav.addInputListener(edges)
        nav.addInputListener(toggle)
        onDispose {
            nav.removeInputListener(edges)
            nav.removeInputListener(toggle)
        }
    }

    LaunchedEffect(navigator) {
        val nav = navigator ?: return@LaunchedEffect
        launch { nav.currentLocator.collect { locator = it } }
        nav.currentLocator.debounce(600).collect { vm.savePosition(it) }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        navigator?.currentLocator?.value?.let(vm::savePosition)
    }

    LaunchedEffect(navigator, pageTheme, fontSize, readingFont) {
        navigator?.submitPreferences(epubPreferences(pageTheme, fontSize, readingFont))
    }

    // Seçili metni oku, sonra seçimi kapat (önce kapatılırsa seçim kaybolur).
    LaunchedEffect(navigator) {
        val nav = navigator ?: return@LaunchedEffect
        selectionRequests.collect { request ->
            val selection = nav.currentSelection()
            request.mode.finish()
            nav.clearSelection()
            val text = selection?.locator?.text ?: return@collect
            val highlight = text.highlight.orEmpty()
            val word = TextTools.cleanWord(highlight)
            if (word.isEmpty()) return@collect
            val ctx = WordContext(
                word = word,
                sentence = TextTools.sentenceAround(text.before.orEmpty(), highlight, text.after.orEmpty()),
                location = selection?.locator?.title ?: locator?.title,
            )
            when (request.action) {
                WordAction.TRANSLATE -> wordContext = ctx
                WordAction.ADD -> {
                    val added = words.add(ctx, bookId, ready.title)
                    val msg = if (added) "\u201c$word\u201d sözlüğe eklendi" else "\u201c$word\u201d zaten sözlükte"
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    EpubChrome(
        visible = chromeVisible,
        title = ready.title,
        locator = locator,
        onBack = onBack,
        onToc = { showToc = true },
        onSettings = { showSettings = true },
    )

    if (showToc) {
        TocSheet(
            toc = ready.publication.tableOfContents,
            currentHref = locator?.href?.toString(),
            onSelect = { link ->
                showToc = false
                ready.publication.locatorFromLink(link)?.let { target -> navigator?.go(target) }
            },
            onDismiss = { showToc = false },
        )
    }
    if (showSettings) {
        ReaderSettingsSheet(
            themeMode = themeMode,
            onThemeChange = { scope.launch { settings.setThemeMode(it) } },
            fontSize = fontSize,
            onFontSizeChange = { scope.launch { settings.setEpubFontSize(it) } },
            onDismiss = { showSettings = false },
            readingFont = readingFont,
            onReadingFontChange = { scope.launch { settings.setReadingFont(it) } },
        )
    }
    wordContext?.let { ctx ->
        WordSheet(
            context = ctx,
            words = words,
            bookId = bookId,
            bookTitle = ready.title,
            onDismiss = { wordContext = null },
        )
    }
}

private enum class WordAction { TRANSLATE, ADD }

private class SelectionRequest(val action: WordAction, val mode: ActionMode)

/**
 * Metin seçilince çıkan menü. Seçim, isteği işleyen taraf okuduktan sonra kapatılır;
 * burada [ActionMode.finish] çağrılmaz.
 */
private class WordSelectionCallback(private val onRequest: (SelectionRequest) -> Unit) : ActionMode.Callback {
    override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
        menu.add(Menu.NONE, ID_TRANSLATE, 0, "Çevir")
        menu.add(Menu.NONE, ID_ADD, 1, "Sözlüğe ekle")
        return true
    }

    override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean = false

    override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
        val action = when (item.itemId) {
            ID_TRANSLATE -> WordAction.TRANSLATE
            ID_ADD -> WordAction.ADD
            else -> return false
        }
        onRequest(SelectionRequest(action, mode))
        return true
    }

    override fun onDestroyActionMode(mode: ActionMode) = Unit

    private companion object {
        const val ID_TRANSLATE = 1
        const val ID_ADD = 2
    }
}

@Composable
private fun EpubChrome(
    visible: Boolean,
    title: String,
    locator: Locator?,
    onBack: () -> Unit,
    onToc: () -> Unit,
    onSettings: () -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        AnimatedVisibility(
            visible = visible,
            enter = fadeIn() + slideInVertically { -it },
            exit = fadeOut() + slideOutVertically { -it },
            modifier = Modifier.align(Alignment.TopCenter),
        ) {
            Surface(tonalElevation = 3.dp, shadowElevation = 3.dp) {
                Row(
                    Modifier.fillMaxWidth().statusBarsPadding().padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri")
                    }
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(onClick = onToc) {
                        Icon(Icons.AutoMirrored.Filled.List, contentDescription = "İçindekiler")
                    }
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Filled.FormatSize, contentDescription = "Görünüm ayarları")
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = visible,
            enter = fadeIn() + slideInVertically { it },
            exit = fadeOut() + slideOutVertically { it },
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            Surface(tonalElevation = 3.dp, shadowElevation = 3.dp) {
                Column(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 12.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    locator?.title?.takeIf { it.isNotBlank() }?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    val percent = ((locator?.locations?.totalProgression ?: 0.0) * 100).roundToInt()
                    Text("%$percent", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

private data class TocEntry(val link: Link, val depth: Int)

private fun flatten(links: List<Link>, depth: Int = 0, out: MutableList<TocEntry> = mutableListOf()): List<TocEntry> {
    for (link in links) {
        out += TocEntry(link, depth)
        flatten(link.children, depth + 1, out)
    }
    return out
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TocSheet(
    toc: List<Link>,
    currentHref: String?,
    onSelect: (Link) -> Unit,
    onDismiss: () -> Unit,
) {
    val entries = remember(toc) { flatten(toc) }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Text(
            "İçindekiler",
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.padding(horizontal = 24.dp, vertical = 8.dp),
        )
        if (entries.isEmpty()) {
            Text(
                "Bu kitapta içindekiler tablosu yok.",
                modifier = Modifier.padding(24.dp),
            )
        } else {
            LazyColumn(Modifier.navigationBarsPadding()) {
                items(entries) { entry ->
                    // Bölüm adresinden # sonrası atılarak karşılaştırılır.
                    val isCurrent = currentHref != null &&
                        entry.link.href.toString().substringBefore('#') == currentHref.substringBefore('#')
                    Text(
                        entry.link.title?.takeIf { it.isNotBlank() } ?: entry.link.href.toString(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (isCurrent) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelect(entry.link) }
                            .padding(start = (24 + entry.depth * 16).dp, end = 24.dp, top = 12.dp, bottom = 12.dp),
                    )
                }
            }
        }
    }
}
