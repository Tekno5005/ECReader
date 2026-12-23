/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugins

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.tekno5005.ecreader.plugin.api.NovelItem
import io.github.tekno5005.ecreader.plugin.api.NovelSummary
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Bir kaynaktaki arama. Ekrandan bağımsız yaşar: uzun süren arama, sonuçlardan biri açılıp
 * geri dönülünce ne baştan başlar ne de kaybolur.
 */
class SourceSearch(private val repo: PluginRepository, private val pkg: String) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private var page = 0

    /** Eklentiye aynı anda tek arama veya ayrıntı çağrısı gider; geç kalan biri yeni aramayı bozamaz. */
    private val calls = Mutex()
    private val summaries = mutableStateMapOf<String, NovelSummary>()
    private var detailsRunning = false

    /** Sonuçları gösterilen sorgu (kutuda yazan henüz aranmamış olabilir). */
    var shownQuery by mutableStateOf("")
        private set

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

    /** Seçili filtreler; bir sonraki aramada geçerli olur. */
    var filters by mutableStateOf(repo.filters(pkg))
        private set

    fun choose(chosen: Set<String>) {
        filters = chosen
        repo.setFilters(pkg, chosen)
    }

    val started: Boolean get() = job != null

    fun search(query: String) = start(query.trim(), reset = true)

    fun more() = start(shownQuery, reset = false)

    fun stop() {
        job?.cancel()
    }

    /** Sonuç, sonradan gelen bilgileriyle. */
    fun shown(item: NovelItem): NovelItem {
        val s = summaries[item.url] ?: return item
        return item.copy(
            author = s.author ?: item.author,
            coverUrl = s.coverUrl ?: item.coverUrl,
            note = s.note ?: item.note,
            description = s.description ?: item.description,
        )
    }

    /** Ekrandaki sonuçların kapağını ve özetini, hepsi gelene veya iptal edilene dek ister. */
    suspend fun loadDetails(items: List<NovelItem>) {
        while (true) {
            val missing = items.filter { it.coverUrl == null && it.description == null && it.url !in summaries }
            if (missing.isEmpty()) return
            try {
                calls.withLock {
                    if (loading) return
                    detailsRunning = true
                    repo.details(pkg, missing.map { it.url }).forEach { summaries[it.url] = it }
                }
            } catch (e: PluginException) {
                // Sonuçlar adlarıyla kalır; liste kaydırılınca veya yeniden aranınca tekrar denenir.
                return
            }
            delay(DETAILS_MS)
        }
    }

    /** Ekrandan çıkıldı: eklentide süren ayrıntı işleri dursun. */
    fun releaseDetails() {
        if (!detailsRunning) return
        detailsRunning = false
        scope.launch {
            try {
                calls.withLock { repo.details(pkg, emptyList()) }
            } catch (e: PluginException) {
                // İşler kendiliğinden de biter.
            }
        }
    }

    private fun start(query: String, reset: Boolean) {
        val previous = job
        val chosen = filters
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
                    val r = calls.withLock { repo.search(pkg, query, page + 1, chosen) }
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
        const val DETAILS_MS = 2000L
    }
}
