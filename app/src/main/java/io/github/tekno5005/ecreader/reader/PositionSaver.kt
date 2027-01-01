/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader

import io.github.tekno5005.ecreader.data.BookEntity
import io.github.tekno5005.ecreader.data.LibraryRepository
import io.github.tekno5005.ecreader.data.PageProgress
import io.github.tekno5005.ecreader.data.ReadingPositionEntity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Açık kitabın okuma konumunu kaydeder.
 *
 * Kitabı yalnızca açıp kapatmak ilerleme sayılmaz: sayfa açılıştakiyle aynı kaldıkça kaydın tarihi değişmez. Yoksa
 * eski yerin yeni tarihli kaydı, başka cihazda ilerlenmiş olan konumu eşitlemede ezerdi.
 *
 * Kitap açıkken eşitleme başka cihazdan daha yeni bir konum getirebilir; pencere günlerce açık kalabildiği için bu sıktır.
 * Gelen konumun üstüne yazılmaz, [arrived] ile kullanıcıya sorulur ve yanıtlanana kadar buradaki yer kaydedilmez.
 *
 * Bütün durum ana iş parçacığındadır.
 *
 * @param scope uygulama kapsamı; ekran kapanırken başlayan kayıt da tamamlansın
 * @param opened kitap açılırken okunan kayıt
 * @param pageOf kaydın, sayfa sayısı verilen bu dosyadaki sayfası; gösterdiği yer bu dosyada yoksa null
 */
class PositionSaver(
    private val repo: LibraryRepository,
    private val scope: CoroutineScope,
    private val book: BookEntity,
    opened: ReadingPositionEntity?,
    val pageOf: (ReadingPositionEntity, Int) -> Int? = ReadingPositionEntity::pageOf,
) {
    /** Kayıtlar istendikleri sırayla yazılır. */
    private val turn = Mutex()

    /** Burada bilinen son kaydın tarihi; veritabanındaki daha yeniyse başka cihazdan gelmiştir. */
    private var known = opened?.updatedAt ?: 0L

    /** Sayfası hâlâ ekrandaki olan kayıt. */
    private var unmoved = opened
    private var last: String? = null
    private var here: PageProgress? = null

    private val _arrived = MutableStateFlow<ReadingPositionEntity?>(null)

    /** Başka cihazdan gelen, yanıt bekleyen konum (bkz. [answer]). */
    val arrived: StateFlow<ReadingPositionEntity?> = _arrived

    fun save(locator: String, progress: Float, pages: PageProgress) {
        scope.launch(Dispatchers.Main.immediate) {
            turn.withLock {
                here = pages
                // Kitap kaydın yerinden açılamadı; sorulmadan üstüne yazılmaz.
                unmoved?.takeIf { pageOf(it, pages.count) == null }?.let {
                    unmoved = null
                    _arrived.value = it
                }
                arrived.value?.let(::askUnlessHere)
                if (arrived.value != null || locator == last) return@withLock
                if (unmoved?.page != pages.page || unmoved?.pageCount != pages.count) unmoved = null
                // Diğer cihazın saati ileriyse bile buradaki ilerleme ondan yeni sayılır.
                val at = unmoved?.updatedAt ?: maxOf(System.currentTimeMillis(), known + 1)
                if (repo.savePosition(book, locator, progress, pages, at, known)) {
                    last = locator
                    known = at
                }
            }
        }
    }

    /** Kitap açık kaldıkça gelen konumları izler. */
    suspend fun watch() = repo.observePosition(book).collect { record ->
        turn.withLock { if (record != null && record.updatedAt > known) askUnlessHere(record) }
    }

    private fun askUnlessHere(record: ReadingPositionEntity) {
        _arrived.value = record
        if (here?.let { it.page == pageOf(record, it.count) } == true) answer(go = true)
    }

    /** @param go okuyucu gelen konuma gidiyor; değilse buradaki yer geçerlidir ve sonraki kayıtta onun yerine yazılır */
    fun answer(go: Boolean) {
        val record = arrived.value ?: return
        known = record.updatedAt
        unmoved = record.takeIf { go }
        last = null
        _arrived.value = null
    }
}

/** Konumun [count] sayfalı kitaptaki sayfası; iki cihazda ayrı inmiş romanın sayfa sayıları farklı olabilir. */
fun ReadingPositionEntity.pageOf(count: Int): Int =
    page?.takeIf { pageCount == count } ?: PageProgress.pageAt(progress.toDouble(), count)
