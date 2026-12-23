/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader.pdf

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import android.graphics.RectF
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.data.AnnotationEntity
import io.github.tekno5005.ecreader.data.AnnotationKind
import io.github.tekno5005.ecreader.data.AnnotationRepository
import io.github.tekno5005.ecreader.reader.AnnotationsSheet
import io.github.tekno5005.ecreader.reader.NoteDialog
import io.github.tekno5005.ecreader.reader.ReaderKind
import io.github.tekno5005.ecreader.reader.ReaderSettingsSheet
import io.github.tekno5005.ecreader.reader.SystemBarsVisibility
import io.github.tekno5005.ecreader.reader.VolumeKeyPaging
import io.github.tekno5005.ecreader.reader.WordSheet
import io.github.tekno5005.ecreader.reader.pageColorFilter
import io.github.tekno5005.ecreader.reader.pagePlaceholder
import io.github.tekno5005.ecreader.reader.readerBackground
import io.github.tekno5005.ecreader.settings.PageTurn
import io.github.tekno5005.ecreader.settings.SettingsRepository
import io.github.tekno5005.ecreader.ui.theme.LocalPageTheme
import io.github.tekno5005.ecreader.speech.ReadAloud
import io.github.tekno5005.ecreader.speech.ReadAloudControls
import io.github.tekno5005.ecreader.speech.ReadAloudLifecycle
import io.github.tekno5005.ecreader.speech.SpeechTint
import io.github.tekno5005.ecreader.speech.stateFor
import io.github.tekno5005.ecreader.ui.theme.LocalUiTheme
import io.github.tekno5005.ecreader.vocabulary.WordContext
import io.github.tekno5005.ecreader.vocabulary.WordService
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch

private const val MAX_ZOOM = 4f
private val PageGap = 6.dp

@Composable
fun PdfReaderScreen(
    vm: PdfReaderViewModel,
    bookId: Long,
    settings: SettingsRepository,
    words: WordService,
    annotations: AnnotationRepository,
    readAloud: ReadAloud,
    onBack: () -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    // Boşluk rengi arayüzü izler (sistem karanlıksa koyu); sayfa içeriği ise yalnızca
    // kullanıcı Gece/Sepya seçtiyse filtrelenir.
    Box(Modifier.fillMaxSize().background(readerBackground(LocalUiTheme.current))) {
        when (val s = state) {
            PdfUiState.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            is PdfUiState.Error -> Column(
                Modifier.align(Alignment.Center).padding(32.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(s.message, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onBackground)
                TextButton(onClick = onBack) { Text("Kütüphaneye dön") }
            }
            is PdfUiState.Ready -> PdfPages(s, vm, bookId, settings, words, annotations, readAloud, onBack)
        }
    }
}

/** Okuyucunun ortak konumu; dikey ve yatay görünüm bunu günceller ve kendi hareketlerini kaydeder. */
private class PdfNavigator(page: Int, fraction: Float) {
    var page by mutableIntStateOf(page)
    var fraction by mutableFloatStateOf(fraction)
    var jump: (page: Int, fraction: Float) -> Unit = { _, _ -> }
    var turn: (forward: Boolean) -> Unit = {}

    /** Sesli okunan yer görünmüyorsa oraya kaydırır; [top] sayfa içi oran. */
    var follow: suspend (page: Int, top: Float) -> Unit = { _, _ -> }

    /** Kaydıran kullanıcı değil sesli okuma; menüler gizlenmesin. */
    var following = false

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
private class SpokenMark(val page: Int, val boxes: List<RectF>) {
    fun on(index: Int): List<RectF> = if (index == page) boxes else emptyList()
}

@Composable
private fun PdfPages(
    ready: PdfUiState.Ready,
    vm: PdfReaderViewModel,
    bookId: Long,
    settings: SettingsRepository,
    words: WordService,
    annotations: AnnotationRepository,
    readAloud: ReadAloud,
    onBack: () -> Unit,
) {
    val doc = ready.document
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    // Ayar okunmadan çizilmez; yoksa önce yanlış görünüm açılır.
    val pageTurn = settings.pdfPageTurn.collectAsStateWithLifecycle(initialValue = null).value ?: return
    val twoPages by settings.twoPagesLandscape.collectAsStateWithLifecycle(initialValue = true)
    val volumeKeys by settings.volumeKeys.collectAsStateWithLifecycle(initialValue = true)
    val marks by remember(bookId) { annotations.observe(bookId) }.collectAsStateWithLifecycle(initialValue = emptyList())

    val nav = remember(doc) { PdfNavigator(ready.initialPage, ready.initialFraction) }
    var chromeVisible by rememberSaveable { mutableStateOf(true) }
    var showSettings by remember { mutableStateOf(false) }
    var showMarks by remember { mutableStateOf(false) }
    var newNotePage by remember { mutableStateOf<Int?>(null) }
    var editNote by remember { mutableStateOf<AnnotationEntity?>(null) }
    var wordContext by remember { mutableStateOf<WordContext?>(null) }
    SystemBarsVisibility(chromeVisible)

    val speechSpeed by settings.speechSpeed.collectAsStateWithLifecycle(initialValue = 1.0)
    val speechSource = remember(doc) { PdfSpeech(doc, "pdf:$bookId", ready.title, vm::savePosition) }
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
            Toast.makeText(context, "PDF'in sesli okunması için Android 15 gerekiyor.", Toast.LENGTH_SHORT).show()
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

    fun lookUpWord(page: Int, fx: Float, fy: Float) {
        if (fx !in 0f..1f || fy !in 0f..1f) return
        if (doc is PdfDocument && !doc.hasText) {
            Toast.makeText(context, "PDF'te kelime seçmek için Android 15 gerekiyor.", Toast.LENGTH_SHORT).show()
            return
        }
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            val hit = doc.wordAt(page, fx, fy)
            if (hit == null) {
                Toast.makeText(context, "Burada seçilebilir metin yok.", Toast.LENGTH_SHORT).show()
            } else {
                wordContext = WordContext(hit.word, hit.sentence, "Sayfa ${page + 1}")
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        if (pageTurn == PageTurn.VERTICAL) {
            VerticalPages(
                doc = doc,
                nav = nav,
                mark = mark,
                onSave = vm::savePosition,
                onTap = { chromeVisible = !chromeVisible },
                onScrollStart = { chromeVisible = false },
                onWord = ::lookUpWord,
            )
        } else {
            PagedPages(
                doc = doc,
                nav = nav,
                mark = mark,
                twoPages = twoPages,
                onSave = vm::savePosition,
                onTap = { chromeVisible = !chromeVisible },
                onScrollStart = { chromeVisible = false },
                onWord = ::lookUpWord,
            )
        }

        val bookmarksHere = marks.filter { it.kind == AnnotationKind.BOOKMARK && pageOf(it.locator) == nav.page }
        ReaderChrome(
            visible = chromeVisible,
            title = ready.title,
            currentPage = nav.page,
            pageCount = doc.pageCount,
            bookmarked = bookmarksHere.isNotEmpty(),
            onBack = onBack,
            onSettings = { showSettings = true },
            onMarks = { showMarks = true },
            onToggleBookmark = {
                val page = nav.page
                scope.launch {
                    if (bookmarksHere.isNotEmpty()) {
                        bookmarksHere.forEach { annotations.delete(it) }
                    } else {
                        annotations.add(
                            bookId, AnnotationKind.BOOKMARK, "pdf:$page:0.0", page.toFloat() / doc.pageCount,
                            label = "Sayfa ${page + 1}",
                        )
                    }
                }
            },
            onAddNote = { newNotePage = nav.page },
            onJump = { page -> nav.jump(page, 0f) },
            speechControls = {
                // Çizgi romanda okunacak metin yok.
                if (doc is PdfDocument) ReadAloudControls(readAloud, speech, speechSpeed, onStart = ::readFromHere)
            },
        )
    }

    if (showSettings) {
        ReaderSettingsSheet(settings = settings, kind = ReaderKind.PDF, onDismiss = { showSettings = false })
    }
    if (showMarks) {
        AnnotationsSheet(
            items = marks,
            onOpen = { a ->
                showMarks = false
                pageOf(a.locator)?.let { nav.jump(it.coerceIn(0, doc.pageCount - 1), 0f) }
            },
            onDelete = { a -> scope.launch { annotations.delete(a) } },
            onEditNote = { a -> editNote = a },
            onDismiss = { showMarks = false },
        )
    }
    newNotePage?.let { page ->
        NoteDialog(
            quote = null,
            initial = "",
            onSave = { note ->
                scope.launch {
                    annotations.add(
                        bookId, AnnotationKind.NOTE, "pdf:$page:0.0", page.toFloat() / doc.pageCount,
                        label = "Sayfa ${page + 1}", note = note,
                    )
                }
                newNotePage = null
            },
            onDismiss = { newNotePage = null },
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

/** "pdf:sayfa:oran" konumundan sayfa numarası. */
private fun pageOf(locator: String): Int? =
    locator.split(':').takeIf { it.size == 3 && it[0] == "pdf" }?.get(1)?.toIntOrNull()

/** Kesintisiz dikey kaydırma. */
@OptIn(FlowPreview::class)
@Composable
private fun VerticalPages(
    doc: PagedDocument,
    nav: PdfNavigator,
    mark: SpokenMark?,
    onSave: (page: Int, fraction: Float, progress: Float) -> Unit,
    onTap: () -> Unit,
    onScrollStart: () -> Unit,
    onWord: (page: Int, fx: Float, fy: Float) -> Unit,
) {
    val pageTheme = LocalPageTheme.current
    val filter = pageColorFilter(pageTheme)
    val placeholder = pagePlaceholder(pageTheme)
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val aspects by doc.aspects.collectAsStateWithLifecycle()
    // Jest bloğu uzun ömürlüdür; geri çağrıların güncel hâli kullanılsın.
    val currentOnTap by rememberUpdatedState(onTap)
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

        // Uzun basılan noktadaki kelime: görünen sayfalardan hangisine denk geldiği bulunur.
        fun lookUpWordAt(at: Offset) {
            val item = listState.layoutInfo.visibleItemsInfo
                .firstOrNull { at.y >= it.offset && at.y < it.offset + it.size } ?: return
            val fx = (at.x + hScroll.value) / pageWidthPx
            val fy = (at.y - item.offset) / item.size.toFloat()
            onWord(item.index, fx, fy)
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

        // Görünen sayfaların ±2 komşusunu önceden render et.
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
                        for (i in (last + 1)..(last + 2)) doc.render(i, pageWidthPx)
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
                        onTap = { currentOnTap() },
                        onLongPress = { at -> lookUpWordAt(at) },
                        onDoubleTap = { at -> commitZoom(if (zoom > 1.2f) 1f else 2f, at) },
                    )
                }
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
                    verticalArrangement = Arrangement.spacedBy(PageGap),
                    modifier = Modifier.width(pageWidthDp).fillMaxHeight(),
                ) {
                    items(count = doc.pageCount, key = { it }, contentType = { "page" }) { index ->
                        PdfPage(
                            doc = doc,
                            index = index,
                            widthPx = pageWidthPx,
                            aspect = aspects[index],
                            marks = mark?.on(index).orEmpty(),
                            placeholder = placeholder,
                            filter = filter,
                        )
                    }
                }
            }
        }

    }
}

/**
 * Yatay, sayfa sayfa görünüm. Ekran yataysa ve [twoPages] açıksa iki sayfa yan yana.
 * Kenara dokunma sayfa çevirir; yakınlaştırılmışken tek parmak sayfayı kaydırır.
 */
@Composable
private fun PagedPages(
    doc: PagedDocument,
    nav: PdfNavigator,
    mark: SpokenMark?,
    twoPages: Boolean,
    onSave: (page: Int, fraction: Float, progress: Float) -> Unit,
    onTap: () -> Unit,
    onScrollStart: () -> Unit,
    onWord: (page: Int, fx: Float, fy: Float) -> Unit,
) {
    val pageTheme = LocalPageTheme.current
    val filter = pageColorFilter(pageTheme)
    val placeholder = pagePlaceholder(pageTheme)
    val density = LocalDensity.current
    val aspects by doc.aspects.collectAsStateWithLifecycle()
    val currentOnTap by rememberUpdatedState(onTap)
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

            fun lookUp(at: Offset) {
                val c = Offset(w / 2f, h / 2f)
                val p = (at - c - pan) / zoom + c
                val first = pager.currentPage * per
                val pages = (first until min(first + per, doc.pageCount)).toList()
                var x = (w - pages.sumOf { pageWidth(it).toDouble() }.toFloat()) / 2f
                for (i in pages) {
                    val pw = pageWidth(i)
                    val ph = pw / aspects[i]
                    if (p.x >= x && p.x < x + pw) {
                        onWord(i, (p.x - x) / pw, (p.y - (h - ph) / 2f) / ph)
                        return
                    }
                    x += pw
                }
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
                        // -1: önceki, 1: sonraki, 0: orta
                        fun edge(at: Offset) = when {
                            zoom > 1f -> 0
                            at.x < w * 0.25f -> -1
                            at.x > w * 0.75f -> 1
                            else -> 0
                        }
                        detectTapGestures(
                            onTap = { at -> edge(at).let { if (it == 0) currentOnTap() else turn(it > 0) } },
                            onLongPress = { at -> lookUp(at) },
                            onDoubleTap = { at ->
                                val e = edge(at)
                                if (e != 0) {
                                    // Kenara hızlı iki dokunuş yakınlaştırma değil, iki sayfa çevirmedir.
                                    val target = (pager.targetPage + 2 * e).coerceIn(0, spreads - 1)
                                    scope.launch { pager.animateScrollToPage(target) }
                                } else {
                                    zoomTo(if (zoom > 1.2f) 1f else 2f, at)
                                    renderZoom = zoom
                                }
                            },
                        )
                    },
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
                                    placeholder = placeholder,
                                    filter = filter,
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
    placeholder: androidx.compose.ui.graphics.Color,
    filter: androidx.compose.ui.graphics.ColorFilter?,
) {
    // Anahtar yalnızca sayfa: yakınlaştırınca yeni render gelene kadar eskisi görünür.
    var image by remember(index) { mutableStateOf<ImageBitmap?>(doc.cached(index, widthPx)?.asImageBitmap()) }
    LaunchedEffect(index, widthPx) {
        doc.render(index, widthPx)?.let { image = it.asImageBitmap() }
    }
    Box(
        Modifier
            .fillMaxWidth()
            .aspectRatio(aspect)
            .background(placeholder),
    ) {
        image?.let {
            Image(
                bitmap = it,
                contentDescription = "Sayfa ${index + 1}",
                contentScale = ContentScale.FillBounds,
                colorFilter = filter,
                modifier = Modifier.fillMaxSize(),
            )
        }
        if (marks.isNotEmpty()) {
            Canvas(Modifier.fillMaxSize()) {
                for (box in marks) {
                    drawRect(
                        SpeechTint.copy(alpha = 0.4f),
                        topLeft = Offset(box.left * size.width, box.top * size.height),
                        size = Size(box.width() * size.width, box.height() * size.height),
                    )
                }
            }
        }
    }
}

@Composable
private fun ReaderChrome(
    visible: Boolean,
    title: String,
    currentPage: Int,
    pageCount: Int,
    bookmarked: Boolean,
    onBack: () -> Unit,
    onSettings: () -> Unit,
    onMarks: () -> Unit,
    onToggleBookmark: () -> Unit,
    onAddNote: () -> Unit,
    onJump: (Int) -> Unit,
    speechControls: @Composable () -> Unit,
) {
    var dragging by remember { mutableStateOf<Float?>(null) }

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
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Filled.Palette, contentDescription = "Görünüm ayarları")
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
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    val shown = (dragging?.roundToInt() ?: currentPage) + 1
                    Text(
                        "Sayfa $shown / $pageCount",
                        style = MaterialTheme.typography.labelLarge,
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                    )
                    if (pageCount > 1) {
                        Slider(
                            value = dragging ?: currentPage.toFloat(),
                            onValueChange = { dragging = it },
                            onValueChangeFinished = {
                                dragging?.let { onJump(it.roundToInt()) }
                                dragging = null
                            },
                            valueRange = 0f..(pageCount - 1).toFloat(),
                        )
                    }
                    Box(Modifier.align(Alignment.CenterHorizontally)) { speechControls() }
                }
            }
        }
    }
}
