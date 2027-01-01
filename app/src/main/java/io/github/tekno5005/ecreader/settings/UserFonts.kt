/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.settings

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Typeface
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.data.fileName
import io.github.tekno5005.ecreader.data.openForReading
import io.github.tekno5005.ecreader.language.string
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import kotlin.coroutines.resume

/** [message] kullanıcıya olduğu gibi gösterilir. */
class FontException(message: String) : Exception(message)

/**
 * Kullanıcının telefondan eklediği yazı tipleri. Seçilen dosya kopyalanır; özgünü taşınsa da silinse de çalışır.
 * Klasör telefon yedeğine girmez: büyük bir yazı tipi 25 MB'lık yedek sınırını aşıp ayarların yedeğini de durdururdu.
 */
class UserFonts(private val context: Context) {
    private val dir = File(context.noBackupFilesDir, "fonts")

    private val _all = MutableStateFlow(dir.list().orEmpty().sorted().map(::UserFont))
    val all: StateFlow<List<UserFont>> = _all

    fun file(font: UserFont) = File(dir, font.name)

    /** Değişken yazı tipi her kalınlığı kendi çizer; diğerlerinin kalınını WebView üretir. */
    fun hasWeights(font: UserFont): Boolean = hasWeightAxis(file(font))

    /**
     * Dosyayı denetleyip ekler.
     *
     * @return eklenen yazı tipi ve içinde olmayan Türkçe harfler
     * @throws FontException dosya eklenemiyor
     */
    suspend fun add(document: Uri): Pair<UserFont, String> {
        val copy = File.createTempFile("font", null, context.cacheDir)
        try {
            val font = withContext(Dispatchers.IO) { copyTo(copy, document).also { check(copy) } }
            val missing = missingLetters(copy) ?: throw FontException(NOT_A_FONT)
            withContext(Dispatchers.IO) {
                dir.mkdirs()
                if (!copy.renameTo(file(font))) throw FontException(string(R.string.font_not_saved))
            }
            _all.value = (_all.value + font).sortedBy { it.name }
            return font to missing
        } finally {
            copy.delete()
        }
    }

    suspend fun remove(font: UserFont) {
        _all.value -= font
        withContext(Dispatchers.IO) { file(font).delete() }
    }

    private fun copyTo(target: File, document: Uri): UserFont {
        try {
            val font = UserFont(fontName(document))
            if (font in _all.value) throw FontException(string(R.string.font_already_added, font.name))
            ParcelFileDescriptor.AutoCloseInputStream(context.contentResolver.openForReading(document)).use { input ->
                target.outputStream().use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var size = 0
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        size += n
                        if (size > MAX_BYTES) throw FontException(string(R.string.font_too_large))
                        output.write(buffer, 0, n)
                    }
                }
            }
            return font
        } catch (e: IOException) {
            throw FontException(string(R.string.file_unreadable_reason, e.message))
        } catch (e: SecurityException) {
            throw FontException(string(R.string.file_permission_failed))
        }
    }

    /**
     * OpenType `fvar` tablosunda kalınlık ekseni (`wght`) var mı.
     *
     * @throws IOException tablo dosyanın dışını gösteriyor
     */
    private fun hasWeightAxis(file: File): Boolean = RandomAccessFile(file, "r").use { f ->
        fun number(at: Long): Int {
            f.seek(at)
            return f.readUnsignedShort()
        }
        fun tag(at: Long): String {
            f.seek(at)
            return String(ByteArray(4).also(f::readFully), Charsets.US_ASCII)
        }
        val record = (0 until number(4)).map { 12L + 16 * it }.firstOrNull { tag(it) == "fvar" } ?: return false
        f.seek(record + 8)
        val table = f.readInt().toLong()
        val axes = table + number(table + 4)
        val axisSize = number(table + 10)
        (0 until number(table + 8)).any { tag(axes + it * axisSize) == "wght" }
    }

    /** Android'in okuyabildiği ve kalınlık tablosu sağlam dosya; bozuk tablo kitap açılırken değil burada hata verir. */
    private fun check(file: File) {
        Typeface.Builder(file).build() ?: throw FontException(NOT_A_FONT)
        try {
            hasWeightAxis(file)
        } catch (e: IOException) {
            throw FontException(NOT_A_FONT)
        }
    }

    /** Uzantısız dosya adı. CSS'te ve dosya yolunda anlamı olan karakterler boşluğa çevrilir. */
    private fun fontName(document: Uri): String {
        val name = context.contentResolver.fileName(document).substringBeforeLast('.')
            .map { if (it.isLetterOrDigit() || it in "-_") it else ' ' }.joinToString("")
            .replace(Regex(" +"), " ").trim().take(MAX_NAME).trim()
        return name.ifEmpty { throw FontException(string(R.string.font_no_letters)) }
    }

    /**
     * Kitabı WebView çizer ve yazı tipini Android'den sıkı denetler; dosya ona da yükletilir.
     *
     * @return yazı tipinde olmayan Türkçe harfler; WebView yazı tipini kabul etmiyorsa null
     */
    @SuppressLint("SetJavaScriptEnabled")
    private suspend fun missingLetters(file: File): String? = withContext(Dispatchers.Main) {
        val view = WebView(context)
        try {
            suspendCancellableCoroutine { result ->
                view.settings.javaScriptEnabled = true
                view.settings.blockNetworkLoads = true
                view.addJavascriptInterface(CheckResult(result), "Result")
                view.webViewClient = CheckClient(file, result)
                view.loadDataWithBaseURL(ORIGIN, CHECK_PAGE, "text/html", "utf-8", null)
            }
        } finally {
            view.destroy()
        }
    }

    private class CheckResult(private val result: CancellableContinuation<String?>) {
        @JavascriptInterface
        fun done(missing: String?) = result.resume(missing)
    }

    /** Yalnızca denetlenen dosyayı verir; başka her adres boş yanıt alır. */
    private class CheckClient(private val file: File, private val result: CancellableContinuation<String?>) : WebViewClient() {
        override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse =
            if (request.url.toString() == "${ORIGIN}font") {
                WebResourceResponse("font/ttf", null, file.inputStream())
            } else {
                WebResourceResponse("text/plain", null, ByteArrayInputStream(ByteArray(0)))
            }

        /** Bozuk dosya WebView sürecini düşürebilir; true dönmezse uygulama da kapanır. */
        override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean {
            if (result.isActive) result.resume(null)
            return true
        }
    }

    private companion object {
        const val MAX_BYTES = 20 * 1024 * 1024
        const val MAX_NAME = 60
        val NOT_A_FONT get() = string(R.string.not_a_font)
        const val ORIGIN = "https://ecreader.invalid/"

        /** Yazı tipinde olmayan harfin genişliği yedek yazı tipinden gelir, yedek değişince değişir. */
        val CHECK_PAGE = """
            <script>
            new FontFace('checked', 'url(font)').load().then(function (font) {
              document.fonts.add(font);
              var pen = document.createElement('canvas').getContext('2d');
              function width(letter, fallback) {
                pen.font = '100px checked, ' + fallback;
                return pen.measureText(letter).width;
              }
              Result.done('çÇğĞıİöÖşŞüÜ'.split('').filter(function (letter) {
                return width(letter, 'monospace') !== width(letter, 'serif');
              }).join(' '));
            }).catch(function () { Result.done(null); });
            </script>
        """.trimIndent()
    }
}
