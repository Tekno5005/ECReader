/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.library

import android.icu.text.Collator
import android.icu.text.RuleBasedCollator
import io.github.tekno5005.ecreader.data.LibraryBook
import io.github.tekno5005.ecreader.data.ShelfEntity
import java.util.Locale

/** Kütüphane listesinin bir satırı: tek kitap ya da içindeki kitaplarla raf. */
sealed interface LibraryEntry {
    val title: String
    val lastOpenedAt: Long
    val addedAt: Long

    data class Book(val item: LibraryBook) : LibraryEntry {
        override val title get() = item.book.title
        override val lastOpenedAt get() = item.book.lastOpenedAt ?: 0L
        override val addedAt get() = item.book.addedAt
    }

    /** @param books seri sırasıyla; boş olamaz */
    data class Shelf(val shelf: ShelfEntity, val books: List<LibraryBook>) : LibraryEntry {
        override val title get() = shelf.name
        override val lastOpenedAt get() = books.maxOf { it.book.lastOpenedAt ?: 0L }
        override val addedAt get() = books.maxOf { it.book.addedAt }
    }
}

private val Turkish = Locale.forLanguageTag("tr")

/** "Dune 2", "Dune 10"dan önce gelir. */
private val numericCollator = (Collator.getInstance(Turkish) as RuleBasedCollator).apply { numericCollation = true }

/**
 * Raftaki sıra: önce sırası bilinenler, sonra başlığa göre. Rafta birden çok seri varsa dosyalardaki sıralar birbirine
 * karışacağından yalnızca elle verilen sıra geçerlidir.
 */
internal fun List<LibraryBook>.inShelfOrder(): List<LibraryBook> {
    val oneSeries = mapNotNull { it.book.series?.lowercase(Locale.ROOT) }.distinct().size <= 1
    fun index(item: LibraryBook) = item.book.seriesIndex.takeIf { oneSeries || it != item.originalSeriesIndex }
    return sortedWith(compareBy<LibraryBook, Double?>(nullsLast(), ::index).thenBy(numericCollator) { it.book.title })
}

/** Başlık, dosya adı veya yazar [query] içeriyor mu; büyük küçük harf ayrılmaz. */
internal fun LibraryBook.matches(query: String): Boolean {
    val needle = query.trim().lowercase(Turkish)
    return listOfNotNull(book.title, book.fileName, book.author).any { it.lowercase(Turkish).contains(needle) }
}
