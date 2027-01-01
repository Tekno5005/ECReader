/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugins

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.tekno5005.ecreader.AppContainer
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.plugin.api.ChapterImages
import io.github.tekno5005.ecreader.plugin.api.NovelDetails
import io.github.tekno5005.ecreader.reader.epub.EpubOpenException
import io.github.tekno5005.ecreader.reader.epub.ReadiumServices
import io.github.tekno5005.ecreader.reader.pdf.CbzDocument
import io.github.tekno5005.ecreader.reader.pdf.PagedDocument
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException

sealed interface ImageChapterState {
    /** [total] 0: sayfa sayısı henüz bilinmiyor. */
    data class Preparing(val done: Int, val total: Int) : ImageChapterState
    data class Error(val message: String) : ImageChapterState
    data class Ready(val document: PagedDocument) : ImageChapterState
    /** Bölüm resimli değilmiş. */
    data object Text : ImageChapterState
}

/** Resimli bölümü eklentiye hazırlatır ve açar; bölüm okunurken sonrakini de hazırlatır. */
class ImageChapterViewModel(
    private val repo: PluginRepository,
    private val readium: ReadiumServices,
    private val appScope: CoroutineScope,
    private val pkg: String,
    private val novelUrl: String,
    private val index: Int,
) : ViewModel() {
    var state by mutableStateOf<ImageChapterState>(ImageChapterState.Preparing(0, 0))
        private set
    var novel by mutableStateOf<NovelDetails?>(null)
        private set

    private var job: Job? = null
    private var document: PagedDocument? = null

    /** Eklentide süren iş kalmadı; ekrandan çıkınca durdurmaya gerek yok. */
    private var finished = false

    init {
        openScreens++
        load()
    }

    fun load() {
        job?.cancel()
        state = ImageChapterState.Preparing(0, 0)
        job = viewModelScope.launch {
            try {
                // Bağlantı açık kalır; yoksa Android, hazırlama sürerken eklentinin sürecini dondurabilir.
                repo.connected(pkg) { run() }
            } catch (e: PluginException) {
                // Sonraki bölümün hatası okunanı kapatmaz; o bölüm açılınca gösterilir.
                if (state !is ImageChapterState.Ready) state = ImageChapterState.Error(e.message.orEmpty())
            }
        }
    }

    private suspend fun run() {
        val details = repo.novel(pkg, novelUrl)
        novel = details
        val chapter = details.chapters.getOrNull(index) ?: throw PluginException(string(R.string.chapter_not_found))
        val file = prepare(chapter.url) { state = ImageChapterState.Preparing(it.done, it.total) }
        if (file == null) {
            finished = true
            state = ImageChapterState.Text
            return
        }
        val opened = open(file)
        if (!currentCoroutineContext().isActive) {
            appScope.launch { opened.close() }
            return
        }
        document = opened
        opened.primeAspects(0)
        opened.loadAllAspects(viewModelScope)
        state = ImageChapterState.Ready(opened)
        repo.setLastChapter(pkg, details.url, index)
        details.chapters.getOrNull(index + 1)?.let { next -> prepare(next.url) { } }
        finished = true
    }

    /** Hazır bölümün dosya adı; bölüm resimli değilse null. */
    private suspend fun prepare(url: String, onProgress: (ChapterImages) -> Unit): String? {
        while (true) {
            val images = repo.images(pkg, url) ?: return null
            if (images.ready) return images.file ?: throw PluginException(string(R.string.plugin_file_not_named))
            onProgress(images)
            delay(POLL_MS)
        }
    }

    private suspend fun open(file: String): PagedDocument = try {
        // Yarıda kesilmez: açılmış dosya sahipsiz kalmasın.
        withContext(NonCancellable) {
            withContext(Dispatchers.IO) { CbzDocument.ofChapter(readium.openZip(repo.imagesUri(pkg, file))) }
        }
    } catch (e: SecurityException) {
        throw PluginException(string(R.string.plugin_file_not_given))
    } catch (e: IOException) {
        throw PluginException(string(R.string.chapter_not_opened))
    } catch (e: EpubOpenException) {
        throw PluginException(string(R.string.chapter_not_opened))
    }

    /** Başka bölüme geçiliyor: bu ekranın istekleri yenisinin işini bölmesin. */
    fun leave() {
        job?.cancel()
    }

    override fun onCleared() {
        openScreens--
        val stop = !finished && openScreens == 0
        appScope.launch {
            document?.close()
            if (!stop) return@launch
            job?.join()
            try {
                repo.images(pkg, "")
            } catch (e: PluginException) {
                // İş kendiliğinden de biter.
            }
        }
    }

    companion object {
        private const val POLL_MS = 500L

        /** Bölüm değişirken yeni ekran açılır, eskisi sonra kapanır; eklentideki işi yalnızca sonuncusu durdurur. */
        private var openScreens = 0

        fun factory(container: AppContainer, pkg: String, novelUrl: String, index: Int): ViewModelProvider.Factory =
            viewModelFactory {
                initializer {
                    ImageChapterViewModel(container.plugins, container.readium, container.appScope, pkg, novelUrl, index)
                }
            }
    }
}
