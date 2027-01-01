/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.settings

import androidx.annotation.StringRes
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string

enum class LibrarySort(@param:StringRes private val labelId: Int) {
    TITLE(R.string.sort_title),
    RECENT(R.string.sort_recent),
    ADDED(R.string.sort_added),
    ;

    val label: String get() = string(labelId)
}

enum class LibraryViewMode { GRID, LIST }
