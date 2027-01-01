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
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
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
        topBar = { TopAppBar(title = { FittingText(string(R.string.pair_device)) }, navigationIcon = { BackButton(onBack) }) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            when (val s = step) {
                PairingStep.Searching -> Search(pairing)
                is PairingStep.Connecting -> Waiting(string(R.string.pairing_connecting, s.name))
                is PairingStep.Compare -> Compare(s, pairing::answer)
                is PairingStep.Paired -> {
                    Text(string(R.string.pairing_done, s.name), style = MaterialTheme.typography.titleMedium)
                    Text(string(R.string.pairing_done_hint))
                    Button(shape = MaterialTheme.shapes.small, onClick = onBack) { Text(string(R.string.ok)) }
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

    Text(string(R.string.pairing_hint))
    ownName?.let { Text(string(R.string.pairing_own_name, PairingTalk.displayName(it)), style = MaterialTheme.typography.titleSmall) }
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
    Waiting(if (others.isEmpty()) string(R.string.pairing_searching_first) else string(R.string.pairing_searching))
    Text(
        string(R.string.pairing_help),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Compare(step: PairingStep.Compare, onAnswer: (Boolean) -> Unit) {
    Text(string(R.string.pairing_compare, step.name), style = MaterialTheme.typography.titleMedium)
    Text(
        "${step.code.take(3)} ${step.code.drop(3)}",
        style = MaterialTheme.typography.displayMedium,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth(),
    )
    if (step.answered) {
        Waiting(string(R.string.pairing_waiting))
        return
    }
    Text(
        string(R.string.pairing_compare_hint),
        style = MaterialTheme.typography.bodyMedium,
    )
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { onAnswer(false) }) { Text(string(R.string.pairing_different)) }
        Button(shape = MaterialTheme.shapes.small, onClick = { onAnswer(true) }) { Text(string(R.string.pairing_same)) }
    }
}

@Composable
internal fun Waiting(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        CircularProgressIndicator(Modifier.size(24.dp), strokeWidth = 2.dp)
        Text(text)
    }
}
