/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.speech

import android.content.ActivityNotFoundException
import android.content.Intent
import android.speech.tts.TextToSpeech
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.SkipNext
import androidx.compose.material.icons.filled.SkipPrevious
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.AppLanguage
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.reader.Stepper
import kotlin.math.roundToInt

/** Okunan cümlenin rengi; notların sarısından ayrı. */
val SpeechTint = Color(0xFF64B5F6)

/** Bu ekranın okuması; başka kitabınki ya da hiçbiri yoksa null. Ekran görünmezken güncellenmez. */
@Composable
fun ReadAloud.stateFor(key: String): SpeechState? {
    val current by state.collectAsStateWithLifecycle()
    return current?.takeIf { it.key == key }
}

/** Okuyucu kapanınca okumayı da kapatır. [keep] true ise (sonraki bölümün ekranına geçiş) sürer. */
@Composable
fun ReadAloudLifecycle(readAloud: ReadAloud, key: String, keep: () -> Boolean = { false }) {
    LifecycleStartEffect(readAloud, key) {
        readAloud.viewers += key
        onStopOrDispose { readAloud.viewers -= key }
    }
    DisposableEffect(readAloud, key) {
        onDispose { if (!keep()) readAloud.stop(key) }
    }
}

/** Okuyucunun alt menüsünde: başlatma tuşu, okuma sürerken kontroller. */
@Composable
fun ReadAloudControls(readAloud: ReadAloud, state: SpeechState?, speed: Double, onStart: () -> Unit) {
    if (state == null) {
        TextButton(onClick = onStart, shape = MaterialTheme.shapes.small) {
            Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, modifier = Modifier.padding(end = 8.dp))
            Text(string(R.string.read_aloud_start))
        }
        return
    }
    var choosingVoice by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        state.message?.let {
            Text(it, style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 8.dp))
            if (state.missingVoice) InstallVoice()
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            IconButton(onClick = readAloud::previous) {
                Icon(Icons.Filled.SkipPrevious, contentDescription = string(R.string.previous_sentence))
            }
            IconButton(onClick = readAloud::toggle) {
                if (state.playing) {
                    Icon(Icons.Filled.Pause, contentDescription = string(R.string.pause))
                } else {
                    Icon(Icons.Filled.PlayArrow, contentDescription = string(R.string.play))
                }
            }
            IconButton(onClick = readAloud::next) {
                Icon(Icons.Filled.SkipNext, contentDescription = string(R.string.next_sentence))
            }
            IconButton(enabled = state.language != null, onClick = { choosingVoice = true }) {
                Icon(Icons.Filled.RecordVoiceOver, contentDescription = string(R.string.choose_voice))
            }
            IconButton(onClick = readAloud::stop) {
                Icon(Icons.Filled.Close, contentDescription = string(R.string.read_aloud_close))
            }
        }
        fun step(by: Int) = readAloud.setSpeed(((speed * 10).roundToInt() + by) / 10.0)
        Stepper(
            string(R.string.speech_speed),
            onPrevious = if (speed > MIN_SPEED + 0.01) ({ step(-1) }) else null,
            onNext = if (speed < MAX_SPEED - 0.01) ({ step(1) }) else null,
        ) {
            Text(string(R.string.speech_speed_value, String.format(AppLanguage.locale, "%.1f", speed)), style = MaterialTheme.typography.bodyLarge)
        }
    }
    if (choosingVoice) state.language?.let { VoiceSheet(readAloud, it, onDismiss = { choosingVoice = false }) }
}

@Composable
internal fun InstallVoice() {
    val context = LocalContext.current
    TextButton(
        shape = MaterialTheme.shapes.small,
        onClick = {
            // Ses verisi ekranı olmayan motorlarda sistemin metin okuma ayarı açılır.
            for (action in listOf(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA, "com.android.settings.TTS_SETTINGS")) {
                try {
                    context.startActivity(Intent(action))
                    return@TextButton
                } catch (e: ActivityNotFoundException) {
                    continue
                } catch (e: SecurityException) {
                    continue
                }
            }
        },
    ) { Text(string(R.string.install_voice)) }
}

private const val MIN_SPEED = 0.5
private const val MAX_SPEED = 3.0
