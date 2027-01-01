/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader.epub

import android.os.Bundle
import android.view.KeyEvent
import android.view.View
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.view.allViews
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.webkit.ProxyConfig
import androidx.webkit.ProxyController
import androidx.webkit.WebViewFeature
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.readium.r2.shared.util.ThrowableError
import org.readium.r2.shared.util.Try
import org.readium.r2.shared.util.http.HttpClient
import org.readium.r2.shared.util.http.HttpError
import org.readium.r2.shared.util.http.HttpRequest
import org.readium.r2.shared.util.http.HttpStreamResponse
import org.readium.r2.shared.util.http.HttpTry
import java.io.IOException
import kotlin.coroutines.resume

/*
 * Kitap internete çıkamaz. Uygulamanın internet izni aynı ağdaki cihazlarla eşitleme, kullanıcının istediği kapak
 * araması (online/OnlineBooks.kt) ve güncelleme (updates/Updates.kt) içindir; kitabın içine yazılmış uzak bir resim, yazı
 * tipi veya betik onu kullanabilseydi kitabı açanın adresi dışarı sızardı.
 *
 * WebView'un blockNetworkLoads ayarı yalnızca sayfa yüklemelerini durdurur. Önceden bağlanma (preconnect) ölü bir vekil
 * sunucuyla kapatılır. Betiklerin açabildiği WebRTC ikisine de uymaz; onu durdurmanın tek yolu kitabın betiklerini
 * çalıştırmamaktır.
 */

/** Uygulamadaki bütün WebView'ların bağlantılarını hiçbir yere çıkmayan bir vekil sunucuya yönlendirir; yürürlüğe girince döner. */
suspend fun blockWebViewInternet() {
    // İlk soru WebView'un kodunu da yükler; ana iş parçacığı bunu beklemez.
    val supported = withContext(Dispatchers.IO) { WebViewFeature.isFeatureSupported(WebViewFeature.PROXY_OVERRIDE) }
    if (!supported) return // 2019'dan eski WebView
    // 9 numaralı kapıyı cihazda kimse dinlemez.
    val nowhere = ProxyConfig.Builder().addProxyRule("127.0.0.1:9").removeImplicitRules().build()
    suspendCancellableCoroutine { applied ->
        ProxyController.getInstance().setProxyOverride(nowhere, Runnable::run) { applied.resume(Unit) }
    }
}

/** Readium, kitabın listesindeki uzak dosyaları bununla ister. */
object NoHttp : HttpClient {
    override suspend fun stream(request: HttpRequest): HttpTry<HttpStreamResponse> =
        Try.failure(HttpError.IO(ThrowableError(IOException(string(R.string.books_stay_offline)))))
}

/** Readium'un bölüm sayfaları; WebView'larını kendisi oluşturur, ağa buradan kapatılır. */
object OfflinePages : FragmentManager.FragmentLifecycleCallbacks() {
    override fun onFragmentViewCreated(fm: FragmentManager, f: Fragment, v: View, savedInstanceState: Bundle?) {
        v.allViews.filterIsInstance<WebView>().forEach { page ->
            page.settings.blockNetworkLoads = true
            page.webViewClient = NoBookScripts(page.webViewClient)
            // Readium bölümü az önce kendi istemciyle istedi; bu istek onu yarıda kesip yerine geçer.
            // Çift sayfanın boş tarafı bir şey istemez, adresi yoktur.
            page.url?.let(page::loadUrl)
        }
    }
}

/**
 * Kitabın betiklerini durdurur, Readium'un kendi betikleri çalışır. "Dikey (devamlı)" görünümde kitap betikleri zaten
 * çalışmaz (sandbox). [readium], Readium 3.4.0'ın istemcisidir; onun kullandığı dört yöntem ona iletilir.
 */
private class NoBookScripts(private val readium: WebViewClient) : WebViewClient() {
    private var opened = false

    override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
        val fromReadium = request.url.host == READIUM_HOST
        if (!fromReadium && request.url.path.orEmpty().startsWith(READIUM_SCRIPTS)) return WebResourceResponse(null, null, null)
        return readium.shouldInterceptRequest(view, request)?.apply {
            responseHeaders = responseHeaders.orEmpty() + ("Content-Security-Policy" to "script-src https://*$READIUM_SCRIPTS")
        }
    }

    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean =
        readium.shouldOverrideUrlLoading(view, request)

    override fun shouldOverrideKeyEvent(view: WebView, event: KeyEvent): Boolean = readium.shouldOverrideKeyEvent(view, event)

    override fun doUpdateVisitedHistory(view: WebView, url: String?, isReload: Boolean) {
        opened = true
    }

    /** WebView yarıda kesilen istek için de "bitti" der; Readium onu bölüm açıldı sanıp yerini boş sayfada arardı. */
    override fun onPageFinished(view: WebView, url: String?) {
        if (opened) readium.onPageFinished(view, url)
    }

    private companion object {
        /** Alt çizgi yüzünden CSP'ye yazılamaz (geçersiz sayılır); kural yola göredir, aynı yolu kitap kullanamaz. */
        const val READIUM_HOST = "readium_assets"
        const val READIUM_SCRIPTS = "/readium/scripts/"
    }
}
