/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.speech

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedSecureTextField
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.online.ApiException

/** Kullanıcının kendi ses servisi. */
@Composable
internal fun SpeechApiCard(readAloud: ReadAloud) {
    var saved by remember { mutableStateOf<SpeechApi?>(null) }
    var loaded by remember { mutableStateOf(false) }
    // Yaşam döngüsüne bağlı değildir: anahtarı kopyalamak için başka uygulamaya geçip dönünce yazılanlar silinmesin.
    LaunchedEffect(readAloud) {
        readAloud.voices.api.collect {
            saved = it
            loaded = true
        }
    }
    if (loaded) key(saved) { ApiForm(saved, onSave = readAloud::saveApi) }
}

/** @param onSave null = sil */
@Composable
private fun ApiForm(saved: SpeechApi?, onSave: (SpeechApi?) -> Unit) {
    var address by remember { mutableStateOf(saved?.address ?: SpeechApi.DEFAULT_ADDRESS) }
    // rememberTextFieldState değil: o, anahtarı Android'in diske de yazabildiği ekran durumuna koyar.
    val secret = remember { TextFieldState(saved?.key.orEmpty()) }
    var model by remember { mutableStateOf(saved?.model.orEmpty()) }
    var voice by remember { mutableStateOf(saved?.voice.orEmpty()) }
    var dialogueVoice by remember { mutableStateOf(saved?.dialogueVoice.orEmpty()) }
    var error by remember { mutableStateOf<String?>(null) }

    Hint(string(R.string.speech_api_hint))
    OutlinedTextField(
        address, { address = it }, label = { Text(string(R.string.api_address)) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth(),
    )
    OutlinedSecureTextField(secret, label = { Text(string(R.string.api_key)) }, modifier = Modifier.fillMaxWidth())
    NameField(string(R.string.api_model), model) { model = it }
    NameField(string(R.string.speech_api_voice_name), voice) { voice = it }
    NameField(string(R.string.speech_api_dialogue_voice), dialogueVoice) { dialogueVoice = it }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    val unchanged = saved != null && saved.address == address && saved.key == secret.text.toString() &&
        saved.model == model && saved.voice == voice && saved.dialogueVoice == dialogueVoice
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            shape = MaterialTheme.shapes.small,
            enabled = !unchanged,
            onClick = {
                try {
                    val api = SpeechApi.of(address, secret.text.toString(), model, voice, dialogueVoice)
                    error = null
                    onSave(api)
                } catch (e: ApiException) {
                    error = e.message
                }
            },
        ) { Text(if (unchanged) string(R.string.saved) else string(R.string.save)) }
        if (saved != null) {
            OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { onSave(null) }) { Text(string(R.string.remove)) }
        }
    }
    Hint(string(R.string.speech_api_privacy))
}

@Composable
private fun NameField(label: String, value: String, onChange: (String) -> Unit) = OutlinedTextField(
    value, onChange, label = { Text(label) }, singleLine = true,
    keyboardOptions = KeyboardOptions(autoCorrectEnabled = false), modifier = Modifier.fillMaxWidth(),
)
