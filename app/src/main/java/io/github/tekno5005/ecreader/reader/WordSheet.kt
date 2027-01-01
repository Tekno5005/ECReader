/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.dictionary.Dictionaries
import io.github.tekno5005.ecreader.dictionary.Dictionary
import io.github.tekno5005.ecreader.dictionary.DictionaryEntry
import io.github.tekno5005.ecreader.dictionary.TextTools
import io.github.tekno5005.ecreader.language.plural
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.translate.Translation
import io.github.tekno5005.ecreader.translate.TranslationSection
import io.github.tekno5005.ecreader.ui.components.ChoiceMenu
import io.github.tekno5005.ecreader.vocabulary.WordContext
import io.github.tekno5005.ecreader.vocabulary.WordService
import kotlinx.coroutines.launch

/** Seçilen kelimenin sözlükteki anlamı ve "Sözlüğe ekle" düğmesi, seçilen metnin çevirisi. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WordSheet(
    context: WordContext,
    words: WordService,
    translation: Translation,
    bookId: Long?,
    bookTitle: String,
    onDismiss: () -> Unit,
) {
    // Sözlükte aranamayacak kadar uzun seçim yalnızca çevrilir.
    val isWord = context.text.length <= TextTools.MAX_WORD

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (isWord) {
                Meaning(context, words, bookId, bookTitle)
                HorizontalDivider()
            } else {
                Text(context.text, style = MaterialTheme.typography.bodyMedium, maxLines = 8, overflow = TextOverflow.Ellipsis)
            }
            TranslationSection(translation, context.text)
        }
    }
}

@Composable
private fun Meaning(context: WordContext, words: WordService, bookId: Long?, bookTitle: String) {
    val scope = rememberCoroutineScope()
    val dictionary by words.dictionaries.active.collectAsStateWithLifecycle(initialValue = null)
    // null = aranıyor
    val entries by produceState<List<DictionaryEntry>?>(null, context, dictionary) {
        value = null
        value = dictionary?.lookup(context.word)
    }
    var added by remember(context) { mutableStateOf(false) }
    val word = TextTools.cleanWord(context.word)

    Text(word, style = MaterialTheme.typography.headlineSmall)
    val found = entries
    when {
        found == null -> CircularProgressIndicator(Modifier.size(24.dp))
        found.isEmpty() -> Text(string(R.string.word_not_found), color = MaterialTheme.colorScheme.onSurfaceVariant)
        else -> found.forEach { Entry(it, word) }
    }
    if (context.sentence.isNotBlank()) {
        HorizontalDivider()
        Text(context.sentence, style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic)
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        dictionary?.let { DictionaryChoice(words.dictionaries, it, Modifier.weight(1f)) }
        Button(
            shape = MaterialTheme.shapes.small,
            enabled = !added,
            onClick = {
                scope.launch {
                    words.add(context, bookId, bookTitle)
                    added = true
                }
            },
        ) {
            if (added) {
                Icon(Icons.Filled.Check, contentDescription = null)
                Text(string(R.string.in_vocabulary))
            } else {
                Text(string(R.string.add_word))
            }
        }
    }
}

@Composable
private fun Entry(entry: DictionaryEntry, word: String) {
    if (!entry.headword.equals(word, ignoreCase = true)) {
        Text("→ ${entry.headword}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
    }
    entry.senses.take(MAX_SENSES).forEachIndexed { i, sense ->
        Text("${i + 1}. $sense", style = MaterialTheme.typography.bodyLarge)
    }
    if (entry.senses.size > MAX_SENSES) {
        Text(plural(R.plurals.more_senses, entry.senses.size - MAX_SENSES, entry.senses.size - MAX_SENSES), style = MaterialTheme.typography.bodySmall)
    }
}

/** Aranan sözlüğün adı; birden çok sözlük varsa dokununca değiştirilir. */
@Composable
private fun DictionaryChoice(dictionaries: Dictionaries, active: Dictionary, modifier: Modifier) {
    val scope = rememberCoroutineScope()
    val all by dictionaries.all.collectAsStateWithLifecycle(initialValue = listOf(active))
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Row(
            Modifier.heightIn(min = 48.dp).clickable(enabled = all.size > 1, role = Role.Button) { open = true },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                active.title,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f, fill = false),
            )
            if (all.size > 1) Icon(Icons.Filled.ArrowDropDown, contentDescription = string(R.string.choose_dictionary))
        }
        ChoiceMenu(open, { open = false }, all.map { it.id }, active.id, { id -> all.first { it.id == id }.title }) { id ->
            scope.launch { dictionaries.select(all.first { it.id == id }) }
        }
    }
}

private const val MAX_SENSES = 8
