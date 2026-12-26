/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import java.util.UUID

/** Yer imi, not ya da vurgu konan yer. [locator] okuyucunun kendi konum biçimindedir, [quote] seçilen metindir. */
class MarkPlace(val locator: String, val progress: Float, val label: String?, val quote: String? = null)

/** Yer imleri, notlar ve vurgular; kitap kimliğinden cihazlar arası anahtara çevirir. */
class AnnotationRepository(private val library: LibraryRepository, private val dao: AnnotationDao) {

    private suspend fun keyOf(bookId: Long): String? = library.book(bookId)?.let { library.positionKey(it) }

    fun observe(bookId: Long): Flow<List<AnnotationEntity>> = flow {
        val key = keyOf(bookId)
        emitAll(if (key == null) emptyFlow() else dao.observe(key))
    }

    suspend fun add(bookId: Long, kind: Int, place: MarkPlace, note: String? = null) {
        val key = keyOf(bookId) ?: return
        val now = System.currentTimeMillis()
        dao.insert(
            AnnotationEntity(
                uid = UUID.randomUUID().toString(),
                bookKey = key,
                kind = kind,
                locator = place.locator,
                progress = place.progress.coerceIn(0f, 1f),
                label = place.label,
                quote = place.quote,
                note = note,
                createdAt = now,
                updatedAt = now,
            ),
        )
    }

    /** @param here açık sayfadaki yer imleri; varsa kaldırılır, yoksa [place] eklenir */
    suspend fun toggleBookmark(bookId: Long, here: List<AnnotationEntity>, place: MarkPlace) {
        if (here.isEmpty()) add(bookId, AnnotationKind.BOOKMARK, place) else here.forEach { delete(it) }
    }

    suspend fun delete(item: AnnotationEntity) = dao.setDeleted(item.id, true, System.currentTimeMillis())

    /** @param same aynı metnin var olan vurgusu; varsa yalnızca rengi değişir */
    suspend fun highlight(bookId: Long, color: HighlightColor, place: MarkPlace, same: AnnotationEntity?) =
        if (same == null) add(bookId, color.kind, place) else recolor(same, color)

    suspend fun recolor(item: AnnotationEntity, color: HighlightColor) = dao.setKind(item.id, color.kind, System.currentTimeMillis())

    suspend fun editNote(item: AnnotationEntity, note: String) = dao.setNote(item.id, note, System.currentTimeMillis())
}
