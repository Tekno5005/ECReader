/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.tekno5005.ecreader.data.BookEntity
import java.io.File

private val PlaceholderColors = listOf(
    Color(0xFF7A4E2D), Color(0xFF3E5C76), Color(0xFF5B6E3A),
    Color(0xFF7D3C4A), Color(0xFF4B4A6B), Color(0xFF6B5B3E),
)

/**
 * Kapak varsa resmi, yoksa başlıklı renkli bir kart gösterir (2:3 oran).
 *
 * @param badge köşedeki yazı; null = yok
 */
@Composable
fun BookCover(book: BookEntity, modifier: Modifier = Modifier, badge: String? = null) {
    Box(modifier.aspectRatio(2f / 3f).clip(RectangleShape)) {
        if (book.coverPath != null) {
            AsyncImage(
                model = File(book.coverPath),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize(),
            )
        } else {
            val color = PlaceholderColors[(book.title.hashCode() and Int.MAX_VALUE) % PlaceholderColors.size]
            Box(
                Modifier.matchParentSize().background(color).padding(10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    book.title,
                    color = Color.White.copy(alpha = 0.92f),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 5,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (badge != null) CoverBadge(badge, Modifier.align(Alignment.TopEnd).padding(4.dp))
    }
}

private const val STACK_STEP = 0.08f

/** Arkadaki kapakların görünürlüğü, önden arkaya. */
private val StackFade = listOf(0.75f, 0.55f, 0.35f)

/** Rafın kapağı: ilk kitap önde, sonrakiler arkasında sağ üste kayar ve giderek soluklaşır. */
@Composable
fun CoverStack(books: List<BookEntity>, modifier: Modifier = Modifier) {
    val behind = minOf(books.size - 1, StackFade.size)
    val cover = Modifier.fillMaxWidth(1f - STACK_STEP * behind)
    Box(modifier.aspectRatio(2f / 3f)) {
        for (i in behind downTo 1) {
            val shift = 2f * i / behind
            BookCover(
                books[i],
                // Zemin, soluk kapağın altından daha arkadakinin görünmesini önler.
                cover.align(BiasAlignment(shift - 1f, 1f - shift)).background(MaterialTheme.colorScheme.background).alpha(StackFade[i - 1]),
            )
        }
        BookCover(books[0], cover.align(Alignment.BottomStart))
    }
}

@Composable
private fun CoverBadge(text: String, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = Color.Black.copy(alpha = 0.55f),
        shape = RectangleShape,
    ) {
        Text(
            text,
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
        )
    }
}

@Composable
private fun ProgressBar(progress: Float, modifier: Modifier = Modifier) {
    if (progress > 0f) {
        LinearProgressIndicator(
            progress = { progress.coerceIn(0f, 1f) },
            modifier = modifier.fillMaxWidth().height(3.dp),
        )
    }
}

/** Dokununca açar, uzun basınca kartı (işlemleri) gösterir. */
@Composable
fun BookGridItem(book: BookEntity, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier) =
    ReadableGridItem(book, book.format.name, book.progress, "Kitap işlemleri", onClick, onLongClick, modifier)

/** Kapak ızgarasında seri: tek kitap gibi durur, köşesinde kitap sayısı yazar. */
@Composable
fun SeriesGridItem(series: LibraryEntry.Series, onClick: () -> Unit, onLongClick: () -> Unit) =
    ReadableGridItem(series.cover, "${series.books.size} kitap", series.progress, "Seri işlemleri", onClick, onLongClick)

@Composable
private fun ReadableGridItem(
    cover: BookEntity,
    badge: String,
    progress: Float,
    longClickLabel: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier.combinedClickable(onLongClickLabel = longClickLabel, onLongClick = onLongClick, onClick = onClick)) {
        BookCover(cover, Modifier.fillMaxWidth(), badge)
        ProgressBar(progress, Modifier.padding(top = 4.dp))
        Text(
            cover.title,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** Kapak ızgarasında raf. */
@Composable
fun ShelfGridItem(shelf: LibraryEntry.Shelf, onClick: () -> Unit) {
    Column(Modifier.clickable(onClickLabel = "Rafı aç", onClick = onClick)) {
        CoverStack(shelf.items.map { it.cover }, Modifier.fillMaxWidth())
        Text(
            shelf.title,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
        BookCount(shelf)
    }
}

@Composable
fun BookCount(shelf: LibraryEntry.Shelf) {
    Text(
        "${shelf.items.sumOf { it.books.size }} kitap",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
