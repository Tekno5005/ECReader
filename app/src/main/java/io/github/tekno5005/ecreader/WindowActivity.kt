/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader

import android.os.Bundle
import android.view.ActionMode
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.reader.LocalSelectionMenu
import io.github.tekno5005.ecreader.reader.LocalVolumeKeys
import io.github.tekno5005.ecreader.reader.SelectionMenu
import io.github.tekno5005.ecreader.reader.VolumeKeys
import io.github.tekno5005.ecreader.reader.epub.OfflinePages
import io.github.tekno5005.ecreader.ui.theme.ECReaderTheme
import kotlinx.coroutines.CompletableDeferred

/**
 * Kitap gösteren pencerelerin ortak yanı: kütüphanenin penceresi ([AppActivity]) ve dışarıdan açılan dosyalarınkiler
 * ([BookActivity]). Birkaçı aynı anda ekranda olabilir; tuşlar ve metin seçimi her pencerenin kendisinindir.
 *
 * FragmentActivity çünkü Readium'un EPUB navigator'ı bir Fragment'tır.
 */
abstract class WindowActivity : FragmentActivity() {
    protected val container: AppContainer by lazy { AppContainer.of(this) }
    private val volumeKeys = VolumeKeys()
    private val selectionMenu = SelectionMenu()

    /** İlk ekran çizildi; açılışı geciktirebilecek işler bunu bekler. */
    private val drawn = CompletableDeferred<Unit>()

    @Composable
    protected abstract fun Content()

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (!volumeKeys.dispatch(event)) return super.dispatchKeyEvent(event)
        // Tuş Activity'ye ulaşmadığından Android bunu kendisi çağırmaz.
        onUserInteraction()
        return true
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        selectionMenu.touch(event)
        return super.dispatchTouchEvent(event)
    }

    /** Ekrana her dokunuşta ve her tuşta. */
    override fun onUserInteraction() {
        container.readingTimer.touch()
    }

    /** Kitapta metin seçilince Android'in menüsü yerine uygulamanın çubuğu (bkz. [SelectionMenu]). */
    override fun onWindowStartingActionMode(callback: ActionMode.Callback, type: Int): ActionMode? =
        selectionMenu.start(this, callback, type) ?: super.onWindowStartingActionMode(callback, type)

    override fun onCreate(savedInstanceState: Bundle?) {
        // Pencere hazırlanırken ayarlar arka planda okunur; ilk ekran onları bekler.
        val appearance = container.appearance
        enableEdgeToEdge()
        // Kayıtlı durum bilerek verilmiyor: Readium'in EpubNavigatorFragment'ı yalnızca kendi
        // FragmentFactory'siyle oluşturulabilir. Süreç ölümünden sonra FragmentManager onu
        // varsayılan fabrikayla geri yüklemeye çalışır ve uygulama çöker. Okuma konumu zaten veritabanında.
        super.onCreate(null)
        supportFragmentManager.registerFragmentLifecycleCallbacks(OfflinePages, true)
        fullyDrawnReporter.addOnReportDrawnListener { drawn.complete(Unit) }

        setContent {
            // null = ayar henüz okunmadı; o anda çizilseydi kurulu temadan önce uygulamanın kendi görünümü parlardı.
            val current by appearance.collectAsStateWithLifecycle()
            current?.let {
                LaunchedEffect(it.orientation) { requestedOrientation = it.orientation.request }
                ECReaderTheme(it.themeMode, it.accent, it.theme, it.menuText, container.settings.userFonts) {
                    CompositionLocalProvider(LocalVolumeKeys provides volumeKeys, LocalSelectionMenu provides selectionMenu) {
                        Content()
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        container.foreground.enter(drawn)
    }

    override fun onStop() {
        super.onStop()
        container.foreground.leave()
    }
}
