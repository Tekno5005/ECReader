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
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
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
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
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
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.reader.ReaderSettingsSheet
import io.github.tekno5005.ecreader.reader.SystemBarsVisibility
import io.github.tekno5005.ecreader.reader.WordSheet
import io.github.tekno5005.ecreader.reader.pageColorFilter
import io.github.tekno5005.ecreader.reader.pagePlaceholder
import io.github.tekno5005.ecreader.reader.readerBackground
import io.github.tekno5005.ecreader.settings.SettingsRepository
import io.github.tekno5005.ecreader.settings.ThemeMode
import io.github.tekno5005.ecreader.ui.theme.LocalPageTheme
import io.github.tekno5005.ecreader.vocabulary.WordContext
import io.github.tekno5005.ecreader.vocabulary.WordService
import io.github.tekno5005.ecreader.ui.theme.LocalUiTheme
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

private const val MAX_ZOOM = 4f
private val PageGap = 6.dp

@Composable
fun PdfReaderScreen(
    vm: PdfReaderViewModel,
    bookId: Long,
    settings: SettingsRepository,
    words: WordService,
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
            is PdfUiState.Ready -> PdfPages(s, vm, bookId, settings, words, onBack)
        }
    }
}

@OptIn(FlowPreview::class)
@Composable
private fun PdfPages(
    ready: PdfUiState.Ready,
    vm: PdfReaderViewModel,
    bookId: Long,
    settings: SettingsRepository,
    words: WordService,
    onBack: () -> Unit,
) {
    val doc = ready.document
    val context = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val pageTheme = LocalPageTheme.current
    val filter = pageColorFilter(pageTheme)
    val placeholder = pagePlaceholder(pageTheme)
    val density = LocalDensity.current
    val scope = rememberCoroutineScope()
    val aspects by doc.aspects.collectAsStateWithLifecycle()

    var chromeVisible by rememberSaveable { mutableStateOf(true) }
    var showSettings by remember { mutableStateOf(false) }
    var wordContext by remember { mutableStateOf<WordContext?>(null) }
    val themeMode by settings.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
    SystemBarsVisibility(chromeVisible)

    // Kalıcı yakınlaştırma: sayfalar gerçekten bu genişlikte yerleşir ve render edilir.
    var zoom by rememberSaveable { mutableFloatStateOf(1f) }
    // Parmaklar ekrandayken anlık önizleme ölçeği; bırakınca [zoom]'a işlenir.
    var gestureZoom by remember { mutableFloatStateOf(1f) }
    var pivot by remember { mutableStateOf(Offset.Zero) }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val viewportWidthPx = constraints.maxWidth
        val pageWidthPx = (viewportWidthPx * zoom).roundToInt()
        val pageWidthDp = with(density) { pageWidthPx.toDp() }

        val listState = rememberLazyListState(
            initialFirstVisibleItemIndex = ready.initialPage,
            initialFirstVisibleItemScrollOffset =
                (ready.initialFraction * viewportWidthPx / aspects[ready.initialPage]).roundToInt(),
        )
        val hScroll = rememberScrollState()

        fun commitZoom(target: Float, focus: Offset) {
            val newZoom = target.coerceIn(1f, MAX_ZOOM)
            val ratio = newZoom / zoom
            gestureZoom = 1f
            if (abs(ratio - 1f) < 0.01f) return
            val first = listState.firstVisibleItemIndex
            val firstOffset = listState.firstVisibleItemScrollOffset
            val newV = (firstOffset + focus.y) * ratio - focus.y
            val newH = (hScroll.value + focus.x) * ratio - focus.x
            zoom = newZoom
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
            if (fx !in 0f..1f) return
            if (!PdfText.supported) {
                Toast.makeText(context, "PDF'te kelime seçmek için Android 15 gerekiyor.", Toast.LENGTH_SHORT).show()
                return
            }
            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
            scope.launch {
                val hit = doc.wordAt(item.index, fx, fy)
                if (hit == null) {
                    Toast.makeText(context, "Burada seçilebilir metin yok.", Toast.LENGTH_SHORT).show()
                } else {
                    wordContext = WordContext(hit.word, hit.sentence, "Sayfa ${item.index + 1}")
                }
            }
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
            snapshotFlow { listState.firstVisibleItemIndex to listState.firstVisibleItemScrollOffset }
                .distinctUntilChanged()
                .debounce(800)
                .collect { currentPosition()?.let { (p, f, pr) -> vm.savePosition(p, f, pr) } }
        }
        LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
            currentPosition()?.let { (p, f, pr) -> vm.savePosition(p, f, pr) }
        }

        // Kaydırmaya başlayınca menüleri gizle.
        LaunchedEffect(listState) {
            snapshotFlow { listState.isScrollInProgress }
                .filter { it }
                .collect { chromeVisible = false }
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
                .pointerInput(Unit) {
                    // İki parmak: yakınlaştırma. Initial geçişinde tüketilir ki liste kaymasın.
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        var pinching = false
                        do {
                            val event = awaitPointerEvent(PointerEventPass.Initial)
                            if (event.changes.count { it.pressed } >= 2) {
                                if (!pinching) {
                                    pinching = true
                                    pivot = event.calculateCentroid(useCurrent = true)
                                }
                                gestureZoom = (gestureZoom * event.calculateZoom())
                                    .coerceIn(1f / zoom, MAX_ZOOM / zoom)
                                event.changes.forEach { it.consume() }
                            }
                        } while (event.changes.any { it.pressed })
                        if (pinching) commitZoom(zoom * gestureZoom, pivot)
                    }
                }
                // Genişlik değişince (yakınlaştırma, katlama) yeniden kurulur; uzun basma hesabı güncel kalsın.
                .pointerInput(pageWidthPx) {
                    detectTapGestures(
                        onTap = { chromeVisible = !chromeVisible },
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
                            placeholder = placeholder,
                            filter = filter,
                        )
                    }
                }
            }
        }

        ReaderChrome(
            visible = chromeVisible,
            title = ready.title,
            listState = listState,
            pageCount = doc.pageCount,
            onBack = onBack,
            onSettings = { showSettings = true },
            onJump = { page -> scope.launch { listState.scrollToItem(page) } },
        )

        if (showSettings) {
            ReaderSettingsSheet(
                themeMode = themeMode,
                onThemeChange = { scope.launch { settings.setThemeMode(it) } },
                fontSize = null,
                onFontSizeChange = {},
                onDismiss = { showSettings = false },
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
}

@Composable
private fun PdfPage(
    doc: PdfDocument,
    index: Int,
    widthPx: Int,
    aspect: Float,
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
    }
}

@Composable
private fun ReaderChrome(
    visible: Boolean,
    title: String,
    listState: LazyListState,
    pageCount: Int,
    onBack: () -> Unit,
    onSettings: () -> Unit,
    onJump: (Int) -> Unit,
) {
    val currentPage by remember { derivedStateOf { listState.firstVisibleItemIndex } }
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
                    IconButton(onClick = onSettings) {
                        Icon(Icons.Filled.Palette, contentDescription = "Tema")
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
                        "$shown / $pageCount",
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
                }
            }
        }
    }
}
