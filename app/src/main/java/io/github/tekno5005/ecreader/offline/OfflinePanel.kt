/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.offline

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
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
import androidx.compose.material3.AlertDialog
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
import io.github.tekno5005.ecreader.plugin.api.NovelDetails
import kotlinx.coroutines.launch

/** "120 / 3278 bölüm · 4,2 MB" */
@Composable
fun offlineSummary(state: OfflineState): String =
    "${state.done} / ${state.total} bölüm · ${Formatter.formatShortFileSize(LocalContext.current, state.bytes)}"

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
        ) { Text("Çevrimdışı okumak için indir") }
    } else {
        val book = state.book
        val small = MaterialTheme.typography.bodySmall
        val soft = MaterialTheme.colorScheme.onSurfaceVariant
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("İndirilen: ${offlineSummary(state)}", style = MaterialTheme.typography.labelLarge)
            if (book.active) {
                LinearProgressIndicator(
                    progress = { state.done.toFloat() / state.total.coerceAtLeast(1) },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            val noWifi = book.message == OfflineBooks.WAITING_FOR_WIFI || (waiting && working == book.id)
            val status = when {
                book.active && noWifi -> "${OfflineBooks.WAITING_FOR_WIFI}. Bağlanınca kaldığı yerden sürer."
                book.active && book.message != null -> "Ara verildi: ${book.message} Kendiliğinden yeniden denenecek."
                book.active && working == book.id -> "İndiriliyor. Uygulamadan çıkabilirsiniz."
                book.active -> "Sırada."
                book.message != null -> book.message
                state.missing > 0 -> "${state.missing} bölüm indirilmedi."
                book.filePending -> "Dosya, kitap okuyucuda kapanınca yazılacak."
                book.format != OfflineFormat.APP -> "${book.format.label} seçtiğiniz klasörde."
                else -> null
            }
            status?.let { Text(it, style = small, color = if (book.message != null && !noWifi) MaterialTheme.colorScheme.error else soft) }
            if (book.failed.isNotEmpty()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${book.failed.size} bölüm indirilemedi", style = small, color = MaterialTheme.colorScheme.error, modifier = Modifier.weight(1f))
                    TextButton(onClick = { showFailed = true }) { Text("Göster") }
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Yeni bölümleri otomatik indir", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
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
                    TextButton(onClick = { scope.launch { offline.stop(book.id) } }) { Text("Durdur") }
                } else if (state.missing > 0 || book.active) {
                    TextButton(onClick = { scope.launch { offline.resume(book.id) } }) { Text("İndir") }
                }
                TextButton(onClick = { options = true }) { Text("Ayarlar") }
                TextButton(onClick = { confirmDelete = true }) { Text("Sil") }
            }
        }

        if (confirmDelete) {
            AlertDialog(
                onDismissRequest = { confirmDelete = false },
                title = { Text("İndirilenler silinsin mi?") },
                text = {
                    Text(
                        "${offlineSummary(state)} telefondan silinir; kitabı internetten okumayı sürdürebilirsiniz." +
                            if (book.file != null) " Klasörünüze yazılan ${book.format.label} silinmez." else "",
                    )
                },
                confirmButton = {
                    TextButton(onClick = {
                        confirmDelete = false
                        scope.launch { offline.delete(book.id) }
                    }) { Text("Sil") }
                },
                dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Vazgeç") } },
            )
        }
        if (showFailed && book.failed.isNotEmpty()) {
            AlertDialog(
                onDismissRequest = { showFailed = false },
                title = { Text("İndirilemeyen bölümler") },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        val failed = book.chapters.filter { it.id in book.failed }
                        for (c in failed.take(MAX_LISTED)) Text("${c.title}\n${book.failed[c.id]}", style = small)
                        if (failed.size > MAX_LISTED) Text("ve ${failed.size - MAX_LISTED} bölüm daha", style = small)
                    }
                },
                confirmButton = {
                    TextButton(onClick = {
                        showFailed = false
                        scope.launch { offline.retryFailed(book.id) }
                    }) { Text("Yeniden dene") }
                },
                dismissButton = { TextButton(onClick = { showFailed = false }) { Text("Kapat") } },
            )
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
            context.contentResolver.takePersistableUriPermission(
                uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
            folder = uri.toString()
            problem = null
        } catch (e: SecurityException) {
            problem = "Bu klasöre yazılamıyor; başka bir klasör seçin."
        }
    }
    val start = { onStart(format, folder.takeIf { format != OfflineFormat.APP }, auto, wifiOnly) }
    // Bildirim izni verilmese de indirme çalışır; yalnızca bildirimler görünmez.
    val askNotification = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { start() }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (state == null) "$chapterCount bölümü indir" else "İndirme ayarları") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Biçim", style = MaterialTheme.typography.titleSmall)
                OfflineFormat.entries.forEach { f -> Choice(f.label, selected = f == format) { format = f } }
                Text(
                    when (format) {
                        OfflineFormat.APP -> "Kitap eklentideki gibi, internetsiz açılır."
                        else -> "Kitap uygulamada da internetsiz açılır; ayrıca seçtiğiniz klasöre dosya yazılır. Klasör " +
                            "kütüphanenizdeyse kitap orada da görünür. Yeni bölüm gelince dosya yenilenir; kaldığınız yer ve notlar korunur."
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
                                problem = "Telefonda klasör seçici yok."
                            }
                        },
                        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
                    ) { Text(folder?.let { "Klasör: ${folderName(it)}" } ?: "Klasör seç") }
                }
                problem?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                Text("Ağ", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 16.dp))
                Choice("Yalnızca Wi-Fi", selected = wifiOnly) { chosenWifiOnly = true }
                Choice("Wi-Fi veya mobil ağ", selected = !wifiOnly) { chosenWifiOnly = false }
                Text(
                    "Bütün kitapların indirilmesi ve otomatik güncellenmesi için geçerlidir.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(Modifier.padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Yeni bölümleri otomatik indir")
                        Text(
                            "İnternet varken yaklaşık 12 saatte bir bakılır; yeni bölüm inince bildirim gelir.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = auto, onCheckedChange = { auto = it })
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = format == OfflineFormat.APP || folder != null,
                onClick = {
                    if (NewChapterNotice.needsPermission(context)) askNotification.launch(Manifest.permission.POST_NOTIFICATIONS) else start()
                },
            ) { Text(if (state == null) "İndir" else "Uygula") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Vazgeç") } },
    )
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
    DocumentsContract.getTreeDocumentId(Uri.parse(tree)).substringAfterLast('/').substringAfterLast(':').ifEmpty { "seçildi" }

private const val MAX_LISTED = 100
