/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.navigation.ECReaderNavHost
import io.github.tekno5005.ecreader.settings.ThemeMode
import io.github.tekno5005.ecreader.ui.theme.ECReaderTheme

/**
 * Tek Activity. FragmentActivity çünkü Readium'un EPUB navigator'ı bir Fragment
 * ve 4. aşamada Compose içine gömülecek.
 */
class MainActivity : FragmentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        // Kayıtlı durum bilerek verilmiyor: Readium'in EpubNavigatorFragment'ı yalnızca kendi
        // FragmentFactory'siyle oluşturulabilir. Süreç ölümünden sonra FragmentManager onu
        // varsayılan fabrikayla geri yüklemeye çalışır ve uygulama çöker. Bu durumda
        // uygulama kütüphaneden açılır; okuma konumu zaten veritabanında.
        super.onCreate(null)
        val container = (application as ECReaderApp).container

        setContent {
            val themeMode by container.settings.themeMode
                .collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
            ECReaderTheme(themeMode = themeMode) {
                ECReaderNavHost(container = container)
            }
        }
    }
}
