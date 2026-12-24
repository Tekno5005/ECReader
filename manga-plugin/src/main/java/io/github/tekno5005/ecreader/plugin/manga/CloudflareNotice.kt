/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugin.manga

import okhttp3.Interceptor
import okhttp3.Response
import java.io.IOException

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
