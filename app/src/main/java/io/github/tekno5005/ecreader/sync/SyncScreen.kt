/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.sync

import android.net.Uri
import android.provider.DocumentsContract
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.AppLanguage
import io.github.tekno5005.ecreader.language.plural
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.settings.SettingsRepository
import io.github.tekno5005.ecreader.ui.components.AppScaffold
import io.github.tekno5005.ecreader.ui.components.BackButton
import io.github.tekno5005.ecreader.ui.components.ConfirmDialog
import io.github.tekno5005.ecreader.ui.components.FittingText
import io.github.tekno5005.ecreader.ui.components.cardBorder
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncScreen(sync: SyncManager, direct: DirectSync, settings: SettingsRepository, onPair: () -> Unit, onBack: () -> Unit) {
    val folder by settings.syncFolder.collectAsStateWithLifecycle(initialValue = null)
    val lastSync by settings.lastSyncAt.collectAsStateWithLifecycle(initialValue = 0L)
    val status by sync.status.collectAsStateWithLifecycle()
    val oldSettings by sync.oldSettings.collectAsStateWithLifecycle()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) sync.setFolder(uri)
    }

    AppScaffold(
        topBar = {
            TopAppBar(
                title = { FittingText(string(R.string.sync_title)) },
                navigationIcon = { BackButton(onBack) },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                string(R.string.sync_hint),
                style = MaterialTheme.typography.bodyMedium,
            )

            DirectSyncSection(direct, onPair)

            HorizontalDivider()
            Text(string(R.string.folder_sync), style = MaterialTheme.typography.titleMedium)
            Text(
                string(R.string.folder_sync_hint),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Card(border = cardBorder()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(string(R.string.sync_folder), style = MaterialTheme.typography.titleSmall)
                    Text(folder?.let(::folderLabel) ?: string(R.string.sync_folder_none))
                    if (folder != null) {
                        Text(
                            if (lastSync > 0) string(R.string.last_sync, shownTime(lastSync))
                            else string(R.string.not_synced_yet),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    when (val s = status) {
                        SyncStatus.Running -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(Modifier.padding(2.dp))
                            Text(string(R.string.syncing))
                        }
                        is SyncStatus.Done -> Text(
                            if (s.devices == 0) string(R.string.sync_folder_alone)
                            else plural(R.plurals.sync_folder_received, s.devices, s.devices, s.received.summary),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        is SyncStatus.Failed -> Text(s.message, color = MaterialTheme.colorScheme.error)
                        SyncStatus.Idle -> Unit
                    }
                }
            }

            if (oldSettings.isNotEmpty()) OldSettings(oldSettings, settings)

            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { picker.launch(null) }) {
                    Text(if (folder == null) string(R.string.choose_folder) else string(R.string.change_folder))
                }
                if (folder != null) {
                    Button(shape = MaterialTheme.shapes.small, enabled = status != SyncStatus.Running, onClick = { sync.syncInBackground() }) {
                        Text(string(R.string.sync_now))
                    }
                }
            }
            if (folder != null) {
                TextButton(onClick = { sync.setFolder(null) }) { Text(string(R.string.folder_sync_off)) }
            }
            Text(
                string(R.string.folder_sync_when),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** Önceki kurulumun ayarları; yalnızca kullanıcı seçip onaylayınca geri gelir. */
@Composable
private fun OldSettings(backups: List<SettingsBackup>, settings: SettingsRepository) {
    val scope = rememberCoroutineScope()
    var chosen by remember { mutableStateOf<SettingsBackup?>(null) }
    var restored by remember { mutableStateOf(false) }

    Card(border = cardBorder()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(string(R.string.old_settings), style = MaterialTheme.typography.titleSmall)
            Text(string(R.string.old_settings_hint), style = MaterialTheme.typography.bodySmall)
            backups.forEach { backup ->
                OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { chosen = backup }) {
                    Text(string(R.string.old_settings_of, backup.shownDevice, shownTime(backup.writtenAt)))
                }
            }
            if (restored) {
                Text(string(R.string.old_settings_restored), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }
        }
    }

    chosen?.let { backup ->
        ConfirmDialog(
            title = string(R.string.restore_settings_title),
            confirm = string(R.string.restore_settings),
            onConfirm = {
                chosen = null
                scope.launch {
                    settings.restore(backup.settings)
                    restored = true
                }
            },
            onDismiss = { chosen = null },
        ) { Text(string(R.string.restore_settings_text, backup.shownDevice, shownTime(backup.writtenAt))) }
    }
}

private val SettingsBackup.shownDevice: String get() = deviceName.ifBlank { string(R.string.unnamed_device) }

private fun shownTime(at: Long): String =
    DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT, AppLanguage.locale).format(Date(at))

/** "primary:Sync/ECReader" → "Sync/ECReader" */
private fun folderLabel(uri: String): String = try {
    DocumentsContract.getTreeDocumentId(Uri.parse(uri)).substringAfter(':').ifEmpty { string(R.string.root_folder) }
} catch (e: IllegalArgumentException) {
    uri
}
