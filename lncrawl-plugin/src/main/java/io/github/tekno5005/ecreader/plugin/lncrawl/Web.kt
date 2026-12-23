/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugin.lncrawl

import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/** Kaynak sitelere giden istekler. Kullanıcının sunucu bilgileri buraya hiç ulaşmaz. */
fun interface Web {
    @Throws(IOException::class)
    fun get(url: String): ByteArray
}

class HttpsWeb : Web {
    override fun get(url: String): ByteArray {
        val address = if (url.startsWith("http://", ignoreCase = true)) "https://" + url.substring(7) else url
        if (!address.startsWith("https://", ignoreCase = true)) throw IOException("Yalnızca https")
        // Yönlendirme izlenir; HttpURLConnection https'ten http'ye geçmez.
        val c = URL(address).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            // Varsayılan değer telefonun modelini de yazar.
            c.setRequestProperty("User-Agent", "ECReader")
            if (c.responseCode != 200) throw IOException("HTTP ${c.responseCode}")
            val out = ByteArrayOutputStream()
            c.inputStream.use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    if (out.size() > MAX_BYTES) throw IOException("Yanıt çok büyük")
                }
            }
            return out.toByteArray()
        } catch (e: IOException) {
            c.disconnect()
            throw e
        }
    }

    private companion object {
        const val MAX_BYTES = 8 * 1024 * 1024
    }
}
