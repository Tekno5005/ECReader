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
import kotlinx.coroutines.launch

/**
 * Açık kitabın okuma konumunu kaydeder.
 *
 * Kitabı yalnızca açıp kapatmak ilerleme sayılmaz: sayfa açılıştakiyle aynı kaldıkça kaydın tarihi değişmez. Yoksa
 * eski yerin yeni tarihli kaydı, başka cihazda ilerlenmiş olan konumu eşitlemede ezerdi.
 *
 * @param scope uygulama kapsamı; ekran kapanırken başlayan kayıt da tamamlansın
 * @param opened kitap açılırken okunan kayıt
 */
class PositionSaver(
    private val repo: LibraryRepository,
    private val scope: CoroutineScope,
    private val book: BookEntity,
    private var opened: ReadingPositionEntity?,
) {
    private var last: String? = null

    fun save(locator: String, progress: Float, pages: PageProgress) {
        if (locator == last) return
        last = locator
        if (opened?.page != pages.page || opened?.pageCount != pages.count) opened = null
        val unmovedSince = opened?.updatedAt
        scope.launch { repo.savePosition(book, locator, progress, pages, unmovedSince) }
    }
}
