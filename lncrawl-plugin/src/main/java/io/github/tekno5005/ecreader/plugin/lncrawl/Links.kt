/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugin.lncrawl

import java.net.URI
import java.net.URISyntaxException

object Links {
    fun isLink(text: String): Boolean =
        text.startsWith("https://", ignoreCase = true) || text.startsWith("http://", ignoreCase = true)

    /**
     * Sunucunun anlayacağı kitap adresi. lncrawl v4.14.0, novelbuddy'nin yeni biçimli
     * bağlantılarını (/titles/VYPGVZ8z-shadow-slave) bulamaz, kısa biçimi (/shadow-slave) bulur;
     * arama sonuçları da yeni biçimde gelir. Bölüm bağlantısı yapıştırılırsa kitabınkine indirgenir.
     */
    fun novel(link: String): String {
        val trimmed = link.trim()
        val uri = parse(trimmed) ?: return trimmed
        val host = uri.host.lowercase()
        if (!isNovelbuddy(trimmed)) return trimmed.substringBefore('#')
        val parts = uri.rawPath.orEmpty().split('/').filter { it.isNotEmpty() }
        val slug = if (parts.firstOrNull() == "titles") {
            parts.getOrNull(1)?.substringAfter('-', "")
        } else {
            parts.firstOrNull()
        }
        return if (slug.isNullOrEmpty()) trimmed else "https://${host.removePrefix("www.")}/$slug"
    }

    fun host(link: String): String? = parse(link)?.host?.lowercase()?.removePrefix("www.")

    fun isNovelbuddy(link: String): Boolean = host(link) in NOVELBUDDY

    /** Ayarlardaki sunucu adresini düzeltir; kabul edilmeyecekse kullanıcıya gösterilecek hatayı fırlatır. */
    fun server(text: String): String {
        val typed = text.trim()
        require(typed.isNotEmpty()) { "Sunucu adresini yazın." }
        require(!typed.startsWith("http://", ignoreCase = true)) {
            "Adres https:// ile başlamalı; http ile şifreniz ağda açık gider."
        }
        val uri = parse(if ("://" in typed) typed else "https://$typed")
        require(uri != null && uri.scheme.equals("https", ignoreCase = true) && uri.userInfo == null) {
            "Sunucu adresi geçersiz."
        }
        val port = if (uri.port > 0) ":${uri.port}" else ""
        return "https://${uri.host.lowercase()}$port" + uri.rawPath.orEmpty().trimEnd('/').removeSuffix("/api")
    }

    /** Başlık değeri olarak gönderilebilecek anahtar. */
    fun readerKey(text: String): String = text.trim().also { key ->
        require(key.all { it in '!'..'~' }) { "Gizli anahtarda boşluk veya özel harf olamaz; yeniden kopyalayın." }
    }

    /** "https://novelbuddy.me/" -> "novelbuddy.me" */
    fun site(text: String): String =
        text.trim().lowercase().substringAfter("://").substringBefore('/')

    private fun parse(link: String): URI? = try {
        URI(link).takeIf { it.host != null }
    } catch (e: URISyntaxException) {
        null
    }

    private val NOVELBUDDY = listOf("novelbuddy.me", "novelbuddy.io", "novelbuddy.com")
}
