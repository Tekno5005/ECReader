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

    Text("Aynı Wi-Fi'da, doğrudan", style = MaterialTheme.typography.titleMedium)
    Text(
        "Hesap, sunucu veya başka uygulama gerekmez. Cihazları bir kez eşleştirin; aynı Wi-Fi'dayken ve ECReader ikisinde " +
            "de açıkken kendiliğinden, şifreli olarak eşitlenirler.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    problem?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    devices.forEach { device ->
        DeviceCard(device, device.id in visible, status[device.id], onRemove = { removing = device })
    }
    if (devices.any { it.id !in visible }) {
        Text(
            "Cihaz görünmüyorsa: ECReader'ı diğer cihazda da açın ve ikisinin aynı Wi-Fi'da olduğuna bakın. Yurt, okul ve misafir ağları " +
                "cihazların birbirini görmesini engelleyebilir; o zaman birinin mobil erişim noktasına (hotspot) diğerini bağlayın.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(shape = MaterialTheme.shapes.small, onClick = onPair) { Text("Cihaz eşleştir") }
        if (devices.isNotEmpty()) {
            Button(shape = MaterialTheme.shapes.small, onClick = direct::syncNow) { Text("Şimdi eşitle") }
        }
    }

    if (devices.isNotEmpty()) {
        Row(
            Modifier.fillMaxWidth().toggleable(copyBooks, role = Role.Switch) { on -> scope.launch { direct.books.setEnabled(on) } },
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text("Kitap dosyalarını da aktar")
                Text(
                    "Bir cihazda olup diğerinde olmayan kitaplar kopyalanır. Gelenler uygulamanın içinde, \"Açılan dosyalar\" klasöründe " +
                        "durur. Bir cihazda silinen kitap diğerinden silinmez. İki cihazda da açık olmalıdır.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = copyBooks, onCheckedChange = null)
        }
        if (copyBooks && removedBooks > 0) {
            Text(
                "Bu cihazdan silinen $removedBooks kitap eşitlemeyle geri gelmez.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = { scope.launch { direct.books.takeRemovedAgain() } }) { Text("Silinenler de gelsin") }
        }
    }

    removing?.let { device ->
        ConfirmDialog(
            title = "Eşleştirme kaldırılsın mı?",
            confirm = "Kaldır",
            onConfirm = {
                direct.unpair(device.id)
                removing = null
            },
            onDismiss = { removing = null },
            danger = true,
        ) {
            Text("${device.name} artık bu cihazla eşitlenemez. Şimdiye kadar eşitlenen kayıtlar iki cihazda da kalır. Diğer cihazdaki listeden de kaldırın.")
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
                Text(if (visible) "Ağda görünüyor" else "Şu an ağda görünmüyor", style = MaterialTheme.typography.bodySmall)
                Text(lastSync(device.lastSyncAt), style = MaterialTheme.typography.bodySmall)
                when (status) {
                    DirectStatus.Running -> Waiting("Eşitleniyor…")
                    is DirectStatus.Copying -> Copying(status.book)
                    is DirectStatus.Done -> Done(status)
                    is DirectStatus.Failed -> Text(status.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    null -> Unit
                }
            }
            TextButton(onClick = onRemove) { Text("Kaldır") }
        }
    }
}

@Composable
private fun Copying(book: CopiedBook) {
    val what = if (book.incoming) "Kitap alınıyor (${book.number}/${book.count})" else "Kitap gönderiliyor (${book.number}.)"
    Text("$what: ${book.name}", style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
    LinearProgressIndicator(progress = { book.percent / 100f }, modifier = Modifier.fillMaxWidth())
    Text("Bitene kadar ECReader iki cihazda da açık kalsın.", style = MaterialTheme.typography.bodySmall)
}

@Composable
private fun Done(status: DirectStatus.Done) {
    Text(status.received.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
    if (status.books > 0) {
        Text("${status.books} kitap dosyası alındı.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
    }
    if (status.noSpace > 0) {
        Text("Bu cihazda yer olmadığı için ${status.noSpace} kitap alınmadı.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
    }
}

private fun lastSync(at: Long): String =
    if (at == 0L) "Henüz eşitlenmedi"
    else "Son eşitleme: " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(at))
