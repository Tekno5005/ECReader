/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.sync

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.keepScreenOn
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.AppLanguage
import io.github.tekno5005.ecreader.language.plural
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.ui.components.ConfirmDialog
import io.github.tekno5005.ecreader.ui.components.cardBorder
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

/** Eşitleme ekranının "aynı Wi-Fi'da" bölümü. */
@Composable
fun DirectSyncSection(direct: DirectSync, onPair: () -> Unit) {
    val scope = rememberCoroutineScope()
    val copyBooks by direct.books.enabled.collectAsStateWithLifecycle(initialValue = true)
    val removedBooks by direct.books.removedCount.collectAsStateWithLifecycle(initialValue = 0)
    val devices by direct.paired.all.collectAsStateWithLifecycle()
    val visible by direct.visible.collectAsStateWithLifecycle()
    val status by direct.status.collectAsStateWithLifecycle()
    val problem by direct.problem.collectAsStateWithLifecycle()
    var removing by remember { mutableStateOf<PairedDevice?>(null) }

    Text(string(R.string.direct_sync), style = MaterialTheme.typography.titleMedium)
    Text(
        string(R.string.direct_sync_hint),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    devices.forEach { device ->
        DeviceCard(device, device.id in visible, status[device.id], onRemove = { removing = device })
    }
    if (devices.any { it.id !in visible }) {
        Text(
            string(R.string.direct_sync_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(shape = MaterialTheme.shapes.small, onClick = onPair) { Text(string(R.string.pair_device)) }
        if (devices.isNotEmpty()) {
            Button(shape = MaterialTheme.shapes.small, onClick = direct::syncNow) { Text(string(R.string.sync_now)) }
        }
    }

    if (devices.isNotEmpty()) {
        Row(
            Modifier.fillMaxWidth().toggleable(copyBooks, role = Role.Switch) { on -> scope.launch { direct.books.setEnabled(on) } },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(string(R.string.sync_books))
                Text(
                    string(R.string.sync_books_hint),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = copyBooks, onCheckedChange = null)
        }
        if (copyBooks && removedBooks > 0) {
            Text(
                plural(R.plurals.sync_removed_books, removedBooks, removedBooks),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = { scope.launch { direct.books.takeRemovedAgain() } }) { Text(string(R.string.sync_removed_again)) }
        }
    }

    removing?.let { device ->
        ConfirmDialog(
            title = string(R.string.unpair_title),
            confirm = string(R.string.remove),
            onConfirm = {
                direct.unpair(device.id)
                removing = null
            },
            onDismiss = { removing = null },
            danger = true,
        ) {
            Text(string(R.string.unpair_text, device.name))
        }
    }
}

@Composable
private fun DeviceCard(device: PairedDevice, visible: Boolean, status: DirectStatus?, onRemove: () -> Unit) {
    val copying = status is DirectStatus.Copying
    // Ekran kapanınca Android uygulamayı durdurabilir, aktarım yarıda kalır.
    Card(Modifier.fillMaxWidth().then(if (copying) Modifier.keepScreenOn() else Modifier), border = cardBorder()) {
        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 12.dp, end = 4.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(device.name, style = MaterialTheme.typography.titleSmall)
                Text(if (visible) string(R.string.device_visible) else string(R.string.device_not_visible), style = MaterialTheme.typography.bodySmall)
                Text(lastSync(device.lastSyncAt), style = MaterialTheme.typography.bodySmall)
                when (status) {
                    DirectStatus.Running -> Waiting(string(R.string.syncing))
                    is DirectStatus.Copying -> Copying(status.book)
                    is DirectStatus.Done -> Done(status)
                    is DirectStatus.Failed -> Text(status.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    null -> Unit
                }
            }
            TextButton(onClick = onRemove) { Text(string(R.string.remove)) }
        }
    }
}

@Composable
private fun Copying(book: CopiedBook) {
    val what = when {
        book.chapters -> string(if (book.incoming) R.string.sync_receiving_chapters else R.string.sync_sending_chapters)
        book.incoming -> string(R.string.sync_receiving_book, book.number, book.count)
        else -> string(R.string.sync_sending_book, book.number)
    }
    Text("$what: ${book.name}", style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    LinearProgressIndicator(progress = { book.percent / 100f }, modifier = Modifier.fillMaxWidth())
    Text(string(R.string.sync_keep_open), style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Done(status: DirectStatus.Done) {
    Text(status.received.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
    if (status.books > 0) {
        Text(plural(R.plurals.sync_books_received, status.books, status.books), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
    }
    if (status.chapters > 0) {
        Text(plural(R.plurals.sync_chapters_received, status.chapters, status.chapters), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
    }
    if (status.noSpace > 0) {
        Text(plural(R.plurals.sync_books_no_space, status.noSpace, status.noSpace), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
}

private fun lastSync(at: Long): String =
    if (at == 0L) string(R.string.not_synced_yet)
    else string(R.string.last_sync, DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, AppLanguage.locale).format(Date(at)))
