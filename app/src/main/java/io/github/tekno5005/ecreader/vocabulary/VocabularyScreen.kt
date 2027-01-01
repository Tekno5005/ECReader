/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.vocabulary

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.data.VocabularyEntity
import io.github.tekno5005.ecreader.data.shownPlace
import io.github.tekno5005.ecreader.language.AppLanguage
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.plugins.InstalledPlugin
import io.github.tekno5005.ecreader.plugins.PluginRepository
import io.github.tekno5005.ecreader.plugins.studyLauncher
import io.github.tekno5005.ecreader.ui.components.AppScaffold
import io.github.tekno5005.ecreader.ui.components.BackButton
import io.github.tekno5005.ecreader.ui.components.FittingText
import io.github.tekno5005.ecreader.ui.components.cardBorder
import kotlinx.coroutines.launch
import java.text.DateFormat
import java.util.Date

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VocabularyScreen(words: WordService, plugins: PluginRepository, onBack: () -> Unit) {
    val flow = remember(words) { words.observeAll() }
    val items by flow.collectAsStateWithLifecycle(initialValue = null)
    val snackbar = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var expanded by rememberSaveable { mutableStateOf<Long?>(null) }
    var study by remember { mutableStateOf<InstalledPlugin?>(null) }
    var refreshKey by remember { mutableIntStateOf(0) }
    val openStudy = studyLauncher(plugins)

    // Eklenti kaldırılıp geri dönülünce düğme kalmasın.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refreshKey++ }
    LaunchedEffect(refreshKey) { study = plugins.studyPlugin() }

    AppScaffold(
        topBar = {
            TopAppBar(
                title = { FittingText(items?.let { string(R.string.vocabulary_count, it.size) } ?: string(R.string.vocabulary)) },
                navigationIcon = { BackButton(onBack) },
                actions = {
                    study?.let { plugin ->
                        Button(onClick = { openStudy(plugin) }, shape = MaterialTheme.shapes.small, modifier = Modifier.padding(end = 8.dp)) {
                            Text(string(R.string.study))
                        }
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        val list = items
        when {
            list == null -> Unit
            list.isEmpty() -> Box(Modifier.fillMaxSize().padding(padding).padding(32.dp)) {
                Text(
                    string(R.string.no_words),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            else -> LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxSize().padding(padding),
            ) {
                items(list, key = { it.id }) { item ->
                    WordCard(
                        item = item,
                        expanded = expanded == item.id,
                        onClick = { expanded = if (expanded == item.id) null else item.id },
                        onDelete = {
                            scope.launch {
                                words.delete(item)
                                val r = snackbar.showSnackbar(string(R.string.word_deleted, item.word), actionLabel = string(R.string.undo))
                                if (r == SnackbarResult.ActionPerformed) words.restore(item)
                            }
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun WordCard(item: VocabularyEntity, expanded: Boolean, onClick: () -> Unit, onDelete: () -> Unit) {
    val senses = item.translation?.split(" | ").orEmpty()
    Card(
        Modifier.fillMaxWidth().animateContentSize().clip(MaterialTheme.shapes.medium).clickable(onClick = onClick),
        border = cardBorder(),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(item.word, style = MaterialTheme.typography.titleMedium)
                    if (!expanded) {
                        Text(
                            senses.firstOrNull() ?: string(R.string.no_translation),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (expanded) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Filled.Delete, contentDescription = string(R.string.delete))
                    }
                }
            }
            if (expanded) {
                if (item.headword != null && !item.headword.equals(item.word, ignoreCase = true)) {
                    Text("→ ${item.headword}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                }
                senses.take(8).forEachIndexed { i, s -> Text("${i + 1}. $s", style = MaterialTheme.typography.bodyMedium) }
                if (item.sentence.isNotBlank()) {
                    Text(
                        highlight(item.sentence, item.word),
                        style = MaterialTheme.typography.bodyMedium,
                        fontStyle = FontStyle.Italic,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
                val source = listOfNotNull(item.bookTitle, item.location?.let(::shownPlace)).joinToString(" · ")
                Text(
                    listOf(source, DateFormat.getDateInstance(DateFormat.MEDIUM, AppLanguage.locale).format(Date(item.createdAt)))
                        .filter { it.isNotBlank() }.joinToString(" — "),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Cümlede kelimeyi kalın gösterir. */
private fun highlight(sentence: String, word: String): AnnotatedString {
    val i = sentence.indexOf(word, ignoreCase = true)
    if (i < 0 || word.isEmpty()) return AnnotatedString(sentence)
    return buildAnnotatedString {
        append(sentence.substring(0, i))
        withStyle(SpanStyle(fontWeight = FontWeight.Bold, fontStyle = FontStyle.Normal)) {
            append(sentence.substring(i, i + word.length))
        }
        append(sentence.substring(i + word.length))
    }
}
