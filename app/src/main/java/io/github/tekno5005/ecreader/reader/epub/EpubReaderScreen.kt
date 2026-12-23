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
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CollectionsBookmark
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.FragmentActivity
import androidx.fragment.compose.AndroidFragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.data.AnnotationEntity
import io.github.tekno5005.ecreader.data.AnnotationKind
import io.github.tekno5005.ecreader.data.AnnotationRepository
import io.github.tekno5005.ecreader.dictionary.TextTools
import io.github.tekno5005.ecreader.reader.AnnotationsSheet
import io.github.tekno5005.ecreader.reader.NoteDialog
import io.github.tekno5005.ecreader.reader.ReaderKind
import io.github.tekno5005.ecreader.reader.ReaderSettingsSheet
import io.github.tekno5005.ecreader.reader.SelectionBar
import io.github.tekno5005.ecreader.reader.SystemBarsVisibility
import io.github.tekno5005.ecreader.reader.VolumeKeyPaging
import io.github.tekno5005.ecreader.reader.WordSheet
import io.github.tekno5005.ecreader.reader.readerBackground
import io.github.tekno5005.ecreader.settings.PageTurn
import io.github.tekno5005.ecreader.settings.ReadingFont
import io.github.tekno5005.ecreader.settings.ReadingStyle
import io.github.tekno5005.ecreader.settings.SettingsRepository
import io.github.tekno5005.ecreader.settings.TextAlignment
import io.github.tekno5005.ecreader.settings.ThemeMode
import io.github.tekno5005.ecreader.ui.theme.LocalPageTheme
import io.github.tekno5005.ecreader.speech.ReadAloud
import io.github.tekno5005.ecreader.speech.ReadAloudControls
import io.github.tekno5005.ecreader.speech.ReadAloudLifecycle
import io.github.tekno5005.ecreader.speech.SpeechTint
import io.github.tekno5005.ecreader.speech.stateFor
import io.github.tekno5005.ecreader.ui.theme.LocalUiTheme
import io.github.tekno5005.ecreader.vocabulary.WordContext
import io.github.tekno5005.ecreader.vocabulary.WordService
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import org.json.JSONObject
import org.readium.r2.navigator.Decoration
import org.readium.r2.navigator.epub.EpubDefaults
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.epub.css.FontStyle
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.navigator.preferences.ColumnCount
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.navigator.preferences.TextAlign as ReadiumTextAlign
import org.readium.r2.navigator.preferences.Theme
import org.readium.r2.navigator.util.DirectionalNavigationAdapter
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.services.positionsByReadingOrder
import org.readium.r2.shared.util.AbsoluteUrl
import kotlin.math.abs

@Composable
fun EpubReaderScreen(
    vm: EpubReaderViewModel,
    bookId: Long,
    settings: SettingsRepository,
    words: WordService,
    annotations: AnnotationRepository,
    readAloud: ReadAloud,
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
            is EpubUiState.Ready -> EpubContent(s, vm, bookId, settings, words, annotations, readAloud, onBack)
        }
    }
}

/**
 * Uygulama ayarlarını Readium tercihlerine çevirir. Satır aralığı, hizalama, tireleme ve
 * kalınlık yalnızca yayıncı stilleri kapalıyken uygulanır; satır aralığı her zaman bir sayı
 * olduğundan yayıncı stilleri hep kapalıdır. null kalan ayarda kitabınki geçerlidir.
 */
@OptIn(ExperimentalReadiumApi::class)
private fun epubPreferences(pageTheme: ThemeMode, style: ReadingStyle, turn: PageTurn, twoPages: Boolean): EpubPreferences =
    EpubPreferences(
        theme = when (pageTheme) {
            ThemeMode.NIGHT -> Theme.DARK
            ThemeMode.SEPIA -> Theme.SEPIA
            else -> Theme.LIGHT
        },
        fontSize = style.fontSize,
        fontFamily = style.font.css?.let(::FontFamily),
        fontWeight = style.fontWeight.takeIf { abs(it - 1.0) > 0.01 },
        lineHeight = style.lineHeight,
        textAlign = when (style.align) {
            TextAlignment.ORIGINAL -> null
            TextAlignment.JUSTIFY -> ReadiumTextAlign.JUSTIFY
            TextAlignment.LEFT -> ReadiumTextAlign.LEFT
            TextAlignment.CENTER -> ReadiumTextAlign.CENTER
            TextAlignment.RIGHT -> ReadiumTextAlign.RIGHT
        },
        hyphens = style.hyphens,
        publisherStyles = false,
        pageMargins = if (style.margins) 1.4 else 0.4,
        scroll = turn == PageTurn.VERTICAL,
        // AUTO: geniş ekranda (yatay telefon, açık katlanabilir) iki sütun.
        columnCount = if (twoPages) ColumnCount.AUTO else ColumnCount.ONE,
    )

@OptIn(ExperimentalReadiumApi::class, FlowPreview::class, ExperimentalMaterial3Api::class)
@Composable
private fun EpubContent(
    ready: EpubUiState.Ready,
    vm: EpubReaderViewModel,
    bookId: Long,
    settings: SettingsRepository,
    words: WordService,
    annotations: AnnotationRepository,
    readAloud: ReadAloud,
    onBack: () -> Unit,
) {
    val activity = LocalActivity.current as FragmentActivity
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pageTheme = LocalPageTheme.current
    // Ayarlar okunmadan kitap açılmaz; yoksa varsayılanlarla açılıp hemen yeniden sayfalanır.
    val style = settings.readingStyle.collectAsStateWithLifecycle(initialValue = null).value ?: return
    val pageTurn = settings.epubPageTurn.collectAsStateWithLifecycle(initialValue = null).value ?: return
    val twoPages = settings.twoPagesLandscape.collectAsStateWithLifecycle(initialValue = null).value ?: return
    val speechSpeed by settings.speechSpeed.collectAsStateWithLifecycle(initialValue = 1.0)
    val volumeKeys by settings.volumeKeys.collectAsStateWithLifecycle(initialValue = true)
    val marks by remember(bookId) { annotations.observe(bookId) }.collectAsStateWithLifecycle(initialValue = emptyList())

    val continuous = pageTurn == PageTurn.CONTINUOUS
    // Aynı anda yalnızca biri vardır: devamlı modda flow, diğerlerinde Readium'un navigator'ı.
    var navigator by remember { mutableStateOf<EpubNavigatorFragment?>(null) }
    var flow by remember { mutableStateOf<ContinuousReader?>(null) }
    fun goTo(target: Locator) {
        flow?.go(target) ?: navigator?.go(target)
    }
    fun clearSelection() {
        flow?.clearSelection() ?: navigator?.clearSelection()
    }
    var locator by remember { mutableStateOf(ready.initialLocator) }
    var chromeVisible by rememberSaveable { mutableStateOf(false) }
    var showToc by remember { mutableStateOf(false) }
    var showSettings by remember { mutableStateOf(false) }
    var showMarks by remember { mutableStateOf(false) }
    var wordContext by remember { mutableStateOf<WordContext?>(null) }
    // Yeni not (seçilen metin + konum) ya da düzenlenen not.
    var newNote by remember { mutableStateOf<Pair<String?, Locator>?>(null) }
    var editNote by remember { mutableStateOf<AnnotationEntity?>(null) }
    // Uzun basınca çıkan seçim menüsünden gelen istekler.
    val selectionRequests = remember { MutableSharedFlow<SelectionRequest>(extraBufferCapacity = 4) }

    SystemBarsVisibility(chromeVisible)

    val speechSource = remember(ready.publication) {
        EpubSpeech(ready.publication, "epub:$bookId", ready.title, vm::savePosition)
    }
    ReadAloudLifecycle(readAloud, speechSource.key)
    val speech = readAloud.stateFor(speechSource.key)
    val spoken = speech?.current?.sentence?.place as? EpubPlace

    /** Ekranda görünen ilk cümleden okur. */
    fun readFromHere() {
        scope.launch {
            val at = locator
            val shown = flow?.visibleText() ?: navigator?.visibleText(speechSource.unitOf(navigator?.currentLocator?.value))
            readAloud.start(speechSource, shown?.unit ?: speechSource.unitOf(at)) { sentences ->
                speechSource.pick(
                    sentences, shown?.before.orEmpty(), shown?.after.orEmpty(), containing = false,
                    progression = at?.locations?.progression ?: 0.0,
                )
            }
        }
    }

    val openExternal: (String) -> Unit = { url ->
        try {
            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
        } catch (e: ActivityNotFoundException) {
            // Bağlantıyı açacak uygulama yok.
        }
    }

    if (continuous) {
        ContinuousContent(
            ready = ready,
            initial = locator,
            style = style,
            pageTheme = pageTheme,
            onSelection = { selectionRequests.tryEmit(it) },
            onReady = { vm.timing.finish("ilk sayfanın çizimi") },
            onTap = { chromeVisible = !chromeVisible },
            onExternalLink = openExternal,
            onView = { flow = it },
        )
    } else {
        // Fabrika, AndroidFragment fragment'ı oluşturmadan (ilk kompozisyondan sonra) kurulmalı.
        remember(ready.publication) {
            activity.supportFragmentManager.fragmentFactory =
                EpubNavigatorFactory(
                    publication = ready.publication,
                    configuration = EpubNavigatorFactory.Configuration(
                        defaults = EpubDefaults(pageMargins = 1.4),
                    ),
                ).createFragmentFactory(
                    initialLocator = locator,
                    initialPreferences = epubPreferences(pageTheme, style, pageTurn, twoPages),
                    configuration = EpubNavigatorFragment.Configuration {
                        servedAssets = servedAssets + "fonts/.*"
                        selectionActionModeCallback = WordSelectionCallback { selectionRequests.tryEmit(it) }
                        // Uygulamayla gelen yazı tipleri (SIL OFL 1.1).
                        ReadingFont.entries.filter { it.regular != null }.forEach { font ->
                            addFontFamilyDeclaration(FontFamily(font.css!!)) {
                                addFontFace {
                                    addSource(font.regular!!)
                                    setFontStyle(FontStyle.NORMAL)
                                    setFontWeight(200..900)
                                }
                                font.italic?.let { italic ->
                                    addFontFace {
                                        addSource(italic)
                                        setFontStyle(FontStyle.ITALIC)
                                        setFontWeight(200..900)
                                    }
                                }
                            }
                        }
                    },
                    paginationListener = object : EpubNavigatorFragment.PaginationListener {
                        override fun onPageLoaded() = vm.timing.finish("ilk sayfanın çizimi")
                    },
                    listener = object : EpubNavigatorFragment.Listener {
                        override fun onExternalLinkActivated(url: AbsoluteUrl) = openExternal(url.toString())
                    },
                )
            Unit
        }

        AndroidFragment(
            clazz = EpubNavigatorFragment::class.java,
            modifier = Modifier.fillMaxSize(),
            onUpdate = {
                if (navigator == null) vm.timing.mark("okuyucu kurulumu")
                navigator = it
            },
        )
        DisposableEffect(Unit) { onDispose { navigator = null } }
    }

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

    VolumeKeyPaging(enabled = volumeKeys && speech?.playing != true && (navigator != null || flow != null)) { forward ->
        flow?.page(forward) ?: navigator?.let { if (forward) it.goForward(animated = true) else it.goBackward(animated = true) }
    }

    LaunchedEffect(navigator, flow) {
        val current: Flow<Locator> = flow?.currentLocator?.filterNotNull()
            ?: navigator?.currentLocator ?: return@LaunchedEffect
        launch { current.collect { locator = it } }
        current.debounce(600).collect { vm.savePosition(it) }
    }
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        (flow?.currentLocator ?: navigator?.currentLocator)?.value?.let(vm::savePosition)
    }

    LaunchedEffect(navigator, pageTheme, style, pageTurn, twoPages) {
        navigator?.submitPreferences(epubPreferences(pageTheme, style, pageTurn, twoPages))
    }
    LaunchedEffect(flow, pageTheme, style) { flow?.setLook(style, pageTheme) }

    // Notlar metinde vurgulanır.
    LaunchedEffect(flow, marks) {
        flow?.setNotes(marks.filter { it.kind == AnnotationKind.NOTE }.mapNotNull { parseLocator(it.locator) })
    }
    LaunchedEffect(navigator, marks) {
        val nav = navigator ?: return@LaunchedEffect
        val decorations = marks.filter { it.kind == AnnotationKind.NOTE }.mapNotNull { a ->
            parseLocator(a.locator)?.let { Decoration(id = a.uid, locator = it, style = Decoration.Style.Highlight(tint = NOTE_TINT)) }
        }
        nav.applyDecorations(decorations, "notes")
    }

    // Sesli okunan cümle vurgulanır ve görünür tutulur.
    LaunchedEffect(flow, spoken) { flow?.setSpeech(spoken?.locator) }
    LaunchedEffect(navigator, spoken) {
        val nav = navigator ?: return@LaunchedEffect
        val decorations = listOfNotNull(
            spoken?.let {
                Decoration(id = "speech", locator = it.locator, style = Decoration.Style.Highlight(tint = SpeechTint.toArgb()))
            },
        )
        nav.applyDecorations(decorations, "speech")
        spoken?.let { nav.follow(it, scroll = pageTurn == PageTurn.VERTICAL) }
    }

    // Seçili metni oku, sonra seçimi kapat (önce kapatılırsa seçim kaybolur).
    LaunchedEffect(navigator, flow) {
        if (navigator == null && flow == null) return@LaunchedEffect
        selectionRequests.collect { request ->
            val selected = flow?.currentSelection() ?: navigator?.currentSelection()?.locator
            request.mode.finish()
            clearSelection()
            val text = selected?.text ?: return@collect
            val highlight = text.highlight.orEmpty()
            if (request.action == WordAction.NOTE) {
                newNote = highlight.trim().take(600) to selected
                return@collect
            }
            if (request.action == WordAction.LISTEN) {
                readAloud.start(speechSource, speechSource.unitOf(selected)) { sentences ->
                    speechSource.pick(
                        sentences, text.before.orEmpty(), highlight + text.after.orEmpty(), containing = true,
                        progression = selected.locations.progression ?: 0.0,
                    )
                }
                return@collect
            }
            val word = TextTools.cleanWord(highlight)
            if (word.isEmpty()) return@collect
            val ctx = WordContext(
                word = word,
                sentence = TextTools.sentenceAround(text.before.orEmpty(), highlight, text.after.orEmpty()),
                location = selected.title ?: locator?.title,
            )
            when (request.action) {
                WordAction.TRANSLATE -> wordContext = ctx
                WordAction.ADD -> {
                    val added = words.add(ctx, bookId, ready.title)
                    val msg = if (added) "\u201c$word\u201d sözlüğe eklendi" else "\u201c$word\u201d zaten sözlükte"
                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                }
                WordAction.NOTE, WordAction.LISTEN -> Unit
            }
        }
    }

    val currentProgress = locator?.locations?.totalProgression ?: 0.0
    val bookmarksHere = marks.filter { it.kind == AnnotationKind.BOOKMARK && abs(it.progress - currentProgress) < BOOKMARK_TOLERANCE }

    EpubChrome(
        visible = chromeVisible,
        title = ready.title,
        locator = locator,
        pages = ready.pages,
        bookmarked = bookmarksHere.isNotEmpty(),
        onBack = onBack,
        onToc = { showToc = true },
        onSettings = { showSettings = true },
        onMarks = { showMarks = true },
        onToggleBookmark = {
            val loc = locator ?: return@EpubChrome
            scope.launch {
                if (bookmarksHere.isNotEmpty()) {
                    bookmarksHere.forEach { annotations.delete(it) }
                } else {
                    annotations.add(
                        bookId, AnnotationKind.BOOKMARK, loc.toJSON().toString(), currentProgress.toFloat(),
                        label = loc.title ?: "Sayfa ${ready.pages.page(loc)}",
                    )
                }
            }
        },
        onAddNote = { locator?.let { newNote = null to it } },
        speechControls = { ReadAloudControls(readAloud, speech, speechSpeed, onStart = ::readFromHere) },
    )
    SelectionBar(onBack = ::clearSelection)

    if (showToc) {
        TocSheet(
            toc = ready.toc,
            currentHref = locator?.href?.toString(),
            onSelect = { link ->
                showToc = false
                ready.publication.locatorFromLink(link)?.let(::goTo)
            },
            onDismiss = { showToc = false },
        )
    }
    if (showSettings) {
        ReaderSettingsSheet(settings = settings, kind = ReaderKind.EPUB, onDismiss = { showSettings = false })
    }
    if (showMarks) {
        AnnotationsSheet(
            items = marks,
            pageCount = ready.pages.count,
            onOpen = { a ->
                showMarks = false
                parseLocator(a.locator)?.let(::goTo)
            },
            onDelete = { a -> scope.launch { annotations.delete(a) } },
            onEditNote = { a -> editNote = a },
            onDismiss = { showMarks = false },
        )
    }
    newNote?.let { (quote, loc) ->
        NoteDialog(
            quote = quote,
            initial = "",
            onSave = { note ->
                scope.launch {
                    val p = loc.locations.totalProgression ?: currentProgress
                    annotations.add(
                        bookId, AnnotationKind.NOTE, loc.toJSON().toString(), p.toFloat(),
                        label = loc.title ?: locator?.title, quote = quote, note = note,
                    )
                }
                newNote = null
            },
            onDismiss = { newNote = null },
        )
    }
    editNote?.let { a ->
        NoteDialog(
            quote = a.quote,
            initial = a.note.orEmpty(),
            onSave = { note ->
                scope.launch { annotations.editNote(a, note) }
                editNote = null
            },
            onDismiss = { editNote = null },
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

/** "Dikey (devamlı)" görünümü. WebView süreci kapanırsa kalınan yerden yeniden kurulur. */
@Composable
private fun ContinuousContent(
    ready: EpubUiState.Ready,
    initial: Locator?,
    style: ReadingStyle,
    pageTheme: ThemeMode,
    onSelection: (SelectionRequest) -> Unit,
    onReady: () -> Unit,
    onTap: () -> Unit,
    onExternalLink: (String) -> Unit,
    onView: (ContinuousReader?) -> Unit,
) {
    // Konumlar kitap açılırken hazırlandı; bu çağrı bellekten döner.
    val positions by produceState<List<List<Locator>>?>(null, ready.publication) {
        value = ready.publication.positionsByReadingOrder()
    }
    val loaded = positions ?: return
    var restarts by remember { mutableIntStateOf(0) }
    val start by rememberUpdatedState(initial)
    val tap by rememberUpdatedState(onTap)
    val external by rememberUpdatedState(onExternalLink)
    key(restarts) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                ContinuousReader(
                    context = context,
                    publication = ready.publication,
                    positions = loaded,
                    initial = start,
                    style = style,
                    pageTheme = pageTheme,
                    selectionCallback = WordSelectionCallback(onSelection),
                    events = object : ContinuousReader.Events {
                        override fun onReady() = onReady()
                        override fun onTap() = tap()
                        override fun onExternalLink(url: String) = external(url)
                        override fun onCrash() {
                            restarts++
                        }
                    },
                ).also(onView)
            },
            onRelease = {
                it.destroy()
            },
        )
    }
    DisposableEffect(Unit) { onDispose { onView(null) } }
}

private const val NOTE_TINT = 0xFFFFD54F.toInt()

/** Aynı yer sayılan ilerleme farkı (~bir sayfanın küçük bir kısmı). */
private const val BOOKMARK_TOLERANCE = 0.002

private fun parseLocator(json: String): Locator? =
    runCatching { Locator.fromJSON(JSONObject(json)) }.getOrNull()

private enum class WordAction { TRANSLATE, ADD, NOTE, LISTEN }

private class SelectionRequest(val action: WordAction, val mode: ActionMode)

/**
 * Metin seçilince çıkan menü. Seçim, isteği işleyen taraf okuduktan sonra kapatılır;
 * burada [ActionMode.finish] çağrılmaz.
 */
private class WordSelectionCallback(private val onRequest: (SelectionRequest) -> Unit) : ActionMode.Callback {
    override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean {
        menu.add(Menu.NONE, ID_TRANSLATE, 0, "Çevir")
        menu.add(Menu.NONE, ID_ADD, 1, "Sözlüğe ekle")
        menu.add(Menu.NONE, ID_NOTE, 2, "Not al")
        menu.add(Menu.NONE, ID_LISTEN, 3, "Dinle")
        return true
    }

    override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean = false

    override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean {
        val action = when (item.itemId) {
            ID_TRANSLATE -> WordAction.TRANSLATE
            ID_ADD -> WordAction.ADD
            ID_NOTE -> WordAction.NOTE
            ID_LISTEN -> WordAction.LISTEN
            else -> return false
        }
        onRequest(SelectionRequest(action, mode))
        return true
    }

    override fun onDestroyActionMode(mode: ActionMode) = Unit

    private companion object {
        const val ID_TRANSLATE = 1
        const val ID_ADD = 2
        const val ID_NOTE = 3
        const val ID_LISTEN = 4
    }
}

@Composable
private fun EpubChrome(
    visible: Boolean,
    title: String,
    locator: Locator?,
    pages: EpubPages,
    bookmarked: Boolean,
    onBack: () -> Unit,
    onToc: () -> Unit,
    onSettings: () -> Unit,
    onMarks: () -> Unit,
    onToggleBookmark: () -> Unit,
    onAddNote: () -> Unit,
    speechControls: @Composable () -> Unit,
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
                    IconButton(onClick = onToggleBookmark) {
                        Icon(
                            if (bookmarked) Icons.Filled.Bookmark else Icons.Filled.BookmarkBorder,
                            contentDescription = if (bookmarked) "Yer imini kaldır" else "Yer imi ekle",
                        )
                    }
                    IconButton(onClick = onAddNote) {
                        Icon(Icons.AutoMirrored.Filled.NoteAdd, contentDescription = "Not ekle")
                    }
                    IconButton(onClick = onMarks) {
                        Icon(Icons.Filled.CollectionsBookmark, contentDescription = "Yer imleri ve notlar")
                    }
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
                    val place = listOfNotNull(
                        pages.chapterText(locator),
                        "Sayfa ${pages.page(locator)} / ${pages.count}".takeIf { pages.count > 0 },
                    ).joinToString("  ·  ")
                    Text(place, style = MaterialTheme.typography.labelLarge)
                    speechControls()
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
