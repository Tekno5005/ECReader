/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.library

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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

/** Kapak varsa resmi, yoksa başlıklı renkli bir kart gösterir (2:3 oran). */
@Composable
fun BookCover(book: BookEntity, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(6.dp)
    Box(modifier.aspectRatio(2f / 3f).clip(shape)) {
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
        FormatBadge(book, Modifier.align(Alignment.TopEnd).padding(4.dp))
    }
}

@Composable
private fun FormatBadge(book: BookEntity, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = Color.Black.copy(alpha = 0.55f),
        shape = RoundedCornerShape(4.dp),
    ) {
        Text(
            book.format.name,
            color = Color.White,
            style = MaterialTheme.typography.labelSmall,
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
        )
    }
}

@Composable
private fun ProgressBar(book: BookEntity, modifier: Modifier = Modifier) {
    if (book.progress > 0f) {
        LinearProgressIndicator(
            progress = { book.progress.coerceIn(0f, 1f) },
            modifier = modifier.fillMaxWidth().height(3.dp),
        )
    }
}

@Composable
fun BookGridItem(book: BookEntity, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.clickable(onClick = onClick)) {
        BookCover(book, Modifier.fillMaxWidth())
        ProgressBar(book, Modifier.padding(top = 4.dp))
        Text(
            book.title,
            style = MaterialTheme.typography.bodySmall,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

@Composable
fun BookListItem(book: BookEntity, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BookCover(book, Modifier.width(48.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(book.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(book.author, book.format.name, formatSize(book.sizeBytes)).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            ProgressBar(book)
        }
    }
}

private fun formatSize(bytes: Long): String? = when {
    bytes <= 0 -> null
    bytes < 1024 * 1024 -> "%.0f KB".format(bytes / 1024.0)
    else -> "%.1f MB".format(bytes / (1024.0 * 1024.0))
}
