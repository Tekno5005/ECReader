/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.library

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LayersClear
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import io.github.tekno5005.ecreader.data.BookEntity
import io.github.tekno5005.ecreader.data.LibraryBook
import io.github.tekno5005.ecreader.data.ShelfEntity
import io.github.tekno5005.ecreader.data.exists
import io.github.tekno5005.ecreader.online.OnlineBooks
import io.github.tekno5005.ecreader.ui.components.ConfirmDialog
import io.github.tekno5005.ecreader.ui.components.cardBorder
import io.github.tekno5005.ecreader.ui.components.dialogBorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

/** Kart düğmelerinin yaptığı işler. */
class BookActions(
    val open: (LibraryBook) -> Unit,
    val toggleFavorite: (LibraryEntry.Readable) -> Unit,
    val toggleFinished: (LibraryEntry.Readable) -> Unit,
    /** Seri tek kitap gibi rafa girer: herhangi bir kitabı yeter. */
    val shelves: (LibraryBook) -> Unit,
    val series: (LibraryBook) -> Unit,
    val openSeries: (LibraryEntry.Series) -> Unit,
    val editSeries: (LibraryEntry.Series) -> Unit,
    val dissolveSeries: (LibraryEntry.Series) -> Unit,
    val shareSeries: (LibraryEntry.Series) -> Unit,
    val share: (LibraryBook) -> Unit,
    val remove: (LibraryBook) -> Unit,
    val restore: (LibraryBook) -> Unit,
    val edit: (LibraryBook) -> Unit,
)

/** Kapak, başlık, tür ve boyut, ilerleme çizgisi ve işlem düğmeleri. */
@Composable
fun BookCard(item: LibraryBook, actions: BookActions, modifier: Modifier = Modifier) {
    val book = item.book
    ReadableCard(
        cover = { BookCover(book, it) },
        title = book.title,
        author = book.author,
        detail = listOfNotNull(book.format.name, formatSize(book.sizeBytes)).joinToString(", "),
        clickLabel = "Kitabı aç",
        onClick = { actions.open(item) },
        progress = { DottedProgress(item) },
        buttons = { CardButtons(item, actions) },
        modifier = modifier,
    )
}

/** Seri de kitap kartıyla görünür; dokununca kitapları açılır. */
@Composable
fun SeriesCard(series: LibraryEntry.Series, actions: BookActions, modifier: Modifier = Modifier) {
    ReadableCard(
        cover = { SeriesCover(series, it, titled = false) },
        title = series.title,
        author = series.books.map { it.book.author }.distinct().singleOrNull(),
        detail = "Seri, ${series.books.size} kitap",
        clickLabel = "Serinin kitaplarını göster",
        onClick = { actions.openSeries(series) },
        progress = {
            val done = series.books.count { it.isRead }
            val value = series.progress
            val text = if (value > 0f) "$done / ${series.books.size} okundu" else "Başlanmadı"
            DottedProgress(value, atEnd = done == series.books.size, text)
        },
        buttons = { SeriesButtons(series, actions) },
        modifier = modifier,
    )
}

@Composable
private fun ReadableCard(
    cover: @Composable (Modifier) -> Unit,
    title: String,
    author: String?,
    detail: String,
    clickLabel: String,
    onClick: () -> Unit,
    progress: @Composable () -> Unit,
    buttons: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    Card(
        border = cardBorder(),
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.clickable(onClickLabel = clickLabel, onClick = onClick)) {
            Row(Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 12.dp)) {
                cover(Modifier.width(72.dp))
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f).heightIn(min = 108.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    author?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text(
                        detail,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.weight(1f, fill = false))
                    progress()
                }
            }
            buttons()
        }
    }
}

/** Liste görünümünde raf. */
@Composable
fun ShelfCard(shelf: LibraryEntry.Shelf, onClick: () -> Unit) {
    Card(
        border = cardBorder(),
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(
            Modifier.clickable(onClickLabel = "Rafı aç", onClick = onClick).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    shelf.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(14.dp))
                BookCount(shelf)
            }
            ShelfRow(shelf)
        }
    }
}

/** Son sayfasına gelinmiş mi. */
private val BookEntity.atEnd: Boolean
    get() {
        val page = this.page
        val count = this.pageCount
        return if (page != null && count != null) page >= count else progress >= 0.995f
    }

private val LibraryBook.isRead: Boolean get() = finished || book.atEnd

/** Okunmuş kitap, kalınan yer neresi olursa olsun tam sayılır. */
internal val LibraryBook.progress: Float get() = if (isRead) 1f else book.progress.coerceIn(0f, 1f)

/** Kitapların ortalaması. */
internal val LibraryEntry.Series.progress: Float get() = books.map { it.progress }.average().toFloat()

@Composable
internal fun DottedProgress(item: LibraryBook) {
    val book = item.book
    val text = when {
        item.finished -> book.pageCount?.let { "Sayfa $it / $it" } ?: "Okundu"
        book.page != null && book.pageCount != null -> "Sayfa ${book.page} / ${book.pageCount}"
        book.progress > 0f -> "Okunuyor"
        else -> "Başlanmadı"
    }
    DottedProgress(item.progress, item.isRead, text)
}

/** İki ucunda nokta olan ilerleme çizgisi ve okunan sayfa. */
@Composable
private fun DottedProgress(value: Float, atEnd: Boolean, text: String) {
    val active = MaterialTheme.colorScheme.primary
    val track = MaterialTheme.colorScheme.outlineVariant
    Row(
        Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = text },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Canvas(Modifier.weight(1f).height(10.dp)) {
            val radius = 4.dp.toPx()
            val stroke = 3.dp.toPx()
            val y = size.height / 2
            val from = radius
            val to = size.width - radius
            drawLine(track, Offset(from, y), Offset(to, y), stroke, StrokeCap.Round)
            if (value > 0f) drawLine(active, Offset(from, y), Offset(from + (to - from) * value, y), stroke, StrokeCap.Round)
            drawCircle(if (value > 0f) active else track, radius, Offset(from, y))
            // Sondaki nokta son sayfada dolar.
            drawCircle(if (atEnd) active else track, radius, Offset(to, y))
        }
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

@Composable
private fun CardButtons(item: LibraryBook, actions: BookActions) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        val slot = Modifier.weight(1f)
        if (item.hidden) {
            TextButton(onClick = { actions.restore(item) }) {
                Icon(Icons.Filled.Restore, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Kütüphaneye geri al")
            }
            return@Row
        }
        Toggle(
            item.favorite, if (item.favorite) Icons.Filled.Star else Icons.Filled.StarBorder,
            "Favori", slot,
        ) { actions.toggleFavorite(LibraryEntry.Book(item)) }
        Toggle(item.series != null, Icons.Filled.Layers, "Seri", slot) { actions.series(item) }
        Toggle(item.finished, Icons.Filled.DoneAll, "Okundu", slot) { actions.toggleFinished(LibraryEntry.Book(item)) }
        Toggle(item.shelfIds.isNotEmpty(), Icons.Outlined.CollectionsBookmark, "Raflar", slot) { actions.shelves(item) }
        Action(Icons.Filled.Share, "Paylaş", slot) { actions.share(item) }
        Action(Icons.Filled.Delete, "Sil", slot) { actions.remove(item) }
        Action(Icons.Filled.Edit, "Kitap bilgisini düzenle", slot) { actions.edit(item) }
    }
}

@Composable
private fun SeriesButtons(series: LibraryEntry.Series, actions: BookActions) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        val slot = Modifier.weight(1f)
        Toggle(
            series.favorite, if (series.favorite) Icons.Filled.Star else Icons.Filled.StarBorder,
            "Favori", slot,
        ) { actions.toggleFavorite(series) }
        Toggle(series.finished, Icons.Filled.DoneAll, "Okundu", slot) { actions.toggleFinished(series) }
        Toggle(series.books.first().shelfIds.isNotEmpty(), Icons.Outlined.CollectionsBookmark, "Raflar", slot) {
            actions.shelves(series.books.first())
        }
        Action(Icons.Filled.Share, "Seriyi paylaş", slot) { actions.shareSeries(series) }
        Action(Icons.Filled.LayersClear, "Seriyi dağıt", slot) { actions.dissolveSeries(series) }
        Action(Icons.Filled.Edit, "Seriyi düzenle", slot) { actions.editSeries(series) }
    }
}

@Composable
internal fun Toggle(checked: Boolean, icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    IconToggleButton(checked = checked, onCheckedChange = { onClick() }, modifier = modifier) {
        Icon(
            icon,
            contentDescription = label,
            tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun Action(icon: ImageVector, label: String, modifier: Modifier, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private val Turkish = Locale.forLanguageTag("tr")

/** "2,0 MB" */
internal fun formatSize(bytes: Long): String? = when {
    bytes <= 0 -> null
    bytes < 1024 * 1024 -> String.format(Turkish, "%.0f KB", bytes / 1024.0)
    else -> String.format(Turkish, "%.1f MB", bytes / (1024.0 * 1024.0))
}

/** Dosyayı başka bir uygulamayla paylaşır; alıcıya yalnızca bu dosya için okuma izni verilir. */
fun shareBook(context: Context, book: BookEntity) {
    val send = Intent(Intent.ACTION_SEND)
        .setType(book.format.mimeType)
        .putExtra(Intent.EXTRA_STREAM, Uri.parse(book.documentUri))
    share(context, send, book.title)
}

/** Serinin bütün dosyalarını sırasıyla, tek seferde paylaşır. Dosyası bulunamayan kitap varsa hiçbiri gönderilmez. */
suspend fun shareSeries(context: Context, series: LibraryEntry.Series) {
    val books = series.books.map { it.book }
    val missing = try {
        withContext(Dispatchers.IO) { books.count { !context.contentResolver.exists(Uri.parse(it.documentUri)) } }
    } catch (e: SecurityException) {
        Toast.makeText(context, "Seri paylaşılamadı: klasör izni yok.", Toast.LENGTH_SHORT).show()
        return
    }
    if (missing > 0) {
        val text = "$missing kitabın dosyası bulunamadı, seri paylaşılmadı. Kütüphaneyi yenileyin."
        Toast.makeText(context, text, Toast.LENGTH_LONG).show()
        return
    }
    val send = Intent(Intent.ACTION_SEND_MULTIPLE)
        .setType(books.map { it.format.mimeType }.distinct().singleOrNull() ?: "*/*")
        .putParcelableArrayListExtra(Intent.EXTRA_STREAM, books.mapTo(ArrayList()) { Uri.parse(it.documentUri) })
    share(context, send, series.name)
}

private fun share(context: Context, send: Intent, title: String) {
    send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    try {
        context.startActivity(Intent.createChooser(send, title))
    } catch (e: ActivityNotFoundException) {
        Toast.makeText(context, "Paylaşılacak uygulama bulunamadı.", Toast.LENGTH_SHORT).show()
    } catch (e: SecurityException) {
        Toast.makeText(context, "Dosya paylaşılamadı: klasör izni yok.", Toast.LENGTH_SHORT).show()
    }
}

/** Varsayılan yalnızca kütüphaneden kaldırır; dosyayı silmek ayrıca işaretlenir. */
@Composable
fun RemoveBookDialog(item: LibraryBook, onConfirm: (deleteFile: Boolean) -> Unit, onDismiss: () -> Unit) {
    var deleteFile by rememberSaveable(item.id) { mutableStateOf(false) }
    ConfirmDialog(
        title = if (deleteFile) "Dosya silinsin mi?" else "Kütüphaneden kaldırılsın mı?",
        confirm = if (deleteFile) "Dosyayı sil" else "Kaldır",
        danger = deleteFile,
        onConfirm = { onConfirm(deleteFile) },
        onDismiss = onDismiss,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("\u201c${item.book.title}\u201d")
            Text(
                if (deleteFile) {
                    "${item.book.fileName} telefondan kalıcı olarak silinir. Bu işlem geri alınamaz."
                } else {
                    "Dosya telefonda kalır. Kitabı \u201cKaldırılanlar\u201d filtresinden geri alabilirsiniz."
                },
                color = if (deleteFile) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            )
            CheckRow("Dosyayı da telefondan sil", deleteFile) { deleteFile = it }
        }
    }
}

/** Kitap bilgisi kaydedilirken kapağa ne olacağı. */
sealed interface CoverChange {
    data object Keep : CoverChange

    /** Seçilen kapak kalkar, dosyadaki görünür. */
    data object FromFile : CoverChange
    class Chosen(val image: File) : CoverChange
}

@Composable
fun EditBookDialog(
    item: LibraryBook,
    online: OnlineBooks,
    onSave: (title: String, author: String, seriesIndex: Double?, toRead: Boolean, coverHidden: Boolean, cover: CoverChange) -> Unit,
    onDismiss: () -> Unit,
) {
    var title by rememberSaveable(item.id) { mutableStateOf(item.book.title) }
    var author by rememberSaveable(item.id) { mutableStateOf(item.book.author.orEmpty()) }
    var index by rememberSaveable(item.id) { mutableStateOf(formatIndex(item.book.seriesIndex)) }
    var toRead by rememberSaveable(item.id) { mutableStateOf(item.toRead) }
    var coverHidden by rememberSaveable(item.id) { mutableStateOf(item.coverHidden) }
    /** İnternetten seçilen kapağın geçici dosyası. */
    var newCover by rememberSaveable(item.id) { mutableStateOf<String?>(null) }
    var coverFromFile by rememberSaveable(item.id) { mutableStateOf(false) }
    /** İnternetteki bilgi yazılmadan önce kutularda duranlar; null = internetten bilgi alınmadı. */
    var titleBefore by rememberSaveable(item.id) { mutableStateOf<String?>(null) }
    var authorBefore by rememberSaveable(item.id) { mutableStateOf<String?>(null) }
    var searching by rememberSaveable(item.id) { mutableStateOf(false) }
    val indexValid = index.isBlank() || parseIndex(index) != null
    ConfirmDialog(
        title = "Kitap bilgisi",
        confirm = "Kaydet",
        enabled = title.isNotBlank() && indexValid,
        onConfirm = {
            val cover = newCover?.let { CoverChange.Chosen(File(it)) } ?: if (coverFromFile) CoverChange.FromFile else CoverChange.Keep
            onSave(title.trim(), author.trim(), parseIndex(index), toRead, coverHidden, cover)
        },
        onDismiss = onDismiss,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { searching = true }) {
                Icon(Icons.Filled.Search, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("İnternetten bul")
            }
            newCover?.let { path ->
                NewCoverRow(path) {
                    newCover = null
                    coverHidden = item.coverHidden
                }
            }
            if (coverFromFile) Text("Kapak dosyadakine döner.", style = MaterialTheme.typography.bodySmall)
            OutlinedTextField(title, { title = it }, label = { Text("Başlık") }, maxLines = 3)
            KeepOld(titleBefore, title) { title = it }
            OutlinedTextField(author, { author = it }, label = { Text("Yazar") }, singleLine = true)
            KeepOld(authorBefore, author) { author = it }
            OutlinedTextField(
                index, { index = it },
                label = { Text("Raftaki ve serideki sırası") },
                singleLine = true,
                isError = !indexValid,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            )
            CheckRow("Okunacak", toRead) { toRead = it }
            CheckRow("Kapağı gizle", coverHidden) { coverHidden = it }
            Text(
                "Yalnızca kütüphanedeki görünüm değişir, dosyaya dokunulmaz.",
                style = MaterialTheme.typography.bodySmall,
            )
            TextButton(onClick = {
                title = item.originalTitle
                author = item.originalAuthor.orEmpty()
                index = formatIndex(item.originalSeriesIndex)
                newCover = null
                coverFromFile = item.coverChosen
            }) { Text("Dosyadaki bilgiye dön") }
        }
    }
    if (searching) {
        OnlineSearchDialog(
            online = online,
            startTitle = title,
            startAuthor = author,
            onPick = { book, cover ->
                if (titleBefore == null) {
                    titleBefore = title
                    authorBefore = author
                }
                title = book.title
                book.author?.let { author = it }
                if (cover != null) {
                    newCover = cover.path
                    coverFromFile = false
                    coverHidden = false
                }
                searching = false
            },
            onDismiss = { searching = false },
        )
    }
}

/** Kaydedilmeyi bekleyen kapak. */
@Composable
private fun NewCoverRow(path: String, onUndo: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AsyncImage(
            model = File(path),
            contentDescription = "Yeni kapak",
            contentScale = ContentScale.Crop,
            modifier = Modifier.width(72.dp).aspectRatio(2f / 3f),
        )
        Column {
            Text("Yeni kapak")
            TextButton(onClick = onUndo) { Text("Eskisi kalsın") }
        }
    }
}

/** İnternetten gelen bilgi [before] yerine geçtiyse eskisini gösterir; dokununca geri yazar. */
@Composable
private fun KeepOld(before: String?, now: String, onKeep: (String) -> Unit) {
    if (before == null || before == now) return
    TextButton(onClick = { onKeep(before) }) {
        Text(
            if (before.isBlank()) "Eskisi kalsın (boş)" else "Eskisi kalsın: $before",
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private fun parseIndex(text: String): Double? = text.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it.isFinite() }

/** 1.0 -> "1", 2.5 -> "2,5" */
private fun formatIndex(index: Double?): String = index?.toString().orEmpty().removeSuffix(".0").replace('.', ',')

@Composable
fun ShelvesDialog(
    item: LibraryBook,
    shelves: List<ShelfEntity>,
    onToggle: (ShelfEntity, Boolean) -> Unit,
    onCreate: (String) -> Unit,
    onDeleteShelf: (ShelfEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var confirm by remember { mutableStateOf<ShelfEntity?>(null) }
    AlertDialog(
        modifier = Modifier.dialogBorder(),
        onDismissRequest = onDismiss,
        title = { Text("Raflar") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (shelves.isEmpty()) Text("Henüz raf yok. Aşağıdan bir raf oluşturun.")
                LazyColumn(Modifier.heightIn(max = 280.dp)) {
                    items(shelves, key = { it.id }) { shelf ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CheckRow(shelf.name, shelf.id in item.shelfIds, Modifier.weight(1f)) { onToggle(shelf, it) }
                            IconButton(onClick = { confirm = shelf }) {
                                Icon(Icons.Filled.Delete, contentDescription = "${shelf.name} rafını sil")
                            }
                        }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        name, { name = it },
                        label = { Text("Yeni raf") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = {
                            onCreate(name.trim())
                            name = ""
                        },
                        enabled = name.isNotBlank(),
                    ) { Icon(Icons.Filled.Add, contentDescription = "Rafı oluştur ve kitabı ekle") }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Tamam") } },
    )
    confirm?.let { shelf ->
        DeleteShelfDialog(
            shelf = shelf,
            onConfirm = {
                onDeleteShelf(shelf)
                confirm = null
            },
            onDismiss = { confirm = null },
        )
    }
}

@Composable
fun DeleteShelfDialog(shelf: ShelfEntity, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    ConfirmDialog(title = "Raf silinsin mi?", confirm = "Sil", onConfirm = onConfirm, onDismiss = onDismiss) {
        Text("\u201c${shelf.name}\u201d rafı, eşitlediğiniz cihazlarda da silinir. İçindeki kitaplar kütüphanede kalır.")
    }
}

@Composable
internal fun CheckRow(text: String, checked: Boolean, modifier: Modifier = Modifier, onChange: (Boolean) -> Unit) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Checkbox, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null)
        Spacer(Modifier.width(12.dp))
        Text(text, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
