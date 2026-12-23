/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.offline

import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import io.github.tekno5005.ecreader.ECReaderApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Birkaç saatte bir çalışır: zamanı gelen kitaplarda yeni bölüm arar, yarım kalan indirmeyi sürdürür.
 * İnternet koşulu verilmez: Android bunun için ECReader'dan internet izni ister. Bağlantı yoksa eklenti
 * hata verir ve sonraki çalışmada yeniden denenir.
 */
class OfflineUpdateJob : JobService() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var running: Job? = null

    override fun onStartJob(params: JobParameters): Boolean {
        val offline = (application as ECReaderApp).container.offline
        running = scope.launch {
            try {
                offline.background()
            } finally {
                jobFinished(params, false)
            }
        }
        return true
    }

    /** Süre doldu; inen bölümler kayıtlı, kalanı sonraki çalışmada. */
    override fun onStopJob(params: JobParameters): Boolean {
        running?.cancel()
        return false
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        private const val ID = 1
        private const val PERIOD = 3 * 3_600_000L

        fun schedule(context: Context, needed: Boolean) {
            val scheduler = context.getSystemService(JobScheduler::class.java)
            val pending = scheduler.getPendingJob(ID) != null
            if (needed && !pending) {
                scheduler.schedule(
                    JobInfo.Builder(ID, ComponentName(context, OfflineUpdateJob::class.java))
                        .setPeriodic(PERIOD)
                        .setPersisted(true)
                        .build(),
                )
            } else if (!needed && pending) {
                scheduler.cancel(ID)
            }
        }
    }
}
