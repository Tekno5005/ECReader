/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader.pdf

import android.graphics.Rect
import android.graphics.RectF
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.AppContainer
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.data.AnnotationKind
import io.github.tekno5005.ecreader.data.HighlightColor
import io.github.tekno5005.ecreader.data.MarkPlace
import io.github.tekno5005.ecreader.data.highlight
import io.github.tekno5005.ecreader.data.pageLabel
import io.github.tekno5005.ecreader.dictionary.TextTools
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.reader.ArrivedPosition
import io.github.tekno5005.ecreader.reader.PageFrame
import io.github.tekno5005.ecreader.reader.PageInfo
import io.github.tekno5005.ecreader.reader.ReaderChrome
import io.github.tekno5005.ecreader.reader.ReaderKind
import io.github.tekno5005.ecreader.reader.ReaderMessage
import io.github.tekno5005.ecreader.reader.ReaderPanelState
import io.github.tekno5005.ecreader.reader.ReaderPanels
import io.github.tekno5005.ecreader.reader.SelectedText
import io.github.tekno5005.ecreader.reader.SystemBarsVisibility
import io.github.tekno5005.ecreader.reader.VolumeKeyPaging
import io.github.tekno5005.ecreader.reader.addWord
import io.github.tekno5005.ecreader.reader.keepScreenOnWhileReading
import io.github.tekno5005.ecreader.reader.pageColorFilter
import io.github.tekno5005.ecreader.reader.pagePlaceholder
import io.github.tekno5005.ecreader.reader.readerBackground
import io.github.tekno5005.ecreader.reader.removeWord
import io.github.tekno5005.ecreader.reader.savedWordLine
import io.github.tekno5005.ecreader.settings.PageTurn
import io.github.tekno5005.ecreader.settings.TapAction
import io.github.tekno5005.ecreader.settings.TapZones
import io.github.tekno5005.ecreader.settings.TextAction
import io.github.tekno5005.ecreader.settings.ThemeMode
import io.github.tekno5005.ecreader.speech.ReadAloudControls
import io.github.tekno5005.ecreader.speech.ReadAloudLifecycle
import io.github.tekno5005.ecreader.speech.SpeechTint
import io.github.tekno5005.ecreader.speech.stateFor
import io.github.tekno5005.ecreader.stats.CountReadingTime
import io.github.tekno5005.ecreader.ui.theme.LocalPageTheme
import io.github.tekno5005.ecreader.ui.theme.LocalUiTheme
import io.github.tekno5005.ecreader.ui.theme.OnPage
import io.github.tekno5005.ecreader.vocabulary.SavedWords
import io.github.tekno5005.ecreader.vocabulary.WordContext
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

private const val MAX_ZOOM = 4f
private val PageGap = 6.dp

/** Kenardaki dokunma alanlarının ekrandaki payı. */
private const val TAP_EDGE = 0.25f

@Composable
fun PdfReaderScreen(vm: PdfReaderViewModel, bookId: Long, container: AppContainer, onBack: () -> Unit, onShare: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    Box(Modifier.fillMaxSize().background(readerBackground(LocalUiTheme.current)).keepScreenOnWhileReading(container.settings)) {
        when (val s = state) {
            PdfUiState.Loading -> OnPage { CircularProgressIndicator(Modifier.align(Alignment.Center)) }
            is PdfUiState.Error -> ReaderMessage(s.message, onBack)
            is PdfUiState.Ready -> PdfPages(s, vm, bookId, container, onBack, onShare)
        }
    }
}

/** Okuyucunun ortak konumu; dikey ve yatay görünüm bunu günceller ve kendi hareketlerini kaydeder. */
internal class PdfNavigator(page: Int, fraction: Float) {
    var page by mutableIntStateOf(page)
    var fraction by mutableFloatStateOf(fraction)
    var jump: (page: Int, fraction: Float) -> Unit = { _, _ -> }
    var turn: (forward: Boolean) -> Unit = {}

    /** Sesli okunan yer görünmüyorsa oraya kaydırır; [top] sayfa içi oran. */
    var follow: suspend (page: Int, top: Float) -> Unit = { _, _ -> }

    /** Kaydıran kullanıcı değil sesli okuma; menüler gizlenmesin. */
    var following = false

    /** Seçili metin; aynı anda tek yerde. */
    var selection by mutableStateOf<PdfPassage?>(null)

    /** [selection]'ın penceredeki yeri. */
    var selectionArea by mutableStateOf(Rect())

    /** Not ve vurguların kutuları, sayfa numarasına göre. */
    val markBoxes = mutableStateMapOf<Int, List<Pair<PdfMark, List<RectF>>>>()

    suspend fun followed(scroll: suspend () -> Unit) {
        following = true
        try {
            scroll()
        } finally {
            following = false
        }
    }
}

/** Sesli okunan cümlenin sayfadaki kutuları. */
internal class SpokenMark(val page: Int, val boxes: List<RectF>) {
    fun on(index: Int): List<RectF> = if (index == page) boxes else emptyList()
}

@Composable
private fun PdfPages(
    ready: PdfUiState.Ready,
    vm: PdfReaderViewModel,
    bookId: Long,
    container: AppContainer,
    onBack: () -> Unit,
    onShare: () -> Unit,
) {
    val doc = ready.document
    val settings = container.settings
    val annotations = container.annotations
    val readAloud = container.readAloud
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    // Ayar okunmadan çizilmez; yoksa önce yanlış görünüm açılır.
    val pageTurn = settings.pdfPageTurn.collectAsStateWithLifecycle(initialValue = null).value
    val screen = settings.readingScreen.collectAsStateWithLifecycle(initialValue = null).value
    if (pageTurn == null || screen == null) return
    val tapZones by settings.tapZones.collectAsStateWithLifecycle(initialValue = TapZones())
    val twoPages by settings.twoPagesLandscape.collectAsStateWithLifecycle(initialValue = true)
    val volumeKeys by settings.volumeKeys.collectAsStateWithLifecycle(initialValue = true)
    val marks by remember(bookId) { annotations.observe(bookId) }.collectAsStateWithLifecycle(initialValue = emptyList())
    val savedWords by remember(container) { container.words.observeSaved() }.collectAsStateWithLifecycle(initialValue = SavedWords.NONE)

    val nav = remember(doc) { PdfNavigator(ready.initialPage, ready.initialFraction) }
    var chromeVisible by rememberSaveable { mutableStateOf(true) }
    val panels = remember { ReaderPanelState() }
    SystemBarsVisibility(chromeVisible, screen)
    CountReadingTime(container.readingTimer)

    val speechSpeed by settings.speechSpeed.collectAsStateWithLifecycle(initialValue = 1.0)
    val speechSource = remember(doc) { PdfSpeech(doc, bookId, "pdf:$bookId", ready.title, vm::savePosition) }
    ReadAloudLifecycle(readAloud, speechSource.key)
    val speech = readAloud.stateFor(speechSource.key)
    var mark by remember(doc) { mutableStateOf<SpokenMark?>(null) }
    LaunchedEffect(speech?.current) {
        val current = speech?.current
        val place = current?.sentence?.place as? PdfPlace
        if (current == null || place == null) {
            mark = null
            return@LaunchedEffect
        }
        val boxes = doc.textBounds(current.unit, place.range)
        mark = SpokenMark(current.unit, boxes)
        nav.follow(current.unit, boxes.minOfOrNull { it.top } ?: place.fraction)
    }

    fun readFromHere() {
        if (!doc.hasText) {
            Toast.makeText(context, string(R.string.pdf_read_aloud_needs_15), Toast.LENGTH_SHORT).show()
            return
        }
        val from = nav.fraction
        readAloud.start(speechSource, nav.page) { sentences ->
            // Sayfanın başındaysa ilk cümle; ortasındaysa metnin aynı oranındaki cümle.
            if (from < 0.05f) 0 else sentences.indexOfFirst { (it.place as PdfPlace).fraction >= from }.let { if (it < 0) sentences.size else it }
        }
    }

    VolumeKeyPaging(enabled = volumeKeys && speech?.playing != true) { forward ->
        chromeVisible = false
        nav.turn(forward)
    }

    // Not ve vurgular metinde renklidir.
    val tinted = remember(marks) { pdfMarks(marks) }
    var selecting by remember { mutableStateOf(false) }

    /** @return seçim başladıysa true */
    fun selectText(press: TextPress): Boolean {
        if (!press.from.inside) return false
        if (!doc.hasText) {
            val reason = if (doc is PdfDocument) string(R.string.pdf_word_needs_15) else string(R.string.no_selectable_text)
            Toast.makeText(context, reason, Toast.LENGTH_SHORT).show()
            return false
        }
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            val hit = doc.wordAt(press.from.page, press.from.x, press.from.y)
            if (hit == null) {
                Toast.makeText(context, string(R.string.no_selectable_text), Toast.LENGTH_SHORT).show()
                return@launch
            }
            selecting = true
            if (hit.range != null) doc.followPress(press, hit.range) { nav.selection = it }
            // Sürüklenmeden basılan kelimenin çevirisi, araya menü girmeden açılır.
            if (hit.range == null || (!press.dragged && settings.textAction.first() == null)) {
                nav.selection = null
                panels.word = WordContext(hit.word, hit.sentence, pageLabel(press.from.page + 1))
            }
            selecting = false
        }
        return true
    }

    fun useSelection(action: TextAction, color: HighlightColor) {
        val passage = nav.selection ?: return
        nav.selection = null
        val label = pageLabel(passage.page + 1)
        val word = WordContext(TextTools.cleanWord(passage.text), passage.sentence, label, TextTools.cleanPassage(passage.text))
        val place = MarkPlace(PdfLocator(passage.page, passage.at).toString(), (passage.page + passage.at) / doc.pageCount, label, passage.text)
        when (action) {
            TextAction.TRANSLATE -> panels.word = word
            TextAction.ADD_WORD -> scope.launch { addWord(context, container.words, word, bookId, ready.title) }
            TextAction.HIGHLIGHT -> {
                // Aynı yer yeniden seçildiyse ikinci bir vurgu binmez, rengi değişir.
                val same = marks.firstOrNull { it.highlight != null && it.locator == place.locator && it.quote == place.quote }
                scope.launch { annotations.highlight(bookId, color, place, same) }
            }
            TextAction.NOTE -> panels.newNote = place
            TextAction.LISTEN -> readAloud.start(speechSource, passage.page) { sentences ->
                sentences.indexOfFirst { (it.place as PdfPlace).range.last >= passage.range.first }.coerceAtLeast(0)
            }
        }
    }

    /** Dokunuş seçimi kapattıysa ya da bir vurguyu açtıysa true; sayfa çevrilmez, menü açılmaz. */
    fun tapText(at: PagePoint?): Boolean {
        if (nav.selection != null) {
            nav.selection = null
            return true
        }
        val mark = at?.let { point ->
            nav.markBoxes[point.page].orEmpty().lastOrNull { (mark, boxes) -> mark.item.highlight != null && boxes.hit(point) }
        } ?: return false
        panels.highlight = mark.first.item
        return true
    }

    fun scrolled() {
        chromeVisible = false
        nav.selection = null
    }

    // Kendi rengindeki sayfanın çevresi arayüzü izler (sistem karanlıksa koyu), Gece ve Sepya sayfanınki sayfayı.
    val pageTheme = LocalPageTheme.current
    val around = if (pageTheme == ThemeMode.LIGHT) LocalUiTheme.current else pageTheme
    Box(Modifier.fillMaxSize().background(readerBackground(around))) {
        PageFrame(
            screen,
            info = PageInfo(ready.title, nav.page + 1, doc.pageCount),
            theme = around,
            paper = readerBackground(around),
        ) {
            if (pageTurn == PageTurn.VERTICAL) {
                VerticalPages(
                    doc = doc,
                    nav = nav,
                    mark = mark,
                    savedWords = savedWords,
                    tinted = tinted,
                    onSave = vm::savePosition,
                    onTap = { if (!tapText(it)) chromeVisible = !chromeVisible },
                    onScrollStart = ::scrolled,
                    onTextPress = ::selectText,
                )
            } else {
                PagedPages(
                    doc = doc,
                    nav = nav,
                    mark = mark,
                    savedWords = savedWords,
                    twoPages = twoPages,
                    tapZones = tapZones,
                    tinted = tinted,
                    onSave = vm::savePosition,
                    onTextTap = ::tapText,
                    onTap = { chromeVisible = !chromeVisible },
                    onScrollStart = ::scrolled,
                    onTextPress = ::selectText,
                )
            }
        }

        val bookmarksHere = marks.filter { it.kind == AnnotationKind.BOOKMARK && PdfLocator.parse(it.locator)?.page == nav.page }
        fun place() = MarkPlace(PdfLocator(nav.page, 0f).toString(), nav.page.toFloat() / doc.pageCount, pageLabel(nav.page + 1))
        ReaderChrome(
            visible = chromeVisible,
            title = ready.title,
            bookmarked = bookmarksHere.isNotEmpty(),
            settingsIcon = Icons.Filled.Palette,
            onBack = onBack,
            onToggleBookmark = {
                val place = place()
                scope.launch { annotations.toggleBookmark(bookId, bookmarksHere, place) }
            },
            onAddNote = { panels.newNote = place() },
            onMarks = { panels.marks = true },
            onSettings = { panels.settings = true },
            onShare = onShare,
        ) {
            PageSlider(nav.page, doc.pageCount, onJump = { nav.jump(it, 0f) })
            // Çizgi romanda okunacak metin yok.
            if (doc is PdfDocument) ReadAloudControls(readAloud, speech, speechSpeed, onStart = ::readFromHere)
        }
        nav.selection?.let { passage ->
            BackHandler { nav.selection = null }
            val touched = nav.markBoxes[passage.page].orEmpty()
                .filter { (mark, boxes) -> mark.item.highlight != null && boxes.overlaps(passage.boxes) }
                .map { (mark, _) -> mark.item }
            val word = TextTools.cleanWord(passage.text)
            // null = okunuyor; menü düğmeleri belli olarak çıkar, açıkken değişmez.
            var saved by remember(passage) { mutableStateOf<Boolean?>(null) }
            LaunchedEffect(passage, selecting) { if (!selecting) saved = container.words.observeIsSaved(word).first() }
            SelectedText(
                settings, passage, nav.selectionArea,
                ready = !selecting,
                visible = !selecting && saved != null,
                onDelete = if (touched.isEmpty()) null else {
                    {
                        nav.selection = null
                        scope.launch { touched.forEach { annotations.delete(it) } }
                    }
                },
                onRemoveWord = if (saved != true) null else {
                    {
                        nav.selection = null
                        scope.launch { removeWord(context, container.words, word) }
                    }
                },
                onAction = ::useSelection,
            )
        }
    }

    vm.positions?.let { positions ->
        ArrivedPosition(positions, nav.page + 1, doc.pageCount, onClose = onBack) { record ->
            PdfLocator.parse(record.locator)?.let { nav.jump(it.page.coerceIn(0, doc.pageCount - 1), it.fraction) }
        }
    }

    ReaderPanels(
        panels, container, ReaderKind.PDF, bookId, ready.title, marks,
        onOpenMark = { mark -> PdfLocator.parse(mark.locator)?.let { nav.jump(it.page.coerceIn(0, doc.pageCount - 1), 0f) } },
    )
}

/** Kesintisiz dikey kaydırma. [gap]: sayfa arası boşluk. */
@OptIn(FlowPreview::class)
@Composable
internal fun VerticalPages(
    doc: PagedDocument,
    nav: PdfNavigator,
    mark: SpokenMark?,
    savedWords: SavedWords,
    onSave: (page: Int, fraction: Float, progress: Float) -> Unit,
    onTap: (at: PagePoint?) -> Unit,
    onScrollStart: () -> Unit,
    onTextPress: (TextPress) -> Boolean,
    gap: Dp = PageGap,
    tinted: Map<Int, List<PdfMark>> = emptyMap(),
) {
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val aspects by doc.aspects.collectAsStateWithLifecycle()
    // Jest bloğu uzun ömürlüdür; geri çağrıların güncel hâli kullanılsın.
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnTextPress by rememberUpdatedState(onTextPress)
    val currentOnScrollStart by rememberUpdatedState(onScrollStart)

    // Kalıcı yakınlaştırma: sayfalar gerçekten bu genişlikte yerleşir ve render edilir.
    var wantedZoom by rememberSaveable { mutableFloatStateOf(1f) }
    // Parmaklar ekrandayken anlık önizleme ölçeği; bırakınca [wantedZoom]'a işlenir.
    var gestureZoom by remember { mutableFloatStateOf(1f) }
    var pivot by remember { mutableStateOf(Offset.Zero) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val viewportWidthPx = constraints.maxWidth
        val viewportHeightPx = constraints.maxHeight
        // Compose 8190 x 262142 pikselden büyük ölçüde hata verip uygulamayı kapatır; uzun şeritli çizgi romanda aşılabilir.
        val maxZoom = minOf(MAX_ZOOM, 8_000f / viewportWidthPx, 260_000f * aspects.min() / viewportWidthPx).coerceAtLeast(1f)
        val zoom = min(wantedZoom, maxZoom)
        val pageWidthPx = (viewportWidthPx * zoom).roundToInt()
        val pageWidthDp = with(density) { pageWidthPx.toDp() }

        // Ekran genişliği değişince (katlama, döndürme) sayfaların boyu da değişir; liste aynı yerden yeniden kurulur.
        val listState = remember(doc, viewportWidthPx) {
            LazyListState(
                firstVisibleItemIndex = nav.page,
                firstVisibleItemScrollOffset = (nav.fraction * pageWidthPx / aspects[nav.page]).roundToInt(),
            )
        }
        val hScroll = rememberScrollState()

        fun commitZoom(target: Float, focus: Offset) {
            val newZoom = target.coerceIn(1f, maxZoom)
            val ratio = newZoom / zoom
            gestureZoom = 1f
            if (abs(ratio - 1f) < 0.01f) return
            val first = listState.firstVisibleItemIndex
            val firstOffset = listState.firstVisibleItemScrollOffset
            val newV = (firstOffset + focus.y) * ratio - focus.y
            val newH = (hScroll.value + focus.x) * ratio - focus.x
            wantedZoom = newZoom
            scope.launch {
                withFrameNanos { } // yeni genişlikle yerleşimi bekle
                listState.scrollToItem(first, 0)
                listState.scrollBy(newV)
                hScroll.scrollTo(newH.roundToInt().coerceAtLeast(0))
            }
        }

        /** [at] noktasının sayfadaki karşılığı; [page] null ise altında kalan görünür sayfaya göre. */
        fun pointAt(at: Offset, page: Int?): PagePoint? {
            val item = listState.layoutInfo.visibleItemsInfo
                .firstOrNull { if (page == null) at.y >= it.offset && at.y < it.offset + it.size else it.index == page } ?: return null
            return PagePoint(item.index, (at.x + hScroll.value) / pageWidthPx, (at.y - item.offset) / item.size.toFloat())
        }

        // --- Konum kaydı ---
        fun currentPosition(): Triple<Int, Float, Float>? {
            val info = listState.layoutInfo.visibleItemsInfo.firstOrNull() ?: return null
            val fraction = if (info.size > 0) {
                (listState.firstVisibleItemScrollOffset.toFloat() / info.size.coerceAtLeast(1))
                    .coerceIn(0f, 1f)
            } else {
                0f
            }
            val progress = if (!listState.canScrollForward) 1f else (info.index + fraction) / doc.pageCount
            return Triple(info.index, fraction, progress)
        }

        LaunchedEffect(listState) {
            snapshotFlow { currentPosition() }.collect { pos ->
                if (pos != null) {
                    nav.page = pos.first
                    nav.fraction = pos.second
                }
            }
        }
        SideEffect {
            nav.jump = { page, fraction ->
                scope.launch { listState.scrollToItem(page, (fraction * pageWidthPx / aspects[page]).roundToInt()) }
            }
            nav.turn = { forward ->
                // Ekranın onda biri örtüşür; okunan satır kaybolmasın.
                val step = viewportHeightPx * 0.9f
                scope.launch { listState.animateScrollBy(if (forward) step else -step) }
            }
            nav.follow = { page, top ->
                val height = pageWidthPx / aspects[page]
                val y = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.index == page }?.let { it.offset + top * height }
                if (y == null || y < 0f || y > viewportHeightPx * 0.75f) {
                    nav.followed {
                        listState.animateScrollToItem(page, (top * height - viewportHeightPx * 0.15f).roundToInt())
                    }
                }
            }
        }
        LaunchedEffect(listState) {
            snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
                .distinctUntilChanged()
                .debounce(800)
                .collect { currentPosition()?.let { (p, f, pr) -> onSave(p, f, pr) } }
        }
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
            currentPosition()?.let { (p, f, pr) -> onSave(p, f, pr) }
        }

        // Kaydırmaya başlayınca menüleri gizle.
        LaunchedEffect(listState) {
            snapshotFlow { listState.isScrollInProgress }
                .filter { it && !nav.following }
                .collect { currentOnScrollStart() }
        }

        // Önce görünen sayfalar, sonra ±2 komşusu render edilir; sayfalar tek sırada çizilir.
        LaunchedEffect(listState, pageWidthPx) {
            var job: Job? = null
            snapshotFlow {
                val visible = listState.layoutInfo.visibleItemsInfo
                (visible.firstOrNull()?.index ?: 0) to (visible.lastOrNull()?.index ?: 0)
            }
                .distinctUntilChanged()
                .collect { (first, last) ->
                    job?.cancel()
                    job = launch {
                        for (i in first..(last + 2)) doc.render(i, pageWidthPx)
                        for (i in (first - 1) downTo (first - 2)) doc.render(i, pageWidthPx)
                    }
                }
        }

        Box(
            Modifier
                .fillMaxSize()
                // Jestler genişlik değişince (yakınlaştırma, katlama) yeniden kurulur; hesapları güncel kalsın.
                .pointerInput(listState, pageWidthPx, maxZoom) {
                    // İki parmak: yakınlaştırma. Initial geçişinde tüketilir ki liste kaymasın.
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var pinching = false
                        try {
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                if (event.changes.count { it.pressed } >= 2) {
                                    if (!pinching) {
                                        pinching = true
                                        pivot = event.calculateCentroid(useCurrent = true)
                                    }
                                    gestureZoom = (gestureZoom * event.calculateZoom())
                                        .coerceIn(1f / zoom, maxZoom / zoom)
                                    event.changes.forEach { it.consume() }
                                }
                            } while (event.changes.any { it.pressed })
                        } finally {
                            // Hareketi sistem keserse de (bildirim paneli, ekran görüntüsü) sayfa önizlemede kalmaz.
                            if (pinching) commitZoom(zoom * gestureZoom, pivot)
                        }
                    }
                }
                .pointerInput(listState, pageWidthPx, maxZoom) {
                    detectTapGestures(
                        onTap = { at -> currentOnTap(pointAt(at, null)) },
                        // Uzun basmayı detectTextPress izler; burada yalnızca dokunuş sayılmasın.
                        onLongPress = {},
                        onDoubleTap = { at -> commitZoom(if (zoom > 1.2f) 1f else 2f, at) },
                    )
                }
                .pointerInput(listState, pageWidthPx, maxZoom) { detectTextPress(::pointAt) { currentOnTextPress(it) } }
                .graphicsLayer {
                    scaleX = gestureZoom
                    scaleY = gestureZoom
                    transformOrigin = if (size.width > 0f && size.height > 0f) {
                        TransformOrigin(pivot.x / size.width, pivot.y / size.height)
                    } else {
                        TransformOrigin.Center
                    }
                },
        ) {
            Box(Modifier.fillMaxSize().horizontalScroll(hScroll, enabled = zoom > 1f)) {
                LazyColumn(
                    state = listState,
                    verticalArrangement = Arrangement.spacedBy(gap),
                    modifier = Modifier.width(pageWidthDp).fillMaxHeight(),
                ) {
                    items(count = doc.pageCount, key = { it }, contentType = { "page" }) { index ->
                        PdfPage(
                            doc = doc,
                            index = index,
                            widthPx = pageWidthPx,
                            aspect = aspects[index],
                            marks = mark?.on(index).orEmpty(),
                            savedWords = savedWords,
                            tinted = tinted[index].orEmpty(),
                            nav = nav,
                        )
                    }
                }
            }
        }

    }
}

/**
 * Yatay, sayfa sayfa görünüm. Ekran yataysa ve [twoPages] açıksa iki sayfa yan yana.
 * Dokunulan yerin işini [tapZones] belirler; yakınlaştırılmışken tek parmak sayfayı kaydırır, dokunuş menüyü açar.
 */
@Composable
private fun PagedPages(
    doc: PagedDocument,
    nav: PdfNavigator,
    mark: SpokenMark?,
    savedWords: SavedWords,
    twoPages: Boolean,
    tapZones: TapZones,
    tinted: Map<Int, List<PdfMark>>,
    onSave: (page: Int, fraction: Float, progress: Float) -> Unit,
    /** true dönerse dokunuşun başka işi yapılmaz. */
    onTextTap: (at: PagePoint?) -> Boolean,
    onTap: () -> Unit,
    onScrollStart: () -> Unit,
    onTextPress: (TextPress) -> Boolean,
) {
    val density = LocalDensity.current
    val aspects by doc.aspects.collectAsStateWithLifecycle()
    val currentOnTap by rememberUpdatedState(onTap)
    val currentOnTextTap by rememberUpdatedState(onTextTap)
    val currentOnTextPress by rememberUpdatedState(onTextPress)
    val currentZones by rememberUpdatedState(tapZones)
    val currentOnScrollStart by rememberUpdatedState(onScrollStart)

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val w = constraints.maxWidth
        val h = constraints.maxHeight
        val per = if (twoPages && w > h) 2 else 1
        val spreads = (doc.pageCount + per - 1) / per

        // Bir sayfanın yakınlaştırılmamış genişliği: hem ekrana hem yüksekliğe sığar.
        fun pageWidth(index: Int): Float = min(w.toFloat() / per, h * aspects[index])

        // Ekran döndürülünce veya katlanınca aynı sayfadan, yakınlaştırılmamış olarak yeniden kurulur.
        key(w, h, per) {
            val scope = rememberCoroutineScope()
            val pager = rememberPagerState(initialPage = nav.page / per) { spreads }
            var zoom by remember { mutableFloatStateOf(1f) }
            var pan by remember { mutableStateOf(Offset.Zero) }
            // Parmaklar kalkınca bu ölçekte yeniden render edilir (keskin görüntü).
            var renderZoom by remember { mutableFloatStateOf(1f) }

            fun clampPan(p: Offset, z: Float): Offset {
                val maxX = w * (z - 1f) / 2f
                val maxY = h * (z - 1f) / 2f
                return Offset(p.x.coerceIn(-maxX, maxX), p.y.coerceIn(-maxY, maxY))
            }

            /** [focus] altındaki nokta yerinde kalacak şekilde yakınlaştırır. */
            fun zoomTo(target: Float, focus: Offset) {
                val z = target.coerceIn(1f, MAX_ZOOM)
                val c = Offset(w / 2f, h / 2f)
                pan = clampPan((focus - c) - (focus - c - pan) * (z / zoom), z)
                zoom = z
            }

            fun turn(forward: Boolean) {
                val target = (pager.targetPage + if (forward) 1 else -1).coerceIn(0, spreads - 1)
                scope.launch { pager.animateScrollToPage(target) }
            }

            fun save() {
                val spread = pager.settledPage
                // Çift sayfanın sağındaki sayfada kalındıysa o sayfa korunur.
                val page = if (nav.page / per == spread) nav.page else spread * per
                onSave(page, 0f, if (spread == spreads - 1) 1f else page.toFloat() / doc.pageCount)
            }

            /** [at] noktasının sayfadaki karşılığı; [page] null ise altında kalan sayfaya göre. */
            fun pointAt(at: Offset, page: Int?): PagePoint? {
                val c = Offset(w / 2f, h / 2f)
                val p = (at - c - pan) / zoom + c
                val first = pager.currentPage * per
                val pages = (first until min(first + per, doc.pageCount)).toList()
                var x = (w - pages.sumOf { pageWidth(it).toDouble() }.toFloat()) / 2f
                for (i in pages) {
                    val pw = pageWidth(i)
                    val ph = pw / aspects[i]
                    if (if (page == null) p.x >= x && p.x < x + pw else i == page) return PagePoint(i, (p.x - x) / pw, (p.y - (h - ph) / 2f) / ph)
                    x += pw
                }
                return null
            }

            SideEffect {
                nav.jump = { page, _ -> scope.launch { pager.scrollToPage(page / per) } }
                nav.turn = ::turn
                nav.follow = { page, _ ->
                    if (page / per != pager.currentPage) nav.followed { pager.animateScrollToPage(page / per) }
                }
            }
            LaunchedEffect(pager) {
                snapshotFlow { pager.currentPage }.collect { spread ->
                    // Çift sayfada tek numaralı sayfadan başlanmışsa konumu bozma.
                    if (nav.page / per != spread) nav.page = spread * per
                    nav.fraction = 0f
                    zoom = 1f
                    renderZoom = 1f
                    pan = Offset.Zero
                }
            }
            LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.collect { save() } }
            LaunchedEffect(pager) {
                snapshotFlow { pager.isScrollInProgress }.filter { it && !nav.following }.collect { currentOnScrollStart() }
            }
            LifecycleEventEffect(Lifecycle.Event.ON_STOP) { save() }

            Box(
                Modifier
                    .fillMaxSize()
                    .pointerInput(w, h) {
                        // Initial geçişinde tüketilir ki sayfa çevirici yakınlaştırmaya karışmasın.
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                            var pinched = false
                            var panning = false
                            try {
                                do {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val pressed = event.changes.filter { it.pressed }
                                    if (pressed.size >= 2) {
                                        pinched = true
                                        zoomTo(zoom * event.calculateZoom(), event.calculateCentroid(useCurrent = true))
                                        pan = clampPan(pan + event.calculatePan(), zoom)
                                        event.changes.forEach { it.consume() }
                                    } else if (pressed.size == 1 && (zoom > 1f || pinched)) {
                                        val change = pressed.first()
                                        if (!panning && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) {
                                            panning = true
                                        }
                                        if (panning || pinched) {
                                            pan = clampPan(pan + change.positionChange(), zoom)
                                            change.consume()
                                        }
                                    }
                                } while (event.changes.any { it.pressed })
                            } finally {
                                if (pinched) {
                                    if (zoom < 1.05f) zoomTo(1f, Offset(w / 2f, h / 2f))
                                    renderZoom = zoom
                                }
                            }
                        }
                    }
                    .pointerInput(w, h) {
                        fun zone(at: Offset) = if (zoom > 1f) TapAction.MENU else currentZones.at(at.x / w, at.y / h, TAP_EDGE)
                        detectTapGestures(
                            onTap = { at ->
                                if (!currentOnTextTap(pointAt(at, null))) {
                                    when (zone(at)) {
                                        TapAction.PREVIOUS -> turn(false)
                                        TapAction.NEXT -> turn(true)
                                        TapAction.MENU -> currentOnTap()
                                        TapAction.NONE -> Unit
                                    }
                                }
                            },
                            // Uzun basmayı detectTextPress izler; burada yalnızca dokunuş sayılmasın.
                            onLongPress = {},
                            onDoubleTap = { at ->
                                val step = when (zone(at)) {
                                    TapAction.PREVIOUS -> -2
                                    TapAction.NEXT -> 2
                                    TapAction.MENU, TapAction.NONE -> 0
                                }
                                if (step != 0) {
                                    // Sayfa çeviren alana hızlı iki dokunuş yakınlaştırma değil, iki sayfa çevirmedir.
                                    val target = (pager.targetPage + step).coerceIn(0, spreads - 1)
                                    scope.launch { pager.animateScrollToPage(target) }
                                } else {
                                    zoomTo(if (zoom > 1.2f) 1f else 2f, at)
                                    renderZoom = zoom
                                }
                            },
                        )
                    }
                    .pointerInput(w, h) { detectTextPress(::pointAt) { currentOnTextPress(it) } },
            ) {
                HorizontalPager(
                    state = pager,
                    beyondViewportPageCount = 1,
                    userScrollEnabled = zoom <= 1f,
                    modifier = Modifier.fillMaxSize(),
                ) { spread ->
                    val current = spread == pager.currentPage
                    Row(
                        Modifier.fillMaxSize().graphicsLayer {
                            if (current) {
                                scaleX = zoom
                                scaleY = zoom
                                translationX = pan.x
                                translationY = pan.y
                            }
                        },
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val first = spread * per
                        for (i in first until min(first + per, doc.pageCount)) {
                            val pw = pageWidth(i)
                            Box(Modifier.width(with(density) { pw.toDp() })) {
                                PdfPage(
                                    doc = doc,
                                    index = i,
                                    widthPx = (pw * if (current) renderZoom else 1f).roundToInt(),
                                    aspect = aspects[i],
                                    marks = mark?.on(i).orEmpty(),
                                    savedWords = savedWords,
                                    tinted = tinted[i].orEmpty(),
                                    nav = nav,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PdfPage(
    doc: PagedDocument,
    index: Int,
    widthPx: Int,
    aspect: Float,
    marks: List<RectF>,
    savedWords: SavedWords,
    tinted: List<PdfMark>,
    nav: PdfNavigator,
) {
    val theme = LocalPageTheme.current
    // Anahtar yalnızca sayfa: yakınlaştırınca yeni render gelene kadar eskisi görünür.
    var image by remember(index) { mutableStateOf<ImageBitmap?>(doc.cached(index, widthPx)?.asImageBitmap()) }
    LaunchedEffect(index, widthPx) {
        doc.render(index, widthPx)?.let { image = it.asImageBitmap() }
    }
    // Sayfa göründükten sonra aranır; sayfa çevirmeyi bekletmez.
    val shown = image != null
    var wordBounds by remember(index) { mutableStateOf<List<RectF>>(emptyList()) }
    LaunchedEffect(index, savedWords, shown) { if (shown) wordBounds = doc.savedWordBounds(index, savedWords) }
    LaunchedEffect(index, tinted, shown) {
        if (shown) nav.markBoxes[index] = tinted.zip(doc.quoteBounds(index, tinted.map { it.quote to it.at }))
    }
    val tints = nav.markBoxes[index].orEmpty()
    val selected = nav.selection?.takeIf { it.page == index }?.boxes.orEmpty()
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .background(pagePlaceholder(theme))
            .onGloballyPositioned { page ->
                if (selected.isEmpty()) return@onGloballyPositioned
                val start = page.localToWindow(Offset(selected.minOf { it.left } * page.size.width, selected.minOf { it.top } * page.size.height))
                val end = page.localToWindow(Offset(selected.maxOf { it.right } * page.size.width, selected.maxOf { it.bottom } * page.size.height))
                nav.selectionArea = Rect(start.x.roundToInt(), start.y.roundToInt(), end.x.roundToInt(), end.y.roundToInt())
            },
    ) {
        image?.let {
            Image(
                bitmap = it,
                contentDescription = string(R.string.page, index + 1),
                contentScale = ContentScale.FillBounds,
                colorFilter = pageColorFilter(theme),
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (marks.isNotEmpty() || wordBounds.isNotEmpty() || tints.isNotEmpty() || selected.isNotEmpty()) {
            Canvas(Modifier.fillMaxSize()) {
                // Renk yalnızca zemine işler; üst üste binse de yazı soluklaşmaz.
                val blend = if (theme == ThemeMode.NIGHT) BlendMode.Screen else BlendMode.Multiply
                fun tint(boxes: List<RectF>, color: Color) = boxes.forEach { box ->
                    drawRect(
                        color.copy(alpha = 0.4f),
                        topLeft = Offset(box.left * size.width, box.top * size.height),
                        size = Size(box.width() * size.width, box.height() * size.height),
                        blendMode = blend,
                    )
                }
                for (box in wordBounds) {
                    savedWordLine(box.left * size.width, box.right * size.width, box.bottom * size.height + 2.dp.toPx())
                }
                tints.forEach { (mark, boxes) -> tint(boxes, Color(mark.tint)) }
                tint(marks, SpeechTint)
                tint(selected, SpeechTint)
            }
        }
    }
}

/** "Sayfa 5 / 120" ve sayfaya götüren kaydırıcı. */
@Composable
internal fun PageSlider(page: Int, pageCount: Int, onJump: (Int) -> Unit) {
    var dragging by remember { mutableStateOf<Float?>(null) }
    Text(string(R.string.page_of, (dragging?.roundToInt() ?: page) + 1, pageCount), style = MaterialTheme.typography.labelLarge)
    if (pageCount > 1) {
        Slider(
            value = dragging ?: page.toFloat(),
            onValueChange = { dragging = it },
            onValueChangeFinished = {
                dragging?.let { onJump(it.roundToInt()) }
                dragging = null
            },
            valueRange = 0f..(pageCount - 1).toFloat(),
        )
    }
}
