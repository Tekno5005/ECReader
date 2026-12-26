/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.sync

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import io.github.tekno5005.ecreader.ui.components.AppScaffold
import io.github.tekno5005.ecreader.ui.components.BackButton
import io.github.tekno5005.ecreader.ui.components.FittingText

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PairingScreen(pairing: Pairing, onBack: () -> Unit) {
    val step by pairing.step.collectAsStateWithLifecycle()
    val error by pairing.error.collectAsStateWithLifecycle()
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(pairing, owner) { owner.repeatOnLifecycle(Lifecycle.State.STARTED) { pairing.open() } }

    AppScaffold(
        topBar = { TopAppBar(title = { FittingText("Cihaz eşleştir") }, navigationIcon = { BackButton(onBack) }) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            when (val s = step) {
                PairingStep.Searching -> Search(pairing)
                is PairingStep.Connecting -> Waiting("${s.name} cihazına bağlanılıyor…")
                is PairingStep.Compare -> Compare(s, pairing::answer)
                is PairingStep.Paired -> {
                    Text("${s.name} eşleştirildi.", style = MaterialTheme.typography.titleMedium)
                    Text("İki cihaz aynı Wi-Fi'da ve ECReader ikisinde de açık olduğunda kendiliğinden eşitlenir.")
                    Button(shape = MaterialTheme.shapes.small, onClick = onBack) { Text("Tamam") }
                }
            }
        }
    }
}

@Composable
private fun Search(pairing: Pairing) {
    val nearby by pairing.nearby.collectAsStateWithLifecycle()
    val ownName by pairing.ownName.collectAsStateWithLifecycle()
    val others = nearby.values.filter { it.serviceName != ownName }

    Text("Diğer cihazda da ECReader'da bu ekranı açın. İki cihaz aynı Wi-Fi'da olmalı. Sonra birinde diğerinin adına dokunun.")
    ownName?.let { Text("Bu cihazın adı: ${PairingTalk.displayName(it)}", style = MaterialTheme.typography.titleSmall) }
    Column {
        others.forEach { service ->
            HorizontalDivider()
            Row(
                Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(role = Role.Button) { pairing.choose(service) }
                    .padding(horizontal = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(PairingTalk.displayName(service.serviceName), style = MaterialTheme.typography.bodyLarge)
            }
        }
        if (others.isNotEmpty()) HorizontalDivider()
    }
    Waiting(if (others.isEmpty()) "Diğer cihaz aranıyor…" else "Aranıyor…")
    Text(
        "Bulunamıyorsa: iki cihazda da Wi-Fi'ın açık, ağ adının aynı ve VPN'in kapalı olduğuna bakın. Yurt, okul, kafe ve " +
            "misafir ağları cihazların birbirini görmesini engelleyebilir. O zaman bir telefonda mobil erişim noktası " +
            "(hotspot) açıp diğer cihazı ona bağlayın; eşitleme mobil internet kotasını harcamaz.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Compare(step: PairingStep.Compare, onAnswer: (Boolean) -> Unit) {
    Text("${step.name} cihazının ekranındaki kod da bu mu?", style = MaterialTheme.typography.titleMedium)
    Text(
        "${step.code.take(3)} ${step.code.drop(3)}",
        style = MaterialTheme.typography.displayMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
    if (step.answered) {
        Waiting("Diğer cihazda da onaylanması bekleniyor…")
        return
    }
    Text(
        "Kod farklıysa ya da diğer cihazda kod yoksa eşleştirmeyin: aynı ağdaki başka biri araya girmeye çalışıyor olabilir.",
        style = MaterialTheme.typography.bodyMedium,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { onAnswer(false) }) { Text("Farklı") }
        Button(shape = MaterialTheme.shapes.small, onClick = { onAnswer(true) }) { Text("Aynı, eşleştir") }
    }
}

@Composable
internal fun Waiting(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
        Text(text)
    }
}
