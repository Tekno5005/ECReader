/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader.epub

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Rect
import android.net.Uri
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import io.github.tekno5005.ecreader.data.AnnotationKind
import io.github.tekno5005.ecreader.data.HighlightColor
import io.github.tekno5005.ecreader.data.highlight
import io.github.tekno5005.ecreader.settings.BuiltInFont
import io.github.tekno5005.ecreader.settings.ReadingStyle
import io.github.tekno5005.ecreader.settings.TextAlignment
import io.github.tekno5005.ecreader.settings.ThemeMode
import io.github.tekno5005.ecreader.settings.UserFonts
import io.github.tekno5005.ecreader.vocabulary.SavedWords
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONArray
import org.json.JSONObject
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.mediatype.MediaType
import org.readium.r2.shared.util.use
import java.io.ByteArrayInputStream
import java.io.IOException
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.ceil

/**
 * EPUB'un "Dikey (devamlı)" görünümü: bölümler tek sayfada arka arkaya akar. Readium'un
 * navigator'ı her bölümü ayrı sayfada tuttuğu için ayrı bir WebView kullanılır; bölüm
 * yükleme ve kaydırma assets/continuous/reader.js içindedir. Metin görünümü yine ReadiumCSS'tir,
 * konumlar Readium'unkiyle aynı [Locator]'lardır; modlar arasında yer, yer imi ve not taşınır.
 *
 * İçerik yalnızca kitaptan ve uygulamadan sunulur; başka her adres boş yanıt alır.
 */
@SuppressLint("ViewConstructor", "SetJavaScriptEnabled")
class ContinuousReader(
    context: Context,
    private val publication: Publication,
    private val positions: List<List<Locator>>,
    private val initial: Locator?,
    private var style: ReadingStyle,
    private val userFonts: UserFonts,
    private var pageTheme: ThemeMode,
    private val selectionCallback: ActionMode.Callback,
    private val events: Events,
) : WebView(context) {

    interface Events {
        fun onReady()
        fun onTap()

        /** Kitaptaki bir vurguya dokunuldu. */
        fun onHighlight(uid: String)
        fun onExternalLink(url: String)

        /** WebView süreci kapandı; görünüm yeniden kurulmalı. */
        fun onCrash()
    }

    private val links = publication.readingOrder
    private val indexes = chapterIndexes(links)
    private val assets = context.applicationContext.assets
    private val rtl = publication.metadata.languages.firstOrNull().orEmpty().substringBefore('-').lowercase(Locale.ROOT) in RTL
    private var marks: List<TintedMark> = emptyList()
    private var started = false

    /** WebView kendi iş parçacığından okur. */
    @Volatile
    private var savedWords = SavedWords.NONE

    private val _locator = MutableStateFlow<Locator?>(null)
    val currentLocator: StateFlow<Locator?> = _locator

    init {
        layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
        isVerticalScrollBarEnabled = false
        isHorizontalScrollBarEnabled = false
        overScrollMode = OVER_SCROLL_NEVER
        settings.apply {
            javaScriptEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            blockNetworkLoads = true
            setSupportZoom(false)
            textZoom = 100
        }
        setBackgroundColor(Color.parseColor(background()))
        addJavascriptInterface(Bridge(), "EcrNative")
        webViewClient = Client()
        loadUrl("$ORIGIN/app/reader.html")
    }

    fun go(locator: Locator) = run("ECR.go(${target(locator)})")

    fun page(forward: Boolean) = run("ECR.page($forward)")

    fun clearSelection() = run("ECR.clearSelection()")

    fun setLook(newStyle: ReadingStyle, newTheme: ThemeMode) {
        if (newStyle == style && newTheme == pageTheme) return
        style = newStyle
        pageTheme = newTheme
        setBackgroundColor(Color.parseColor(background()))
        run("ECR.setLook(${look()})")
    }

    fun setMarks(tinted: List<TintedMark>) {
        marks = tinted
        run("ECR.setMarks(${marksJson()})")
    }

    fun setSavedWords(words: SavedWords) {
        savedWords = words
        run("ECR.savedWordsChanged()")
    }

    /** Sesli okunan cümleyi vurgular ve görünür tutar; null vurguyu kaldırır. */
    fun setSpeech(locator: Locator?) = run("ECR.setSpeech(${locator?.let(::target) ?: "null"})")

    suspend fun visibleText(): VisibleText? =
        query("ECR.firstText()")?.let { VisibleText(it.getInt("i"), it.getString("before"), it.getString("after")) }

    private suspend fun query(script: String): JSONObject? {
        if (!started) return null
        val json = suspendCancellableCoroutine { cont ->
            evaluateJavascript(script) { if (cont.isActive) cont.resume(it) }
        }
        return if (json == null || json == "null") null else JSONObject(json)
    }

    suspend fun currentSelection(): Locator? {
        val o = query("ECR.selectedText()") ?: return null
        return locate(o.getInt("i"), o.getDouble("progression"))?.copy(
            text = Locator.Text(
                before = o.getString("before"),
                highlight = o.getString("highlight"),
                after = o.getString("after"),
            ),
        )
    }

    /** Seçimin değdiği vurguların kimlikleri. */
    suspend fun selectedHighlights(): List<String> = query("ECR.selectedHighlights()")?.getJSONArray("uids")?.strings().orEmpty()

    /** Sayfa hazır olmadan gelen ayar, not ve vurgular init ile birlikte gider. */
    private fun run(script: String) {
        if (started) evaluateJavascript(script, null)
    }

    private fun start() {
        if (started) return
        started = true
        val config = JSONObject()
            .put("order", JSONArray(links.map { it.url().toString() }))
            .put("css", css())
            .put("look", look())
            .put("marks", marksJson())
            .put("target", target(initial))
        evaluateJavascript("ECR.init($config)", null)
    }

    // ---------------------------------------------------------------- konumlar

    /** Readium'un navigator'ındaki hesapla aynı: bölüm içi oran, listedeki en yakın konuma bağlanır. */
    private fun locate(index: Int, progression: Double): Locator? {
        val list = positions.getOrNull(index).orEmpty()
        if (list.isEmpty()) {
            val link = links.getOrNull(index) ?: return null
            return Locator(
                href = link.url(),
                mediaType = link.mediaType ?: MediaType.XHTML,
                locations = Locator.Locations(progression = progression),
            )
        }
        val at = ceil(progression * (list.size - 1)).toInt().coerceIn(list.indices)
        return list[at].copyWithLocations(progression = progression)
    }

    private fun target(locator: Locator?) = JSONObject()
        .put("i", indexes[locator?.chapterHref] ?: 0)
        .put("progression", locator?.locations?.progression ?: 0.0)
        .put("fragment", locator?.locations?.fragments?.firstOrNull() ?: JSONObject.NULL)
        .put("text", textJson(locator))

    private fun textJson(locator: Locator?): Any {
        val highlight = locator?.text?.highlight ?: return JSONObject.NULL
        return JSONObject().put("before", locator.text.before.orEmpty()).put("highlight", highlight)
    }

    private fun marksJson() = JSONArray(
        marks.filter { it.at.text.highlight != null && it.at.chapterHref in indexes }.map {
            target(it.at).put("kind", it.item.kind).put("uid", it.item.uid).put("tappable", it.item.highlight != null)
        },
    )

    /** Not ve vurguların türüne göre arka plan rengi. */
    private fun markColors(): JSONObject {
        fun css(argb: Int) = "rgba(${Color.red(argb)},${Color.green(argb)},${Color.blue(argb)},0.45)"
        val json = JSONObject().put("${AnnotationKind.NOTE}", css(HighlightColor.YELLOW.argb))
        HighlightColor.entries.forEach { json.put("${it.kind}", css(it.argb)) }
        return json
    }

    // ---------------------------------------------------------------- görünüm

    private fun background() = when (pageTheme) {
        ThemeMode.NIGHT -> "#000000"
        ThemeMode.SEPIA -> "#faf4e8"
        else -> "#ffffff"
    }

    /** ReadiumCSS kullanıcı değişkenleri; null olan kaldırılır. */
    private fun look(): JSONObject {
        fun percent(v: Double) = "${Math.round(v * 100)}%"
        val properties = mapOf(
            "--USER__view" to "readium-scroll-on",
            "--USER__advancedSettings" to "readium-advanced-on",
            "--USER__appearance" to when (pageTheme) {
                ThemeMode.NIGHT -> "readium-night-on"
                ThemeMode.SEPIA -> "readium-sepia-on"
                else -> null
            },
            "--USER__fontOverride" to style.font.css?.let { "readium-font-on" },
            "--USER__fontFamily" to style.font.css?.let { if (it in GENERIC) it else "\"$it\"" },
            "--USER__fontSize" to percent(style.fontSize),
            "--USER__lineHeight" to style.lineHeight.toString(),
            "--USER__pageMargins" to if (style.margins) "1.4" else "0.4",
            "--USER__bodyHyphens" to if (style.hyphens) "auto" else "none",
            "--USER__textAlign" to when (style.align) {
                TextAlignment.ORIGINAL -> null
                TextAlignment.JUSTIFY -> "justify"
                TextAlignment.LEFT -> "left"
                TextAlignment.CENTER -> "center"
                TextAlignment.RIGHT -> "right"
            },
            "font-weight" to (400 * style.fontWeight).toInt().coerceIn(100, 900)
                .takeIf { abs(style.fontWeight - 1.0) > 0.01 }?.toString(),
        )
        val json = JSONObject()
        properties.forEach { (name, value) -> json.put(name, value ?: JSONObject.NULL) }
        return JSONObject().put("background", background()).put("properties", json)
            .put("blend", if (pageTheme == ThemeMode.NIGHT) "screen" else "multiply")
    }

    private fun css(): JSONObject {
        val dir = if (rtl) "readium/readium-css/rtl" else "readium/readium-css"
        fun file(name: String) = try {
            assets.open("$dir/ReadiumCSS-$name.css").bufferedReader().use { it.readText() }
                // Göreli yazı tipi adresleri bölümün adresine göre çözülmesin.
                .replace("url(fonts/", "url($ORIGIN/readium-fonts/")
        } catch (e: IOException) {
            ""
        }
        val fonts = buildString {
            for (font in BuiltInFont.entries) {
                fun face(path: String, style: String) = append(
                    "@font-face{font-family:\"${font.css}\";font-style:$style;font-weight:200 900;src:url($ORIGIN/$path)}",
                )
                font.regular?.let { face(it, "normal") }
                font.italic?.let { face(it, "italic") }
            }
            for (font in userFonts.all.value) {
                val weight = if (userFonts.hasWeights(font)) "font-weight:200 900;" else ""
                append("@font-face{font-family:\"${font.css}\";${weight}src:url($ORIGIN/user-fonts/${Uri.encode(font.name)})}")
            }
            append("@font-face{font-family:\"OpenDyslexic\";src:url($ORIGIN/open-dyslexic)}")
        }
        return JSONObject()
            .put("fonts", fonts)
            .put("before", file("before"))
            .put("normal", file("default"))
            .put("after", file("after"))
            .put("rtl", rtl)
            .put("markColors", markColors())
            .put("speechColor", "rgba(100,181,246,0.45)")
    }

    // ---------------------------------------------------------------- sayfa ile uygulama arası

    /** WebView bu metotları kendi iş parçacığında çağırır. Kitap bölümleri buraya erişemez (sandbox). */
    inner class Bridge {
        @JavascriptInterface
        fun onReady() = ui { events.onReady() }

        @JavascriptInterface
        fun onTap() = ui { events.onTap() }

        @JavascriptInterface
        fun onHighlight(uid: String) = ui { events.onHighlight(uid) }

        @JavascriptInterface
        fun onPosition(index: Int, progression: Double) = ui {
            locate(index, progression.coerceIn(0.0, 1.0))?.let { _locator.value = it }
        }

        @JavascriptInterface
        fun onExternalLink(url: String) = ui { events.onExternalLink(url) }

        /** [text] içinde altı çizilecek yerler (bkz. words.js). */
        @JavascriptInterface
        fun savedWordsIn(text: String): String = placesJson(savedWords.find(text))

        private fun ui(block: () -> Unit) {
            post { block() }
        }
    }

    private inner class Client : WebViewClient() {
        override fun onPageFinished(view: WebView, url: String) = start()

        // Bağlantıları reader.js izler; sayfanın kendisi hiçbir yere gitmez.
        override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true

        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse {
            val url = request.url
            val path = url.encodedPath.orEmpty().removePrefix("/")
            if ("${url.scheme}://${url.host}" != ORIGIN) return empty()
            return when {
                path.startsWith("book/") -> book(path.removePrefix("book/"))
                path == "app/reader.html" -> asset("continuous/reader.html", "text/html")
                path == "app/reader.js" -> asset("continuous/reader.js", "text/javascript")
                path == "app/words.js" -> asset("words.js", "text/javascript")
                path == "open-dyslexic" -> asset("readium/fonts/OpenDyslexic-Regular.otf", "font/otf")
                path.startsWith("readium-fonts/") ->
                    asset("readium/readium-css/fonts/" + path.removePrefix("readium-fonts/"), "font/otf")
                path.startsWith("fonts/") -> asset(path, "font/ttf")
                path.startsWith("user-fonts/") -> userFont(Uri.decode(path.removePrefix("user-fonts/")))
                else -> empty()
            }
        }

        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            started = false
            events.onCrash()
            return true
        }
    }

    private fun book(encodedPath: String): WebResourceResponse {
        val url = Url(encodedPath) ?: return empty()
        // WebView'un arka plan iş parçacığındayız; beklemek arayüzü durdurmaz.
        val bytes = publication.get(url)?.use { resource -> runBlocking { resource.read() }.getOrElse { null } } ?: return empty()
        val index = indexes[encodedPath]
        val type = (if (index != null) links[index] else publication.linkWithHref(url))?.mediaType?.toString()
            ?: if (index != null) "application/xhtml+xml" else typeByExtension(encodedPath)
        return response(type.substringBefore(';').trim(), bytes)
    }

    private fun typeByExtension(path: String): String = when (path.substringAfterLast('.').lowercase(Locale.ROOT)) {
        "css" -> "text/css"
        "xhtml", "html", "htm" -> "application/xhtml+xml"
        "svg" -> "image/svg+xml"
        "jpg", "jpeg" -> "image/jpeg"
        "png" -> "image/png"
        "gif" -> "image/gif"
        "webp" -> "image/webp"
        else -> "application/octet-stream"
    }

    private fun asset(path: String, type: String): WebResourceResponse = try {
        response(type, assets.open(path).use { it.readBytes() })
    } catch (e: IOException) {
        empty()
    }

    private fun userFont(name: String): WebResourceResponse {
        val font = userFonts.all.value.firstOrNull { it.name == name } ?: return empty()
        return WebResourceResponse("font/ttf", null, 200, "OK", NO_CACHE, userFonts.file(font).inputStream())
    }

    private fun response(type: String, bytes: ByteArray): WebResourceResponse {
        // XML bölümler kodlamalarını kendileri bildirir; bildirmeyenlerde varsayılan zaten UTF-8.
        val encoding = if (type == "text/css" || type == "text/javascript") "utf-8" else null
        return WebResourceResponse(type, encoding, 200, "OK", NO_CACHE, ByteArrayInputStream(bytes))
    }

    private fun empty() =
        WebResourceResponse("text/plain", "utf-8", 404, "Not Found", NO_CACHE, ByteArrayInputStream(ByteArray(0)))

    // ---------------------------------------------------------------- seçim menüsü

    override fun startActionMode(callback: ActionMode.Callback, type: Int): ActionMode? =
        super.startActionMode(SelectionCallback(callback), type)

    /** Menüyü uygulama doldurur; seçimin yerini WebView bildirir. */
    private inner class SelectionCallback(private val original: ActionMode.Callback) : ActionMode.Callback2() {
        override fun onCreateActionMode(mode: ActionMode, menu: Menu) = selectionCallback.onCreateActionMode(mode, menu)
        override fun onPrepareActionMode(mode: ActionMode, menu: Menu) = selectionCallback.onPrepareActionMode(mode, menu)
        override fun onActionItemClicked(mode: ActionMode, item: MenuItem) =
            selectionCallback.onActionItemClicked(mode, item)
        override fun onDestroyActionMode(mode: ActionMode) = selectionCallback.onDestroyActionMode(mode)
        override fun onGetContentRect(mode: ActionMode, view: View, outRect: Rect) {
            (original as? ActionMode.Callback2)?.onGetContentRect(mode, view, outRect)
        }
    }

    private companion object {
        /** .invalid hiçbir zaman gerçek bir site olamaz (RFC 2606). */
        const val ORIGIN = "https://ecreader.invalid"
        val NO_CACHE = mapOf("Cache-Control" to "no-store")
        val GENERIC = setOf("serif", "sans-serif", "monospace")
        val RTL = setOf("ar", "fa", "he", "iw", "ur", "ps", "sd", "ug", "yi", "ji", "dv")
    }
}
