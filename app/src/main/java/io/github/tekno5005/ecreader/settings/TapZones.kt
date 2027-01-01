/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.settings

import androidx.annotation.StringRes
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string

/** Sayfaya dokununca olan. */
enum class TapAction(@param:StringRes private val labelId: Int) {
    PREVIOUS(R.string.tap_previous),
    MENU(R.string.tap_menu),
    NEXT(R.string.tap_next),
    NONE(R.string.tap_none),
    ;

    val label: String get() = string(labelId)
}

/**
 * Sayfa sayfa görünümde ekranın 3 × 3 dokunma alanı; soldan sağa, yukarıdan aşağıya. En az biri menüyü açar,
 * yoksa kitaptan çıkılamaz ve ayara dönülemezdi. Varsayılan: kenarlar sayfa çevirir, orta sütun menüyü açar.
 */
data class TapZones(val actions: List<TapAction> = List(ROWS) { listOf(TapAction.PREVIOUS, TapAction.MENU, TapAction.NEXT) }.flatten()) {
    init {
        require(actions.size == ROWS * COLUMNS && TapAction.MENU in actions)
    }

    /**
     * @param x,y ekrandaki yer, 0..1
     * @param edge kenar alanlarının payı
     * @param mirrored sağdan sola okunan kitap; sol ile sağ yer değiştirir
     */
    fun at(x: Float, y: Float, edge: Float, mirrored: Boolean = false): TapAction {
        val column = third(x, edge)
        return actions[third(y, edge) * COLUMNS + if (mirrored) COLUMNS - 1 - column else column]
    }

    fun with(index: Int, action: TapAction) = TapZones(actions.toMutableList().also { it[index] = action })

    /** Menüyü açan tek alan; başka işe ayrılamaz. */
    fun isOnlyMenu(index: Int): Boolean = actions[index] == TapAction.MENU && actions.count { it == TapAction.MENU } == 1

    override fun toString() = actions.joinToString(",") { it.name }

    companion object {
        const val ROWS = 3
        const val COLUMNS = 3

        private fun third(at: Float, edge: Float) = if (at < edge) 0 else if (at > 1 - edge) 2 else 1

        /** Kayıt yoksa ya da başka sürümün bilinmeyen bir işini içeriyorsa varsayılan. */
        fun parse(text: String?): TapZones {
            val actions = text.orEmpty().split(',').mapNotNull { name -> TapAction.entries.firstOrNull { it.name == name } }
            return if (actions.size == ROWS * COLUMNS && TapAction.MENU in actions) TapZones(actions) else TapZones()
        }
    }
}
