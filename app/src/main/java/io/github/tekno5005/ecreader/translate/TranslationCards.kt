/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.translate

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
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.AppLanguage
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.online.ApiException
import io.github.tekno5005.ecreader.reader.OptionSetting
import kotlinx.coroutines.launch
import java.util.Locale

/** Seçilen metnin açılacağı uygulama. */
@Composable
fun TranslationAppCard(translation: Translation) {
    val scope = rememberCoroutineScope()
    val apps by produceState<List<TextApp>?>(null, translation) { value = translation.apps() }
    val component by translation.app.collectAsStateWithLifecycle(initialValue = null)
    val found = apps ?: return
    if (found.isEmpty()) {
        Hint(string(R.string.no_translation_app))
        return
    }
    OptionSetting(
        string(R.string.open_selection_in), listOf(null) + found, found.firstOrNull { it.component == component },
        { it?.label ?: string(R.string.translation_app_ask) },
        hint = string(R.string.translation_app_hint), first = true,
    ) { scope.launch { translation.selectApp(it) } }
}

/** Kullanıcının kendi çeviri servisi. */
@Composable
fun TranslationApiCard(translation: Translation) {
    var saved by remember { mutableStateOf<TranslationApi?>(null) }
    var loaded by remember { mutableStateOf(false) }
    // Yaşam döngüsüne bağlı değildir: anahtarı kopyalamak için başka uygulamaya geçip dönünce yazılanlar silinmesin.
    LaunchedEffect(translation) {
        translation.api.collect {
            saved = it
            loaded = true
        }
    }
    if (loaded) key(saved) { ApiForm(translation, saved) }
}

@Composable
private fun ApiForm(translation: Translation, saved: TranslationApi?) {
    val scope = rememberCoroutineScope()
    var kind by remember { mutableStateOf(saved?.kind ?: ApiKind.DEEPL) }
    var address by remember { mutableStateOf(saved?.address ?: kind.defaultAddress) }
    // rememberTextFieldState değil: o, anahtarı Android'in diske de yazabildiği ekran durumuna koyar.
    val secret = remember { TextFieldState(saved?.key.orEmpty()) }
    var model by remember { mutableStateOf(saved?.model.orEmpty()) }
    var target by remember { mutableStateOf(saved?.target ?: appTarget()) }
    var error by remember { mutableStateOf<String?>(null) }

    OptionSetting(
        string(R.string.api_kind), ApiKind.entries, kind, { it.label },
        hint = when (kind) {
            ApiKind.DEEPL -> string(R.string.api_hint_deepl)
            ApiKind.LIBRE -> string(R.string.api_hint_libre)
            ApiKind.CHAT -> string(R.string.api_hint_chat)
        },
        first = true,
    ) {
        kind = it
        address = it.defaultAddress
    }
    OutlinedTextField(
        address, { address = it }, label = { Text(string(R.string.api_address)) }, singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri), modifier = Modifier.fillMaxWidth(),
    )
    OutlinedSecureTextField(secret, label = { Text(string(R.string.api_key)) }, modifier = Modifier.fillMaxWidth())
    if (kind == ApiKind.CHAT) {
        OutlinedTextField(
            model, { model = it }, label = { Text(string(R.string.api_model)) }, singleLine = true,
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false), modifier = Modifier.fillMaxWidth(),
        )
    }
    OptionSetting(string(R.string.translate_into), TargetLanguage.entries, target, ::labelOf, first = true) { target = it }
    error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    val unchanged = saved != null && saved.kind == kind && saved.address == address && saved.key == secret.text.toString() &&
        saved.model == model && saved.target == target
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(
            shape = MaterialTheme.shapes.small,
            enabled = !unchanged,
            onClick = {
                try {
                    val api = TranslationApi.of(kind, address, secret.text.toString(), model, target)
                    error = null
                    scope.launch { translation.save(api) }
                } catch (e: ApiException) {
                    error = e.message
                }
            },
        ) { Text(if (unchanged) string(R.string.saved) else string(R.string.save)) }
        if (saved != null) {
            OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { scope.launch { translation.removeApi() } }) { Text(string(R.string.remove)) }
        }
    }
    Hint(string(R.string.api_privacy))
}

/** Arayüzün dili; listede yoksa ilki. */
private fun appTarget() = TargetLanguage.entries.firstOrNull { it.code == AppLanguage.locale.language } ?: TargetLanguage.entries.first()

private fun labelOf(language: TargetLanguage): String =
    Locale.forLanguageTag(language.code).getDisplayLanguage(AppLanguage.locale).replaceFirstChar { it.titlecase(AppLanguage.locale) }

@Composable
private fun Hint(text: String) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
