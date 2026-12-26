/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.settings.ReadingScreen
import io.github.tekno5005.ecreader.settings.ScreenOrientation
import io.github.tekno5005.ecreader.settings.SettingsRepository
import io.github.tekno5005.ecreader.ui.components.BackButton
import kotlinx.coroutines.launch

/** Bundan geniş ekranda (açık katlanabilir telefon, tablet) Android yön isteğini uygulamaz. */
private const val LARGE_SCREEN_DP = 600

/**
 * Okuma ekranının ayarları: yön, çubuklar, dokunma. Kütüphane menüsünden de açılır.
 *
 * @param kind açık okuyucu; onda işe yaramayan ayarlar gösterilmez. null: kütüphane, hepsi gösterilir.
 * @param onBack okuma ayarlarına dönüş; null: panel kütüphaneden açıldı
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadingScreenSheet(settings: SettingsRepository, kind: ReaderKind?, onDismiss: () -> Unit, onBack: (() -> Unit)? = null) {
    val scope = rememberCoroutineScope()
    val orientation by settings.orientation.collectAsStateWithLifecycle(initialValue = ScreenOrientation.SYSTEM)
    val keepScreenOn by settings.keepScreenOn.collectAsStateWithLifecycle(initialValue = false)
    val screen by settings.readingScreen.collectAsStateWithLifecycle(initialValue = ReadingScreen())
    val largeScreen = LocalConfiguration.current.smallestScreenWidthDp >= LARGE_SCREEN_DP

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Row(Modifier.padding(horizontal = if (onBack == null) 20.dp else 8.dp), verticalAlignment = Alignment.CenterVertically) {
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
        }
    }
}
