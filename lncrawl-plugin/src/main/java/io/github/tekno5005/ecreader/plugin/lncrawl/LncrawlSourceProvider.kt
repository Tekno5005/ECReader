/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugin.lncrawl

import io.github.tekno5005.ecreader.plugin.api.ChapterContent
import io.github.tekno5005.ecreader.plugin.api.NovelDetails
import io.github.tekno5005.ecreader.plugin.api.PluginInfo
import io.github.tekno5005.ecreader.plugin.api.SearchPage
import io.github.tekno5005.ecreader.plugin.api.SourcePluginProvider

/** Kullanıcının kendi lncrawl sunucusunu ECReader kaynağı olarak sunar. */
class LncrawlSourceProvider : SourcePluginProvider() {
    private var source: LncrawlSource? = null
    private var revision = -1

    override fun info() = PluginInfo(id = "lncrawl", name = "lncrawl sunucum", language = "mul", supportsLinks = true)

    override fun search(query: String, page: Int): SearchPage = source().search(query, page)

    override fun novel(url: String): NovelDetails = novel(url, refresh = false)

    override fun novel(url: String, refresh: Boolean): NovelDetails = source().novel(url, refresh)

    override fun chapter(url: String): ChapterContent = source().chapter(url)

    @Synchronized
    private fun source(): LncrawlSource {
        // Sağlayıcı dışa açık: başka uygulamalar kullanıcının sunucusunu kullanamasın.
        if (callingPackage != ECREADER) throw SecurityException("Bu eklentiyi yalnızca ECReader kullanabilir.")
        val store = AccountStore(requireNotNull(context))
        val saved = store.revision
        source?.takeIf { revision == saved }?.let { return it }
        val account = store.load()
            ?: throw LncrawlException("Önce sağ üstteki ayar düğmesinden sunucu adresini ve giriş bilgilerini yazın.")
        revision = saved
        return LncrawlSource(LncrawlClient(account, store, HttpsTransport()), store, store).also { source = it }
    }

    private companion object {
        const val ECREADER = "io.github.tekno5005.ecreader"
    }
}
