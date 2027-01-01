/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader

import android.content.Intent
import android.os.Bundle
import androidx.compose.runtime.Composable
import io.github.tekno5005.ecreader.navigation.ECReaderNavHost
import io.github.tekno5005.ecreader.offline.NewChapterNotice
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * Kütüphanenin penceresi; kütüphaneden açılan kitap da buradadır. Tektir. "MainActivity" adı ana ekrandaki varsayılan
 * girişindir (bkz. AndroidManifest.xml).
 */
class AppActivity : WindowActivity() {
    /** Yeni bölüm bildirimine dokunulan kitap; açılınca null olur. */
    private val noticeBook = MutableStateFlow<String?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent) {
        NewChapterNotice.bookOf(intent)?.let { noticeBook.value = it }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        // Pencere hazırlanırken veritabanı arka planda açılır; ilk ekran onu bekler.
        container.appScope.launch { container.library.books.first() }
        // Yeniden oluşturulan Activity aynı intent'i taşır; dokunuş yalnızca ilk açılışta geçerlidir.
        if (savedInstanceState == null) handle(intent)
        super.onCreate(savedInstanceState)
    }

    @Composable
    override fun Content() = ECReaderNavHost(container = container, noticeBook = noticeBook)
}
