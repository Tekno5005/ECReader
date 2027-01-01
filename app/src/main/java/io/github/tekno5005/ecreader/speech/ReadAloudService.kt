/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.speech

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.drawable.Icon
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import io.github.tekno5005.ecreader.AppActivity
import io.github.tekno5005.ecreader.AppContainer
import io.github.tekno5005.ecreader.BookActivity
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Sesli okuma sürerken uygulamayı ayakta tutar; bildirimden, kilit ekranından ve kulaklık
 * tuşlarından yönetilmesini sağlar. Okumanın kendisi [ReadAloud]'dadır.
 */
class ReadAloudService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var readAloud: ReadAloud
    private lateinit var session: MediaSession

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        readAloud = AppContainer.of(this).readAloud
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, string(R.string.read_aloud), NotificationManager.IMPORTANCE_LOW),
        )
        session = MediaSession(this, "ECReader").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = readAloud.resume()
                override fun onPause() = readAloud.pause()
                override fun onStop() = readAloud.stop()
                override fun onSkipToNext() = readAloud.next()
                override fun onSkipToPrevious() = readAloud.previous()
                override fun onCustomAction(action: String, extras: Bundle?) {
                    if (action == ACTION_CLOSE) readAloud.stop()
                }
            })
            isActive = true
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Android, servis başlatılınca birkaç saniye içinde bildirimi bekler; okuma çoktan bitmiş olsa bile.
        val now = readAloud.state.value
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0
        ServiceCompat.startForeground(this, NOTIFICATION, notification(now?.title.orEmpty(), now?.playing == true, openReader(now?.bookId)), type)
        when (intent?.action) {
            ACTION_TOGGLE -> readAloud.toggle()
            ACTION_NEXT -> readAloud.next()
            ACTION_PREVIOUS -> readAloud.previous()
            ACTION_CLOSE -> readAloud.stop()
        }
        if (!watching) {
            watching = true
            scope.launch {
                readAloud.state
                    .map { s -> s?.takeIf { it.message == null }?.copy(current = null) }
                    .distinctUntilChanged()
                    .collect { shown -> if (shown == null) close() else show(shown.title, shown.playing, openReader(shown.bookId)) }
            }
        }
        return START_NOT_STICKY
    }

    private var watching = false

    private fun close() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun show(title: String, playing: Boolean, reader: PendingIntent) {
        session.setSessionActivity(reader)
        session.setMetadata(
            MediaMetadata.Builder()
                .putString(MediaMetadata.METADATA_KEY_TITLE, title)
                .putString(MediaMetadata.METADATA_KEY_ARTIST, string(R.string.read_aloud))
                .build(),
        )
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS or PlaybackState.ACTION_STOP,
                )
                .addCustomAction(ACTION_CLOSE, string(R.string.close), android.R.drawable.ic_menu_close_clear_cancel)
                .setState(
                    if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED,
                    PlaybackState.PLAYBACK_POSITION_UNKNOWN,
                    1f,
                )
                .build(),
        )
        getSystemService(NotificationManager::class.java).notify(NOTIFICATION, notification(title, playing, reader))
    }

    private fun notification(title: String, playing: Boolean, reader: PendingIntent): Notification =
        Notification.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.ic_lock_silent_mode_off)
            .setContentTitle(title)
            .setContentText(string(R.string.read_aloud))
            .setContentIntent(reader)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(playing)
            .addAction(action(android.R.drawable.ic_media_previous, string(R.string.previous_sentence), ACTION_PREVIOUS))
            .addAction(
                if (playing) {
                    action(android.R.drawable.ic_media_pause, string(R.string.pause), ACTION_TOGGLE)
                } else {
                    action(android.R.drawable.ic_media_play, string(R.string.play), ACTION_TOGGLE)
                },
            )
            .addAction(action(android.R.drawable.ic_media_next, string(R.string.next_sentence), ACTION_NEXT))
            .addAction(action(android.R.drawable.ic_menu_close_clear_cancel, string(R.string.close), ACTION_CLOSE))
            .setStyle(Notification.MediaStyle().setMediaSession(session.sessionToken).setShowActionsInCompactView(0, 1, 2))
            .build()

    private fun action(icon: Int, label: String, name: String): Notification.Action {
        val intent = Intent(this, ReadAloudService::class.java).setAction(name)
        val pending = PendingIntent.getForegroundService(this, 0, intent, PendingIntent.FLAG_IMMUTABLE)
        return Notification.Action.Builder(Icon.createWithResource(this, icon), label, pending).build()
    }

    /** Okunan kitabın penceresi. */
    private fun openReader(bookId: Long?): PendingIntent {
        val window = if (bookId != null && BookActivity.isOpen(this, bookId)) BookActivity.intent(this, bookId) else Intent(this, AppActivity::class.java)
        return PendingIntent.getActivity(this, 0, window, PendingIntent.FLAG_IMMUTABLE)
    }

    /** Pencerelerden biri kapandı ya da son uygulamalardan atıldı; okunan kitabınkiyse okuma da biter. */
    override fun onTaskRemoved(rootIntent: Intent?) {
        val reading = readAloud.state.value?.bookId
        val removed = BookActivity.bookOf(rootIntent)
        val readingRemoved = if (removed != null) removed == reading else reading == null || !BookActivity.isOpen(this, reading)
        if (readingRemoved) readAloud.stop()
    }

    override fun onDestroy() {
        scope.cancel()
        session.release()
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "read_aloud"
        private const val NOTIFICATION = 1
        private const val ACTION_TOGGLE = "toggle"
        private const val ACTION_NEXT = "next"
        private const val ACTION_PREVIOUS = "previous"
        private const val ACTION_CLOSE = "close"

        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, ReadAloudService::class.java))
            } catch (e: IllegalStateException) {
                // Arka planda başlatma engeli: okuma yine sürer, yalnızca bildirim görünmez.
            }
        }
    }
}
