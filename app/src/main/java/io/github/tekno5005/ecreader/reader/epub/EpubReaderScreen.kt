/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader.epub

import android.content.Intent
import android.net.Uri
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import androidx.activity.compose.LocalActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.FormatSize
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.dimensionResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.fragment.app.FragmentActivity
import androidx.fragment.compose.AndroidFragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.AppContainer
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.data.AnnotationKind
import io.github.tekno5005.ecreader.data.HighlightColor
import io.github.tekno5005.ecreader.data.MarkPlace
import io.github.tekno5005.ecreader.data.PageProgress
import io.github.tekno5005.ecreader.data.highlight
import io.github.tekno5005.ecreader.data.pageLabel
import io.github.tekno5005.ecreader.dictionary.TextTools
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.reader.ArrivedPosition
import io.github.tekno5005.ecreader.reader.NoBlank
import io.github.tekno5005.ecreader.reader.PageFrame
import io.github.tekno5005.ecreader.reader.PageInfo
import io.github.tekno5005.ecreader.reader.ReaderChrome
import io.github.tekno5005.ecreader.reader.ReaderKind
import io.github.tekno5005.ecreader.reader.ReaderMessage
import io.github.tekno5005.ecreader.reader.ReaderPanelState
import io.github.tekno5005.ecreader.reader.ReaderPanels
import io.github.tekno5005.ecreader.reader.SelectionBar
import io.github.tekno5005.ecreader.reader.SelectionInfo
import io.github.tekno5005.ecreader.reader.SelectionMode
import io.github.tekno5005.ecreader.reader.SystemBarsVisibility
import io.github.tekno5005.ecreader.reader.VolumeKeyPaging
import io.github.tekno5005.ecreader.reader.addWord
import io.github.tekno5005.ecreader.reader.keepScreenOnWhileReading
import io.github.tekno5005.ecreader.reader.readerBackground
import io.github.tekno5005.ecreader.reader.removeWord
import io.github.tekno5005.ecreader.settings.BuiltInFont
import io.github.tekno5005.ecreader.settings.PageTurn
import io.github.tekno5005.ecreader.settings.ReadingStyle
import io.github.tekno5005.ecreader.settings.TapAction
import io.github.tekno5005.ecreader.settings.TapZones
import io.github.tekno5005.ecreader.settings.TextAction
import io.github.tekno5005.ecreader.settings.TextAlignment
import io.github.tekno5005.ecreader.settings.ThemeMode
import io.github.tekno5005.ecreader.settings.UserFonts
import io.github.tekno5005.ecreader.speech.ReadAloudControls
import io.github.tekno5005.ecreader.speech.ReadAloudLifecycle
import io.github.tekno5005.ecreader.speech.SpeechTint
import io.github.tekno5005.ecreader.speech.stateFor
import io.github.tekno5005.ecreader.stats.CountReadingTime
import io.github.tekno5005.ecreader.ui.components.ChapterSheet
import io.github.tekno5005.ecreader.ui.theme.LocalPageTheme
import io.github.tekno5005.ecreader.ui.theme.LocalUiTheme
import io.github.tekno5005.ecreader.ui.theme.OnPage
import io.github.tekno5005.ecreader.vocabulary.SavedWords
import io.github.tekno5005.ecreader.vocabulary.WordContext
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.readium.r2.navigator.DecorableNavigator
import org.readium.r2.navigator.Decoration
import org.readium.r2.navigator.R as ReadiumR
import org.readium.r2.navigator.epub.EpubDefaults
import org.readium.r2.navigator.epub.EpubNavigatorFactory
import org.readium.r2.navigator.epub.EpubNavigatorFragment
import org.readium.r2.navigator.epub.EpubPreferences
import org.readium.r2.navigator.epub.css.FontStyle
import org.readium.r2.navigator.input.InputListener
import org.readium.r2.navigator.input.TapEvent
import org.readium.r2.navigator.preferences.ColumnCount
import org.readium.r2.navigator.preferences.FontFamily
import org.readium.r2.navigator.preferences.ReadingProgression
import org.readium.r2.navigator.preferences.TextAlign as ReadiumTextAlign
import org.readium.r2.navigator.preferences.Theme
import org.readium.r2.navigator.util.DirectionalNavigationAdapter
import org.readium.r2.shared.ExperimentalReadiumApi
import org.readium.r2.shared.publication.Layout
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.positionsByReadingOrder
import org.readium.r2.shared.util.AbsoluteUrl
import kotlin.math.abs

@Composable
fun EpubReaderScreen(vm: EpubReaderViewModel, bookId: Long, container: AppContainer, onBack: () -> Unit, onShare: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize().background(readerBackground(LocalUiTheme.current)).keepScreenOnWhileReading(container.settings)) {
        when (val s = state) {
            EpubUiState.Loading -> OnPage { CircularProgressIndicator(Modifier.align(Alignment.Center)) }
            is EpubUiState.Error -> ReaderMessage(s.message, onBack)
            is EpubUiState.Ready -> EpubContent(s, vm, bookId, container, onBack, onShare)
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

@OptIn(ExperimentalReadiumApi::class, FlowPreview::class)
@Composable
private fun EpubContent(
    ready: EpubUiState.Ready,
    vm: EpubReaderViewModel,
    bookId: Long,
    container: AppContainer,
    onBack: () -> Unit,
    onShare: () -> Unit,
) {
    val settings = container.settings
    val annotations = container.annotations
    val readAloud = container.readAloud
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val pageTheme = LocalPageTheme.current
    // Ayarlar okunmadan kitap açılmaz; yoksa varsayılanlarla açılıp hemen yeniden sayfalanır. Hepsi aynı anda istenir.
    val style = settings.readingStyle.collectAsStateWithLifecycle(initialValue = null).value
    val chosenTurn = settings.epubPageTurn.collectAsStateWithLifecycle(initialValue = null).value
    val twoPages = settings.twoPagesLandscape.collectAsStateWithLifecycle(initialValue = null).value
    val screen = settings.readingScreen.collectAsStateWithLifecycle(initialValue = null).value
    val tapZones = settings.tapZones.collectAsStateWithLifecycle(initialValue = null).value
    if (style == null || chosenTurn == null || twoPages == null || screen == null || tapZones == null) return
    // Sayfalı görünümde yana kaydırmak sayfa çevirir; geniş tablonun kalanı görülemezdi.
    val pageTurn = if (ready.sheet) PageTurn.CONTINUOUS else chosenTurn
    val speechSpeed by settings.speechSpeed.collectAsStateWithLifecycle(initialValue = 1.0)
    val volumeKeys by settings.volumeKeys.collectAsStateWithLifecycle(initialValue = true)
    val preferences = remember(pageTheme, style, pageTurn, twoPages) { epubPreferences(pageTheme, style, pageTurn, twoPages) }
    val marks by remember(bookId) { annotations.observe(bookId) }.collectAsStateWithLifecycle(initialValue = emptyList())

    val savedWords by remember(container) { container.words.observeSaved() }.collectAsStateWithLifecycle(initialValue = SavedWords.NONE)

    val continuous = pageTurn == PageTurn.CONTINUOUS
    // Aynı anda yalnızca biri vardır: devamlı modda flow, diğerlerinde Readium'un navigator'ı.
    var navigator by remember { mutableStateOf<EpubNavigatorFragment?>(null) }
    var flow by remember { mutableStateOf<ContinuousReader?>(null) }
    // Readium'un yüklediği bölüm sayısı; ekrandakinin iki yanındakiler de önceden yüklenir.
    var loadedPages by remember { mutableIntStateOf(0) }
    fun goTo(target: Locator) {
        flow?.go(target) ?: navigator?.go(target)
    }
    fun clearSelection() {
        flow?.clearSelection() ?: navigator?.clearSelection()
    }
    var locator by remember { mutableStateOf(ready.initialLocator) }
    var chromeVisible by rememberSaveable { mutableStateOf(false) }
    var showToc by remember { mutableStateOf(false) }
    val panels = remember { ReaderPanelState() }
    // Seçilen metinle yapılacak işler.
    val selectionRequests = remember { MutableSharedFlow<SelectionRequest>(extraBufferCapacity = 4) }

    SystemBarsVisibility(chromeVisible, screen)
    CountReadingTime(container.readingTimer)

    val speechSource = remember(ready.publication) {
        EpubSpeech(ready.publication, bookId, "epub:$bookId", ready.title, vm::savePosition)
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
        } catch (e: RuntimeException) {
            // Bağlantıyı açacak uygulama yok ya da adres başka uygulamaya verilemiyor (file://).
        }
    }

    /** Kitapta dokunulan vurgunun rengi ve silme çubuğu. */
    fun openHighlight(uid: String) {
        panels.highlight = marks.firstOrNull { it.uid == uid }
    }

    val currentPage = ready.pages.page(locator)
    val blank = if (continuous) NoBlank else readiumBlank(ready.publication, preferences)
    PageFrame(
        screen,
        info = PageInfo(locator?.title?.takeIf { it.isNotBlank() } ?: ready.title, currentPage, ready.pages.count),
        theme = pageTheme,
        paper = Color((preferences.theme ?: Theme.LIGHT).backgroundColor),
        blank = blank,
    ) {
        if (continuous) {
            ContinuousContent(
                ready = ready,
                initial = locator,
                style = style,
                userFonts = settings.userFonts,
                pageTheme = pageTheme,
                onReady = { vm.timing.finish("ilk sayfanın çizimi") },
                onTap = { chromeVisible = !chromeVisible },
                onHighlight = ::openHighlight,
                onExternalLink = openExternal,
                onView = { flow = it },
            )
        } else {
            ReadiumContent(
                ready = ready,
                initial = locator,
                preferences = preferences,
                userFonts = settings.userFonts,
                onReady = {
                    vm.timing.finish("ilk sayfanın çizimi")
                    loadedPages++
                },
                onExternalLink = openExternal,
                onView = {
                    if (navigator == null) vm.timing.mark("okuyucu kurulumu")
                    navigator = it
                },
            )
        }
    }

    // Sayfalı görünümde dokunulan yerin işi yapılır; kaydırmalı görünümde her dokunuş menüyü açar/kapatır.
    val currentZones by rememberUpdatedState(tapZones)
    // Readium dokunuşun yerini metnin üst kenarından ölçer.
    val textTop by rememberUpdatedState(with(LocalDensity.current) { blank.calculateTopPadding().toPx() })
    DisposableEffect(navigator) {
        val nav = navigator ?: return@DisposableEffect onDispose { }
        // Klavyenin okları; dokunmaya karışmaz.
        val keys = DirectionalNavigationAdapter(nav, tapEdges = emptySet())
        val taps = object : InputListener {
            override fun onTap(event: TapEvent): Boolean {
                val handled = !nav.overflow.value.scroll && when (nav.tapped(event, textTop, currentZones)) {
                    // İlk sayfada geri, son sayfada ileri gidilemez; o zaman menü açılır.
                    TapAction.PREVIOUS -> nav.goBackward()
                    TapAction.NEXT -> nav.goForward()
                    TapAction.NONE -> true
                    TapAction.MENU -> false
                }
                if (!handled) chromeVisible = !chromeVisible
                return true
            }
        }
        val highlights = object : DecorableNavigator.Listener {
            override fun onDecorationActivated(event: DecorableNavigator.OnActivatedEvent): Boolean {
                openHighlight(event.decoration.id)
                return true
            }
        }
        nav.addInputListener(keys)
        nav.addInputListener(taps)
        nav.addDecorationListener("highlights", highlights)
        onDispose {
            nav.removeDecorationListener(highlights)
            nav.removeInputListener(keys)
            nav.removeInputListener(taps)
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

    LaunchedEffect(navigator, preferences) { navigator?.submitPreferences(preferences) }
    LaunchedEffect(flow, pageTheme, style) { flow?.setLook(style, pageTheme) }

    // Vurgular ve not alınan yerler metinde renklidir.
    val tinted by rememberUpdatedState(remember(marks) { marks.mapNotNull(::tintedMark) })
    LaunchedEffect(flow, tinted) { flow?.setMarks(tinted) }
    LaunchedEffect(navigator, tinted) {
        val (highlights, notes) = tinted.partition { it.item.highlight != null }
        navigator?.applyDecorations(highlights.map { decoration(it.item.uid, it.at, it.tint) }, "highlights")
        navigator?.applyDecorations(notes.map { decoration(it.item.uid, it.at, it.tint) }, "notes")
    }

    // Sözlükteki kelimelerin altı çizilir.
    LaunchedEffect(flow, savedWords) { flow?.setSavedWords(savedWords) }
    LaunchedEffect(navigator, savedWords, loadedPages) { if (loadedPages > 0) navigator?.view?.underlineWords(savedWords) }

    // Sesli okunan cümle vurgulanır ve görünür tutulur.
    LaunchedEffect(flow, spoken) { flow?.setSpeech(spoken?.locator) }
    LaunchedEffect(navigator, spoken) {
        val nav = navigator ?: return@LaunchedEffect
        nav.applyDecorations(listOfNotNull(spoken?.let { decoration("speech", it.locator, SpeechTint.toArgb()) }), "speech")
        spoken?.let { nav.follow(it, scroll = pageTurn == PageTurn.VERTICAL) }
    }

    /** @param label konumun bölüm başlığı yoksa yazılır */
    fun markAt(at: Locator, label: String?, quote: String? = null) = MarkPlace(
        locator = at.toJSON().toString(),
        progress = (at.locations.totalProgression ?: locator?.locations?.totalProgression ?: 0.0).toFloat(),
        label = at.title ?: label,
        quote = quote,
    )

    suspend fun selectedPlace(): Locator? = flow?.currentSelection() ?: navigator?.currentSelection()?.locator

    // Seçili metni oku, sonra seçimi kapat (önce kapatılırsa seçim kaybolur).
    LaunchedEffect(navigator, flow) {
        if (navigator == null && flow == null) return@LaunchedEffect
        selectionRequests.collect { request ->
            val selected = selectedPlace()
            request.mode.finish()
            clearSelection()
            val text = selected?.text ?: return@collect
            val before = text.before.orEmpty()
            val highlight = text.highlight.orEmpty()
            val after = text.after.orEmpty()
            val word = TextTools.cleanWord(highlight)
            val wordContext = WordContext(word, TextTools.sentenceAround(before, highlight, after), selected.title ?: locator?.title, TextTools.cleanPassage(highlight))
            when (request.action) {
                TextAction.TRANSLATE -> if (word.isNotEmpty()) panels.word = wordContext
                TextAction.ADD_WORD -> if (word.isNotEmpty()) addWord(context, container.words, wordContext, bookId, ready.title)
                TextAction.HIGHLIGHT -> if (highlight.isNotBlank()) {
                    // Aynı yer yeniden seçildiyse ikinci bir vurgu binmez, rengi değişir.
                    val same = tinted.firstOrNull { it.item.highlight != null && sameText(it.at, selected) }?.item
                    annotations.highlight(bookId, request.color, markAt(selected, locator?.title, quote = highlight.trim().take(600)), same)
                }
                TextAction.NOTE -> panels.newNote = markAt(selected, locator?.title, quote = highlight.trim().take(600))
                TextAction.LISTEN -> readAloud.start(speechSource, speechSource.unitOf(selected)) { sentences ->
                    speechSource.pick(
                        sentences, before, highlight + after, containing = true,
                        progression = selected.locations.progression ?: 0.0,
                    )
                }
            }
        }
    }

    val bookmarksHere = marks.filter {
        it.kind == AnnotationKind.BOOKMARK && PageProgress.pageAt(it.progress.toDouble(), ready.pages.count) == currentPage
    }

    ReaderChrome(
        visible = chromeVisible,
        title = ready.title,
        bookmarked = bookmarksHere.isNotEmpty(),
        settingsIcon = Icons.Filled.FormatSize,
        onBack = onBack,
        onToggleBookmark = {
            locator?.let {
                val place = markAt(it, pageLabel(currentPage))
                scope.launch { annotations.toggleBookmark(bookId, bookmarksHere, place) }
            }
        },
        onAddNote = { locator?.let { panels.newNote = markAt(it, label = null) } },
        onMarks = { panels.marks = true },
        onSettings = { panels.settings = true },
        onShare = onShare,
        onToc = { showToc = true },
    ) {
        Column(Modifier.padding(vertical = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            locator?.title?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val place = listOfNotNull(
                ready.pages.chapterText(locator),
                string(R.string.page_of, currentPage, ready.pages.count).takeIf { ready.pages.count > 0 },
            ).joinToString("  ·  ")
            Text(place, style = MaterialTheme.typography.labelLarge)
            ReadAloudControls(readAloud, speech, speechSpeed, onStart = ::readFromHere)
        }
    }
    SelectionBar(
        settings,
        onBack = ::clearSelection,
        read = {
            val word = TextTools.cleanWord(selectedPlace()?.text?.highlight.orEmpty())
            SelectionInfo(
                highlights = flow?.selectedHighlights() ?: navigator?.selectedHighlights().orEmpty(),
                savedWord = word.takeIf { container.words.observeIsSaved(it).first() },
            )
        },
        onDelete = { uids -> scope.launch { marks.filter { it.uid in uids }.forEach { annotations.delete(it) } } },
        onRemoveWord = { word -> scope.launch { removeWord(context, container.words, word) } },
    ) { action, color, mode ->
        selectionRequests.tryEmit(SelectionRequest(action, color, mode))
    }

    if (navigator != null || flow != null) vm.positions?.let { positions ->
        ArrivedPosition(positions, currentPage, ready.pages.count, onClose = onBack) { parseLocator(it.locator)?.let(::goTo) }
    }

    if (showToc) {
        val entries = remember(ready.toc) { flatten(ready.toc) }
        ChapterSheet(
            heading = string(R.string.contents),
            titles = remember(entries) { entries.map { (link, _) -> link.title?.takeIf { it.isNotBlank() } ?: link.href.toString() } },
            current = remember(entries, locator?.chapterHref) { ready.pages.entryAt(entries.map { it.first }, locator) },
            onOpen = { ready.publication.locatorFromLink(entries[it].first)?.let(::goTo) },
            onDismiss = { showToc = false },
            depth = { entries[it].second },
        )
    }
    ReaderPanels(
        panels, container, if (ready.sheet) ReaderKind.SHEET else ReaderKind.EPUB, bookId, ready.title, marks,
        onOpenMark = { mark -> parseLocator(mark.locator)?.let(::goTo) },
        pageCount = ready.pages.count,
    )
}

@OptIn(ExperimentalReadiumApi::class)
private fun EpubNavigatorFragment.tapped(event: TapEvent, textTop: Float, zones: TapZones): TapAction = zones.at(
    x = event.point.x / publicationView.width,
    y = (event.point.y + textTop) / publicationView.height,
    edge = TAP_EDGE,
    mirrored = overflow.value.readingProgression == ReadingProgression.RTL,
)

/** Readium'un metnin üstünde ve altında kendi bıraktığı boşluk (R2EpubPageFragment.updatePadding). */
@OptIn(ExperimentalReadiumApi::class)
@Composable
private fun readiumBlank(publication: Publication, preferences: EpubPreferences): PaddingValues {
    if (publication.metadata.layout == Layout.FIXED) return NoBlank
    val cutout = WindowInsets.displayCutout.asPaddingValues()
    val margin = if (preferences.scroll == true) 0.dp else dimensionResource(ReadiumR.dimen.readium_navigator_epub_vertical_padding)
    return PaddingValues(top = cutout.calculateTopPadding() + margin, bottom = cutout.calculateBottomPadding() + margin)
}

/** Sayfalı ve "Dikey" görünüm: Readium'un kendi okuyucusu. Yazı tipleri baştan bildirilir; yenisi eklenince kalınan yerden yeniden kurulur. */
@OptIn(ExperimentalReadiumApi::class)
@Composable
private fun ReadiumContent(
    ready: EpubUiState.Ready,
    initial: Locator?,
    preferences: EpubPreferences,
    userFonts: UserFonts,
    onReady: () -> Unit,
    onExternalLink: (String) -> Unit,
    onView: (EpubNavigatorFragment?) -> Unit,
) {
    val activity = LocalActivity.current as FragmentActivity
    val fonts by userFonts.all.collectAsStateWithLifecycle()
    // Fabrika, AndroidFragment fragment'ı oluşturmadan (ilk kompozisyondan sonra) kurulmalı.
    remember(ready.publication, fonts) {
        activity.supportFragmentManager.fragmentFactory =
            EpubNavigatorFactory(
                publication = ready.publication,
                configuration = EpubNavigatorFactory.Configuration(defaults = EpubDefaults(pageMargins = 1.4)),
            ).createFragmentFactory(
                // Kayıtlı yeri olmayan kitapta da yer verilir; yoksa Readium sayfayı yükleme bitince başa götürmez ve
                // yüklenirken çizilen sağdan sola bölüm iki ekran ileride kalabilir.
                initialLocator = initial ?: ready.publication.locatorFromLink(ready.publication.readingOrder.first()),
                initialPreferences = preferences,
                configuration = EpubNavigatorFragment.Configuration {
                    servedAssets = servedAssets + "fonts/.*"
                    selectionActionModeCallback = EmptyMenu
                    // Uygulamayla gelen yazı tipleri (SIL OFL 1.1).
                    for (font in BuiltInFont.entries) {
                        val regular = font.regular ?: continue
                        addFontFamilyDeclaration(FontFamily(font.css!!)) {
                            fun face(path: String, style: FontStyle) = addFontFace {
                                addSource(path)
                                setFontStyle(style)
                                setFontWeight(200..900)
                            }
                            face(regular, FontStyle.NORMAL)
                            font.italic?.let { face(it, FontStyle.ITALIC) }
                        }
                    }
                    for (font in fonts) {
                        addFontFamilyDeclaration(FontFamily(font.css)) {
                            addFontFace {
                                addSource(userFontUrl(font))
                                if (userFonts.hasWeights(font)) setFontWeight(200..900)
                            }
                        }
                    }
                },
                paginationListener = object : EpubNavigatorFragment.PaginationListener {
                    override fun onPageLoaded() = onReady()
                },
                listener = object : EpubNavigatorFragment.Listener {
                    override fun onExternalLinkActivated(url: AbsoluteUrl) = onExternalLink(url.toString())
                },
            )
        Unit
    }
    key(fonts) {
        AndroidFragment(clazz = EpubNavigatorFragment::class.java, modifier = Modifier.fillMaxSize(), onUpdate = onView)
    }
    DisposableEffect(Unit) { onDispose { onView(null) } }
}

/** "Dikey (devamlı)" görünümü. WebView süreci kapanırsa ya da yazı tipi eklenirse kalınan yerden yeniden kurulur. */
@Composable
private fun ContinuousContent(
    ready: EpubUiState.Ready,
    initial: Locator?,
    style: ReadingStyle,
    userFonts: UserFonts,
    pageTheme: ThemeMode,
    onReady: () -> Unit,
    onTap: () -> Unit,
    onHighlight: (uid: String) -> Unit,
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
    val highlight by rememberUpdatedState(onHighlight)
    val external by rememberUpdatedState(onExternalLink)
    val fonts by userFonts.all.collectAsStateWithLifecycle()
    key(restarts, fonts) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { context ->
                ContinuousReader(
                    context = context,
                    publication = ready.publication,
                    positions = loaded,
                    initial = start,
                    style = style,
                    userFonts = userFonts,
                    pageTheme = pageTheme,
                    selectionCallback = EmptyMenu,
                    events = object : ContinuousReader.Events {
                        override fun onReady() = onReady()
                        override fun onTap() = tap()
                        override fun onHighlight(uid: String) = highlight(uid)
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

/** Kenardaki dokunma alanlarının ekrandaki payı. */
private const val TAP_EDGE = 0.3f

private fun decoration(id: String, at: Locator, tint: Int) =
    Decoration(id = id, locator = at, style = Decoration.Style.Highlight(tint = tint))

/** reader.js'teki selectedHighlights ile aynı; vurguların yerini Readium tutar. */
private suspend fun EpubNavigatorFragment.selectedHighlights(): List<String> {
    val raw = evaluateJavascript(
        """(function(){var s=getSelection();if(!s.rangeCount)return [];var r=s.getRangeAt(0);
return readium.getDecorations("highlights").items.filter(function(i){
return r.compareBoundaryPoints(Range.START_TO_END,i.range)>0&&r.compareBoundaryPoints(Range.END_TO_START,i.range)<0;
}).map(function(i){return i.decoration.id;});})()""",
    ) ?: return emptyList()
    return JSONArray(raw).strings()
}

internal fun JSONArray.strings(): List<String> = List(length(), ::getString)

private class SelectionRequest(val action: TextAction, val color: HighlightColor, val mode: SelectionMode)

/** WebView'a verilen boş menü; düğmeleri [SelectionBar] çizer. */
private object EmptyMenu : ActionMode.Callback {
    override fun onCreateActionMode(mode: ActionMode, menu: Menu): Boolean = true
    override fun onPrepareActionMode(mode: ActionMode, menu: Menu): Boolean = false
    override fun onActionItemClicked(mode: ActionMode, item: MenuItem): Boolean = false
    override fun onDestroyActionMode(mode: ActionMode) = Unit
}

/** İçindekiler, alt başlıklarıyla düz liste: bağlantı ve derinliği. */
private fun flatten(links: List<Link>, depth: Int = 0): List<Pair<Link, Int>> =
    links.flatMap { listOf(it to depth) + flatten(it.children, depth + 1) }
