/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugin.lncrawl

import io.github.tekno5005.ecreader.plugin.api.ChapterContent
import io.github.tekno5005.ecreader.plugin.api.DownloadedChapter
import io.github.tekno5005.ecreader.plugin.api.FilterOption
import io.github.tekno5005.ecreader.plugin.api.NovelDetails
import io.github.tekno5005.ecreader.plugin.api.NovelSummary
import io.github.tekno5005.ecreader.plugin.api.PluginInfo
import io.github.tekno5005.ecreader.plugin.api.SearchPage
import io.github.tekno5005.ecreader.plugin.api.SourcePluginProvider
import java.io.IOException

/** Kullanıcının kendi lncrawl sunucusunu ECReader kaynağı olarak sunar. */
class LncrawlSourceProvider : SourcePluginProvider() {
    private var source: LncrawlSource? = null
    private var revision = -1
    private val web = HttpsWeb()

    override fun info(): PluginInfo {
        checkCaller()
        return PluginInfo(
            id = "lncrawl",
            name = "lncrawl sunucum",
            language = "mul",
            supportsLinks = true,
            supportsDetails = true,
            filters = AccountStore(requireNotNull(context)).load()?.sites.orEmpty().map { FilterOption(it, it) },
        )
    }

    override fun search(query: String, page: Int): SearchPage = search(query, page, emptySet())

    override fun search(query: String, page: Int, filters: Set<String>): SearchPage = source().search(query, page, filters)

    override fun novel(url: String): NovelDetails = novel(url, refresh = false)

    override fun novel(url: String, refresh: Boolean): NovelDetails = source().novel(url, refresh)

    override fun chapter(url: String): ChapterContent = source().chapter(url)

    override fun download(urls: List<String>, fresh: Boolean): List<DownloadedChapter> = source().download(urls, fresh)

    override fun details(urls: List<String>): List<NovelSummary> = source().details(urls)

    /** Kapak sunucudan değil, kitabın sitesinden gelir: sunucudaki kopya API'nin dışında kalır. */
    override fun cover(url: String): ByteArray? {
        checkCaller()
        return try {
            web.get(url)
        } catch (e: IOException) {
            null
        }
    }

    /** Sağlayıcı dışa açık: başka uygulamalar kullanıcının sunucusunu kullanamasın. */
    private fun checkCaller() {
        if (callingPackage != ECREADER) throw SecurityException("Bu eklentiyi yalnızca ECReader kullanabilir.")
    }

    @Synchronized
    private fun source(): LncrawlSource {
        checkCaller()
        val store = AccountStore(requireNotNull(context))
        val saved = store.revision
        source?.takeIf { revision == saved }?.let { return it }
        val account = store.load()
            ?: throw LncrawlException("Önce sağ üstteki ayar düğmesinden sunucu adresini ve giriş bilgilerini yazın.")
        revision = saved
        return LncrawlSource(LncrawlClient(account, store, HttpsTransport()), store, store, store).also { source = it }
    }

    private companion object {
        const val ECREADER = "io.github.tekno5005.ecreader"
    }
}
