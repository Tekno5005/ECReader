/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugin.manga

import eu.kanade.tachiyomi.network.HttpException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException
import java.io.InterruptedIOException
import java.net.UnknownHostException
import java.net.UnknownServiceException

/** Kullanıcıya olduğu gibi gösterilecek hata. */
class MangaException(message: String) : IOException(message)

/** Cloudflare doğrulaması isteyen sitede anlaşılır hata verir; doğrulama geçilmez. */
class CloudflareNotice : Interceptor {
    override fun intercept(chain: Interceptor.Chain): Response {
        val response = chain.proceed(chain.request())
        if (response.header("cf-mitigated") != "challenge") return response
        response.close()
        throw MangaException("Site Cloudflare doğrulaması istiyor; bu eklenti öyle siteleri açamaz.")
    }
}

/**
 * Site eklentisinin kodunu çalıştırır. Eklenti her türlü hatayı verebilir (eksik sınıf dahil); hepsi süreci
 * düşürmeden okunur bir [MangaException] olur.
 */
suspend fun <T> askSite(block: suspend () -> T): T = try {
    block()
} catch (e: CancellationException) {
    currentCoroutineContext().ensureActive()
    throw MangaException("Site zamanında yanıt vermedi.") // eklentinin kendi süre sınırı
} catch (e: Throwable) {
    throw MangaException(explain(e))
}

private fun explain(error: Throwable): String {
    val causes = generateSequence(error) { it.cause }.take(10).toList()
    for (e in causes) {
        return when (e) {
            is MangaException -> e.message.orEmpty()
            is HttpException -> "Site hata verdi (HTTP ${e.code})."
            is UnknownHostException -> "Siteye ulaşılamadı; internet bağlantınızı denetleyin."
            is UnknownServiceException -> "Site şifresiz bağlantı istiyor; buna izin verilmiyor."
            is InterruptedIOException -> "Site zamanında yanıt vermedi."
            is LinkageError -> "Site eklentisi bu sürümle uyumlu değil: ${e.message}"
            else -> continue
        }
    }
    return "Site eklentisi hata verdi: ${error.message ?: error.javaClass.simpleName}"
}
