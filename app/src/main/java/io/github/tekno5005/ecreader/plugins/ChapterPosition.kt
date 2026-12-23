/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugins

import android.content.Context
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.text.TextLayoutResult
import io.github.tekno5005.ecreader.plugin.api.NovelDetails
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlin.math.ceil

/** Ekranın üstündeki metin: paragrafın sırası ve içindeki karakter. Yazı boyutuna ve ekrana bağlı değildir. */
data class TextPlace(val paragraph: Int, val offset: Int)

/** Web roman bölümlerinde kalınan yerler; bölüm indirilmiş olsa da olmasa da aynı kayıt kullanılır. */
class ChapterPositions(context: Context) {
    private val prefs = context.getSharedPreferences("plugin_positions", Context.MODE_PRIVATE)

    fun get(key: String): TextPlace? = prefs.getString(key, null)?.let(::decode)?.second

    /** @param place null ise kayıt silinir. */
    fun set(key: String, place: TextPlace?) {
        val edit = prefs.edit()
        if (place == null) {
            edit.remove(key)
        } else {
            val all = prefs.all
            if (key !in all && all.size >= MAX) {
                all.entries.sortedBy { (it.value as? String)?.let(::decode)?.first ?: 0 }.take(MAX / 4).forEach { edit.remove(it.key) }
            }
            edit.putString(key, "${System.currentTimeMillis()} ${place.paragraph} ${place.offset}")
        }
        edit.apply()
    }

    companion object {
        private const val MAX = 1000

        private fun decode(value: String): Pair<Long, TextPlace>? {
            val parts = value.split(' ').mapNotNull { it.toLongOrNull() }
            return if (parts.size == 3) parts[0] to TextPlace(parts[1].toInt(), parts[2].toInt()) else null
        }

        /** Listeye bölüm eklenince sıra ve adres kayabilir; adı kitapta tek olan bölüm adıyla tanınır. */
        fun key(pkg: String, novel: NovelDetails, index: Int): String {
            val chapter = novel.chapters[index]
            val unique = novel.chapters.count { it.title == chapter.title } == 1
            return "$pkg|${novel.url}|" + if (unique) chapter.title else "${chapter.title}|${chapter.url}"
        }
    }
}

/**
 * Açık bölümde kalınan yeri izler. Yer yalnızca kaydırınca değişir; yazı boyutu, ayarlar veya ekran değişip
 * metin yeniden dizilince liste aynı metne geri getirilir ([restore]).
 */
class ChapterScroll(private val list: LazyListState, private val positions: ChapterPositions) {
    private var key: String? = null
    private var place = TextPlace(0, 0)
    private val layouts = HashMap<Int, TextLayoutResult>()

    /** [place] ile eşleşen liste konumu. */
    private var settled = 0 to 0
    private var restoring = true

    /** Kalınan yere gidildi; öncesinde metin gösterilmez. */
    var ready by mutableStateOf(false)
        private set

    fun open(key: String) {
        this.key = key
        place = positions.get(key) ?: TextPlace(0, 0)
        layouts.clear()
        restoring = true
        ready = false
    }

    fun onLayout(paragraph: Int, layout: TextLayoutResult) {
        layouts[paragraph] = layout
    }

    /** Metin (yeniden) dizilince çağrılır. @param speaking sesli okuma sürüyorsa onun yeri. */
    suspend fun restore(paragraphs: Int, speaking: TextPlace? = null) {
        restoring = true
        speaking?.let { place = it }
        val index = place.paragraph.coerceIn(0, paragraphs)
        try {
            list.scrollToItem(index)
            // Bir sonraki karede paragrafın yeni dizilişi bilinir.
            withFrameNanos { }
            val top = layouts[index]?.let { lineTop(it, place.offset) } ?: 0
            if (index == place.paragraph && top > 0) list.scrollToItem(index, top)
        } catch (e: CancellationException) {
            // Kullanıcı o sırada kaydırdıysa kaydırdığı yer geçerlidir; iş iptal edildiyse çıkılır.
            currentCoroutineContext().ensureActive()
        }
        settled = now()
        restoring = false
        ready = true
    }

    /** Kaydırma her durduğunda yeri kaydeder. */
    suspend fun track() = snapshotFlow { list.isScrollInProgress }.collect { scrolling -> if (!scrolling) save() }

    fun save() {
        val key = key ?: return
        val now = now()
        if (restoring || now == settled) return
        settled = now
        place = placeAt(now.first, now.second)
        positions.set(key, place)
    }

    /**
     * Sonraki bölüme geçiliyor: sonuna gelinmiş bölüm bitmiştir, yeniden açılınca baştan başlar.
     * @param finished sesli okuma bölümü bitirdi; ekranın nerede olduğuna bakılmaz.
     */
    fun leaveForNext(finished: Boolean = false) {
        if (!finished && (restoring || list.canScrollForward)) return
        key?.let { positions.set(it, null) }
        key = null
    }

    private fun now() = list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset

    private fun placeAt(index: Int, scrolled: Int): TextPlace {
        val layout = layouts[index]
        return when {
            scrolled == 0 || layout == null -> TextPlace(index, 0)
            // Yalnızca paragrafın altındaki boşluk görünüyor.
            scrolled >= layout.size.height -> TextPlace(index + 1, 0)
            else -> TextPlace(index, layout.getLineStart(layout.getLineForVerticalPosition(scrolled.toFloat())))
        }
    }

    private fun lineTop(layout: TextLayoutResult, offset: Int): Int {
        val line = layout.getLineForOffset(offset.coerceIn(0, layout.layoutInput.text.length))
        // Yukarı yuvarlanır; yoksa yeniden kaydedilirken bir üstteki satır bulunur.
        return ceil(layout.getLineTop(line)).toInt()
    }
}
