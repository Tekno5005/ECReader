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
     * Sunucunun anlayacağı kitap adresi. lncrawl v4.14.0, kimlikli bağlantıları (/titles/Ab12Cd34-kitap-adi)
     * bulamaz, kısa biçimi (/kitap-adi) bulur; arama sonuçları ise kimlikli gelir. Kitabın hemen altındaki
     * bölüm bağlantısı (/kitap-adi/chapter-12) da kitabınkine indirgenir.
     */
    fun novel(link: String): String {
        val trimmed = link.trim()
        val host = host(trimmed) ?: return trimmed
        val path = parse(trimmed)?.rawPath.orEmpty()
        val slug = TITLE_PATH.find(path) ?: CHAPTER_PATH.find(path)
        return if (slug == null) trimmed.substringBefore('#') else "https://$host/${slug.groupValues[1]}"
    }

    fun host(link: String): String? = parse(link)?.host?.lowercase()?.removePrefix("www.")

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

    /** Ayarlara yazılan siteler ("https://www.ornek.com/" -> "ornek.com"); tanınmayan satırda hata fırlatır. */
    fun sites(text: String): List<String> = text.split('\n', ',', ' ').map { it.trim() }.filter { it.isNotEmpty() }.map { typed ->
        val site = host("https://" + typed.substringAfter("://"))
        requireNotNull(site?.takeIf { '.' in it }) { "Site adresi geçersiz: $typed" }
    }.distinct()

    private fun parse(link: String): URI? = try {
        URI(link).takeIf { it.host != null }
    } catch (e: URISyntaxException) {
        null
    }

    /** Kimlik 8 harf ve rakamdır; hepsi küçük harfse kimlik değil, adın ilk sözcüğüdür. */
    private val TITLE_PATH = Regex("^/titles/(?![a-z]{8}-)[A-Za-z0-9]{8}-([^/]+)")
    /** Rakam aranır: adı "chapter-" ile başlayan kitabın bağlantısı (/novel/chapter-of-fate) kısaltılmasın. */
    private val CHAPTER_PATH = Regex("^/([^/]+)/chapter-[0-9][^/]*/?$")
}
