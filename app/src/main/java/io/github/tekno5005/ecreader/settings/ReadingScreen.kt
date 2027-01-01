/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.settings

import android.content.pm.ActivityInfo
import androidx.annotation.StringRes
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string

/**
 * Uygulamanın ekran yönü. Android 16, büyük ekranda (en dar kenarı 600 dp ve üstü) dikey ve yatay isteğini
 * uygulamaz; [CURRENT] orada da geçerlidir.
 */
enum class ScreenOrientation(@param:StringRes private val labelId: Int, val request: Int) {
    SYSTEM(R.string.orientation_system, ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED),
    PORTRAIT(R.string.orientation_portrait, ActivityInfo.SCREEN_ORIENTATION_PORTRAIT),
    LANDSCAPE(R.string.orientation_landscape, ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE),
    CURRENT(R.string.orientation_current, ActivityInfo.SCREEN_ORIENTATION_LOCKED),
    ;

    val label: String get() = string(labelId)
}

/** Okurken sayfanın çevresinde kalanlar. Hepsi kapalıyken sayfa bütün ekranı kaplar. */
data class ReadingScreen(
    val statusBar: Boolean = false,
    val navigationBar: Boolean = false,
    /** Bölüm ya da kitap adı ve saat. */
    val header: Boolean = false,
    /** Sayfa numarası ve yüzde. */
    val footer: Boolean = false,
)

/** Kütüphaneden açılan PDF'nin telefondaki başka bir uygulamaya verilmesi. */
enum class ExternalPdf(@param:StringRes private val labelId: Int) {
    NEVER(R.string.external_pdf_never),
    LARGE(R.string.external_pdf_large),
    ALWAYS(R.string.external_pdf_always),
    ;

    val label: String get() = string(labelId)
}
