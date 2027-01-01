/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.licenses

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.ui.components.AppScaffold
import io.github.tekno5005.ecreader.ui.components.BackButton
import io.github.tekno5005.ecreader.ui.components.FittingText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Uygulamanın içindeki bir bileşen; [file] lisans metninin `assets` içindeki yoludur. */
internal class Component(val name: String, val note: String, val file: String)

internal val COMPONENTS: List<Component> get() = listOf(
    Component(
        "ECReader",
        string(R.string.license_ecreader),
        "licenses/gpl-3.0.txt",
    ),
    Component("Readium Kotlin Toolkit, Readium CSS", string(R.string.license_readium), "licenses/readium.txt"),
    Component(
        string(R.string.license_readium_js),
        "Hammer.js, PixiJS, approx-string-match, css-selector-generator, matchAll, hash.js, object-assign, punycode. MIT",
        "licenses/readium-js.txt",
    ),
    Component(
        "AndroidX, Jetpack Compose, Room, DataStore, Media3",
        "© The Android Open Source Project. Apache-2.0",
        "licenses/apache-2.0.txt",
    ),
    Component("Kotlin, kotlinx", string(R.string.license_kotlin), "licenses/apache-2.0.txt"),
    Component("Coil, Okio, PhotoView, Timber, Koi", "Apache-2.0", "licenses/apache-2.0.txt"),
    Component(string(R.string.license_plugin_api), "Apache-2.0", "licenses/apache-2.0.txt"),
    Component("Protocol Buffers", "© Google Inc. BSD-3-Clause", "licenses/protobuf.txt"),
    Component("jsoup", "© Jonathan Hedley. MIT", "licenses/jsoup.txt"),
    Component("desugar_jdk_libs", string(R.string.license_desugar), "licenses/gpl-2.0-classpath.txt"),
    Component(
        "FreeDict English-Turkish 0.3",
        string(R.string.license_freedict),
        "licenses/gpl-3.0.txt",
    ),
    Component("Literata", string(R.string.license_font_ofl), "fonts/OFL-Literata.txt"),
    Component("Lora", string(R.string.license_font_ofl), "fonts/OFL-Lora.txt"),
    Component("Atkinson Hyperlegible Next", string(R.string.license_font_ofl), "fonts/OFL-AtkinsonHyperlegibleNext.txt"),
    Component("Comfortaa", string(R.string.license_font_ofl), "fonts/OFL-Comfortaa.txt"),
    Component("Pixelify Sans", string(R.string.license_font_ofl), "fonts/OFL-PixelifySans.txt"),
    Component("Source Serif 4", string(R.string.license_font_ofl), "fonts/OFL-SourceSerif4.txt"),
    Component(
        "OpenDyslexic",
        string(R.string.license_open_dyslexic),
        "licenses/opendyslexic.txt",
    ),
    Component("AccessibleDfA", string(R.string.license_accessible_dfa), "licenses/accessible-dfa.txt"),
    Component("iA Writer Duospace", string(R.string.license_duospace), "licenses/ia-writer-duospace.txt"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LicensesScreen(onBack: () -> Unit) {
    var opened by rememberSaveable { mutableStateOf<String?>(null) }
    val component = COMPONENTS.find { it.name == opened }
    val list = rememberLazyListState()
    BackHandler(enabled = component != null) { opened = null }
    AppScaffold(
        topBar = {
            TopAppBar(
                title = { FittingText(component?.name ?: string(R.string.licenses)) },
                navigationIcon = { BackButton { if (component != null) opened = null else onBack() } },
            )
        },
    ) { padding ->
        if (component != null) {
            LicenseText(component, Modifier.padding(padding))
        } else {
            LazyColumn(state = list, modifier = Modifier.fillMaxSize().padding(padding)) {
                items(COMPONENTS) { c ->
                    Column(Modifier.fillMaxWidth().clickable { opened = c.name }.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(c.name, style = MaterialTheme.typography.bodyLarge)
                        Text(c.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

@Composable
private fun LicenseText(component: Component, modifier: Modifier) {
    val context = LocalContext.current
    val paragraphs by produceState(emptyList<String>(), component) {
        value = withContext(Dispatchers.IO) { paragraphs(context, component.file) }
    }
    LazyColumn(contentPadding = PaddingValues(16.dp), modifier = modifier.fillMaxSize()) {
        items(paragraphs) { Text(it, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 12.dp)) }
    }
}

/** Uzun metin tek parça çizilmesin diye boş satırlardan bölünür. */
private fun paragraphs(context: Context, file: String): List<String> =
    context.assets.open(file).bufferedReader().use { it.readText() }.split(Regex("\\R\\s*\\R")).map { it.trimEnd() }.filter { it.isNotBlank() }
