/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.unit.dp
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.dictionary.DictionaryEntry
import io.github.tekno5005.ecreader.dictionary.TextTools
import io.github.tekno5005.ecreader.language.plural
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.vocabulary.WordContext
import io.github.tekno5005.ecreader.vocabulary.WordService
import kotlinx.coroutines.launch

/** Seçilen kelimenin çevirisi ve "Sözlüğe ekle" düğmesi. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WordSheet(
    context: WordContext,
    words: WordService,
    bookId: Long?,
    bookTitle: String,
    onDismiss: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    var loading by remember(context) { mutableStateOf(true) }
    var entry by remember(context) { mutableStateOf<DictionaryEntry?>(null) }
    var added by remember(context) { mutableStateOf(false) }
    LaunchedEffect(context) {
        entry = words.lookup(context.word)
        loading = false
    }
    val word = TextTools.cleanWord(context.word)

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(word, style = MaterialTheme.typography.headlineSmall)
            val e = entry
            when {
                loading -> CircularProgressIndicator(Modifier.size(24.dp))
                e == null -> Text(
                    string(R.string.word_not_found),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                else -> {
                    if (!e.headword.equals(word, ignoreCase = true)) {
                        Text("→ ${e.headword}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    }
                    e.senses.take(MAX_SENSES).forEachIndexed { i, sense ->
                        Text("${i + 1}. $sense", style = MaterialTheme.typography.bodyLarge)
                    }
                    if (e.senses.size > MAX_SENSES) {
                        Text(plural(R.plurals.more_senses, e.senses.size - MAX_SENSES, e.senses.size - MAX_SENSES), style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            if (context.sentence.isNotBlank()) {
                HorizontalDivider()
                Text(context.sentence, style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic)
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    string(R.string.dictionary_name),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                )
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
    }
}

private const val MAX_SENSES = 8
