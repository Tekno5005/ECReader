/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.settings.BuiltInStyles
import io.github.tekno5005.ecreader.settings.NamedStyle
import io.github.tekno5005.ecreader.settings.PageTurn
import io.github.tekno5005.ecreader.settings.ReadingFont
import io.github.tekno5005.ecreader.settings.ReadingStyle
import io.github.tekno5005.ecreader.settings.SettingsRepository
import io.github.tekno5005.ecreader.settings.TextAlignment
import io.github.tekno5005.ecreader.settings.ThemeMode
import io.github.tekno5005.ecreader.ui.components.AppMenu
import io.github.tekno5005.ecreader.ui.components.AppMenuItem
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Ayar panelinin hangi okuyucu için açıldığı. PDF'te metin ayarları gösterilmez. */
enum class ReaderKind { PDF, EPUB, PLUGIN }

/**
 * Okuyucu ayarları tek panelde: sayfa çevirme, renk düzeni, metin tarzı, yazı tipi,
 * boyut, kalınlık, satır aralığı, hizalama, iki sayfa, kenar boşluğu ve genel tercihler.
 * Değerler doğrudan [SettingsRepository]'ye yazılır; okuyucular akışlardan izler.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderSettingsSheet(settings: SettingsRepository, kind: ReaderKind, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val theme by settings.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
    val style by settings.readingStyle.collectAsStateWithLifecycle(initialValue = ReadingStyle())
    val custom by settings.customStyles.collectAsStateWithLifecycle(initialValue = emptyList())
    val turnFlow = if (kind == ReaderKind.PDF) settings.pdfPageTurn else settings.epubPageTurn
    val pageTurn by turnFlow.collectAsStateWithLifecycle(initialValue = PageTurn.HORIZONTAL)
    val twoPages by settings.twoPagesLandscape.collectAsStateWithLifecycle(initialValue = true)
    val volumeKeys by settings.volumeKeys.collectAsStateWithLifecycle(initialValue = true)
    val autoOpen by settings.autoOpenLast.collectAsStateWithLifecycle(initialValue = false)

    fun update(change: (ReadingStyle) -> ReadingStyle) {
        scope.launch { settings.updateReadingStyle(change) }
    }

    var saveDialog by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<NamedStyle?>(null) }
    val reflow = kind != ReaderKind.PDF

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 4.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (kind != ReaderKind.PLUGIN) {
                SettingRow("Sayfa çevirme") {
                    ChipRow(PageTurn.entries, pageTurn, { it.label }) {
                        scope.launch {
                            if (kind == ReaderKind.PDF) settings.setPdfPageTurn(it) else settings.setEpubPageTurn(it)
                        }
                    }
                }
            }
            SettingRow("Renk düzeni") {
                ChipRow(ThemeMode.entries, theme, { it.label() }) { scope.launch { settings.setThemeMode(it) } }
            }
            if (theme == ThemeMode.SYSTEM || theme == ThemeMode.LIGHT) {
                Hint("Sistem ve Açık düzende sayfalar orijinal renkleriyle gösterilir.")
            }

            if (reflow) {
                HorizontalDivider()
                Text("Metin tarzı", style = MaterialTheme.typography.titleSmall)
                StyleChips(
                    styles = BuiltInStyles + custom,
                    current = style,
                    onSelect = { s ->
                        scope.launch {
                            settings.setReadingStyle(s.style)
                            s.theme?.let { settings.setThemeMode(it) }
                        }
                    },
                    onDelete = { s -> deleteTarget = s },
                    onAdd = { saveDialog = true },
                )

                SettingRow("Yazı tipi") { FontPicker(style.font) { f -> update { it.copy(font = f) } } }

                SettingRow("Yazı boyutu") {
                    PercentStepper(
                        value = style.fontSize,
                        min = ReadingStyle.MIN_SIZE,
                        max = ReadingStyle.MAX_SIZE,
                        step = 0.05,
                    ) { v -> update { it.copy(fontSize = v) } }
                }

                Column {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Yazı kalınlığı", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                        Text("%${(style.fontWeight * 100).roundToInt()}", style = MaterialTheme.typography.labelLarge)
                    }
                    // Kaydırırken yalnızca yerel değer değişir; bırakınca kaydedilir (her adımda yeniden sayfalama olmasın).
                    var local by remember(style.fontWeight) { mutableFloatStateOf(style.fontWeight.toFloat()) }
                    Slider(
                        value = local,
                        onValueChange = { local = it },
                        onValueChangeFinished = { update { s -> s.copy(fontWeight = local.toDouble()) } },
                        valueRange = ReadingStyle.MIN_WEIGHT.toFloat()..ReadingStyle.MAX_WEIGHT.toFloat(),
                    )
                }

                SettingRow("Satır aralığı") {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = style.lineHeight == null,
                            onClick = { update { it.copy(lineHeight = if (it.lineHeight == null) 1.5 else null) } },
                            label = { Text("Özgün") },
                        )
                        if (style.lineHeight != null) {
                            PercentStepper(
                                value = style.lineHeight!!,
                                min = ReadingStyle.MIN_LINE,
                                max = ReadingStyle.MAX_LINE,
                                step = 0.1,
                            ) { v -> update { it.copy(lineHeight = v) } }
                        }
                    }
                }

                SettingRow("Metin hizalama") {
                    EnumDropdown(TextAlignment.entries, style.align, { it.label }) { a -> update { it.copy(align = a) } }
                }
                SwitchRow("Sözcük kesme (tireleme)", style.hyphens) { on -> update { it.copy(hyphens = on) } }
                SwitchRow("Sayfa kenar boşluğu", style.margins) { on -> update { it.copy(margins = on) } }
            }

            HorizontalDivider()
            if (kind != ReaderKind.PLUGIN) {
                SwitchRow(
                    "Yatay yönde iki sayfa",
                    twoPages,
                    hint = if (kind == ReaderKind.PDF) "Yatay sayfa çevirmede, ekran genişken iki sayfa yan yana." else
                        "Telefon yatayken veya katlanabilir ekran açıkken iki sütun.",
                ) { scope.launch { settings.setTwoPagesLandscape(it) } }
            }
            SwitchRow("Ses tuşlarıyla sayfa çevir", volumeKeys) { scope.launch { settings.setVolumeKeys(it) } }
            SwitchRow(
                "Açılışta son kitabı aç",
                autoOpen,
                hint = "Uygulama açılınca en son okunan kitap kaldığı yerden açılır.",
            ) { scope.launch { settings.setAutoOpenLast(it) } }
        }
    }

    if (saveDialog) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { saveDialog = false },
            title = { Text("Metin tarzını kaydet") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Şu anki yazı tipi, boyut, kalınlık, satır aralığı, hizalama ve renk düzeni kaydedilir.")
                    OutlinedTextField(value = name, onValueChange = { name = it.take(32) }, label = { Text("Ad") }, singleLine = true)
                }
            },
            confirmButton = {
                TextButton(
                    enabled = name.isNotBlank(),
                    onClick = {
                        scope.launch { settings.saveCustomStyle(name.trim(), style, theme) }
                        saveDialog = false
                    },
                ) { Text("Kaydet") }
            },
            dismissButton = { TextButton(onClick = { saveDialog = false }) { Text("Vazgeç") } },
        )
    }
    deleteTarget?.let { target ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("\"${target.name}\" silinsin mi?") },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { settings.deleteCustomStyle(target.id) }
                    deleteTarget = null
                }) { Text("Sil") }
            },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Vazgeç") } },
        )
    }
}

// ------------------------------------------------------------------ parçalar

@Composable
private fun SettingRow(label: String, content: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).padding(end = 8.dp))
        content()
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, hint: String? = null, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            hint?.let { Hint(it) }
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun Hint(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun <T> ChipRow(items: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { item ->
            FilterChip(selected = item == selected, onClick = { onSelect(item) }, label = { Text(label(item)) })
        }
    }
}

@Composable
private fun <T> EnumDropdown(items: List<T>, selected: T, label: (T) -> String, onSelect: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, shape = MaterialTheme.shapes.small) {
            Text(label(selected))
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        AppMenu(expanded = open, onDismiss = { open = false }) {
            items.forEach { item ->
                AppMenuItem(text = label(item), selected = item == selected, onClick = {
                    open = false
                    onSelect(item)
                })
            }
        }
    }
}

@OptIn(ExperimentalTextApi::class)
@Composable
private fun FontPicker(selected: ReadingFont, onSelect: (ReadingFont) -> Unit) {
    val assets = LocalContext.current.assets
    val families = remember(assets) {
        ReadingFont.entries.associateWith { f ->
            when {
                f.regular != null -> FontFamily(Font(f.regular, assets))
                f == ReadingFont.SANS -> FontFamily.SansSerif
                f == ReadingFont.MONO || f == ReadingFont.DUOSPACE -> FontFamily.Monospace
                else -> FontFamily.Serif
            }
        }
    }
    var open by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { open = true }, shape = MaterialTheme.shapes.small) {
            Text(selected.label, fontFamily = families[selected])
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null)
        }
        AppMenu(expanded = open, onDismiss = { open = false }) {
            ReadingFont.entries.forEach { f ->
                AppMenuItem(
                    text = f.label,
                    selected = f == selected,
                    fontFamily = families[f],
                    onClick = {
                        open = false
                        onSelect(f)
                    },
                )
            }
        }
    }
}

/** − [ %değer ] + ; ortadaki kutuya elle yüzde yazılabilir. */
@Composable
private fun PercentStepper(value: Double, min: Double, max: Double, step: Double, onChange: (Double) -> Unit) {
    fun emit(v: Double) = onChange((Math.round(v.coerceIn(min, max) * 100) / 100.0))
    var text by remember(value) { mutableStateOf((value * 100).roundToInt().toString()) }
    // Yalnızca gerçekten düzenlendiyse kaydet: panel açılırken de "odak yok" olayı gelir.
    var wasFocused by remember { mutableStateOf(false) }
    fun commit() {
        val percent = text.filter { it.isDigit() }.toIntOrNull()
        if (percent == null) text = (value * 100).roundToInt().toString() else emit(percent / 100.0)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        FilledTonalIconButton(onClick = { emit(value - step) }, shape = MaterialTheme.shapes.small, enabled = value > min) {
            Icon(Icons.Filled.Remove, contentDescription = "Azalt")
        }
        OutlinedTextField(
            value = text,
            onValueChange = { text = it.filter(Char::isDigit).take(3) },
            singleLine = true,
            suffix = { Text("%") },
            textStyle = TextStyle(textAlign = TextAlign.End),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { commit() }),
            modifier = Modifier.width(92.dp).onFocusChanged {
                if (wasFocused && !it.isFocused) commit()
                wasFocused = it.isFocused
            },
        )
        FilledTonalIconButton(onClick = { emit(value + step) }, shape = MaterialTheme.shapes.small, enabled = value < max) {
            Icon(Icons.Filled.Add, contentDescription = "Artır")
        }
    }
}

@Composable
private fun StyleChips(
    styles: List<NamedStyle>,
    current: ReadingStyle,
    onSelect: (NamedStyle) -> Unit,
    onDelete: (NamedStyle) -> Unit,
    onAdd: () -> Unit,
) {
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        styles.forEach { s ->
            FilterChip(
                selected = s.style == current,
                onClick = { onSelect(s) },
                label = { Text(s.name) },
                // Kullanıcı tarzlarında silme düğmesi.
                trailingIcon = if (s.builtIn) null else {
                    {
                        Icon(
                            Icons.Filled.Close,
                            contentDescription = "Sil",
                            modifier = Modifier.size(18.dp).clickable { onDelete(s) },
                        )
                    }
                },
            )
        }
        FilterChip(
            selected = false,
            onClick = onAdd,
            label = { Text("Kaydet") },
            leadingIcon = { Icon(Icons.Filled.Add, contentDescription = null) },
        )
    }
}

private fun ThemeMode.label() = when (this) {
    ThemeMode.SYSTEM -> "Sistem"
    ThemeMode.LIGHT -> "Açık"
    ThemeMode.NIGHT -> "Gece"
    ThemeMode.SEPIA -> "Sepya"
}
