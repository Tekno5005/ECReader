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
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.ui.components.ConfirmDialog
import io.github.tekno5005.ecreader.ui.components.cardBorder
import java.text.DateFormat
import java.util.Date

/** Eşitleme ekranının "aynı Wi-Fi'da" bölümü. */
@Composable
fun DirectSyncSection(direct: DirectSync, onPair: () -> Unit) {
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
    Card(Modifier.fillMaxWidth(), border = cardBorder()) {
        Row(Modifier.padding(start = 16.dp, top = 8.dp, bottom = 12.dp, end = 4.dp), verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(device.name, style = MaterialTheme.typography.titleSmall)
                Text(if (visible) "Ağda görünüyor" else "Şu an ağda görünmüyor", style = MaterialTheme.typography.bodySmall)
                Text(lastSync(device.lastSyncAt), style = MaterialTheme.typography.bodySmall)
                when (status) {
                    DirectStatus.Running -> Waiting("Eşitleniyor…")
                    is DirectStatus.Done -> Text(
                        "${status.positions} konum, ${status.words} kelime/yer imi/not alındı.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                    is DirectStatus.Failed -> Text(status.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    null -> Unit
                }
            }
            TextButton(onClick = onRemove) { Text("Kaldır") }
        }
    }
}

private fun lastSync(at: Long): String =
    if (at == 0L) "Henüz eşitlenmedi"
    else "Son eşitleme: " + DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(at))
