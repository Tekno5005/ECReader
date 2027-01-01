/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.updates

import android.content.ActivityNotFoundException
import android.content.Context
import android.text.format.Formatter
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import io.github.tekno5005.ecreader.BuildConfig
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.AppLanguage
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.ui.components.AppScaffold
import io.github.tekno5005.ecreader.ui.components.BackButton
import io.github.tekno5005.ecreader.ui.components.FittingText
import io.github.tekno5005.ecreader.ui.components.cardBorder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

sealed interface DownloadState {
    class Running(val progress: Float) : DownloadState

    /** Dosya indi ve kurucuya verildi; kurulmadıysa yeniden verilebilir. */
    data object Ready : DownloadState
    class Failed(val message: String) : DownloadState
}

/** Güncelleme ve Eklentiler ekranlarının ortak işi. Ekran kapanınca süren indirme bırakılır. */
@Stable
class UpdateState(private val updates: Updates, private val scope: CoroutineScope, private val context: Context) {
    /** Denetlenmediyse null. */
    var release by mutableStateOf<Release?>(null)
        private set
    var checking by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var installed by mutableStateOf<Map<ReleasePart, InstalledPart>>(emptyMap())
        private set
    private val downloads = mutableStateMapOf<ReleasePart, DownloadState>()

    fun download(part: ReleasePart): DownloadState? = downloads[part]

    fun refreshInstalled() {
        scope.launch { installed = updates.installed() }
    }

    fun check() {
        checking = true
        error = null
        scope.launch {
            try {
                release = updates.latest()
            } catch (e: UpdateException) {
                error = e.message
            }
            checking = false
        }
    }

    fun install(part: ReleasePart, file: ReleaseFile) {
        downloads[part] = DownloadState.Running(0f)
        scope.launch {
            downloads[part] = try {
                val apk = updates.download(part, file) { downloads[part] = DownloadState.Running(it) }
                context.startActivity(updates.installIntent(apk))
                DownloadState.Ready
            } catch (e: UpdateException) {
                DownloadState.Failed(e.message.orEmpty())
            } catch (e: ActivityNotFoundException) {
                DownloadState.Failed(string(R.string.update_no_installer))
            }
        }
    }
}

@Composable
fun rememberUpdateState(updates: Updates): UpdateState {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val state = remember(updates) { UpdateState(updates, scope, context) }
    // Kurucudan dönünce kurulu sürüm yeniden okunur.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { state.refreshInstalled() }
    return state
}

/** Uygulamanın kendi güncellemesi; eklentilerinki Eklentiler ekranındadır ([PluginDownloads]). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UpdateScreen(updates: Updates, onBack: () -> Unit) {
    val state = rememberUpdateState(updates)
    AppScaffold(
        topBar = { TopAppBar(title = { FittingText(string(R.string.app_update)) }, navigationIcon = { BackButton(onBack) }) },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Card(border = cardBorder()) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(string(R.string.installed_version, BuildConfig.VERSION_NAME), style = MaterialTheme.typography.titleSmall)
                    Hint(string(R.string.app_update_hint))
                    CheckButton(state, string(R.string.check_for_update))
                }
            }
            state.release?.let { release ->
                Card(border = cardBorder()) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Text(string(R.string.latest_version, release.version), style = MaterialTheme.typography.titleSmall)
                        InstallRow(state, ReleasePart.APP, release.files.getValue(ReleasePart.APP))
                    }
                }
                Card(border = cardBorder()) {
                    Text(remember(release) { releaseNotes(release.notes) }, modifier = Modifier.padding(16.dp))
                }
            }
        }
    }
}

/** Eklentiler ekranında, son sürümle gelen eklentiler. */
@Composable
fun PluginDownloads(state: UpdateState) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(string(R.string.download_plugins), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 8.dp))
        val release = state.release
        if (release == null) {
            Card(border = cardBorder()) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Hint(string(R.string.download_plugins_hint))
                    CheckButton(state, string(R.string.show_plugins))
                }
            }
        } else {
            release.files.filterKeys { it != ReleasePart.APP }.forEach { (part, file) ->
                Card(border = cardBorder()) {
                    Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(part.title, style = MaterialTheme.typography.titleMedium)
                        part.about?.let { Hint(it) }
                        InstallRow(state, part, file)
                    }
                }
            }
        }
    }
}

@Composable
private fun CheckButton(state: UpdateState, label: String) {
    state.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    OutlinedButton(enabled = !state.checking, shape = MaterialTheme.shapes.small, onClick = state::check) {
        Text(if (state.checking) string(R.string.checking_github) else label)
    }
}

/** Kurulu sürüme göre durum ya da indirme düğmesi. */
@Composable
private fun InstallRow(state: UpdateState, part: ReleasePart, file: ReleaseFile) {
    val installed = state.installed[part]
    val download = state.download(part)
    when {
        installed != null && !installed.official -> Text(string(R.string.update_other_signature))
        installed != null && installed.versionCode >= file.versionCode -> Text(string(R.string.up_to_date))
        download is DownloadState.Running -> {
            LinearProgressIndicator(progress = { download.progress }, modifier = Modifier.fillMaxWidth())
            Hint(string(R.string.downloading_keep_open))
        }
        else -> {
            if (download is DownloadState.Failed) Text(download.message, color = MaterialTheme.colorScheme.error)
            OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { state.install(part, file) }) {
                Text(
                    when {
                        download == DownloadState.Ready -> string(R.string.install)
                        installed == null -> string(R.string.download_and_install, Formatter.formatShortFileSize(AppLanguage.context, file.size))
                        else -> string(R.string.download_and_update, Formatter.formatShortFileSize(AppLanguage.context, file.size))
                    },
                )
            }
        }
    }
}

@Composable
private fun Hint(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
