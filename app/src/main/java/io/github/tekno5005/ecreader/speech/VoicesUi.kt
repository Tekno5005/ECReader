/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.speech

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.AppLanguage
import io.github.tekno5005.ecreader.language.plural
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.library.SectionTitle
import io.github.tekno5005.ecreader.reader.OptionSetting
import io.github.tekno5005.ecreader.ui.components.AppScaffold
import io.github.tekno5005.ecreader.ui.components.BackButton
import io.github.tekno5005.ecreader.ui.components.ConfirmDialog
import io.github.tekno5005.ecreader.ui.components.FittingText
import io.github.tekno5005.ecreader.ui.components.cardBorder
import kotlinx.coroutines.flow.map
import java.net.URL

/** Ayarlar → Sesli okuma. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoicesScreen(readAloud: ReadAloud, onBack: () -> Unit) {
    val list by readAloud.voices.available.collectAsStateWithLifecycle(initialValue = null)
    var language by remember { mutableStateOf(languageCode(AppLanguage.locale)) }
    val languages = (list?.voices.orEmpty().map { it.language } + language).distinct().sortedBy(::nameOf)
    AppScaffold(
        topBar = { TopAppBar(title = { FittingText(string(R.string.read_aloud)) }, navigationIcon = { BackButton(onBack) }) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SettingsCard(string(R.string.voice)) {
                OptionSetting(string(R.string.book_language), languages, language, ::nameOf, first = true) {
                    readAloud.stopPreview()
                    language = it
                }
                VoicePicker(readAloud, language, list)
            }
            SettingsCard(string(R.string.network_voices)) { NetworkVoices(readAloud) }
            SettingsCard(string(R.string.speech_api)) { SpeechApiCard(readAloud) }
        }
    }
}

/** Metni cihazdan çıkaran seslerin izni; açılırken nereye gittiği onaylatılır. */
@Composable
private fun NetworkVoices(readAloud: ReadAloud) {
    val on by readAloud.voices.network.collectAsStateWithLifecycle(initialValue = false)
    var asking by remember { mutableStateOf(false) }
    OptionSetting(
        string(R.string.network_voices_use), listOf(false, true), on, { if (it) string(R.string.on) else string(R.string.off) },
        hint = string(R.string.network_voices_hint), first = true,
    ) { if (it) asking = true else readAloud.allowNetworkVoices(false) }
    if (asking) {
        ConfirmDialog(
            title = string(R.string.network_voices_title),
            confirm = string(R.string.network_voices_allow),
            onConfirm = {
                asking = false
                readAloud.allowNetworkVoices(true)
            },
            onDismiss = { asking = false },
        ) { Text(string(R.string.network_voices_text)) }
    }
}

/** Okurken, okunan metnin dilinin sesini seçme. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VoiceSheet(readAloud: ReadAloud, language: String, onDismiss: () -> Unit) {
    val list by readAloud.voices.available.collectAsStateWithLifecycle(initialValue = null)
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(string(R.string.voice_of_language, nameOf(language)), style = MaterialTheme.typography.titleMedium)
            VoicePicker(readAloud, language, list)
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(title)
        Card(border = cardBorder()) { Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), content = content) }
    }
}

/** [language] için ses listesi; her ses dinlenebilir. */
@Composable
private fun VoicePicker(readAloud: ReadAloud, language: String, list: VoiceList?) {
    val saved by remember(readAloud, language) { readAloud.voices.choice(language) }.collectAsStateWithLifecycle(initialValue = null)
    val preview by readAloud.preview.collectAsStateWithLifecycle()
    DisposableEffect(readAloud) { onDispose { readAloud.stopPreview() } }
    val choice = saved ?: return
    val network by readAloud.voices.network.collectAsStateWithLifecycle(initialValue = false)
    // null = henüz okunmadı, boş = girilmemiş
    val apis by remember(readAloud) { readAloud.voices.api.map(::listOfNotNull) }.collectAsStateWithLifecycle(initialValue = null)
    val all = list?.voices.orEmpty().filter { it.language == language }
    val voices = all.filter { network || !it.network }
    val titles = voices.groupBy { it.choice.engine }.values
        .flatMap { ofEngine -> ofEngine.mapIndexed { i, voice -> voice.choice to string(R.string.voice_numbered, i + 1) } }.toMap()

    Column {
        @Composable
        fun option(title: String, detail: String, option: VoiceChoice) = VoiceRow(
            title, detail,
            selected = option == choice,
            playing = preview?.let { it.choice == option && it.message == null } == true,
            onSelect = { readAloud.selectVoice(language, option) },
            onListen = { readAloud.preview(language, option) },
            onStop = readAloud::stopPreview,
        )
        option(string(R.string.voice_automatic), string(R.string.voice_automatic_hint), VoiceChoice.Automatic)
        voices.forEach { option(titles.getValue(it.choice), detailOf(it), it.choice) }
        apis?.firstOrNull()?.let { option(string(R.string.speech_api_voice), detailOf(it), VoiceChoice.Api) }
    }
    if (list == null || list.loading) CircularProgressIndicator(Modifier.size(24.dp))
    preview?.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    if (list?.loading == false && choice is VoiceChoice.Device && voices.none { it.choice == choice }) {
        val off = all.any { it.choice == choice }
        Text(string(if (off) R.string.voice_network_off else R.string.voice_gone), color = MaterialTheme.colorScheme.error)
    }
    if (choice == VoiceChoice.Api && apis?.isEmpty() == true) Text(string(R.string.speech_api_missing), color = MaterialTheme.colorScheme.error)
    val hidden = all.size - voices.size
    if (hidden > 0) Hint(plural(R.plurals.network_voices_hidden, hidden, hidden))
    InstallVoice()
    when (choice) {
        VoiceChoice.Automatic -> Hint(string(R.string.dialogue_voice_needs_choice))
        VoiceChoice.Api -> Hint(string(R.string.dialogue_voice_in_api))
        is VoiceChoice.Device ->
            DialogueVoice(readAloud, language, titles.filterKeys { it.engine == choice.engine && it != choice }, loaded = list?.loading == false)
    }
}

/** @param titles anlatıcının motorundaki diğer sesler ve listedeki adları */
@Composable
private fun DialogueVoice(readAloud: ReadAloud, language: String, titles: Map<VoiceChoice.Device, String>, loaded: Boolean) {
    val selected by remember(readAloud, language) { readAloud.voices.dialogue(language) }.collectAsStateWithLifecycle(initialValue = null)
    OptionSetting(
        string(R.string.dialogue_voice), listOf(null) + titles.keys, selected,
        { if (it == null) string(R.string.dialogue_voice_same) else titles[it] ?: it.name },
        hint = string(R.string.dialogue_voice_hint),
    ) { readAloud.selectDialogueVoice(language, it) }
    if (loaded && selected != null && selected !in titles) Text(string(R.string.dialogue_voice_unavailable), color = MaterialTheme.colorScheme.error)
}

private fun detailOf(api: SpeechApi): String =
    listOf(string(R.string.voice_needs_network), URL(api.address).host, api.model, api.voice).filter { it.isNotEmpty() }.joinToString(" · ")

/** Motorun sese verdiği ad, aynı numaralı seslerin karışmaması için görünür. */
private fun detailOf(voice: DeviceVoice): String =
    listOfNotNull(
        string(R.string.voice_needs_network).takeIf { voice.network },
        voice.engine,
        voice.locale.getDisplayCountry(AppLanguage.locale).ifEmpty { null },
        voice.choice.name,
    ).joinToString(" · ")

@Composable
private fun VoiceRow(title: String, detail: String, selected: Boolean, playing: Boolean, onSelect: () -> Unit, onListen: () -> Unit, onStop: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).selectable(selected, role = Role.RadioButton, onClick = onSelect),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(20.dp)) { if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
        Column(Modifier.weight(1f).padding(horizontal = 14.dp, vertical = 4.dp)) {
            Text(title, color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        IconButton(onClick = if (playing) onStop else onListen) {
            if (playing) {
                Icon(Icons.Filled.Stop, contentDescription = string(R.string.voice_sample_stop))
            } else {
                Icon(Icons.Filled.PlayArrow, contentDescription = string(R.string.voice_sample))
            }
        }
    }
}

@Composable
internal fun Hint(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

private fun nameOf(language: String): String =
    localeOf(language).getDisplayLanguage(AppLanguage.locale).replaceFirstChar { it.titlecase(AppLanguage.locale) }
