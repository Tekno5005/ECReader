/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.themes

import androidx.compose.ui.graphics.Color

/**
 * Kurulan tema dosyasının içeriği: menülerin, kütüphanenin, panellerin ve pencerelerin görünümü.
 * Kitap sayfaları bundan etkilenmez. Biçim `assets/themes/tema-tarifi.txt` içinde anlatılır; uzunluklar dp'dir.
 */
data class AppTheme(
    val name: String,
    val colors: ThemeColors,
    val font: ThemeFont,
    val corners: ThemeCorners,
    val cornerSize: Float,
    val borderWidth: Float,
    val scene: Scene?,
)

data class ThemeColors(
    val background: Color,
    val surface: Color,
    val text: Color,
    val mutedText: Color,
    val accent: Color,
    val onAccent: Color,
    /** Seçili çip ve satırın, "Klasör ekle" düğmesinin zemini. */
    val selected: Color,
    val border: Color,
    val danger: Color,
)

enum class ThemeFont(val key: String, val file: String? = null) {
    SANS("sans"),
    SERIF("serif"),
    MONO("mono"),
    ROUNDED("rounded", "fonts/Comfortaa-Variable.ttf"),
    PIXEL("pixel", "fonts/PixelifySans-Variable.ttf"),
}

enum class ThemeCorners(val key: String) { ROUND("round"), CUT("cut"), PIXEL("pixel") }

/** Kitap sayfası olmayan ekranların arkasındaki resim; [layers] sırayla üst üste çizilir. */
data class Scene(
    /** Her şey bu büyüklükte karelere oturur; 0 = pürüzsüz çizim. */
    val pixel: Float,
    /** Yukarıdan aşağı renk geçişi. */
    val sky: List<Color>,
    val layers: List<SceneLayer>,
)

sealed interface SceneLayer {
    val moving: Boolean
}

/** Alt kenara kadar dolu dalga; [level] yüzeyin ekran yüksekliğine oranı, [height] tepenin yüksekliği. */
data class Waves(val color: Color, val level: Float, val height: Float, val length: Float, val speed: Float) : SceneLayer {
    override val moving get() = speed != 0f && height > 0f
}

enum class ParticleMotion(val key: String) { TWINKLE("twinkle"), FALL("fall"), RISE("rise") }

/** Yıldız, kar, yağmur, kabarcık gibi küçük parçalar. */
data class Particles(
    val color: Color,
    val count: Int,
    val size: Float,
    /** Boyunun enine oranı. */
    val stretch: Float,
    val motion: ParticleMotion,
    val speed: Float,
    /** Yana salınma. */
    val sway: Float,
) : SceneLayer {
    /** Hepsinin birlikte kapladığı yer, dp². */
    val area get() = count * size * size * stretch
    override val moving get() = true
}

/** Karelerden oluşan resim. */
data class Sprite(
    val rows: List<String>,
    val palette: Map<Char, Color>,
    /** Bir karenin kenarı. */
    val scale: Float,
    /** Resmin alt kenar ortasının ekrandaki yerleri, 0-1. */
    val at: List<Pair<Float, Float>>,
    /** Ekran boyunca yan yana dizilir. */
    val repeat: Boolean,
    val drift: Float,
    val bob: Float,
) : SceneLayer {
    override val moving get() = drift != 0f || bob != 0f

    companion object {
        const val EMPTY = '.'
    }
}
