/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.settings

import android.content.pm.ActivityInfo

/**
 * Uygulamanın ekran yönü. Android 16, büyük ekranda (en dar kenarı 600 dp ve üstü) dikey ve yatay isteğini
 * uygulamaz; [CURRENT] orada da geçerlidir.
 */
enum class ScreenOrientation(val label: String, val request: Int) {
    SYSTEM("Sistemi izle", ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED),
    PORTRAIT("Dikey", ActivityInfo.SCREEN_ORIENTATION_PORTRAIT),
    LANDSCAPE("Yatay", ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE),
    CURRENT("Şimdiki yönde kal", ActivityInfo.SCREEN_ORIENTATION_LOCKED),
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
enum class ExternalPdf(val label: String) {
    NEVER("Kapalı"),
    LARGE("Büyük dosyalarda"),
    ALWAYS("Her zaman"),
}
