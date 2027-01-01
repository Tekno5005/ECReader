/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader

import android.content.res.AssetManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material3.OutlinedButton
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
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.settings.AccentColor
import io.github.tekno5005.ecreader.settings.BuiltInFont
import io.github.tekno5005.ecreader.settings.FontException
import io.github.tekno5005.ecreader.settings.PageTurn
import io.github.tekno5005.ecreader.settings.ReadingFont
import io.github.tekno5005.ecreader.settings.ReadingStyle
import io.github.tekno5005.ecreader.settings.SettingsRepository
import io.github.tekno5005.ecreader.settings.TextAlignment
import io.github.tekno5005.ecreader.settings.ThemeMode
import io.github.tekno5005.ecreader.settings.ThemeOwnFont
import io.github.tekno5005.ecreader.settings.UserFont
import io.github.tekno5005.ecreader.settings.UserFonts
import io.github.tekno5005.ecreader.ui.components.ChoiceMenu
import io.github.tekno5005.ecreader.ui.components.ConfirmDialog
import io.github.tekno5005.ecreader.ui.components.menuBorder
import io.github.tekno5005.ecreader.ui.theme.LocalPageTheme
import io.github.tekno5005.ecreader.ui.theme.pageThemeFor
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/** Ayar panelinin hangi okuyucu için açıldığı. PDF'te metin, Excel tablosunda sayfa çevirme ayarları gösterilmez. */
enum class ReaderKind { PDF, EPUB, SHEET, PLUGIN }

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
    val installedTheme by settings.installedTheme.collectAsStateWithLifecycle(initialValue = null)
    val accent by settings.accent.collectAsStateWithLifecycle(initialValue = AccentColor.GRAY)
    val style by settings.readingStyle.collectAsStateWithLifecycle(initialValue = ReadingStyle())
    val turnFlow = if (kind == ReaderKind.PDF) settings.pdfPageTurn else settings.epubPageTurn
    val pageTurn by turnFlow.collectAsStateWithLifecycle(initialValue = PageTurn.HORIZONTAL)
    val twoPages by settings.twoPagesLandscape.collectAsStateWithLifecycle(initialValue = true)
    val volumeKeys by settings.volumeKeys.collectAsStateWithLifecycle(initialValue = true)
    val autoOpen by settings.autoOpenLast.collectAsStateWithLifecycle(initialValue = false)

    var screen by remember { mutableStateOf(false) }
    var textSelection by remember { mutableStateOf(false) }

    fun update(change: (ReadingStyle) -> ReadingStyle) {
        scope.launch { settings.updateReadingStyle(change) }
    }

    if (screen) {
        ReadingScreenSheet(settings, kind, onDismiss, onBack = { screen = false })
        return
    }
    if (textSelection) {
        TextSelectionSheet(settings, kind, onDismiss, onBack = { textSelection = false })
        return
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
                string(R.string.color_scheme), ThemeMode.entries, theme, { it.label },
                hint = if (LocalPageTheme.current != pageThemeFor(theme)) {
                    string(R.string.color_scheme_sheet_hint)
                } else {
                    listOfNotNull(
                        if (theme == ThemeMode.SYSTEM || theme == ThemeMode.LIGHT) string(R.string.color_scheme_original) else null,
                        if (installedTheme != null) string(R.string.color_scheme_theme_hint) else null,
                    ).joinToString(" ").ifEmpty { null }
                },
                first = true,
            ) { scope.launch { settings.setThemeMode(it) } }
            if (installedTheme == null) {
                OptionSetting(string(R.string.interface_color), AccentColor.entries, accent, { it.label }) {
                    scope.launch { settings.setAccent(it) }
                }
            }
            if (kind == ReaderKind.PDF || kind == ReaderKind.EPUB) {
                val turns = if (kind == ReaderKind.PDF) PageTurn.entries - PageTurn.CONTINUOUS else PageTurn.entries
                OptionSetting(
                    string(R.string.page_turning), turns, pageTurn, { it.label },
                    hint = if (pageTurn == PageTurn.CONTINUOUS) string(R.string.page_turning_continuous_hint) else null,
                ) {
                    scope.launch {
                        if (kind == ReaderKind.PDF) settings.setPdfPageTurn(it) else settings.setEpubPageTurn(it)
                    }
                }
            }
            LinkSetting(string(R.string.reading_screen), hint = string(R.string.reading_screen_summary)) { screen = true }
            // Web roman bölümünde seçim menüsü yoktur; uzun basılan kelimenin çevirisi açılır.
            if (kind != ReaderKind.PLUGIN) {
                LinkSetting(string(R.string.text_selection), hint = string(R.string.text_selection_summary)) { textSelection = true }
            }

            if (kind != ReaderKind.PDF) {
                FontSetting(settings.userFonts, BuiltInFont.entries, style.font) { f -> update { it.copy(font = f) } }
                NumberSetting(
                    string(R.string.font_size_percent), style.fontSize, ReadingStyle.MIN_SIZE..ReadingStyle.MAX_SIZE, 0.05, Percent,
                ) { v -> update { it.copy(fontSize = v) } }
                NumberSetting(
                    string(R.string.font_weight_percent), style.fontWeight, ReadingStyle.MIN_WEIGHT..ReadingStyle.MAX_WEIGHT, 0.1, Percent,
                ) { v -> update { it.copy(fontWeight = v) } }
                NumberSetting(
                    string(R.string.line_spacing), style.lineHeight, ReadingStyle.MIN_LINE..ReadingStyle.MAX_LINE, 0.1, Decimal,
                ) { v -> update { it.copy(lineHeight = v) } }
                OptionSetting(string(R.string.text_alignment), TextAlignment.entries, style.align, { it.label }) { a ->
                    update { it.copy(align = a) }
                }
                SwitchSetting(string(R.string.hyphenation), style.hyphens) { on -> update { it.copy(hyphens = on) } }
                SwitchSetting(string(R.string.page_margins), style.margins) { on -> update { it.copy(margins = on) } }
            }

            if (kind == ReaderKind.PDF || kind == ReaderKind.EPUB) {
                SwitchSetting(
                    string(R.string.two_pages),
                    twoPages,
                    hint = if (kind == ReaderKind.PDF) string(R.string.two_pages_pdf_hint) else
                        string(R.string.two_pages_epub_hint),
                ) { scope.launch { settings.setTwoPagesLandscape(it) } }
            }
            SwitchSetting(string(R.string.volume_keys), volumeKeys) { scope.launch { settings.setVolumeKeys(it) } }
            SwitchSetting(
                string(R.string.open_last_book),
                autoOpen,
                hint = string(R.string.open_last_book_hint),
            ) { scope.launch { settings.setAutoOpenLast(it) } }
        }
    }
}

// ------------------------------------------------------------------ yazı tipi

/** [builtIn] ve kullanıcının eklediği yazı tipleri tek listede; altında dosyadan ekleme ve ekleneni kaldırma. */
@Composable
internal fun FontSetting(
    userFonts: UserFonts,
    builtIn: List<ReadingFont>,
    selected: ReadingFont,
    hint: String? = null,
    first: Boolean = false,
    onSelect: (ReadingFont) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val assets = LocalContext.current.assets
    val added by userFonts.all.collectAsStateWithLifecycle()
    val fonts = builtIn + added
    val families = remember(assets, added) { fonts.associateWith { it.family(assets, userFonts) } }
    var adding by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var removing by remember { mutableStateOf<UserFont?>(null) }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            adding = true
            note = try {
                val (font, missing) = userFonts.add(uri)
                onSelect(font)
                if (missing.isEmpty()) null else string(R.string.font_missing_letters, missing)
            } catch (e: FontException) {
                e.message
            } finally {
                adding = false
            }
        }
    }

    OptionSetting(string(R.string.font), fonts, selected, { it.label }, hint = note ?: hint, first = first, family = { families[it] }, below = {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // Android çoğu yazı tipi dosyasının türünü bilmez; süzülürse seçilemezler. İçeriği UserFonts denetler.
            OutlinedButton(shape = MaterialTheme.shapes.small, enabled = !adding, onClick = { pickFile.launch(arrayOf("*/*")) }) {
                Text(if (adding) string(R.string.adding) else string(R.string.add_from_file))
            }
            if (selected is UserFont) {
                OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { removing = selected }) { Text(string(R.string.remove)) }
            }
        }
    }) {
        note = null
        onSelect(it)
    }

    removing?.let { font ->
        ConfirmDialog(
            title = string(R.string.remove_named_title, font.name),
            confirm = string(R.string.remove),
            onConfirm = {
                removing = null
                note = null
                scope.launch { userFonts.remove(font) }
            },
            onDismiss = { removing = null },
            danger = true,
        ) { Text(string(R.string.remove_font_text)) }
    }
}

// ------------------------------------------------------------------ parçalar

/** Ad üstte, kontrol altta; ayarlar yarı geçirgen ince çizgiyle ayrılır. */
@Composable
internal fun Setting(label: String, hint: String? = null, first: Boolean = false, control: @Composable () -> Unit) {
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
        Modifier.fillMaxWidth().height(48.dp).border(menuBorder(), MaterialTheme.shapes.extraSmall),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = { onPrevious?.invoke() }, enabled = onPrevious != null) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = string(R.string.setting_previous, label))
        }
        Box(Modifier.weight(1f).fillMaxSize(), contentAlignment = Alignment.Center) { value() }
        IconButton(onClick = { onNext?.invoke() }, enabled = onNext != null) {
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = string(R.string.setting_next, label))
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

/** Başka bir ayar sayfasını açan satır. */
@Composable
private fun LinkSetting(label: String, hint: String, onClick: () -> Unit) {
    Column {
        HorizontalDivider(color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.18f))
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).padding(vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(label, style = MaterialTheme.typography.bodyLarge)
                Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null)
        }
    }
}

@Composable
internal fun <T> OptionSetting(
    label: String,
    items: List<T>,
    selected: T,
    text: (T) -> String,
    hint: String? = null,
    first: Boolean = false,
    family: (T) -> FontFamily? = { null },
    below: @Composable () -> Unit = {},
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
            ChoiceMenu(open, { open = false }, items, selected, text, fontFamily = family, onSelect = onSelect)
        }
        below()
    }
}

@Composable
internal fun SwitchSetting(label: String, checked: Boolean, hint: String? = null, onChange: (Boolean) -> Unit) {
    Setting(label, hint) {
        Stepper(
            label,
            onPrevious = if (checked) ({ onChange(false) }) else null,
            onNext = if (!checked) ({ onChange(true) }) else null,
        ) {
            ValueText(if (checked) string(R.string.on) else string(R.string.off), onClick = { onChange(!checked) })
        }
    }
}

/** Sayının ekrandaki yazılışı. */
internal class NumberFormat(val keyboard: KeyboardType, val show: (Double) -> String, val read: (String) -> Double?)

/** 1.05 <-> "105"; ayarın adında (%) yazar. */
internal val Percent = NumberFormat(
    keyboard = KeyboardType.Number,
    show = { (it * 100).roundToInt().toString() },
    read = { text -> text.toIntOrNull()?.let { it / 100.0 } },
)

/** 300.0 <-> "300" */
internal val Whole = NumberFormat(
    keyboard = KeyboardType.Number,
    show = { it.roundToInt().toString() },
    read = { text -> text.toIntOrNull()?.toDouble() },
)

/** 1.5 <-> "1,5" */
private val Decimal = NumberFormat(
    keyboard = KeyboardType.Decimal,
    show = { v -> ((v * 100).roundToInt() / 100.0).toString().replace('.', ',') },
    read = { text -> text.replace(',', '.').toDoubleOrNull() },
)

@Composable
internal fun NumberSetting(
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

/** Uygulamanın kendi çizdiği metinde kullanılacak aile; dosyası olmayanlarda sistemin en yakını, [ThemeOwnFont] ise null. */
@OptIn(ExperimentalTextApi::class)
fun ReadingFont.family(assets: AssetManager, userFonts: UserFonts): FontFamily? = when {
    this == ThemeOwnFont -> null
    this is UserFont -> FontFamily(Font(userFonts.file(this)))
    this is BuiltInFont && regular != null -> FontFamily(Font(regular, assets))
    this == BuiltInFont.SANS -> FontFamily.SansSerif
    this == BuiltInFont.MONO || this == BuiltInFont.DUOSPACE -> FontFamily.Monospace
    else -> FontFamily.Serif
}
