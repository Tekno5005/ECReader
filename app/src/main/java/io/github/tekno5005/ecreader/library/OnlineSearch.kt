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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.tekno5005.ecreader.online.CoverSize
import io.github.tekno5005.ecreader.online.OnlineBook
import io.github.tekno5005.ecreader.online.OnlineBooks
import io.github.tekno5005.ecreader.online.OnlineException
import io.github.tekno5005.ecreader.ui.components.ConfirmDialog
import kotlinx.coroutines.launch
import java.io.File

private sealed interface SearchState {
    data object Idle : SearchState
    data object Searching : SearchState
    class Failed(val message: String) : SearchState
    class Found(val books: List<OnlineBook>) : SearchState
}

/**
 * Kitabı Open Library'de arar. "Ara"ya basılmadan hiçbir şey gönderilmez; seçilen sonuç [onPick] ile döner, kitaba
 * burada bir şey yazılmaz.
 */
@Composable
fun OnlineSearchDialog(
    online: OnlineBooks,
    startTitle: String,
    startAuthor: String,
    onPick: (book: OnlineBook, cover: File?) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by rememberSaveable { mutableStateOf(startTitle) }
    var author by rememberSaveable { mutableStateOf(startAuthor) }
    var state by remember { mutableStateOf<SearchState>(SearchState.Idle) }
    /** Kapağı indirilen sonuç. */
    var picking by remember { mutableStateOf<OnlineBook?>(null) }
    var pickError by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val keyboard = LocalSoftwareKeyboardController.current

    fun search() {
        keyboard?.hide()
        pickError = null
        state = SearchState.Searching
        scope.launch {
            state = try {
                SearchState.Found(online.search(title, author))
            } catch (e: OnlineException) {
                SearchState.Failed(e.message.orEmpty())
            }
        }
    }

    fun pick(book: OnlineBook) {
        pickError = null
        picking = book
        scope.launch {
            try {
                onPick(book, book.coverId?.let { online.cover(it, CoverSize.LIBRARY) })
            } catch (e: OnlineException) {
                pickError = e.message
            }
            picking = null
        }
    }

    ConfirmDialog(
        title = "İnternetten bul",
        confirm = "Ara",
        enabled = title.isNotBlank() && state != SearchState.Searching && picking == null,
        onConfirm = { search() },
        onDismiss = onDismiss,
    ) {
        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(title, { title = it }, label = { Text("Başlık ya da ISBN") }, maxLines = 3)
                    OutlinedTextField(author, { author = it }, label = { Text("Yazar (boş kalabilir)") }, singleLine = true)
                    Text(
                        "\u201cAra\u201dya basınca yalnızca bu iki kutuda yazan, Open Library'ye (openlibrary.org) gönderilir; " +
                            "kapaklar da oradan iner. Her internet sitesi gibi telefonunuzun IP adresini görür.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            when (val current = state) {
                SearchState.Idle -> Unit
                SearchState.Searching -> item {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                }
                is SearchState.Failed -> item { ErrorText(current.message) }
                is SearchState.Found -> {
                    item {
                        Text(
                            if (current.books.isEmpty()) {
                                "Sonuç yok. Yazarı silip ya da başlığı kısaltıp yeniden deneyin. Kitabın arkasındaki ISBN de yazılabilir."
                            } else {
                                "Kitabınıza dokunun; kaydetmeden önce değişiklikleri görürsünüz."
                            },
                        )
                    }
                    pickError?.let { message -> item { ErrorText(message) } }
                    items(current.books) { book ->
                        ResultRow(online, book, loading = book === picking, enabled = picking == null) { pick(book) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ErrorText(message: String) = Text(message, color = MaterialTheme.colorScheme.error)

@Composable
private fun ResultRow(online: OnlineBooks, book: OnlineBook, loading: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier.fillMaxWidth().clickable(enabled, onClickLabel = "Bu kitabı seç", onClick = onClick).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ResultCover(online, book.coverId)
        Column(Modifier.weight(1f)) {
            Text(book.title, style = MaterialTheme.typography.titleSmall, maxLines = 3, overflow = TextOverflow.Ellipsis)
            book.author?.let {
                Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            val detail = listOfNotNull(book.published, "kapak yok".takeIf { book.coverId == null }).joinToString(", ")
            if (detail.isNotEmpty()) {
                Text(detail, style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
        if (loading) CircularProgressIndicator(Modifier.size(24.dp))
    }
}

@Composable
private fun ResultCover(online: OnlineBooks, coverId: Long?) {
    val file by produceState<File?>(null, coverId) {
        value = try {
            coverId?.let { online.cover(it, CoverSize.LIST) }
        } catch (e: OnlineException) {
            null // Yerinde simge kalır; sonuç seçilirse kapağın hatası yazıyla görünür.
        }
    }
    Box(
        Modifier.width(56.dp).aspectRatio(2f / 3f).background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null, tint = MaterialTheme.colorScheme.outline)
        file?.let {
            AsyncImage(model = it, contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.matchParentSize())
        }
    }
}
