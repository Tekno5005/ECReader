/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader.epub

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.tekno5005.ecreader.AppContainer
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.convert.ConvertException
import io.github.tekno5005.ecreader.convert.ConvertedBooks
import io.github.tekno5005.ecreader.convert.EpubWriter
import io.github.tekno5005.ecreader.data.BookEntity
import io.github.tekno5005.ecreader.data.BookFormat
import io.github.tekno5005.ecreader.data.LibraryRepository
import io.github.tekno5005.ecreader.data.PageProgress
import io.github.tekno5005.ecreader.data.ReadingPositionEntity
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.reader.PositionSaver
import io.github.tekno5005.ecreader.reader.pageOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.PositionsService
import java.io.IOException

sealed interface EpubUiState {
    data object Loading : EpubUiState
    data class Error(val message: String) : EpubUiState
    data class Ready(
        val title: String,
        val publication: Publication,
        val toc: List<Link>,
        val initialLocator: Locator?,
        val pages: EpubPages,
        /** Excel tablosu: yana kayabilmesi için hep devamlı modda açılır. */
        val sheet: Boolean,
    ) : EpubUiState
}

/** Okuma yerini sayfa ve bölüm numarasına çevirir. */
class EpubPages(readingOrder: List<Link>, toc: List<Link>, val count: Int) {
    private val indexes = chapterIndexes(readingOrder)

    /** İçindekilerde adı geçen bölümlerin okuma sırasındaki yerleri; kapak, künye gibi dosyalar sayılmaz. */
    private val chapters: List<Int> = buildSet { collect(toc) }.sorted()

    private fun MutableSet<Int>.collect(links: List<Link>) {
        for (link in links) {
            indexes[link.chapterHref]?.let(::add)
            collect(link.children)
        }
    }

    /** Okunan yerin [entries] içindeki satırı; adı geçmeyen dosyada ondan önceki son bölüm. */
    fun entryAt(entries: List<Link>, locator: Locator?): Int? {
        val index = indexes[locator?.chapterHref] ?: return null
        val places = entries.map { indexes[it.chapterHref] }
        // İçindekiler okuma sırasında olmayabilir (ör. baştaki künye en sonda yazılır).
        val nearest = places.filterNotNull().filter { it <= index }.maxOrNull() ?: return null
        return places.indexOf(nearest)
    }

    fun page(locator: Locator?): Int {
        val position = locator?.locations?.position
            ?: PageProgress.pageAt(locator?.locations?.totalProgression ?: 0.0, count)
        return position.coerceIn(1, count.coerceAtLeast(1))
    }

    /** Eşitlemeyle gelen konum, dosyaya henüz yazılmamış yeni bir bölümde olabilir: dosya kitap açıkken değişmez. */
    fun has(record: ReadingPositionEntity): Boolean {
        val href = parseLocator(record.locator)?.chapterHref ?: return true
        return href in indexes || EpubWriter.chapterNumber(href) == null
    }

    /** "Bölüm 5 / 18"; içindekiler yoksa ya da ilk bölümden önceyse null. */
    fun chapterText(locator: Locator?): String? {
        if (chapters.size < 2) return null
        val index = indexes[locator?.chapterHref] ?: return null
        val found = chapters.binarySearch(index)
        val number = if (found >= 0) found + 1 else -found - 1
        return if (number > 0) string(R.string.chapter_of, number, chapters.size) else null
    }
}

class EpubReaderViewModel(
    private val bookId: Long,
    private val repo: LibraryRepository,
    private val readium: ReadiumServices,
    private val converted: ConvertedBooks,
    private val appScope: CoroutineScope,
) : ViewModel() {

    private val _state = MutableStateFlow<EpubUiState>(EpubUiState.Loading)
    val state: StateFlow<EpubUiState> = _state

    /** Kitap açılırken kurulur. */
    var positions: PositionSaver? = null
        private set
    private var publication: Publication? = null
    private var pages: EpubPages? = null
    private var cleared = false

    /** Açılış adımlarının süre logu; ekran son adımları işaretler. */
    val timing = OpenTiming()

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        // WebView'un ilk kurulumu uzun sürebilir; dosya bu sırada okunur.
        val offline = viewModelScope.async { blockWebViewInternet() }
        val initial = repo.book(bookId) ?: return fail(string(R.string.book_not_found_refresh))
        val saved = repo.loadPosition(initial)
        val current = repo.book(bookId) ?: initial
        val customTitle = repo.customTitle(current)
        val positions = PositionSaver(repo, appScope, current, saved) { record, count ->
            record.pageOf(count).takeIf { pages?.has(record) != false }
        }
        this.positions = positions
        viewModelScope.launch { positions.watch() }
        timing.mark("veritabanı ve kayıtlı konum")

        val (opened, pages) = try {
            // Yarıda kesilmez: açılmış dosya sahipsiz kalmasın (bkz. keepOrClose).
            withContext(Dispatchers.IO + NonCancellable) { openPublication(current) }
        } catch (e: EpubOpenException) {
            return fail(string(R.string.book_not_opened_reason, e.message))
        } catch (e: ConvertException) {
            return fail(string(R.string.book_not_opened_reason, e.message))
        } catch (e: IOException) {
            return fail(string(R.string.book_unreadable_moved))
        } catch (e: SecurityException) {
            return fail(string(R.string.book_not_opened_permission))
        }

        offline.await()
        timing.mark("WebView kurulumunun kalanı")
        val title = customTitle ?: opened.publication.metadata.title?.takeIf { it.isNotBlank() } ?: current.title
        this.pages = pages
        _state.value = EpubUiState.Ready(
            title, opened.publication, opened.toc,
            // Readium olmayan bölümden açılınca okunan yeri hiç bildirmez.
            saved?.takeIf(pages::has)?.locator?.let(::parseLocator), pages,
            sheet = current.format == BookFormat.XLSX,
        )
    }

    private fun fail(message: String) {
        _state.value = EpubUiState.Error(message)
    }

    private suspend fun openPublication(book: BookEntity): Pair<OpenedEpub, EpubPages> {
        val opened = readium.open(
            converted.epubUri(book),
            positionsKey = book.fingerprint?.takeIf { it.isNotEmpty() },
            timing = timing,
        )
        keepOrClose(opened.publication)
        // Navigator bu listeyi ana iş parçacığında bekler; burada önceden hazırlanır.
        val service = opened.publication.findService(PositionsService::class)
        val count = service?.positions()?.size ?: 0
        val source = if ((service as? StoredPositionsService)?.fromDisk == true) "diskten" else "hesaplandı"
        timing.mark("konum listesi ($count konum, $source)")
        return opened to EpubPages(opened.publication.readingOrder, opened.toc, count)
    }

    /** Ekran, kitap açılırken kapandıysa dosya açık kalmasın. */
    @Synchronized
    private fun keepOrClose(pub: Publication) {
        if (cleared) pub.close() else publication = pub
    }

    fun savePosition(locator: Locator) {
        val p = pages ?: return
        positions?.save(
            locator = locator.toJSON().toString(),
            progress = (locator.locations.totalProgression ?: 0.0).toFloat(),
            pages = PageProgress(p.page(locator), p.count.coerceAtLeast(1)),
        )
    }

    @Synchronized
    override fun onCleared() {
        cleared = true
        publication?.close()
        publication = null
    }

    companion object {
        fun factory(bookId: Long, container: AppContainer): ViewModelProvider.Factory = viewModelFactory {
            initializer {
                EpubReaderViewModel(bookId, container.library, container.readium, container.converted, container.appScope)
            }
        }
    }
}
