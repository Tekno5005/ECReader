/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.settings

import androidx.annotation.StringRes
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string

/** Seçilen metinle yapılabilecekler; menüdeki varsayılan sırasıyla. */
enum class TextAction(@param:StringRes private val labelId: Int) {
    TRANSLATE(R.string.action_translate),
    ADD_WORD(R.string.add_word),
    HIGHLIGHT(R.string.action_highlight),
    NOTE(R.string.take_note),
    LISTEN(R.string.action_listen),
    ;

    val label: String get() = string(labelId)
}

/** Metin seçilince çıkan menünün düğmeleri. [order] gizlenenleri de içerir; en az biri görünür. */
data class TextMenu(val order: List<TextAction> = TextAction.entries, val hidden: Set<TextAction> = emptySet()) {
    init {
        require(order.toSet().size == TextAction.entries.size && hidden.size < order.size)
    }

    val visible: List<TextAction> get() = order - hidden

    /** Görünen tek düğme; gizlenemez. */
    fun isOnlyVisible(action: TextAction): Boolean = visible.singleOrNull() == action

    fun toggled(action: TextAction) = copy(hidden = if (action in hidden) hidden - action else hidden + action)

    /** @param by -1: bir yukarı, 1: bir aşağı */
    fun moved(action: TextAction, by: Int): TextMenu {
        val from = order.indexOf(action)
        return copy(order = order.toMutableList().also { it.add(from + by, it.removeAt(from)) })
    }

    override fun toString() = order.joinToString(",") { if (it in hidden) "-${it.name}" else it.name }

    companion object {
        /** Bilinmeyen iş atlanır, kayıtta olmayan (sonraki sürümde eklenen) sona görünür olarak eklenir. */
        fun parse(text: String?): TextMenu {
            val saved = text.orEmpty().split(',').mapNotNull { part ->
                TextAction.entries.firstOrNull { it.name == part.removePrefix("-") }?.let { it to part.startsWith("-") }
            }.distinctBy { (action, _) -> action }
            val order = saved.map { (action, _) -> action }
            val hidden = saved.filter { (_, hidden) -> hidden }.map { (action, _) -> action }.toSet()
            return if (hidden.size == TextAction.entries.size) TextMenu() else TextMenu(order + (TextAction.entries - order.toSet()), hidden)
        }
    }
}
