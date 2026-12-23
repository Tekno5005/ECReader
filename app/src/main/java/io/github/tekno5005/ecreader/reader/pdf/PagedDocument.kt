/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader.pdf

import android.graphics.Bitmap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow

/** Sayfaları resim olarak gösterilen kitap: PDF ya da çizgi roman (CBZ). */
interface PagedDocument {
    val pageCount: Int

    /** Sayfa en/boy oranları (genişlik / yükseklik). Arka planda doldurulur. */
    val aspects: StateFlow<FloatArray>

    /** Sayfalarda seçilebilir ve okunabilir metin olabilir mi. */
    val hasText: Boolean

    /** İlk çizimden önce [page] çevresinin oranını hazırlar. */
    suspend fun primeAspects(page: Int)

    fun loadAllAspects(scope: CoroutineScope): Job

    fun cached(index: Int, width: Int): Bitmap?

    suspend fun render(index: Int, width: Int): Bitmap?

    suspend fun wordAt(index: Int, fx: Float, fy: Float): PdfWord?

    /** Sayfanın düz metni; yoksa boş. */
    suspend fun pageText(index: Int): String

    suspend fun close()
}
