/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.translate

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.online.ApiException
import io.github.tekno5005.ecreader.ui.components.AppMenu
import io.github.tekno5005.ecreader.ui.components.AppMenuItem
import kotlinx.coroutines.launch

private sealed interface Progress {
    data object Running : Progress
    class Done(val text: String) : Progress
    class Failed(val message: String) : Progress
}

/** Seçilen [text] için kullanıcının servisi ve telefondaki çeviri uygulaması. Metin yalnızca düğmeye basınca gönderilir. */
@Composable
fun TranslationSection(translation: Translation, text: String) {
    val scope = rememberCoroutineScope()
    val api by translation.api.collectAsStateWithLifecycle(initialValue = null)
    val apps by produceState<List<TextApp>?>(null, translation) { value = translation.apps() }
    var progress by remember(text) { mutableStateOf<Progress?>(null) }

    if (text.length > TranslationApi.MAX_TEXT) {
        Hint(string(R.string.translation_too_long, TranslationApi.MAX_TEXT))
        return
    }
    when (val state = progress) {
        null -> Unit
        Progress.Running -> CircularProgressIndicator(Modifier.size(24.dp))
        is Progress.Done -> SelectionContainer { Text(state.text, style = MaterialTheme.typography.bodyLarge) }
        is Progress.Failed -> Text(state.message, color = MaterialTheme.colorScheme.error)
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        api?.let { service ->
            OutlinedButton(
                shape = MaterialTheme.shapes.small,
                enabled = progress != Progress.Running,
                onClick = {
                    progress = Progress.Running
                    scope.launch {
                        progress = try {
                            Progress.Done(service.translate(text))
                        } catch (e: ApiException) {
                            Progress.Failed(e.message.orEmpty())
                        }
                    }
                },
            ) { Text(string(R.string.translate_with, service.kind.label)) }
        }
        apps?.ifEmpty { null }?.let { AppButton(translation, it, text) }
    }
    if (api == null && apps?.isEmpty() == true) Hint(string(R.string.no_translation_way))
}

/** Seçilmiş uygulamayı açar; seçilmemişse önce sorar ve seçimi saklar. */
@Composable
private fun AppButton(translation: Translation, apps: List<TextApp>, text: String) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val component by translation.app.collectAsStateWithLifecycle(initialValue = null)
    val chosen = apps.firstOrNull { it.component == component }
    var choosing by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(
            shape = MaterialTheme.shapes.small,
            onClick = { if (chosen != null) open(context, translation, chosen, text) else choosing = true },
        ) { Text(if (chosen != null) string(R.string.open_in_app, chosen.label) else string(R.string.open_in_translation_app)) }
        AppMenu(choosing, { choosing = false }) {
            apps.forEach { app ->
                AppMenuItem(app.label, onClick = {
                    choosing = false
                    scope.launch { translation.selectApp(app) }
                    open(context, translation, app, text)
                })
            }
        }
    }
}

private fun open(context: Context, translation: Translation, app: TextApp, text: String) {
    translation.open(context, app, text)?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show() }
}

@Composable
private fun Hint(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
