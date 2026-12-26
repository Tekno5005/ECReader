/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.ActionMode
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.incoming.IncomingFiles
import io.github.tekno5005.ecreader.navigation.ECReaderNavHost
import io.github.tekno5005.ecreader.offline.NewChapterNotice
import io.github.tekno5005.ecreader.reader.SelectionMenu
import io.github.tekno5005.ecreader.reader.VolumeKeys
import io.github.tekno5005.ecreader.reader.epub.OfflinePages
import io.github.tekno5005.ecreader.settings.AccentColor
import io.github.tekno5005.ecreader.settings.MenuText
import io.github.tekno5005.ecreader.settings.ThemeMode
import io.github.tekno5005.ecreader.themes.AppTheme
import io.github.tekno5005.ecreader.ui.theme.ECReaderTheme
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine

/**
 * Tek Activity. FragmentActivity çünkü Readium'un EPUB navigator'ı bir Fragment
 * ve 4. aşamada Compose içine gömülecek. "MainActivity" adı ana ekrandaki varsayılan girişindir (bkz. AndroidManifest.xml).
 */
class AppActivity : FragmentActivity() {
    /** Yeni bölüm bildirimine dokunulan kitap; açılınca null olur. */
    private val noticeBook = MutableStateFlow<String?>(null)

    /** "Birlikte aç" veya "Paylaş" ile gelen dosya; açılınca null olur. */
    private val incomingFile = MutableStateFlow<Uri?>(null)

    private class Selected(val theme: AppTheme?, val menuText: MenuText)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent) {
        NewChapterNotice.bookOf(intent)?.let { noticeBook.value = it }
        IncomingFiles.fileOf(intent)?.let { incomingFile.value = it }
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (!VolumeKeys.dispatch(event)) return super.dispatchKeyEvent(event)
        // Tuş Activity'ye ulaşmadığından Android bunu kendisi çağırmaz.
        onUserInteraction()
        return true
    }

    override fun dispatchTouchEvent(event: MotionEvent): Boolean {
        SelectionMenu.touch(event)
        return super.dispatchTouchEvent(event)
    }

    /** Ekrana her dokunuşta ve her tuşta. */
    override fun onUserInteraction() {
        AppContainer.of(this).readingTimer.touch()
    }

    /** Kitapta metin seçilince Android'in menüsü yerine uygulamanın çubuğu (bkz. [SelectionMenu]). */
    override fun onWindowStartingActionMode(callback: ActionMode.Callback, type: Int): ActionMode? =
        SelectionMenu.start(this, callback, type) ?: super.onWindowStartingActionMode(callback, type)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        // Kayıtlı durum bilerek verilmiyor: Readium'in EpubNavigatorFragment'ı yalnızca kendi
        // FragmentFactory'siyle oluşturulabilir. Süreç ölümünden sonra FragmentManager onu
        // varsayılan fabrikayla geri yüklemeye çalışır ve uygulama çöker. Bu durumda
        // uygulama kütüphaneden açılır; okuma konumu zaten veritabanında.
        super.onCreate(null)
        supportFragmentManager.registerFragmentLifecycleCallbacks(OfflinePages, true)
        // Yeniden oluşturulan Activity aynı intent'i taşır; dokunuş yalnızca ilk açılışta geçerlidir.
        if (savedInstanceState == null) handle(intent)
        val container = AppContainer.of(this)

        // Eşitleme: öne gelince diğer cihazların değişikliklerini al, arka plana geçince
        // (okuyucular konumu kaydettikten sonra) kendi durumunu yaz. Klasör seçilmediyse ve cihaz
        // eşleştirilmediyse işlem yok.
        lifecycle.addObserver(
            LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_START -> {
                        container.sync.syncInBackground()
                        container.directSync.onForeground()
                        container.offline.onForeground()
                    }
                    Lifecycle.Event.ON_STOP -> {
                        container.sync.syncInBackground(delayMs = 1500)
                        container.directSync.onBackground()
                    }
                    else -> Unit
                }
            },
        )

        setContent {
            val themeMode by container.settings.themeMode
                .collectAsStateWithLifecycle(initialValue = ThemeMode.SYSTEM)
            val accent by container.settings.accent.collectAsStateWithLifecycle(initialValue = AccentColor.GRAY)
            val orientation by container.settings.orientation.collectAsStateWithLifecycle(initialValue = null)
            LaunchedEffect(orientation) { orientation?.let { requestedOrientation = it.request } }
            // null = ayar henüz okunmadı; o anda çizilseydi kurulu temadan önce uygulamanın kendi görünümü parlardı.
            val selected by produceState<Selected?>(null) {
                combine(container.settings.installedTheme, container.settings.menuText) { theme, text -> Selected(theme?.theme, text) }
                    .collect { value = it }
            }
            selected?.let {
                ECReaderTheme(themeMode, accent, it.theme, it.menuText, container.settings.userFonts) {
                    ECReaderNavHost(container = container, noticeBook = noticeBook, incomingFile = incomingFile)
                }
            }
        }
    }
}
