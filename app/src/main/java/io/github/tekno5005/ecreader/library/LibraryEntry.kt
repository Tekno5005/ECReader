/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.library

import android.icu.text.Collator
import android.icu.text.RuleBasedCollator
import io.github.tekno5005.ecreader.data.BookEntity
import io.github.tekno5005.ecreader.data.LibraryBook
import io.github.tekno5005.ecreader.data.ShelfEntity
import java.util.Locale

/** Kütüphane listesinin bir satırı: tek kitap, seri ya da raf. */
sealed interface LibraryEntry {
    val title: String
    val lastOpenedAt: Long
    val addedAt: Long

    /** Tek kitap gibi duran satır; rafa bunlar girer. */
    sealed interface Readable : LibraryEntry {
        /** Boş olamaz. */
        val books: List<LibraryBook>

        /** Kapağı gösterilen kitap. */
        val cover: BookEntity
        val favorite: Boolean get() = books.all { it.favorite }
        val finished: Boolean get() = books.all { it.finished }
        override val lastOpenedAt get() = books.maxOf { it.book.lastOpenedAt ?: 0L }
        override val addedAt get() = books.maxOf { it.book.addedAt }
    }

    data class Book(val item: LibraryBook) : Readable {
        override val title get() = item.book.title
        override val books get() = listOf(item)
        override val cover get() = item.book
    }

    /** @param books seri sırasıyla */
    data class Series(val name: String, override val books: List<LibraryBook>) : Readable {
        override val title get() = name

        /** Kapağı olmayan ilk kitabın yerine kitabın değil serinin adı yazılır. */
        override val cover get() = books.first().book.copy(title = name)
    }

    /** @param items seri sırasıyla; boş olamaz */
    data class Shelf(val shelf: ShelfEntity, val items: List<Readable>) : LibraryEntry {
        override val title get() = shelf.name
        override val lastOpenedAt get() = items.maxOf { it.lastOpenedAt }
        override val addedAt get() = items.maxOf { it.addedAt }
    }
}

/**
 * Serileri tek satırda toplar. Aramada ya da filtrede serinin yalnızca bir kısmı kaldıysa o kitaplar tek tek görünür.
 *
 * @param all kütüphanede görünen bütün kitaplar
 */
internal fun List<LibraryBook>.withSeries(all: List<LibraryBook>): List<LibraryEntry.Readable> {
    val sizes = all.groupingBy { it.series }.eachCount()
    return groupBy { it.series }.flatMap { (name, books) ->
        if (name != null && books.size == sizes[name]) {
            listOf(LibraryEntry.Series(name, books.map(LibraryEntry::Book).inOrder().map { it.item }))
        } else {
            books.map(LibraryEntry::Book)
        }
    }
}

private val Turkish = Locale.forLanguageTag("tr")

/** "Dune 2", "Dune 10"dan önce gelir. */
private val numericCollator = (Collator.getInstance(Turkish) as RuleBasedCollator).apply { numericCollation = true }

/**
 * Raftaki ve serideki sıra: önce sırası bilinenler, sonra başlığa göre. Dosyalarda birden çok seri yazıyorsa oradaki sıralar
 * birbirine karışacağından yalnızca elle verilen sıra geçerlidir.
 */
internal fun <T : LibraryEntry.Readable> List<T>.inOrder(): List<T> {
    val oneSeries = flatMap { it.books }.mapNotNull { it.book.series?.lowercase(Locale.ROOT) }.distinct().size <= 1
    fun index(entry: T) = (entry as? LibraryEntry.Book)?.item?.let { item ->
        item.book.seriesIndex.takeIf { oneSeries || it != item.originalSeriesIndex }
    }
    return sortedWith(compareBy<T, Double?>(nullsLast(), ::index).thenBy(numericCollator) { it.title })
}

/** Başlık, dosya adı, yazar veya paketlendiği seri [query] içeriyor mu; büyük küçük harf ayrılmaz. */
internal fun LibraryBook.matches(query: String): Boolean {
    val needle = query.trim().lowercase(Turkish)
    return listOfNotNull(book.title, book.fileName, book.author, series).any { it.lowercase(Turkish).contains(needle) }
}
