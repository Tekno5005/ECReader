/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.themes

import android.content.ClipData
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboard
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.toClipEntry
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.AppLanguage
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.settings.SettingsRepository
import io.github.tekno5005.ecreader.ui.components.AppScaffold
import io.github.tekno5005.ecreader.ui.components.BackButton
import io.github.tekno5005.ecreader.ui.components.ConfirmDialog
import io.github.tekno5005.ecreader.ui.components.FittingText
import io.github.tekno5005.ecreader.ui.components.cardBorder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

/** Tarif dosyasını verir, yapay zekânın hazırladığı temayı kurar, kurulu temayı seçtirir ve kaldırır. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThemesScreen(settings: SettingsRepository, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val themes by settings.themes.all.collectAsStateWithLifecycle()
    val selected by settings.installedTheme.collectAsStateWithLifecycle(initialValue = null)
    var problems by remember { mutableStateOf<List<String>>(emptyList()) }
    var removing by remember { mutableStateOf<InstalledTheme?>(null) }

    val saveGuide = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) scope.launch { snackbar.showSnackbar(saveGuide(context, uri)) }
    }
    val pickTheme = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val installed = settings.themes.install(uri)
                settings.setInstalledTheme(installed.id)
                snackbar.showSnackbar(string(R.string.theme_installed, installed.theme?.name))
            } catch (e: ThemeException) {
                problems = e.problems
            }
        }
    }

    AppScaffold(
        topBar = { TopAppBar(title = { FittingText(string(R.string.install_theme)) }, navigationIcon = { BackButton(onBack) }) },
        snackbarHost = { SnackbarHost(snackbar) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Card(border = cardBorder()) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(string(R.string.theme_guide_title), style = MaterialTheme.typography.titleSmall)
                    Text(string(R.string.theme_guide_1))
                    OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { saveGuide.launch(string(R.string.theme_guide_file)) }) {
                        Text(string(R.string.theme_guide_save))
                    }
                    Text(string(R.string.theme_guide_2))
                    Text(string(R.string.theme_guide_3))
                    // Android .json dosyasının türünü her zaman bilmez; süzülürse seçilemez. İçeriği ThemeParser denetler.
                    OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { pickTheme.launch(arrayOf("*/*")) }) {
                        Text(string(R.string.install_theme_from_file))
                    }
                }
            }
            Card(border = cardBorder()) {
                Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    ThemeRow(string(R.string.own_look), selected == null, onSelect = {
                        scope.launch { settings.setBuiltInLook(settings.themeMode.first()) }
                    })
                    themes.forEach { installed ->
                        HorizontalDivider()
                        ThemeRow(
                            installed.theme?.name ?: string(R.string.theme_unreadable),
                            selected == installed,
                            onSelect = if (installed.theme == null) null else ({ scope.launch { settings.setInstalledTheme(installed.id) } }),
                            onRemove = { removing = installed },
                        )
                    }
                }
            }
            Card(border = cardBorder()) {
                Text(
                    string(R.string.themes_hint),
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
    }

    if (problems.isNotEmpty()) ProblemsDialog(problems, onDismiss = { problems = emptyList() })
    removing?.let { installed ->
        ConfirmDialog(
            title = string(R.string.remove_theme_title),
            confirm = string(R.string.remove),
            onConfirm = {
                removing = null
                scope.launch { settings.themes.remove(installed) }
            },
            onDismiss = { removing = null },
            danger = true,
        ) { Text(string(R.string.remove_theme_text)) }
    }
}

@Composable
private fun ThemeRow(name: String, selected: Boolean, onSelect: (() -> Unit)?, onRemove: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp)
            .selectable(selected, enabled = onSelect != null, role = Role.RadioButton) { onSelect?.invoke() }
            .padding(start = 16.dp, end = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, enabled = onSelect != null)
        Text(name, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(horizontal = 12.dp))
        if (onRemove != null) IconButton(onClick = onRemove) { Icon(Icons.Filled.Delete, contentDescription = string(R.string.remove_named_theme, name)) }
    }
}

/** Kopyalanan metin yapay zekâya olduğu gibi yapıştırılır. */
@Composable
private fun ProblemsDialog(problems: List<String>, onDismiss: () -> Unit) {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    val list = problems.joinToString("\n") { "- $it" }
    ConfirmDialog(
        title = string(R.string.theme_failed),
        confirm = string(R.string.copy),
        onConfirm = {
            val message = string(R.string.theme_problems_message, list)
            scope.launch {
                clipboard.setClipEntry(ClipData.newPlainText(string(R.string.theme_problems_label), message).toClipEntry())
                onDismiss()
            }
        },
        onDismiss = onDismiss,
        dismiss = string(R.string.close),
    ) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(string(R.string.theme_problems_hint))
            Text(list, style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** @return kullanıcıya gösterilecek sonuç */
private suspend fun saveGuide(context: Context, target: Uri): String = withContext(Dispatchers.IO) {
    try {
        val output = context.contentResolver.openOutputStream(target, "wt") ?: throw IOException(string(R.string.file_open_failed_lower))
        output.use { AppLanguage.context.resources.openRawResource(R.raw.theme_guide).use { guide -> guide.copyTo(it) } }
        string(R.string.theme_guide_saved)
    } catch (e: IOException) {
        string(R.string.theme_guide_not_saved, e.message)
    }
}
