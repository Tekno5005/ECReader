/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.themes

import android.util.JsonReader
import android.util.JsonToken
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import java.io.EOFException
import java.io.IOException
import java.io.StringReader
import java.util.Locale

/** Tema dosyası kurulamıyor. [problems] kullanıcıya gösterilir ve yapay zekâya geri verilir; her biri tek başına anlaşılır. */
class ThemeException(val problems: List<String>) : Exception(problems.joinToString("\n")) {
    constructor(problem: String) : this(listOf(problem))
}

/**
 * Tema dosyasını okur. Dosya dışarıdan gelir: yalnızca bilinen alanlar ve sınırlar içindeki değerler kabul edilir.
 *
 * @throws ThemeException bulunan bütün hatalarla
 */
fun parseTheme(text: String): AppTheme {
    val problems = Problems()
    val root = Fields("", readJson(text), problems)
    val version = root.number("ecreaderTheme", 1f..Float.MAX_VALUE)
    problems.throwIfAny()
    if (version != 1f) throw ThemeException("ecreaderTheme 1 olmalı; bu ECReader yalnızca 1. biçimi okuyor.")

    val corners = root.child("corners")
    val theme = AppTheme(
        name = root.name("name"),
        colors = colors(root.child("colors")),
        font = root.choice("font", ThemeFont.entries) { it.key },
        corners = corners.choice("style", ThemeCorners.entries) { it.key },
        cornerSize = corners.number("size", 0f..24f),
        borderWidth = root.number("borderWidth", 0f..4f),
        scene = root.optionalChild("scene")?.let { scene(it, problems) },
    )
    corners.finish()
    root.finish()
    checkContrast(theme, problems)
    problems.throwIfAny()
    return theme
}

private fun colors(f: Fields) = ThemeColors(
    background = f.color("background"),
    surface = f.color("surface"),
    text = f.color("text"),
    mutedText = f.color("mutedText"),
    accent = f.color("accent"),
    onAccent = f.color("onAccent"),
    selected = f.color("selected"),
    border = f.color("border"),
    danger = f.color("danger"),
).also { f.finish() }

private fun scene(f: Fields, problems: Problems): Scene {
    val pixel = f.number("pixel", 0f..12f)
    val sky = f.colors("sky", 1..6)
    val layers = f.children("layers", 0..12).mapNotNull { layer(it, sky) }
    if (layers.count { it is Sea } > 1) problems.add("scene.layers içinde en çok bir \"sea\" katmanı olabilir.")
    f.finish()
    return Scene(pixel, sky, layers)
}

/** @return türü bilinmiyorsa null; öbür alanları o zaman denetlenemez */
private fun layer(f: Fields, sky: List<Color>): SceneLayer? = when (f.oneOf("type", listOf("waves", "particles", "sprite", "sea")) { it }) {
    "waves" -> Waves(
        color = f.color("color"),
        level = f.number("level", 0f..1f),
        height = f.number("height", 0f..60f),
        length = f.number("length", 40f..1200f),
        speed = f.number("speed", -80f..80f),
    )
    "particles" -> Particles(
        color = f.color("color"),
        count = f.number("count", 1f..80f).toInt(),
        size = f.number("size", 1f..8f),
        stretch = f.number("stretch", 1f..12f, default = 1f),
        motion = f.choice("motion", ParticleMotion.entries) { it.key },
        speed = f.number("speed", 0f..300f, default = 20f),
        sway = f.number("sway", 0f..40f, default = 0f),
    )
    "sprite" -> sprite(f)
    "sea" -> Sea(
        water = f.colors("water", 2..6),
        foam = f.color("foam"),
        haze = sky.lastOrNull() ?: Color.Unspecified,
        level = f.number("level", 0f..1f),
        height = f.number("height", 50f..200f),
        wind = f.number("wind", -10f..10f),
    )
    else -> null
}?.also { f.finish() }

private fun sprite(f: Fields): Sprite {
    val palette = f.palette("colors")
    return Sprite(
        rows = f.pixelRows("pixels", palette.keys),
        palette = palette,
        scale = f.number("scale", 1f..16f),
        at = f.places("at", 1..12),
        repeat = f.flag("repeat", default = false),
        drift = f.number("drift", -80f..80f, default = 0f),
        bob = f.number("bob", 0f..24f, default = 0f),
    )
}

// ------------------------------------------------------------------ okunabilirlik

private const val TEXT_CONTRAST = 4.5
private const val OTHER_CONTRAST = 3.0

/** dp²; 410 x 900 dp'lik ekranın yaklaşık yüzde biri. */
private const val MAX_BRIGHT_AREA = 4000

/** Seçili satırda ve arka plan resminde ikincil yazılar için daha düşük kontrast yeter. */
private fun leastOverOther(key: String) = if (key == "text") TEXT_CONTRAST else OTHER_CONTRAST

/** Kurulan temada her yazı okunabilmeli; yoksa kullanıcı temayı kaldıracağı düğmeyi de göremez. */
private fun checkContrast(theme: AppTheme, problems: Problems) {
    val c = theme.colors
    val dark = c.text.isSpecified && c.background.isSpecified && c.text.luminance() > c.background.luminance()
    val fix = if (dark) " (yazı daha açık ya da arkası daha koyu)" else " (yazı daha koyu ya da arkası daha açık)"
    fun check(key: String, color: Color, other: String, on: Color, least: Double) {
        if (readable(color, on, least)) return
        val value = contrast(color, on)
        problems.add("colors.$key (${color.hex()}) ile $other (${on.hex()}) arasındaki kontrast ${floor(value)}; en az $least olmalı$fix.")
    }
    val writing = listOf("text" to c.text, "mutedText" to c.mutedText, "accent" to c.accent)
    for ((key, color) in writing + ("danger" to c.danger)) {
        check(key, color, "colors.background", c.background, TEXT_CONTRAST)
        check(key, color, "colors.surface", c.surface, TEXT_CONTRAST)
    }
    for ((key, color) in writing) check(key, color, "colors.selected", c.selected, leastOverOther(key))
    check("onAccent", c.onAccent, "colors.accent", c.accent, TEXT_CONTRAST)

    val scene = theme.scene ?: return
    fun checkBehind(place: String, behind: Color) {
        for ((key, color) in writing) check(key, color, place, behind, leastOverOther(key))
    }
    /** Dosyadaki renkler okunuyorsa, uzaktaki sıralar için karıştırılanların yazıya en yakın olanına da bakar. */
    fun checkSea(place: String, sea: Sea) {
        val written = sea.water.mapIndexed { i, color -> "$place.water[$i]" to color } + ("$place.foam" to sea.foam)
        for ((name, color) in written) checkBehind(name, color)
        val given = written.map { it.second } + sea.haze
        if (given.any { !it.isSpecified }) return
        for ((key, color) in writing) {
            val least = leastOverOther(key)
            if (given.any { !readable(color, it, least) }) continue
            val closest = sea.rows.flatMap { it.water + it.foam }.minBy { contrast(color, it) }
            check(key, color, "$place içindeki renklerin uzakta gökyüzünün son rengiyle karışımı", closest, least)
        }
    }
    scene.sky.forEachIndexed { i, color -> checkBehind("scene.sky[$i]", color) }
    var bright = 0f
    scene.layers.forEachIndexed { i, layer ->
        when (layer) {
            is Waves -> checkBehind("scene.layers[$i].color", layer.color)
            is Sea -> checkSea("scene.layers[$i]", layer)
            is Sprite -> layer.palette.forEach { (letter, color) -> checkBehind("scene.layers[$i].colors.$letter", color) }
            // Yıldız ya da kar yazıdan ayrılmayan renkte olabilir, yeter ki az yer kaplasın.
            is Particles -> if (writing.any { (key, color) -> !readable(color, layer.color, leastOverOther(key)) }) bright += layer.area
        }
    }
    if (bright > MAX_BRIGHT_AREA) {
        problems.add(
            "Yazıyla karışan renkteki parçacıklar çok yer kaplıyor: count × size × size × stretch toplamı ${bright.toInt()}, " +
                "en çok $MAX_BRIGHT_AREA olmalı. Sayılarını ya da boylarını azaltın veya renklerini arka plana yaklaştırın.",
        )
    }
}

private fun readable(color: Color, on: Color, least: Double) = !color.isSpecified || !on.isSpecified || contrast(color, on) >= least

/** WCAG 2 kontrast oranı, 1-21. */
private fun contrast(a: Color, b: Color): Double {
    val (dark, light) = listOf(a.luminance().toDouble(), b.luminance().toDouble()).sorted()
    return (light + 0.05) / (dark + 0.05)
}

/** Aşağı yuvarlanır: 4.49, "4.5" görünüp kafa karıştırmaz. */
private fun floor(value: Double): String = String.format(Locale.ROOT, "%.1f", kotlin.math.floor(value * 10) / 10)

private fun Color.hex(): String = String.format(Locale.ROOT, "#%06X", toArgb() and 0xFFFFFF)

// ------------------------------------------------------------------ alanlar

private class Problems {
    private val list = mutableListOf<String>()

    fun add(problem: String) {
        list += problem
    }

    fun throwIfAny() {
        if (list.size > MAX) throw ThemeException(list.take(MAX) + "… ve ${list.size - MAX} sorun daha.")
        if (list.isNotEmpty()) throw ThemeException(list.toList())
    }

    private companion object {
        const val MAX = 20
    }
}

/**
 * Bir JSON nesnesinin alanları. Yanlış değer [problems]'a yazılır ve yerine geçici bir değer verilir;
 * böylece dosyadaki bütün hatalar tek seferde görülür.
 */
private class Fields(private val path: String, private val values: Map<*, *>, private val problems: Problems) {
    private val known = mutableListOf<String>()

    private fun value(key: String): Any? {
        known += key
        return values[key]
    }

    private fun wrong(key: String, expected: String, value: Any?) {
        val shown = when (value) {
            null -> "yok"
            is Map<*, *> -> "bir nesne"
            is List<*> -> if (value.size <= 3) value.toString().take(40) else "${value.size} öğelik bir liste"
            is String -> "\"${value.take(30)}\""
            is Double -> value.toString().removeSuffix(".0")
            else -> value.toString()
        }
        problems.add("$path$key $expected olmalı; dosyada: $shown.")
    }

    fun name(key: String): String {
        val value = value(key)
        val name = (value as? String)?.trim()
        if (name.isNullOrEmpty() || name.length > 40 || name.any { it.isISOControl() }) wrong(key, "1-40 karakterlik tek satır yazı", value)
        return name.orEmpty()
    }

    fun number(key: String, range: ClosedFloatingPointRange<Float>, default: Float? = null): Float {
        val value = value(key)
        if (value == null && default != null) return default
        val number = (value as? Double)?.toFloat()
        if (number != null && number in range) return number
        val expected = if (range.endInclusive == Float.MAX_VALUE) "bir sayı" else "${range.start.toInt()} ile ${range.endInclusive.toInt()} arasında, tırnaksız bir sayı"
        wrong(key, expected, value)
        return range.start
    }

    fun flag(key: String, default: Boolean): Boolean {
        val value = value(key) ?: return default
        if (value !is Boolean) wrong(key, "true ya da false", value)
        return value == true
    }

    fun <T : Any> oneOf(key: String, choices: List<T>, name: (T) -> String): T? {
        val value = value(key)
        val choice = choices.firstOrNull { name(it) == value }
        if (choice == null) wrong(key, "şunlardan biri: ${choices.joinToString { "\"${name(it)}\"" }}", value)
        return choice
    }

    fun <T : Any> choice(key: String, choices: List<T>, name: (T) -> String): T = oneOf(key, choices, name) ?: choices.first()

    fun color(key: String): Color = toColor(key, value(key))

    private fun toColor(key: String, value: Any?): Color {
        if (value is String && COLOR.matches(value)) return Color(0xFF000000 or value.drop(1).toLong(16))
        wrong(key, "\"#RRGGBB\" biçiminde bir renk", value)
        return Color.Unspecified
    }

    fun colors(key: String, size: IntRange): List<Color> = list(key, size, "renk").mapIndexed { i, c -> toColor("$key[$i]", c) }

    private fun list(key: String, size: IntRange, of: String): List<Any?> {
        val value = value(key)
        if (value is List<*> && value.size in size) return value
        wrong(key, "${size.first}-${size.last} öğelik $of listesi", value)
        return emptyList()
    }

    fun child(key: String): Fields {
        val value = value(key)
        if (value !is Map<*, *>) wrong(key, "bir nesne { }", value)
        return Fields("$path$key.", value as? Map<*, *> ?: return Fields("$path$key.", emptyMap<String, Any>(), Problems()), problems)
    }

    fun optionalChild(key: String): Fields? = if (value(key) == null) null else child(key)

    fun children(key: String, size: IntRange): List<Fields> = list(key, size, "nesne").mapIndexedNotNull { i, child ->
        if (child !is Map<*, *>) wrong("$key[$i]", "bir nesne { }", child)
        (child as? Map<*, *>)?.let { Fields("$path$key[$i].", it, problems) }
    }

    fun palette(key: String): Map<Char, Color> {
        val value = value(key)
        if (value !is Map<*, *> || value.size !in 1..16) {
            wrong(key, "1-16 renkli bir nesne, örneğin {\"a\": \"#RRGGBB\"}", value)
            return emptyMap()
        }
        return value.entries.associate { (name, color) ->
            val letter = (name as String).singleOrNull()
            if (letter == null || letter == Sprite.EMPTY) problems.add("$path$key: \"${name.take(10)}\" tek bir karakter olmalı ve nokta olmamalı.")
            (letter ?: Sprite.EMPTY) to toColor("$key.$name", color)
        }
    }

    /** Kısa satırların sağı boş kalır. */
    fun pixelRows(key: String, letters: Set<Char>): List<String> {
        val rows = list(key, 1..64, "yazı").mapIndexed { i, row ->
            if (row !is String || row.length !in 1..64) wrong("$key[$i]", "1-64 karakterlik yazı", if (row is String) "${row.length} karakter" else row)
            row as? String ?: ""
        }
        val unknown = rows.flatMap { it.toSet() }.toSet() - letters - Sprite.EMPTY
        if (unknown.isNotEmpty()) {
            problems.add("$path$key içindeki ${unknown.joinToString { "\"$it\"" }} için ${path}colors içinde renk yok. Boş kare noktadır.")
        }
        return rows
    }

    fun places(key: String, size: IntRange): List<Pair<Float, Float>> = list(key, size, "[x, y]").mapIndexed { i, place ->
        val numbers = (place as? List<*>)?.mapNotNull { (it as? Double)?.toFloat() }.orEmpty()
        if (numbers.size != 2 || numbers.any { it !in 0f..1f }) {
            wrong("$key[$i]", "0 ile 1 arasında iki sayı, örneğin [0.5, 1]", place)
            0f to 0f
        } else {
            numbers[0] to numbers[1]
        }
    }

    /** Okunmayan alan kalmışsa bildirir: yapay zekânın uydurduğu bir özellik sessizce yok sayılmaz. */
    fun finish() {
        val unknown = values.keys - known.toSet()
        if (unknown.isEmpty()) return
        val place = if (path.isEmpty()) "Dosyada" else "${path.dropLast(1)} içinde"
        problems.add("$place bilinmeyen alan: ${unknown.joinToString { "\"${it.toString().take(30)}\"" }}. Olabilecekler: ${known.joinToString()}.")
    }

    private companion object {
        val COLOR = Regex("#[0-9A-Fa-f]{6}")
    }
}

// ------------------------------------------------------------------ JSON

private const val MAX_DEPTH = 8

private fun readJson(text: String): Map<*, *> {
    val reader = JsonReader(StringReader(text))
    try {
        if (reader.peek() != JsonToken.BEGIN_OBJECT) throw ThemeException("Dosya { ile başlayan bir JSON nesnesi olmalı.")
        val root = reader.value(1) as Map<*, *>
        if (reader.peek() != JsonToken.END_DOCUMENT) throw ThemeException("JSON nesnesinden sonra başka yazı var; dosyada yalnızca JSON olmalı.")
        return root
    } catch (e: EOFException) {
        throw ThemeException("Dosya yarım kalmış: JSON'un kapanışı yok.")
    } catch (e: IOException) {
        // İletinin sonunda yer bulunur: "... at line 3 column 14 path $.colors".
        val place = Regex("line (\\d+) column (\\d+)").find(e.message.orEmpty())?.destructured?.let { (line, column) -> " ($line. satır, $column. karakter dolayı)" }
        throw ThemeException("Dosya geçerli bir JSON değil${place.orEmpty()}. Açıklama, ``` işareti, fazladan ya da eksik virgül olmamalı.")
    }
}

private fun JsonReader.value(depth: Int): Any? {
    if (depth > MAX_DEPTH) throw ThemeException("JSON çok derin iç içe; bu biçimde en çok $MAX_DEPTH kat olur.")
    return when (peek()) {
        JsonToken.BEGIN_OBJECT -> {
            val result = LinkedHashMap<String, Any?>()
            beginObject()
            while (hasNext()) {
                val name = nextName()
                if (name in result) throw ThemeException("\"${name.take(30)}\" aynı nesnede iki kez yazılmış.")
                result[name] = value(depth + 1)
            }
            endObject()
            result
        }
        JsonToken.BEGIN_ARRAY -> {
            val result = mutableListOf<Any?>()
            beginArray()
            while (hasNext()) result += value(depth + 1)
            endArray()
            result
        }
        JsonToken.STRING -> nextString()
        JsonToken.NUMBER -> nextDouble()
        JsonToken.BOOLEAN -> nextBoolean()
        else -> {
            nextNull()
            null
        }
    }
}
