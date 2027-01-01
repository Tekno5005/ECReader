/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.data.BookEntity
import io.github.tekno5005.ecreader.data.LibraryBook
import io.github.tekno5005.ecreader.language.plural
import io.github.tekno5005.ecreader.language.string
import java.io.File

private val PlaceholderColors = listOf(
    Color(0xFF7A4E2D), Color(0xFF3E5C76), Color(0xFF5B6E3A),
    Color(0xFF7D3C4A), Color(0xFF4B4A6B), Color(0xFF6B5B3E),
)

/**
 * Kapak varsa resmi, yoksa başlıklı renkli bir kart gösterir (2:3 oran).
 *
 * @param badge köşedeki yazı; null = yok
 * @param titled kapağı olmayanın başlığı yazılsın mı; küçük kapakta okunmaz
 */
@Composable
fun BookCover(book: BookEntity, modifier: Modifier = Modifier, badge: String? = null, titled: Boolean = true) {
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
                if (titled) {
                    Text(
                        book.title,
                        color = Color.White.copy(alpha = 0.92f),
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 5,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (badge != null) CoverBadge(badge, Modifier.align(Alignment.TopEnd).padding(4.dp))
    }
}

private const val STACK_STEP = 0.08f

/** Arkadaki kapakların görünürlüğü, önden arkaya. */
private val StackFade = listOf(0.75f, 0.55f, 0.35f)

/** Serinin kapağı: ilk kitap önde, sonrakiler arkasında sağ üste kayar ve giderek soluklaşır. */
@Composable
fun SeriesCover(series: LibraryEntry.Series, modifier: Modifier = Modifier, badge: String? = null, titled: Boolean = true) {
    val books = listOf(series.cover) + series.books.drop(1).map { it.book }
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
        BookCover(books[0], cover.align(Alignment.BottomStart), titled = titled)
        // Köşe arkadaki kapağın üstündedir; öndekinin başlığı kapanmaz.
        if (badge != null) CoverBadge(badge, Modifier.align(Alignment.TopEnd).padding(4.dp))
    }
}

private const val GRID_SLOTS = 2

/** Liste görünümündeki rafta bir kitaba ayrılan en az genişlik. */
private val ShelfSlot = 48.dp

/** Izgarada raf: iki katlı kitaplık. Boşluklarla birlikte kitap kapağı kadar yer tutar (2:3 oran). */
@Composable
private fun ShelfCover(shelf: LibraryEntry.Shelf) {
    Column {
        ShelfBoard(shelf.items.take(GRID_SLOTS), GRID_SLOTS)
        ShelfBoard(shelf.items.drop(GRID_SLOTS).take(GRID_SLOTS), GRID_SLOTS)
    }
}

/** Listede raf: genişliğe sığdığı kadar kitabın dizildiği tek kat. */
@Composable
fun ShelfRow(shelf: LibraryEntry.Shelf, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier) {
        val slots = (maxWidth / ShelfSlot).toInt()
        ShelfBoard(shelf.items.take(slots), slots)
    }
}

/** Kitapların üstünde durduğu raf tahtası; [slots] kitaplık yerin kalanı boş görünür. */
@Composable
private fun ShelfBoard(items: List<LibraryEntry.Readable>, slots: Int) {
    Column(Modifier.background(MaterialTheme.colorScheme.surfaceVariant)) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 5.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            items.forEach { BookCover(it.cover, Modifier.weight(1f), titled = false) }
            repeat(slots - items.size) { Spacer(Modifier.weight(1f).aspectRatio(2f / 3f)) }
        }
        Box(Modifier.fillMaxWidth().height(4.dp).background(MaterialTheme.colorScheme.outline))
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
fun BookGridItem(item: LibraryBook, onClick: () -> Unit, onLongClick: () -> Unit, modifier: Modifier = Modifier) =
    ReadableGridItem(item.book.title, item.progress, string(R.string.book_actions), onClick, onLongClick, modifier) {
        BookCover(item.book, Modifier.fillMaxWidth(), item.book.format.name)
    }

/** Kapak ızgarasında seri: kitap gibi durur, kapakları üst üstedir ve köşesinde kitap sayısı yazar. */
@Composable
fun SeriesGridItem(series: LibraryEntry.Series, onClick: () -> Unit, onLongClick: () -> Unit) =
    ReadableGridItem(series.title, series.progress, string(R.string.series_actions), onClick, onLongClick) {
        SeriesCover(series, Modifier.fillMaxWidth(), plural(R.plurals.book_count, series.books.size, series.books.size))
    }

@Composable
private fun ReadableGridItem(
    title: String,
    progress: Float,
    longClickLabel: String,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    cover: @Composable () -> Unit,
) {
    Column(modifier.combinedClickable(onLongClickLabel = longClickLabel, onLongClick = onLongClick, onClick = onClick)) {
        cover()
        ProgressBar(progress, Modifier.padding(top = 4.dp))
        Text(
            title,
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
    Column(Modifier.clickable(onClickLabel = string(R.string.open_shelf), onClick = onClick)) {
        ShelfCover(shelf)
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
        plural(R.plurals.book_count, shelf.items.sumOf { it.books.size }, shelf.items.sumOf { it.books.size }),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}
