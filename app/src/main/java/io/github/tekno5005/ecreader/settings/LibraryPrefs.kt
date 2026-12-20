/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.settings

enum class LibrarySort { TITLE, RECENT, ADDED }

enum class LibraryViewMode { GRID, LIST }

/** EPUB yazı tipi: kitabın kendi yazı tipi ya da uygulamayla gelen Literata (SIL OFL). */
enum class ReadingFont { PUBLISHER, LITERATA }
