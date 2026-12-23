/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.settings

enum class LibrarySort(val label: String) {
    TITLE("Başlık (A-Z)"),
    RECENT("Son okunan"),
    ADDED("Son eklenen"),
}

enum class LibraryViewMode { GRID, LIST }
