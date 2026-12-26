/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.library

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import kotlin.math.abs

/**
 * Listenin satırlarını sürükleyerek sıralar. Listede yalnızca [ids] satırları bulunur, anahtarları da bu numaralardır.
 *
 * @param onChange satır bırakılınca yeni sırayla çağrılır
 */
class DragOrder(private val list: LazyListState, initial: List<Long>, private val onChange: (List<Long>) -> Unit) {
    var ids by mutableStateOf(initial)

    /** Sürüklenen satır; null = sürükleme yok. */
    var dragged by mutableStateOf<Long?>(null)
        private set

    /** Sürüklenen satırın listedeki yerine uzaklığı. */
    private var offset by mutableFloatStateOf(0f)
    private var before = initial

    fun start(id: Long) {
        before = ids
        offset = 0f
        dragged = id
        android.util.Log.i("DENEME", "basla ${list.layoutInfo.visibleItemsInfo.map { it.index }} ilk ${list.firstVisibleItemIndex}/${list.firstVisibleItemScrollOffset} sira ${ids.indexOf(dragged)} kayma $offset")
    }

    fun drag(distance: Float) {
        offset += distance
        settle()
    }

    fun drop() {
        android.util.Log.i("DENEME", "birak ${list.layoutInfo.visibleItemsInfo.map { it.index }} ilk ${list.firstVisibleItemIndex}/${list.firstVisibleItemScrollOffset} sira ${ids.indexOf(dragged)} kayma $offset")
        dragged = null
        if (ids != before) onChange(ids)
    }

    fun cancel() {
        android.util.Log.i("DENEME", "iptal ${list.layoutInfo.visibleItemsInfo.map { it.index }} ilk ${list.firstVisibleItemIndex}/${list.firstVisibleItemScrollOffset} sira ${ids.indexOf(dragged)} kayma $offset")
        dragged = null
        ids = before
    }

    /** Sürüklemeden taşır. */
    fun move(id: Long, to: Int) {
        ids = ids - id
        ids = ids.take(to) + id + ids.drop(to)
        onChange(ids)
    }

    /** Sürüklenen satırın çizileceği kayma; satır listenin dışına taşmaz. */
    fun shift(): Float {
        val row = draggedRow() ?: return 0f
        val view = list.layoutInfo
        return offset
            .coerceAtMost((view.viewportEndOffset - row.size - row.offset).toFloat())
            .coerceAtLeast((view.viewportStartOffset - row.offset).toFloat())
    }

    /** Sürükleme sürerken çalışır: satır kenarı aştıkça listeyi kaydırır. */
    suspend fun scrollAtEdges() {
        while (true) {
            withFrameNanos { }
            val row = draggedRow() ?: continue
            val top = row.offset + offset
            val above = (top - list.layoutInfo.viewportStartOffset).coerceAtMost(0f)
            val below = (top + row.size - list.layoutInfo.viewportEndOffset).coerceAtLeast(0f)
            val beyond = (above + below).coerceIn(-row.size.toFloat(), row.size.toFloat())
            if (beyond != 0f) {
                val m = list.scrollBy(beyond * SCROLL_PER_FRAME)
                offset += m
                android.util.Log.i("DENEME", "kaydir $m satir ${row.index}@${row.offset} ${list.layoutInfo.visibleItemsInfo.map { it.index }} ilk ${list.firstVisibleItemIndex}/${list.firstVisibleItemScrollOffset} sira ${ids.indexOf(dragged)} kayma $offset")
                settle()
            }
        }
    }

    /** null = sürüklenen satır yok ya da son yer değiştirme henüz yerleşmedi, ölçüler eski. */
    private fun draggedRow(): LazyListItemInfo? =
        list.layoutInfo.visibleItemsInfo.firstOrNull { it.key == dragged && ids.getOrNull(it.index) == dragged }

    /** Sürüklenen satırı, üst kenarına en yakın yere geçirir. */
    private fun settle() {
        val row = draggedRow() ?: return
        val top = row.offset + offset

        /** Satır [other]'ın yerine geçerse üst kenarı nerede olur. */
        fun topAt(other: LazyListItemInfo) =
            if (other.index > row.index) other.offset + other.size - row.size else other.offset

        val target = list.layoutInfo.visibleItemsInfo.minBy { abs(top - topAt(it)) }
        if (target.index == row.index) return
        // Liste ilk görünen satırı izler; o satır yer değiştirince birlikte kaymasın.
        if (list.firstVisibleItemIndex in listOf(row.index, target.index)) {
            list.requestScrollToItem(list.firstVisibleItemIndex, list.firstVisibleItemScrollOffset)
        }
        android.util.Log.i("DENEME", "tasi ${row.index} -> ${target.index} ${list.layoutInfo.visibleItemsInfo.map { it.index }} ilk ${list.firstVisibleItemIndex}/${list.firstVisibleItemScrollOffset} sira ${ids.indexOf(dragged)} kayma $offset")
        ids = ids.toMutableList().apply { add(target.index, removeAt(row.index)) }
        offset = top - topAt(target)
    }

    private companion object {
        /** Kenarı aşan uzaklığın her karede kaydırılan payı. */
        const val SCROLL_PER_FRAME = 0.15f
    }
}
