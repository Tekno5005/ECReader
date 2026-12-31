/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: Apache-2.0
 */
package io.github.tekno5005.ecreader.plugin.api

import android.content.Intent

/** ECReader'ın o anki renkleri (ARGB): eklenti, kurulu tema dahil, ECReader ile aynı görünsün diye. */
data class StudyColors(
    val accent: Int,
    val onAccent: Int,
    val background: Int,
    val surface: Int,
    val text: Int,
    val mutedText: Int,
    val border: Int,
    val error: Int,
) {
    fun putInto(intent: Intent): Intent = intent.putExtra(
        StudyContract.EXTRA_COLORS,
        intArrayOf(accent, onAccent, background, surface, text, mutedText, border, error),
    )

    companion object {
        fun from(intent: Intent): StudyColors {
            val c = requireNotNull(intent.getIntArrayExtra(StudyContract.EXTRA_COLORS)) { "Eklenti ECReader'dan açılmalı." }
            return StudyColors(c[0], c[1], c[2], c[3], c[4], c[5], c[6], c[7])
        }
    }
}
