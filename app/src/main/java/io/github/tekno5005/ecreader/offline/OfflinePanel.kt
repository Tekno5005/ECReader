/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.offline

import android.Manifest
import android.content.ActivityNotFoundException
import android.net.Uri
import android.provider.DocumentsContract
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.data.READ_WRITE
import io.github.tekno5005.ecreader.language.AppLanguage
import io.github.tekno5005.ecreader.language.plural
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.plugin.api.NovelDetails
import io.github.tekno5005.ecreader.ui.components.ConfirmDialog
import kotlinx.coroutines.launch

/** "120 / 3278 bölüm · 4,2 MB" */
@Composable
fun offlineSummary(state: OfflineState): String =
    plural(R.plurals.offline_summary, state.total, state.done, state.total, Formatter.formatShortFileSize(AppLanguage.context, state.bytes))

/** Kitap sayfasındaki indirme bölümü. */
@Composable
fun OfflinePanel(offline: OfflineBooks, pkg: String, askedUrl: String, novel: NovelDetails, state: OfflineState?) {
    val scope = rememberCoroutineScope()
    val working by offline.working.collectAsStateWithLifecycle()
    val waiting by offline.waiting.collectAsStateWithLifecycle()
    val context = LocalContext.current
    // İzin verilmese de güncelleme çalışır; yalnızca yeni bölüm bildirimi gelmez.
    val askNotification = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    var options by rememberSaveable { mutableStateOf(false) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var showFailed by rememberSaveable { mutableStateOf(false) }

    if (state == null) {
        OutlinedButton(
            shape = MaterialTheme.shapes.small,
            enabled = novel.chapters.isNotEmpty(),
            onClick = { options = true },
            modifier = Modifier.fillMaxWidth(),
        ) { Text(string(R.string.download_to_read_offline)) }
    } else {
        val book = state.book
        val small = MaterialTheme.typography.bodySmall
        val soft = MaterialTheme.colorScheme.onSurfaceVariant
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(string(R.string.offline_downloaded, offlineSummary(state)), style = MaterialTheme.typography.labelLarge)
            if (book.active) {
                LinearProgressIndicator(
                    progress = { state.done.toFloat() / state.total.coerceAtLeast(1) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            val noWifi = book.message == OfflineBooks.WAITING_FOR_WIFI || (waiting && working == book.id)
            val status = when {
                book.active && noWifi -> string(R.string.offline_waiting_wifi)
                book.active && book.message != null -> string(R.string.offline_paused, book.message)
                book.active && working == book.id -> string(R.string.offline_downloading)
                book.active -> string(R.string.offline_queued)
                book.message != null -> book.message
                state.missing > 0 -> plural(R.plurals.offline_missing, state.missing, state.missing)
                book.filePending -> string(R.string.offline_file_pending)
                book.format != OfflineFormat.APP -> string(R.string.offline_in_folder, book.format.label)
                else -> null
            }
            status?.let { Text(it, style = small, color = if (book.message != null && !noWifi) MaterialTheme.colorScheme.error else soft) }
            if (book.failed.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(plural(R.plurals.offline_failed, book.failed.size, book.failed.size), style = small, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                    TextButton(onClick = { showFailed = true }) { Text(string(R.string.show)) }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(string(R.string.download_new_chapters), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Switch(
                    checked = book.autoUpdate,
                    onCheckedChange = { on ->
                        scope.launch { offline.setAutoUpdate(book.id, on) }
                        if (on && NewChapterNotice.needsPermission(context)) askNotification.launch(Manifest.permission.POST_NOTIFICATIONS)
                    },
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (book.active && book.message == null) {
                    TextButton(onClick = { scope.launch { offline.stop(book.id) } }) { Text(string(R.string.stop)) }
                } else if (state.missing > 0 || book.active) {
                    TextButton(onClick = { scope.launch { offline.resume(book.id) } }) { Text(string(R.string.download)) }
                }
                TextButton(onClick = { options = true }) { Text(string(R.string.settings)) }
                TextButton(onClick = { confirmDelete = true }) { Text(string(R.string.delete)) }
            }
        }

        if (confirmDelete) {
            ConfirmDialog(
                title = string(R.string.delete_downloads_title),
                confirm = string(R.string.delete),
                onConfirm = {
                    confirmDelete = false
                    scope.launch { offline.delete(book.id) }
                },
                onDismiss = { confirmDelete = false },
            ) {
                Text(
                    string(R.string.delete_downloads_text, offlineSummary(state)) +
                        if (book.file != null) " " + string(R.string.delete_downloads_file_kept, book.format.label) else "",
                )
            }
        }
        if (showFailed && book.failed.isNotEmpty()) {
            ConfirmDialog(
                title = string(R.string.failed_chapters),
                confirm = string(R.string.try_again),
                onConfirm = {
                    showFailed = false
                    scope.launch { offline.retryFailed(book.id) }
                },
                onDismiss = { showFailed = false },
                dismiss = string(R.string.close),
            ) {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val failed = book.chapters.filter { it.id in book.failed }
                    for (c in failed.take(MAX_LISTED)) Text("${c.title}\n${book.failed[c.id]}", style = small)
                    if (failed.size > MAX_LISTED) Text(plural(R.plurals.more_chapters, failed.size - MAX_LISTED, failed.size - MAX_LISTED), style = small)
                }
            }
        }
    }

    if (options) {
        OptionsDialog(
            state = state,
            network = offline.network,
            chapterCount = novel.chapters.size,
            onDismiss = { options = false },
            onStart = { format, folder, auto, wifiOnly ->
                options = false
                scope.launch {
                    offline.network.setWifiOnly(wifiOnly)
                    offline.start(pkg, askedUrl, novel, format, folder, auto)
                }
            },
        )
    }
}

@Composable
private fun OptionsDialog(
    state: OfflineState?,
    network: OfflineNetwork,
    chapterCount: Int,
    onDismiss: () -> Unit,
    onStart: (format: OfflineFormat, folder: String?, autoUpdate: Boolean, wifiOnly: Boolean) -> Unit,
) {
    val context = LocalContext.current
    var format by rememberSaveable { mutableStateOf(state?.book?.format ?: OfflineFormat.APP) }
    var folder by rememberSaveable { mutableStateOf(state?.book?.folder) }
    var auto by rememberSaveable { mutableStateOf(state?.book?.autoUpdate == true) }
    val savedWifiOnly by network.wifiOnly.collectAsStateWithLifecycle(initialValue = true)
    var chosenWifiOnly by rememberSaveable { mutableStateOf<Boolean?>(null) }
    val wifiOnly = chosenWifiOnly ?: savedWifiOnly
    var problem by remember { mutableStateOf<String?>(null) }

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        try {
            context.contentResolver.takePersistableUriPermission(uri, READ_WRITE)
            folder = uri.toString()
            problem = null
        } catch (e: SecurityException) {
            problem = string(R.string.folder_not_writable)
        }
    }
    val start = { onStart(format, folder.takeIf { format != OfflineFormat.APP }, auto, wifiOnly) }
    // Bildirim izni verilmese de indirme çalışır; yalnızca bildirimler görünmez.
    val askNotification = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { start() }

    ConfirmDialog(
        title = if (state == null) plural(R.plurals.download_chapters, chapterCount, chapterCount) else string(R.string.download_settings),
        confirm = if (state == null) string(R.string.download) else string(R.string.apply),
        enabled = format == OfflineFormat.APP || folder != null,
        onConfirm = {
            if (NewChapterNotice.needsPermission(context)) askNotification.launch(Manifest.permission.POST_NOTIFICATIONS) else start()
        },
        onDismiss = onDismiss,
    ) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text(string(R.string.download_format), style = MaterialTheme.typography.titleSmall)
            OfflineFormat.entries.forEach { f -> Choice(f.label, selected = f == format) { format = f } }
            Text(
                when (format) {
                    OfflineFormat.APP -> string(R.string.download_format_app_hint)
                    else -> string(R.string.download_format_file_hint)
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (format != OfflineFormat.APP) {
                OutlinedButton(
                    shape = MaterialTheme.shapes.small,
                    onClick = {
                        try {
                            pickFolder.launch(null)
                        } catch (e: ActivityNotFoundException) {
                            problem = string(R.string.no_folder_picker)
                        }
                    },
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                ) { Text(folder?.let { string(R.string.folder_value, folderName(it)) } ?: string(R.string.choose_folder)) }
            }
            problem?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            Text(string(R.string.network), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 16.dp))
            Choice(string(R.string.wifi_only), selected = wifiOnly) { chosenWifiOnly = true }
            Choice(string(R.string.wifi_or_mobile), selected = !wifiOnly) { chosenWifiOnly = false }
            Text(
                string(R.string.network_hint),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(string(R.string.download_new_chapters))
                    Text(
                        string(R.string.download_new_chapters_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(checked = auto, onCheckedChange = { auto = it })
            }
        }
    }
}

@Composable
private fun Choice(label: String, selected: Boolean, onSelect: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(selected = selected, role = Role.RadioButton, onClick = onSelect),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(12.dp))
        Text(label)
    }
}

private fun folderName(tree: String): String =
    DocumentsContract.getTreeDocumentId(Uri.parse(tree)).substringAfterLast('/').substringAfterLast(':').ifEmpty { string(R.string.folder_chosen) }

private const val MAX_LISTED = 100
