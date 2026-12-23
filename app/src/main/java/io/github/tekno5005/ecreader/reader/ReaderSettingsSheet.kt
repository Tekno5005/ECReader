/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.settings.AccentColor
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
 * Okuyucu ayarları tek panelde. Her ayarın adı üstte, altında hep aynı ‹ değer › kontrolü var:
 * oklar bir adım değiştirir, ortadaki değere dokununca sayı yazılır, liste açılır ya da
 * açık/kapalı değişir. Değerler doğrudan [SettingsRepository]'ye yazılır.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderSettingsSheet(settings: SettingsRepository, kind: ReaderKind, onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    val theme by settings.themeMode.collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
    val accent by settings.accent.collectAsStateWithLifecycle(initialValue = AccentColor.GRAY)
    val style by settings.readingStyle.collectAsStateWithLifecycle(initialValue = ReadingStyle())
    val turnFlow = if (kind == ReaderKind.PDF) settings.pdfPageTurn else settings.epubPageTurn
    val pageTurn by turnFlow.collectAsStateWithLifecycle(initialValue = PageTurn.HORIZONTAL)
    val twoPages by settings.twoPagesLandscape.collectAsStateWithLifecycle(initialValue = true)
    val volumeKeys by settings.volumeKeys.collectAsStateWithLifecycle(initialValue = true)
    val autoOpen by settings.autoOpenLast.collectAsStateWithLifecycle(initialValue = false)

    fun update(change: (ReadingStyle) -> ReadingStyle) {
        scope.launch { settings.updateReadingStyle(change) }
    }

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            OptionSetting(
                "Renk düzeni", ThemeMode.entries, theme, { it.label() },
                hint = if (theme == ThemeMode.SYSTEM || theme == ThemeMode.LIGHT) "Sayfalar orijinal renkleriyle gösterilir." else null,
                first = true,
            ) { scope.launch { settings.setThemeMode(it) } }
            OptionSetting("Vurgu rengi", AccentColor.entries, accent, { it.label }) {
                scope.launch { settings.setAccent(it) }
            }
            if (kind != ReaderKind.PLUGIN) {
                val turns = if (kind == ReaderKind.PDF) PageTurn.entries - PageTurn.CONTINUOUS else PageTurn.entries
                OptionSetting(
                    "Sayfa çevirme", turns, pageTurn, { it.label },
                    hint = if (pageTurn == PageTurn.CONTINUOUS) "Bölümler arka arkaya, tek akışta kayar." else null,
                ) {
                    scope.launch {
                        if (kind == ReaderKind.PDF) settings.setPdfPageTurn(it) else settings.setEpubPageTurn(it)
                    }
                }
            }

            if (kind != ReaderKind.PDF) {
                val families = rememberFontFamilies()
                OptionSetting("Yazı tipi", ReadingFont.entries, style.font, { it.label }, family = { families[it] }) { f ->
                    update { it.copy(font = f) }
                }
                NumberSetting(
                    "Yazı boyutu (%)", style.fontSize, ReadingStyle.MIN_SIZE..ReadingStyle.MAX_SIZE, 0.05, Percent,
                ) { v -> update { it.copy(fontSize = v) } }
                NumberSetting(
                    "Yazı kalınlığı (%)", style.fontWeight, ReadingStyle.MIN_WEIGHT..ReadingStyle.MAX_WEIGHT, 0.1, Percent,
                ) { v -> update { it.copy(fontWeight = v) } }
                NumberSetting(
                    "Satır aralığı", style.lineHeight, ReadingStyle.MIN_LINE..ReadingStyle.MAX_LINE, 0.1, Decimal,
                ) { v -> update { it.copy(lineHeight = v) } }
                OptionSetting("Metin hizalama", TextAlignment.entries, style.align, { it.label }) { a ->
                    update { it.copy(align = a) }
                }
                SwitchSetting("Sözcük kesme (tireleme)", style.hyphens) { on -> update { it.copy(hyphens = on) } }
                SwitchSetting("Sayfa kenar boşluğu", style.margins) { on -> update { it.copy(margins = on) } }
            }

            if (kind != ReaderKind.PLUGIN) {
                SwitchSetting(
                    "Yatay yönde iki sayfa",
                    twoPages,
                    hint = if (kind == ReaderKind.PDF) "Yatay sayfa çevirmede, ekran genişken iki sayfa yan yana." else
                        "Telefon yatayken veya katlanabilir ekran açıkken iki sütun.",
                ) { scope.launch { settings.setTwoPagesLandscape(it) } }
            }
            SwitchSetting("Ses tuşlarıyla sayfa çevir", volumeKeys) { scope.launch { settings.setVolumeKeys(it) } }
            SwitchSetting(
                "Açılışta son kitabı aç",
                autoOpen,
                hint = "Uygulama açılınca en son okunan kitap kaldığı yerden açılır.",
            ) { scope.launch { settings.setAutoOpenLast(it) } }
        }
    }
}

// ------------------------------------------------------------------ parçalar

/** Ad üstte, kontrol altta; ayarlar yarı geçirgen ince çizgiyle ayrılır. */
@Composable
private fun Setting(label: String, hint: String? = null, first: Boolean = false, control: @Composable () -> Unit) {
    Column {
        if (!first) HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f))
        Column(Modifier.padding(vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            control()
            hint?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Bütün ayarların ortak kontrolü: ‹ değer ›. Bir yönde adım yoksa o ok null'dır. */
@Composable
internal fun Stepper(label: String, onPrevious: (() -> Unit)?, onNext: (() -> Unit)?, value: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(48.dp).border(1.dp, MaterialTheme.colorScheme.outline),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { onPrevious?.invoke() }, enabled = onPrevious != null) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = "$label: önceki")
        }
        Box(Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.Center) { value() }
        IconButton(onClick = { onNext?.invoke() }, enabled = onNext != null) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = "$label: sonraki")
        }
    }
}

@Composable
private fun ValueText(text: String, onClick: () -> Unit, family: FontFamily? = null) {
    Box(Modifier.fillMaxSize().clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            fontFamily = family,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun <T> OptionSetting(
    label: String,
    items: List<T>,
    selected: T,
    text: (T) -> String,
    hint: String? = null,
    first: Boolean = false,
    family: (T) -> FontFamily? = { null },
    onSelect: (T) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    val index = items.indexOf(selected)
    Setting(label, hint, first) {
        Stepper(
            label,
            onPrevious = if (index > 0) ({ onSelect(items[index - 1]) }) else null,
            onNext = if (index < items.lastIndex) ({ onSelect(items[index + 1]) }) else null,
        ) {
            ValueText(text(selected), onClick = { open = true }, family = family(selected))
            AppMenu(expanded = open, onDismiss = { open = false }) {
                items.forEach { item ->
                    AppMenuItem(
                        text = text(item),
                        selected = item == selected,
                        fontFamily = family(item),
                        onClick = {
                            open = false
                            onSelect(item)
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun SwitchSetting(label: String, checked: Boolean, hint: String? = null, onChange: (Boolean) -> Unit) {
    Setting(label, hint) {
        Stepper(
            label,
            onPrevious = if (checked) ({ onChange(false) }) else null,
            onNext = if (!checked) ({ onChange(true) }) else null,
        ) {
            ValueText(if (checked) "Açık" else "Kapalı", onClick = { onChange(!checked) })
        }
    }
}

/** Sayının ekrandaki yazılışı. */
private class NumberFormat(val keyboard: KeyboardType, val show: (Double) -> String, val read: (String) -> Double?)

/** 1.05 <-> "105"; ayarın adında (%) yazar. */
private val Percent = NumberFormat(
    keyboard = KeyboardType.Number,
    show = { (it * 100).roundToInt().toString() },
    read = { text -> text.toIntOrNull()?.let { it / 100.0 } },
)

/** 1.5 <-> "1,5" */
private val Decimal = NumberFormat(
    keyboard = KeyboardType.Decimal,
    show = { v -> ((v * 100).roundToInt() / 100.0).toString().replace('.', ',') },
    read = { text -> text.replace(',', '.').toDoubleOrNull() },
)

@Composable
private fun NumberSetting(
    label: String,
    value: Double,
    range: ClosedFloatingPointRange<Double>,
    step: Double,
    format: NumberFormat,
    onChange: (Double) -> Unit,
) {
    val focus = LocalFocusManager.current
    var text by remember(value) { mutableStateOf(format.show(value)) }
    // Panel açılırken de "odak yok" olayı gelir; yalnızca gerçekten düzenlendiyse kaydedilir.
    var wasFocused by remember { mutableStateOf(false) }
    // Yazılıp henüz kaydedilmemiş sayı varsa oklar ondan devam eder.
    val current = format.read(text) ?: value

    fun set(v: Double) {
        val next = Math.round(v.coerceIn(range) * 100) / 100.0
        text = format.show(next)
        onChange(next)
    }

    Setting(label) {
        Stepper(
            label,
            onPrevious = if (current > range.start) ({ set(current - step) }) else null,
            onNext = if (current < range.endInclusive) ({ set(current + step) }) else null,
        ) {
            val textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onSurface, textAlign = TextAlign.Center)
            BasicTextField(
                value = text,
                onValueChange = { input -> text = input.filter { it.isDigit() || (format === Decimal && it in ",.") }.take(4) },
                singleLine = true,
                textStyle = textStyle,
                cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                keyboardOptions = KeyboardOptions(keyboardType = format.keyboard, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focus.clearFocus() }),
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { contentDescription = label }
                    .onFocusChanged {
                        if (wasFocused && !it.isFocused) set(format.read(text) ?: value)
                        wasFocused = it.isFocused
                    },
            )
        }
    }
}

@OptIn(ExperimentalTextApi::class)
@Composable
private fun rememberFontFamilies(): Map<ReadingFont, FontFamily> {
    val assets = LocalContext.current.assets
    return remember(assets) {
        ReadingFont.entries.associateWith { f ->
            when {
                f.regular != null -> FontFamily(Font(f.regular, assets))
                f == ReadingFont.SANS -> FontFamily.SansSerif
                f == ReadingFont.MONO || f == ReadingFont.DUOSPACE -> FontFamily.Monospace
                else -> FontFamily.Serif
            }
        }
    }
}

private fun ThemeMode.label() = when (this) {
    ThemeMode.SYSTEM -> "Sistem"
    ThemeMode.LIGHT -> "Açık"
    ThemeMode.NIGHT -> "Gece"
    ThemeMode.SEPIA -> "Sepya"
}
