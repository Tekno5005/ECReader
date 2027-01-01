/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.compose.runtime.Composable
import androidx.lifecycle.lifecycleScope
import io.github.tekno5005.ecreader.reader.ReaderScreen
import kotlinx.coroutines.launch

/**
 * Başka uygulamadan açılan dosyanın kendi penceresi; son uygulamalarda ayrı durur, yeni dosya açılınca kapanmaz. Aynı
 * kitabın ikinci penceresi olmaz: Android [intent]'in adresinden açık olanı bulup öne getirir (documentLaunchMode).
 */
class BookActivity : WindowActivity() {
    private val bookId: Long by lazy { checkNotNull(bookOf(intent)) }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            val book = container.library.book(bookId) ?: return@launch
            // Son uygulamalarda uygulamanın değil kitabın adı; yerine geçen kurucu Android 13'te geldi.
            @Suppress("DEPRECATION")
            setTaskDescription(ActivityManager.TaskDescription(book.title))
        }
    }

    @Composable
    override fun Content() = ReaderScreen(bookId, container, onBack = ::finishAndRemoveTask)

    companion object {
        private const val SCHEME = "ecreader-book"

        /** Kitabın penceresini açar ya da öne getirir. */
        fun intent(context: Context, bookId: Long): Intent =
            Intent(context, BookActivity::class.java).setData(Uri.fromParts(SCHEME, bookId.toString(), null))

        /** Pencerenin kitabı; [intent] bir kitap penceresinin değilse null. */
        fun bookOf(intent: Intent?): Long? = intent?.data?.takeIf { it.scheme == SCHEME }?.schemeSpecificPart?.toLong()

        /** Kitabın penceresi var mı. Android bellekten attıysa da vardır: son uygulamalarda durur, dokununca yeniden açılır. */
        fun isOpen(context: Context, bookId: Long): Boolean =
            context.getSystemService(ActivityManager::class.java).appTasks.any { task ->
                try {
                    bookOf(task.taskInfo?.baseIntent) == bookId
                } catch (e: IllegalArgumentException) {
                    false // pencere tam bu sırada kapandı
                }
            }
    }
}
