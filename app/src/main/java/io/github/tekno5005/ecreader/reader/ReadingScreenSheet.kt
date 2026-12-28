/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.settings.ExternalPdf
import io.github.tekno5005.ecreader.settings.ReadingScreen
import io.github.tekno5005.ecreader.settings.ScreenOrientation
import io.github.tekno5005.ecreader.settings.SettingsRepository
import io.github.tekno5005.ecreader.settings.TapAction
import io.github.tekno5005.ecreader.settings.TapZones
import io.github.tekno5005.ecreader.ui.components.BackButton
import io.github.tekno5005.ecreader.ui.components.ChoiceMenu
import io.github.tekno5005.ecreader.ui.components.menuBorder
import kotlinx.coroutines.launch

/** Bundan geniş ekranda (açık katlanabilir telefon, tablet) Android yön isteğini uygulamaz. */
private const val LARGE_SCREEN_DP = 600

/**
 * Okuma ekranının ayarları: yön, çubuklar, dokunma. Ayarlar ekranından da açılır.
 *
 * @param kind açık okuyucu; onda işe yaramayan ayarlar gösterilmez. null: ayarlar ekranı, hepsi gösterilir.
 * @param onBack okuma ayarlarına dönüş; null: panel ayarlar ekranından açıldı
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadingScreenSheet(settings: SettingsRepository, kind: ReaderKind?, onDismiss: () -> Unit, onBack: (() -> Unit)? = null) {
    val scope = rememberCoroutineScope()
    val orientation by settings.orientation.collectAsStateWithLifecycle(initialValue = ScreenOrientation.SYSTEM)
    val keepScreenOn by settings.keepScreenOn.collectAsStateWithLifecycle(initialValue = false)
    val screen by settings.readingScreen.collectAsStateWithLifecycle(initialValue = ReadingScreen())
    val tapZones by settings.tapZones.collectAsStateWithLifecycle(initialValue = TapZones())
    val externalPdf by settings.externalPdf.collectAsStateWithLifecycle(initialValue = ExternalPdf.NEVER)
    val externalPdfLimit by settings.externalPdfLimit.collectAsStateWithLifecycle(initialValue = 300.0)
    val largeScreen = LocalConfiguration.current.smallestScreenWidthDp >= LARGE_SCREEN_DP

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Row(
            Modifier.heightIn(min = 48.dp).padding(horizontal = if (onBack == null) 20.dp else 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            onBack?.let { BackButton(it) }
            Text("Okuma ekranı", style = MaterialTheme.typography.titleMedium)
        }
        Column(
            Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
        ) {
            OptionSetting(
                "Ekran yönü", ScreenOrientation.entries, orientation, { it.label },
                hint = "Bütün uygulamada geçerlidir." +
                    if (largeScreen) " Bu büyüklükte ekranda Android “Dikey” ve “Yatay”ı uygulamayabilir; “Şimdiki yönde kal” çalışır." else "",
                first = true,
            ) { scope.launch { settings.setOrientation(it) } }
            SwitchSetting(
                "Okurken ekran açık kalsın",
                keepScreenOn,
                hint = "Açıkken telefon, kitap ekrandayken ekranı kendiliğinden kapatıp kilitlemez. Güç tuşu yine kapatır.",
            ) { scope.launch { settings.setKeepScreenOn(it) } }
            // Web roman bölümünün başlığı ve çubukları zaten gizlenmez.
            if (kind != ReaderKind.PLUGIN) {
                SwitchSetting("Okurken durum çubuğu görünsün", screen.statusBar, hint = "Ekranın üstündeki saat, pil ve bildirimler.") {
                    scope.launch { settings.setStatusBar(it) }
                }
                SwitchSetting("Okurken gezinme çubuğu görünsün", screen.navigationBar, hint = "Geri ve ana ekran düğmeleri ya da hareket çizgisi.") {
                    scope.launch { settings.setNavigationBar(it) }
                }
                SwitchSetting("Sayfanın üstünde bilgi satırı", screen.header, hint = "Bölüm ya da kitap adı ve saat.") {
                    scope.launch { settings.setHeader(it) }
                }
                SwitchSetting("Sayfanın altında bilgi satırı", screen.footer, hint = "Sayfa numarası ve yüzde.") {
                    scope.launch { settings.setFooter(it) }
                }
            }
            if (kind != ReaderKind.PLUGIN && kind != ReaderKind.SHEET) {
                TapZoneSetting(tapZones) { scope.launch { settings.setTapZones(it) } }
            }
            if (kind == null || kind == ReaderKind.PDF) {
                OptionSetting(
                    "PDF'yi başka uygulamada aç", ExternalPdf.entries, externalPdf, { it.label },
                    hint = "Kütüphaneden açılan PDF telefondaki PDF uygulamasına gider. Orada kaldığınız yer ECReader'a işlenmez.",
                ) { scope.launch { settings.setExternalPdf(it) } }
                if (externalPdf == ExternalPdf.LARGE) {
                    NumberSetting("Dosya şundan büyükse (MB)", externalPdfLimit, 1.0..9000.0, 50.0, Whole) {
                        scope.launch { settings.setExternalPdfLimit(it) }
                    }
                }
            }
        }
    }
}

/** Ekranın küçük bir resmi: dokuz alan, her birine dokununca işi seçilir. */
@Composable
private fun TapZoneSetting(zones: TapZones, onChange: (TapZones) -> Unit) {
    Setting(
        "Dokunma alanları",
        hint = "Bir alana dokunup işini seçin. Sayfa sayfa görünümde geçerlidir; dikey görünümlerde her dokunuş menüyü açar. " +
            "En az bir alan menüde kalır.",
    ) {
        val line = MaterialTheme.colorScheme.outline
        Column(Modifier.fillMaxWidth().height(240.dp).border(menuBorder(), MaterialTheme.shapes.extraSmall)) {
            repeat(TapZones.ROWS) { row ->
                if (row > 0) HorizontalDivider(color = line)
                Row(Modifier.fillMaxWidth().weight(1f)) {
                    repeat(TapZones.COLUMNS) { column ->
                        if (column > 0) VerticalDivider(color = line)
                        TapZone(zones, row * TapZones.COLUMNS + column, onChange, Modifier.weight(1f))
                    }
                }
            }
        }
        if (zones != TapZones()) {
            OutlinedButton(shape = MaterialTheme.shapes.small, onClick = { onChange(TapZones()) }) { Text("Varsayılana dön") }
        }
    }
}

@Composable
private fun TapZone(zones: TapZones, index: Int, onChange: (TapZones) -> Unit, modifier: Modifier) {
    var open by remember { mutableStateOf(false) }
    val action = zones.actions[index]
    Box(modifier.fillMaxHeight().clickable(role = Role.Button) { open = true }, contentAlignment = Alignment.Center) {
        Text(
            action.label,
            style = MaterialTheme.typography.bodyMedium,
            textAlign = TextAlign.Center,
            color = if (action == TapAction.NONE) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.padding(4.dp),
        )
        val choices = if (zones.isOnlyMenu(index)) listOf(TapAction.MENU) else TapAction.entries
        ChoiceMenu(open, { open = false }, choices, action, { it.label }, onSelect = { onChange(zones.with(index, it)) })
    }
}
