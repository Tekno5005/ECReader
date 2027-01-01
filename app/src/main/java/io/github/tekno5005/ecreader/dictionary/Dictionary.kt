/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.dictionary

/** Sözlükte bulunan madde. [senses] her biri bir anlam grubu. */
data class DictionaryEntry(val headword: String, val senses: List<String>)

interface Dictionary {
    /** Ayarda saklanan adı. */
    val id: String
    val title: String

    /** Kelimenin maddeleri, en uygunu başta; yoksa boş. */
    suspend fun lookup(raw: String): List<DictionaryEntry>
}
