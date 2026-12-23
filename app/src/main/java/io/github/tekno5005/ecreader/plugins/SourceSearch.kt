/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugins

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.tekno5005.ecreader.plugin.api.NovelItem
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Bir kaynaktaki arama. Ekrandan bağımsız yaşar: uzun süren arama, sonuçlardan biri açılıp
 * geri dönülünce ne baştan başlar ne de kaybolur.
 */
class SourceSearch(private val repo: PluginRepository, private val pkg: String) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private var page = 0

    /** Sonuçları gösterilen sorgu (kutuda yazan henüz aranmamış olabilir). */
    private var shownQuery = ""

    var results by mutableStateOf<List<NovelItem>>(emptyList())
        private set
    var loading by mutableStateOf(false)
        private set
    var finished by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var hasNext by mutableStateOf(false)
        private set
    var nextLabel by mutableStateOf<String?>(null)
        private set

    val started: Boolean get() = job != null

    fun search(query: String) = start(query.trim(), reset = true)

    fun more() = start(shownQuery, reset = false)

    fun stop() {
        job?.cancel()
    }

    private fun start(query: String, reset: Boolean) {
        val previous = job
        job = scope.launch {
            // Eklentiye giden çağrı kesilemez; bitmeden yenisi gönderilirse sıraları karışabilir.
            previous?.cancelAndJoin()
            loading = true
            finished = false
            error = null
            message = null
            hasNext = false
            shownQuery = query
            if (reset) {
                page = 0
                results = emptyList()
            }
            val earlier = results
            try {
                while (true) {
                    val r = repo.search(pkg, query, page + 1)
                    results = (earlier + r.items).distinctBy { it.url }
                    message = r.message
                    if (!r.pending) {
                        page++
                        hasNext = r.hasNextPage
                        nextLabel = r.nextPageLabel
                        finished = true
                        break
                    }
                    delay(POLL_MS)
                }
            } catch (e: PluginException) {
                error = e.message
                message = null
            } finally {
                loading = false
                if (!finished && error == null) message = null
            }
        }
    }

    private companion object {
        const val POLL_MS = 1500L
    }
}
