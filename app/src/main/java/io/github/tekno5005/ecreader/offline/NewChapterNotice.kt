/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.offline

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import androidx.core.content.ContextCompat
import io.github.tekno5005.ecreader.AppActivity
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.plural
import io.github.tekno5005.ecreader.language.string

/** Otomatik güncellemenin indirdiği yeni bölümlerin bildirimi; kitap başına bir tane. */
object NewChapterNotice {
    private const val CHANNEL = "new_chapters"
    private const val ID = 3
    private const val EXTRA_BOOK = "offlineBook"
    private const val EXTRA_COUNT = "count"

    fun show(context: Context, book: OfflineBook, count: Int) {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, string(R.string.new_chapters), NotificationManager.IMPORTANCE_DEFAULT))
        // Önceki bildirime bakılmadıysa sayılar toplanır.
        val total = count + (manager.activeNotifications.firstOrNull { it.id == ID && it.tag == book.id }
            ?.notification?.extras?.getInt(EXTRA_COUNT) ?: 0)
        val open = Intent(context, AppActivity::class.java)
            .setAction("$EXTRA_BOOK:${book.id}") // her kitabın PendingIntent'i ayrı olsun
            .putExtra(EXTRA_BOOK, book.id)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        manager.notify(
            book.id, ID,
            Notification.Builder(context, CHANNEL)
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle(book.title)
                .setContentText(plural(R.plurals.new_chapters_downloaded, total, total))
                .setContentIntent(PendingIntent.getActivity(context, 0, open, PendingIntent.FLAG_IMMUTABLE))
                .addExtras(Bundle().apply { putInt(EXTRA_COUNT, total) })
                .setAutoCancel(true)
                .build(),
        )
    }

    /** Dokunulan bildirimin kitabı; uygulama son uygulamalardan açıldıysa eski dokunuş sayılmaz. */
    fun bookOf(intent: Intent?): String? =
        intent?.takeIf { it.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY == 0 }?.getStringExtra(EXTRA_BOOK)

    fun needsPermission(context: Context): Boolean = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
}
