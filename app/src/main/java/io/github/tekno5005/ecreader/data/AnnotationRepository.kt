/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.data

import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flow
import java.util.UUID

/** Yer imi, not ya da vurgu konan yer. [locator] okuyucunun kendi konum biçimindedir, [quote] seçilen metindir. */
/**
 * Sayfanın yer imi, not ve kelimeyle saklanan adı. Kayıtlar cihazlar arasında eşitlenir, bu yüzden arayüz diliyle değişmez;
 * ekranda [shownPlace] gösterilir.
 */
fun pageLabel(page: Int): String = "Sayfa $page"

private val PAGE_LABEL = Regex("Sayfa (\\d+)")

/** Kayıtlı yer adının ekrandaki yazılışı; bölüm adları olduğu gibi kalır. */
fun shownPlace(label: String): String = PAGE_LABEL.matchEntire(label)?.let { string(R.string.page, it.groupValues[1]) } ?: label

class MarkPlace(val locator: String, val progress: Float, val label: String?, val quote: String? = null)

/** Kütüphanede olmayan bir kitabın kayıtları. [title] null = kitap, adı kayda yazılmadan önce silinmiş. */
class LeftoverBook(val key: String, val items: List<AnnotationEntity>) {
    val title: String? = items.firstNotNullOfOrNull { it.bookTitle }
}

sealed interface Leftovers {
    /** Bu klasörlerin tamamı okunamadı: kitaplar silinmiş değil, orada olabilir. */
    class Unreachable(val folders: List<String>) : Leftovers
    class Found(val books: List<LeftoverBook>) : Leftovers
}

/** Yer imleri, notlar ve vurgular; kitap kimliğinden cihazlar arası anahtara çevirir. */
class AnnotationRepository(private val library: LibraryRepository, private val dao: AnnotationDao) {

    private suspend fun keyOf(bookId: Long): String? = library.book(bookId)?.let { library.positionKey(it) }

    fun observe(bookId: Long): Flow<List<AnnotationEntity>> = flow {
        val key = keyOf(bookId)
        emitAll(if (key == null) emptyFlow() else dao.observe(key))
    }

    suspend fun add(bookId: Long, kind: Int, place: MarkPlace, note: String? = null) {
        val book = library.book(bookId) ?: return
        val now = System.currentTimeMillis()
        dao.insert(
            AnnotationEntity(
                uid = UUID.randomUUID().toString(),
                bookKey = library.positionKey(book),
                kind = kind,
                locator = place.locator,
                progress = place.progress.coerceIn(0f, 1f),
                label = place.label,
                quote = place.quote,
                note = note,
                createdAt = now,
                updatedAt = now,
                bookTitle = book.title,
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

    /** Önce kütüphane taranır: taşınan dosya notlarına bağlanır, ulaşılamayan klasör varsa liste verilmez. */
    suspend fun leftovers(): Leftovers {
        val report = library.rescanWithKeys()
        val unreachable = report.failedFolders + report.incompleteFolders
        if (unreachable.isNotEmpty()) return Leftovers.Unreachable(unreachable)
        return Leftovers.Found(dao.leftovers().groupBy { it.bookKey }.map { (key, items) -> LeftoverBook(key, items) })
    }

    /** @return silinen kayıt sayısı; kitabı bu arada kütüphaneye dönenler silinmez */
    suspend fun forget(items: List<AnnotationEntity>): Int = dao.forget(items.map { it.id }, System.currentTimeMillis())
}
