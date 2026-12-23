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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.settings.SettingsRepository
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SyncScreen(sync: SyncManager, settings: SettingsRepository, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val folder by settings.syncFolder.collectAsStateWithLifecycle(initialValue = null)
    val lastSync by settings.lastSyncAt.collectAsStateWithLifecycle(initialValue = 0L)
    val status by sync.status.collectAsStateWithLifecycle()

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        if (uri != null) scope.launch { sync.setFolder(uri) }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Cihazlar arası eşitleme") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri") }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                "ECReader, seçtiğiniz bir klasöre küçük bir eşitleme dosyası yazar ve aynı klasördeki " +
                    "diğer cihazların dosyalarını okur. Klasörü cihazlar arasında taşımak için ücretsiz bir " +
                    "klasör eşitleme uygulaması kullanın (önerilen: Syncthing; Nextcloud veya FolderSync de olur).",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "Eşitlenenler: okuma konumları ve ilerleme, Sözlüğüm, son açılan kitaplar. Kitap dosyaları " +
                    "eşitlenmez; aynı kitap diğer cihazda da kütüphanede olmalıdır (kitapları da eşitlenen bir " +
                    "klasöre koyabilirsiniz).",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Card {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Eşitleme klasörü", style = MaterialTheme.typography.titleSmall)
                    Text(folder?.let(::folderLabel) ?: "Seçilmedi (eşitleme kapalı)")
                    if (folder != null) {
                        Text(
                            if (lastSync > 0) "Son eşitleme: " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(lastSync))
                            else "Henüz eşitlenmedi",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    when (val s = status) {
                        SyncStatus.Running -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(Modifier.padding(2.dp))
                            Text("Eşitleniyor…")
                        }
                        is SyncStatus.Done -> Text(
                            if (s.devices == 0) "Klasörde başka cihaz dosyası yok. Diğer cihazda da aynı klasörü seçin."
                            else "${s.devices} cihazdan ${s.positions} konum, ${s.words} kelime/yer imi/not alındı.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        is SyncStatus.Failed -> Text(s.message, color = MaterialTheme.colorScheme.error)
                        else -> Unit
                    }
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { picker.launch(null) }) {
                    Text(if (folder == null) "Klasör seç" else "Klasörü değiştir")
                }
                if (folder != null) {
                    Button(shape = MaterialTheme.shapes.small, enabled = status != SyncStatus.Running, onClick = { scope.launch { sync.syncNow() } }) {
                        Text("Şimdi eşitle")
                    }
                }
            }
            if (folder != null) {
                TextButton(onClick = { scope.launch { sync.disable() } }) { Text("Eşitlemeyi kapat") }
            }
            Text(
                "Eşitleme otomatik olarak uygulama açıldığında ve arka plana geçtiğinde yapılır. " +
                    "Bir kayıt iki cihazda değiştiyse en son değişiklik geçerli olur.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** "primary:Sync/ECReader" → "Sync/ECReader" */
private fun folderLabel(uri: String): String = try {
    DocumentsContract.getTreeDocumentId(Uri.parse(uri)).substringAfter(':').ifEmpty { "Kök klasör" }
} catch (e: IllegalArgumentException) {
    uri
}
