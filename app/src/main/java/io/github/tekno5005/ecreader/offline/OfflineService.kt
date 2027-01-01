/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.offline

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.tekno5005.ecreader.AppActivity
import io.github.tekno5005.ecreader.AppContainer
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.plural
import io.github.tekno5005.ecreader.language.string
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

/** İndirme sürerken uygulamayı ayakta tutar ve ilerlemeyi bildirimde gösterir. İşin kendisi [OfflineBooks]'tadır. */
class OfflineService : Service() {
    private data class Shown(val id: String?, val title: String, val done: Int, val total: Int, val waiting: Boolean = false)

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var offline: OfflineBooks
    private var wakeLock: PowerManager.WakeLock? = null
    private var watching = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        offline = AppContainer.of(this).offline
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, string(R.string.channel_downloads), NotificationManager.IMPORTANCE_LOW),
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC else 0
        try {
            ServiceCompat.startForeground(this, NOTIFICATION, notification(Shown(null, string(R.string.downloading_book), 0, 0)), type)
        } catch (e: IllegalStateException) {
            // Günlük süre dolmuş: indirme uygulama açıkken ve arka plan görevinde sürer.
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == ACTION_STOP) {
            intent.getStringExtra(EXTRA_BOOK)?.let { id -> scope.launch { offline.stop(id) } }
        }
        if (watching) return START_NOT_STICKY
        watching = true
        val lock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ECReader:indirme").apply { setReferenceCounted(false) }
        wakeLock = lock
        // Wi-Fi beklerken telefon uyuyabilir; bağlantı gelince Android uygulamaya haber verir.
        scope.launch { offline.waiting.collect { waiting -> if (waiting) lock.release() else lock.acquire(MAX_WAKE) } }
        scope.launch {
            combine(offline.working, offline.books, offline.waiting) { id, books, waiting ->
                books[id]?.let { Shown(id, it.book.title, it.done, it.total, waiting) }
            }.distinctUntilChanged().collect { shown ->
                if (shown != null) {
                    getSystemService(NotificationManager::class.java).notify(NOTIFICATION, notification(shown))
                    delay(1_000) // Android sık güncellenen bildirimi atlar
                }
            }
        }
        scope.launch {
            offline.awaitIdle()
            close()
        }
        return START_NOT_STICKY
    }

    /** Android 15+: bu tür servis günde en çok 6 saat çalışır. */
    override fun onTimeout(startId: Int, fgsType: Int) {
        offline.interrupt()
        close()
    }

    private fun close() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun notification(shown: Shown): Notification {
        val open = PendingIntent.getActivity(this, 0, Intent(this, AppActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(shown.title)
            .setContentText(
                when {
                    shown.total == 0 -> string(R.string.preparing)
                    shown.waiting -> plural(R.plurals.download_waiting_wifi, shown.total, shown.done, shown.total)
                    else -> plural(R.plurals.download_progress, shown.total, shown.done, shown.total)
                },
            )
            .setProgress(shown.total, shown.done, shown.total == 0)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .apply {
                if (shown.id == null) return@apply
                val stop = Intent(this@OfflineService, OfflineService::class.java).setAction(ACTION_STOP).putExtra(EXTRA_BOOK, shown.id)
                val pending = PendingIntent.getForegroundService(
                    this@OfflineService, 0, stop, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
                val icon = Icon.createWithResource(this@OfflineService, android.R.drawable.ic_menu_close_clear_cancel)
                addAction(Notification.Action.Builder(icon, string(R.string.stop), pending).build())
            }
            .build()
    }

    override fun onDestroy() {
        scope.cancel()
        wakeLock?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "offline"
        private const val NOTIFICATION = 2
        private const val ACTION_STOP = "stop"
        private const val EXTRA_BOOK = "book"
        private const val MAX_WAKE = 6 * 3_600_000L

        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, OfflineService::class.java))
            } catch (e: IllegalStateException) {
                // Arka planda başlatma engeli: indirme uygulama açık kaldıkça sürer.
            }
        }
    }
}
