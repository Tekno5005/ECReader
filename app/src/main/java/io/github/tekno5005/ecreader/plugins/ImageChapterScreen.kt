/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugins

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import io.github.tekno5005.ecreader.AppContainer
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.data.BookFormat
import io.github.tekno5005.ecreader.language.plural
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.reader.Bar
import io.github.tekno5005.ecreader.reader.PageFrame
import io.github.tekno5005.ecreader.reader.PageInfo
import io.github.tekno5005.ecreader.reader.SystemBarsVisibility
import io.github.tekno5005.ecreader.reader.VolumeKeyPaging
import io.github.tekno5005.ecreader.reader.pdf.PageSlider
import io.github.tekno5005.ecreader.reader.pdf.PdfNavigator
import io.github.tekno5005.ecreader.reader.pdf.VerticalPages
import io.github.tekno5005.ecreader.reader.keepScreenOnWhileReading
import io.github.tekno5005.ecreader.reader.readerBackground
import io.github.tekno5005.ecreader.reader.themeAroundPage
import io.github.tekno5005.ecreader.stats.CountReadingTime
import io.github.tekno5005.ecreader.ui.components.BackButton
import io.github.tekno5005.ecreader.ui.components.ChapterSheet
import io.github.tekno5005.ecreader.ui.theme.LocalPageTheme
import io.github.tekno5005.ecreader.ui.theme.LocalUiTheme
import io.github.tekno5005.ecreader.ui.theme.OnPage
import io.github.tekno5005.ecreader.vocabulary.SavedWords

/** Resimli bölüm: çizgi roman okuyucusunun dikey görünümü, sayfalar arasında boşluk olmadan. */
@Composable
fun ImageChapterScreen(
    container: AppContainer,
    pkg: String,
    novelUrl: String,
    index: Int,
    /** Bölümün metin olduğu anlaşıldı. */
    onText: () -> Unit,
    onNavigate: (Int) -> Unit,
    onBack: () -> Unit,
) {
    val vm: ImageChapterViewModel = viewModel(factory = ImageChapterViewModel.factory(container, pkg, novelUrl, index))
    val state = vm.state
    LaunchedEffect(state) { if (state == ImageChapterState.Text) onText() }

    val pages = (state as? ImageChapterState.Ready)?.document
    val nav = remember(pages) { PdfNavigator(0, 0f) }
    var chromeVisible by rememberSaveable { mutableStateOf(true) }
    val screen = container.settings.readingScreen.collectAsStateWithLifecycle(initialValue = null).value ?: return
    // Bölüm, dosyadan açılan çizgi romanla aynı renk ayarına uyar (bkz. SettingsRepository.pageColors).
    val pageColors = container.settings.pageColors.collectAsStateWithLifecycle(initialValue = null).value ?: return
    val pageTheme = pageColors.getValue(BookFormat.CBZ).mode ?: LocalPageTheme.current
    val around = themeAroundPage(pageTheme, LocalUiTheme.current)
    SystemBarsVisibility(chromeVisible, screen)
    if (pages != null) CountReadingTime(container.readingTimer)
    val volumeKeys by container.settings.volumeKeys.collectAsStateWithLifecycle(initialValue = true)
    VolumeKeyPaging(enabled = volumeKeys && pages != null) { forward ->
        chromeVisible = false
        nav.turn(forward)
    }

    fun open(chapter: Int) {
        vm.leave()
        onNavigate(chapter)
    }
    var showChapters by remember { mutableStateOf(false) }
    if (showChapters) {
        ChapterSheet(string(R.string.chapters), vm.novel?.chapters.orEmpty().map { it.title }, index, onOpen = { if (it != index) open(it) }, onDismiss = { showChapters = false })
    }

    // Sayfalar gelmeden görünen yazılar arayüzün renklerindedir, zemin de öyle.
    val behind = if (pages != null) around else LocalUiTheme.current
    Box(Modifier.fillMaxSize().background(readerBackground(behind)).keepScreenOnWhileReading(container.settings)) {
        when (state) {
            is ImageChapterState.Ready -> PageFrame(
                screen,
                info = PageInfo(vm.novel?.chapters?.getOrNull(index)?.title.orEmpty(), nav.page + 1, state.document.pageCount),
                theme = around,
                paper = readerBackground(around),
            ) {
                CompositionLocalProvider(LocalPageTheme provides pageTheme) {
                    VerticalPages(
                        doc = state.document,
                        nav = nav,
                        mark = null,
                        savedWords = SavedWords.NONE,
                        onSave = { _, _, _ -> },
                        onTap = { chromeVisible = !chromeVisible },
                        onScrollStart = { chromeVisible = false },
                        onTextPress = { false },
                        gap = 0.dp,
                    )
                }
            }
            is ImageChapterState.Error -> Message {
                Text(state.message, color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                OutlinedButton(shape = MaterialTheme.shapes.small, onClick = vm::load) { Text(string(R.string.try_again)) }
            }
            is ImageChapterState.Preparing -> Message {
                CircularProgressIndicator()
                Text(
                    if (state.total > 0) plural(R.plurals.pages_ready, state.total, state.done, state.total) else string(R.string.chapter_preparing),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            ImageChapterState.Text -> Unit
        }

        val chapters = vm.novel?.chapters.orEmpty()
        val bars = chromeVisible || pages == null
        Bar(bars, top = true) {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack)
                Text(
                    chapters.getOrNull(index)?.title.orEmpty(),
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        Bar(bars, top = false) {
            Column(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 8.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                if (pages != null) PageSlider(nav.page, pages.pageCount, onJump = { nav.jump(it, 0f) })
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    OutlinedButton(shape = MaterialTheme.shapes.small, enabled = index > 0, onClick = { open(index - 1) }) {
                        Text(string(R.string.previous))
                    }
                    OutlinedButton(shape = MaterialTheme.shapes.small, enabled = chapters.isNotEmpty(), onClick = { showChapters = true }) {
                        Text(string(R.string.chapters))
                    }
                    OutlinedButton(
                        shape = MaterialTheme.shapes.small,
                        enabled = index + 1 < chapters.size,
                        onClick = { open(index + 1) },
                    ) { Text(string(R.string.next)) }
                }
            }
        }
    }
}

@Composable
private fun Message(content: @Composable () -> Unit) = OnPage {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp)) { content() }
    }
}
