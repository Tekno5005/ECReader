/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.library

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.tekno5005.ecreader.data.AnnotationEntity
import io.github.tekno5005.ecreader.data.AnnotationKind
import io.github.tekno5005.ecreader.data.AnnotationRepository
import io.github.tekno5005.ecreader.data.LeftoverBook
import io.github.tekno5005.ecreader.data.Leftovers
import io.github.tekno5005.ecreader.ui.components.AppScaffold
import io.github.tekno5005.ecreader.ui.components.BackButton
import io.github.tekno5005.ecreader.ui.components.ConfirmDialog
import io.github.tekno5005.ecreader.ui.components.FittingText
import kotlinx.coroutines.launch

/** Kütüphanede olmayan kitaplardan kalan not, yer imi ve vurgular; yalnızca seçilip onaylananlar silinir. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LeftoverNotesScreen(annotations: AnnotationRepository, onBack: () -> Unit) {
    var loads by remember { mutableIntStateOf(0) }
    /** null = kütüphane taranıyor */
    var leftovers by remember { mutableStateOf<Leftovers?>(null) }
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    LaunchedEffect(loads) {
        leftovers = null
        leftovers = annotations.leftovers()
    }

    AppScaffold(
        topBar = {
            TopAppBar(title = { FittingText("Kalan notlar") }, navigationIcon = { BackButton(onBack) })
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (val found = leftovers) {
                null -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                is Leftovers.Unreachable -> Column(
                    Modifier.align(Alignment.Center).padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Text(
                        "Şu klasörlerin tamamı okunamadı: ${found.folders.joinToString()}.\n\nKitaplar orada duruyor olabilir; notları " +
                            "yanlışlıkla silinmesin diye liste gösterilmiyor. Kart takılı değilse takıp yeniden deneyin; klasör artık " +
                            "yoksa Ayarlar → Klasörler'den kaldırın.",
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { loads++ }) { Text("Yeniden dene") }
                }
                is Leftovers.Found -> if (found.books.isEmpty()) {
                    Text(
                        "Kalan not yok.\n\nKütüphanede olmayan bir kitabın yer imi, notu ya da vurgusu kalırsa burada görünür.",
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.align(Alignment.Center).padding(32.dp),
                    )
                } else {
                    LeftoverList(found.books) { items ->
                        scope.launch {
                            val count = annotations.forget(items)
                            loads++
                            snackbar.showSnackbar("$count kayıt silindi.")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LeftoverList(books: List<LeftoverBook>, onDelete: (List<AnnotationEntity>) -> Unit) {
    var chosen by remember(books) { mutableStateOf(emptySet<String>()) }
    var confirm by remember(books) { mutableStateOf(false) }
    val chosenBooks = books.filter { it.key in chosen }

    Column(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(vertical = 16.dp)) {
            item {
                Text(
                    "Bu kitaplar kütüphanede yok ama kayıtları duruyor. Dosyası silinen, başka yere taşınan, klasörü kaldırılan ya da " +
                        "yalnızca başka cihazınızda olan kitaplar burada görünür. Kitabı yeniden ekleyecekseniz silmeyin; dosya geri " +
                        "gelince notları kendiliğinden bağlanır.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
            item {
                CheckRow("Tümünü seç", chosen.size == books.size, Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) { on ->
                    chosen = if (on) books.map { it.key }.toSet() else emptySet()
                }
            }
            items(books, key = { it.key }) { book ->
                LeftoverRow(book, book.key in chosen) { on -> chosen = if (on) chosen + book.key else chosen - book.key }
            }
        }
        Button(
            enabled = chosenBooks.isNotEmpty(),
            shape = MaterialTheme.shapes.small,
            onClick = { confirm = true },
            modifier = Modifier.fillMaxWidth().padding(16.dp),
        ) {
            Text(if (chosenBooks.isEmpty()) "Silinecek kitabı seçin" else "Seçilenleri sil (${chosenBooks.sumOf { it.items.size }} kayıt)")
        }
    }

    if (confirm) {
        ConfirmDialog(
            title = "Kayıtlar silinsin mi?",
            confirm = "Sil",
            danger = true,
            onConfirm = {
                confirm = false
                onDelete(chosenBooks.flatMap { it.items })
            },
            onDismiss = { confirm = false },
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    "Bu işlem geri alınamaz; kitap sonradan eklense de kayıtları geri gelmez. Eşitlediğiniz diğer cihazlardaki " +
                        "kayıtlara dokunulmaz.",
                    color = MaterialTheme.colorScheme.error,
                )
                chosenBooks.forEach { Text("${it.name()}: ${it.counts()}") }
            }
        }
    }
}

@Composable
private fun LeftoverRow(book: LeftoverBook, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().toggleable(checked, role = Role.Checkbox, onValueChange = onChange)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Spacer(Modifier.width(12.dp))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(book.name(), maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(book.counts(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            // Adı bilinmeyen kitap içeriğinden tanınsın.
            book.items.mapNotNull { it.note ?: it.quote ?: it.label }.filter { it.isNotBlank() }.take(3).forEach {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Kitabın adı; kayda yazılmamışsa parmak izinin başındaki dosya boyutu. */
private fun LeftoverBook.name(): String =
    title ?: listOfNotNull("Adı bilinmeyen kitap", key.substringBefore('-').toLongOrNull()?.let(::formatSize)).joinToString(", ")

private fun LeftoverBook.counts(): String {
    val bookmarks = items.count { it.kind == AnnotationKind.BOOKMARK }
    val notes = items.count { it.kind == AnnotationKind.NOTE }
    val highlights = items.size - bookmarks - notes
    return listOf(bookmarks to "yer imi", notes to "not", highlights to "vurgu")
        .filter { (count, _) -> count > 0 }.joinToString(", ") { (count, name) -> "$count $name" }
}
