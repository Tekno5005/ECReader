/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.dictionary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.library.SectionTitle
import io.github.tekno5005.ecreader.reader.OptionSetting
import io.github.tekno5005.ecreader.translate.Translation
import io.github.tekno5005.ecreader.translate.TranslationApiCard
import io.github.tekno5005.ecreader.translate.TranslationAppCard
import io.github.tekno5005.ecreader.ui.components.AppScaffold
import io.github.tekno5005.ecreader.ui.components.BackButton
import io.github.tekno5005.ecreader.ui.components.ConfirmDialog
import io.github.tekno5005.ecreader.ui.components.FittingText
import io.github.tekno5005.ecreader.ui.components.cardBorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Ayarlar → Sözlük ve çeviri. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DictionaryScreen(dictionaries: Dictionaries, translation: Translation, onBack: () -> Unit) {
    val all by dictionaries.all.collectAsStateWithLifecycle(initialValue = emptyList())
    AppScaffold(
        topBar = { TopAppBar(title = { FittingText(string(R.string.dictionary_settings)) }, navigationIcon = { BackButton(onBack) }) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).imePadding().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            SettingsCard(string(R.string.dictionaries)) { Installed(dictionaries, all) }
            SettingsCard(string(R.string.download_dictionary)) { Download(dictionaries, all) }
            SettingsCard(string(R.string.translation_app)) { TranslationAppCard(translation) }
            SettingsCard(string(R.string.translation_api)) { TranslationApiCard(translation) }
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

/** Kelimelerin arandığı sözlüğü seçme ve indirileni silme. */
@Composable
private fun Installed(dictionaries: Dictionaries, all: List<Dictionary>) {
    val scope = rememberCoroutineScope()
    val active by dictionaries.active.collectAsStateWithLifecycle(initialValue = null)
    var deleting by remember { mutableStateOf<Dictionary?>(null) }
    Column {
        all.forEach { dictionary ->
            val selected = dictionary.id == active?.id
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    .selectable(selected, role = Role.RadioButton) { scope.launch { dictionaries.select(dictionary) } },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(20.dp)) { if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                Text(
                    dictionary.title,
                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f).padding(horizontal = 14.dp),
                )
                if (dictionary != dictionaries.builtIn) {
                    IconButton(onClick = { deleting = dictionary }) { Icon(Icons.Filled.Delete, contentDescription = string(R.string.delete)) }
                }
            }
        }
    }
    Hint(string(R.string.dictionaries_hint))
    deleting?.let { dictionary ->
        ConfirmDialog(
            title = string(R.string.delete_dictionary_title),
            confirm = string(R.string.delete),
            onConfirm = {
                deleting = null
                scope.launch { dictionaries.delete(dictionary) }
            },
            onDismiss = { deleting = null },
            danger = true,
        ) { Text(string(R.string.delete_dictionary_text, dictionary.title)) }
    }
}

/** WikDict'teki sözlükler ve süren indirme. */
@Stable
private class DownloadState(private val dictionaries: Dictionaries, private val scope: CoroutineScope) {
    /** Henüz istenmediyse null. */
    var online by mutableStateOf<List<OnlineDictionary>?>(null)
        private set
    var loading by mutableStateOf(false)
        private set

    /** 0-1; indirme yoksa null. */
    var progress by mutableStateOf<Float?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    fun load() {
        loading = true
        scope.launch {
            error = failureOf { online = dictionaries.online() }
            loading = false
        }
    }

    fun install(languages: LanguagePair) {
        progress = 0f
        scope.launch {
            error = failureOf { dictionaries.install(languages) { progress = it } }
            progress = null
        }
    }

    private suspend fun failureOf(work: suspend () -> Unit): String? = try {
        work()
        null
    } catch (e: DictionaryException) {
        e.message
    }
}

@Composable
private fun Download(dictionaries: Dictionaries, installed: List<Dictionary>) {
    val scope = rememberCoroutineScope()
    val state = remember(dictionaries) { DownloadState(dictionaries, scope) }
    val online = state.online
    val progress = state.progress
    if (online == null) {
        Hint(string(R.string.wikdict_hint))
        state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        OutlinedButton(enabled = !state.loading, shape = MaterialTheme.shapes.small, onClick = state::load) {
            Text(if (state.loading) string(R.string.loading_languages) else string(R.string.show_languages))
        }
        return
    }
    if (progress != null) {
        LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
        Hint(string(R.string.downloading_keep_open))
        return
    }
    val chosen = languageChoice(online)
    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    if (installed.any { it.id == chosen.languages.toString() }) {
        Text(string(R.string.dictionary_installed))
    } else {
        OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { state.install(chosen.languages) }) {
            Text(string(R.string.download_size, chosen.size))
        }
    }
    Hint(string(R.string.wikdict_license))
}

/** Kitabın ve anlamın dili; seçilen sözlüğü döndürür. */
@Composable
private fun languageChoice(online: List<OnlineDictionary>): OnlineDictionary {
    val sources = remember(online) { online.map { it.languages.from }.distinct().sortedBy { it.label } }
    var source by remember(online) { mutableStateOf(DictionaryLanguage.ENGLISH.takeIf { it in sources } ?: sources.first()) }
    var wanted by remember(online) { mutableStateOf(DictionaryLanguage.ofApp) }
    val available = online.filter { it.languages.from == source }.sortedBy { it.languages.to.label }
    val chosen = available.firstOrNull { it.languages.to == wanted } ?: available.first()
    Column {
        OptionSetting(string(R.string.book_language), sources, source, { it.label }, first = true) { source = it }
        OptionSetting(string(R.string.meaning_language), available.map { it.languages.to }, chosen.languages.to, { it.label }) { wanted = it }
    }
    return chosen
}

@Composable
private fun Hint(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
