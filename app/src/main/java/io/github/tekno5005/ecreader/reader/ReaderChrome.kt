/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.CollectionsBookmark
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.ui.components.BackButton

/** Okuyucuların üst ve alt çubuğu; sayfanın üstünde birlikte açılıp kapanırlar. [bottom] alt çubuğun içidir. */
@Composable
fun ReaderChrome(
    visible: Boolean,
    title: String,
    bookmarked: Boolean,
    settingsIcon: ImageVector,
    onBack: () -> Unit,
    onToggleBookmark: () -> Unit,
    onAddNote: () -> Unit,
    onMarks: () -> Unit,
    onSettings: () -> Unit,
    onShare: () -> Unit,
    /** null: kitabın içindekiler listesi gösterilmez. */
    onToc: (() -> Unit)? = null,
    bottom: @Composable ColumnScope.() -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        Bar(visible, top = true) {
            Row(Modifier.fillMaxWidth().statusBarsPadding().padding(4.dp), verticalAlignment = Alignment.CenterVertically) {
                BackButton(onBack)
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
                        contentDescription = if (bookmarked) string(R.string.remove_bookmark) else string(R.string.add_bookmark),
                    )
                }
                IconButton(onClick = onAddNote) { Icon(Icons.AutoMirrored.Filled.NoteAdd, contentDescription = string(R.string.add_note)) }
                IconButton(onClick = onMarks) {
                    Icon(Icons.Filled.CollectionsBookmark, contentDescription = string(R.string.bookmarks_and_notes))
                }
                if (onToc != null) {
                    IconButton(onClick = onToc) { Icon(Icons.AutoMirrored.Filled.List, contentDescription = string(R.string.contents)) }
                }
                IconButton(onClick = onSettings) { Icon(settingsIcon, contentDescription = string(R.string.look_settings)) }
            }
        }
        Bar(visible, top = false) {
            Row(
                Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, content = bottom)
                // Üst çubukta değil: dar ekranda (kapalı katlanabilir) oradaki düğmeler kitabın adına yer bırakmazdı.
                IconButton(onClick = onShare) { Icon(Icons.Filled.Share, contentDescription = string(R.string.share_book)) }
            }
        }
    }
}

/** Ekranın üst ([top]) ya da alt kenarından kayarak gelen çubuk. */
@Composable
internal fun BoxScope.Bar(visible: Boolean, top: Boolean, content: @Composable () -> Unit) {
    val side = if (top) -1 else 1
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically { side * it },
        exit = fadeOut() + slideOutVertically { side * it },
        modifier = Modifier.align(if (top) Alignment.TopCenter else Alignment.BottomCenter),
    ) {
        Surface(tonalElevation = 3.dp, shadowElevation = 3.dp, content = content)
    }
}
