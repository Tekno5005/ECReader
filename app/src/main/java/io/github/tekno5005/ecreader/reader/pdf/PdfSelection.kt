/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader.pdf

import android.graphics.RectF
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.PointerInputScope
import io.github.tekno5005.ecreader.data.AnnotationEntity
import io.github.tekno5005.ecreader.data.tint
import kotlinx.coroutines.flow.first

/** Sayfadaki nokta; [x] ve [y] sayfaya oranlı (0..1), sayfanın dışındaysa bu aralığın dışında. */
internal class PagePoint(val page: Int, val x: Float, val y: Float) {
    val inside: Boolean get() = x in 0f..1f && y in 0f..1f
}

/** Sayfada renkli duran not ya da vurgu. [at]: [quote]'un sayfa metnindeki oranı. */
internal class PdfMark(val item: AnnotationEntity, val quote: String, val at: Float, val tint: Int)

/** Sayfa numarasına göre, metin seçilerek konmuş notlar ve vurgular. */
internal fun pdfMarks(items: List<AnnotationEntity>): Map<Int, List<PdfMark>> = items.mapNotNull { item ->
    val at = PdfLocator.parse(item.locator) ?: return@mapNotNull null
    at.page to PdfMark(item, item.quote?.ifEmpty { null } ?: return@mapNotNull null, at.fraction, item.tint ?: return@mapNotNull null)
}.groupBy({ it.first }, { it.second })

/** Metne uzun basan parmak. */
internal class TextPress(val from: PagePoint) {
    /** Parmağın yeri; kıpırdamadıysa [from]. Hep aynı sayfaya göredir. */
    var at by mutableStateOf(from)
    var released by mutableStateOf(false)
    val dragged: Boolean get() = at !== from
}

/**
 * Uzun basmayı ve ardından sürüklemeyi izler; seçim sürerken sayfa kaymaz.
 *
 * @param point ekrandaki yerin sayfadaki karşılığı; [page] null değilse o sayfaya göre
 * @param onPress seçim başlamadıysa false; o zaman parmak sayfayı kaydırabilir
 */
internal suspend fun PointerInputScope.detectTextPress(point: (at: Offset, page: Int?) -> PagePoint?, onPress: (TextPress) -> Boolean) =
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        if (!heldStill(down)) return@awaitEachGesture
        val press = TextPress(point(down.position, null) ?: return@awaitEachGesture)
        if (!onPress(press)) return@awaitEachGesture
        try {
            do {
                val event = awaitPointerEvent(PointerEventPass.Initial)
                val finger = event.changes.firstOrNull { it.id == down.id }
                // Parmağın kendiliğinden titremesi sürükleme sayılmaz.
                if (finger != null && (press.dragged || moved(down, finger))) point(finger.position, press.from.page)?.let { press.at = it }
                event.changes.forEach { it.consume() }
            } while (finger?.pressed == true)
        } finally {
            press.released = true
        }
    }

private suspend fun AwaitPointerEventScope.heldStill(down: PointerInputChange): Boolean =
    withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
        do {
            val changes = awaitPointerEvent(PointerEventPass.Initial).changes
        } while (changes.size == 1 && changes[0].pressed && !moved(down, changes[0]))
        false
    } ?: true

private fun AwaitPointerEventScope.moved(down: PointerInputChange, now: PointerInputChange): Boolean =
    (now.position - down.position).getDistance() > viewConfiguration.touchSlop

/** Basılan [word] ile parmağın üstünden geçtiği kelime arasını, parmak kalkana kadar [onChange]'e verir. */
internal suspend fun PagedDocument.followPress(press: TextPress, word: IntRange, onChange: (PdfPassage?) -> Unit) {
    val page = press.from.page
    onChange(passage(page, word))
    var last = press.from
    while (true) {
        val at = snapshotFlow { press.at to press.released }.first { (at, released) -> at !== last || released }.first
        if (at === last) return
        last = at
        // Parmak kelimelerin arasındaki boşluktaysa önceki kelime sayılır.
        val here = wordAt(page, at.x, at.y)?.range ?: wordBefore(page, at.x, at.y) ?: continue
        onChange(passage(page, minOf(word.first, here.first)..maxOf(word.last, here.last)))
    }
}

/** Aynı satırda üst üste gelen kutu var mı; alt alta satırların kutuları birbirine biraz taşabilir, o sayılmaz. */
internal fun List<RectF>.overlaps(other: List<RectF>): Boolean =
    any { a -> other.any { b -> b.centerY() in a.top..a.bottom && b.left < a.right && a.left < b.right } }

/** [point]'in içinde olduğu kutu var mı. */
internal fun List<RectF>.hit(point: PagePoint): Boolean = any { it.contains(point.x, point.y) }
