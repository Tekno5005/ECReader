/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugin.manga

import io.github.tekno5005.ecreader.plugin.api.ChapterContent
import io.github.tekno5005.ecreader.plugin.api.ChapterImages
import io.github.tekno5005.ecreader.plugin.api.NovelDetails
import io.github.tekno5005.ecreader.plugin.api.PluginContract
import io.github.tekno5005.ecreader.plugin.api.PluginInfo
import io.github.tekno5005.ecreader.plugin.api.SearchPage
import io.github.tekno5005.ecreader.plugin.api.SourcePluginProvider

/** Mihon site eklentilerini tek bir ECReader kaynağı olarak sunar. */
class MangaSourceProvider : SourcePluginProvider() {
    private val catalog by lazy {
        val app = requireNotNull(context)
        MangaCatalog(imagesDir) { Extensions.get(app).all() }
    }

    override fun info() = PluginInfo(
        id = "manga",
        name = "Manga",
        language = "mul",
        filters = catalog().filters(),
        imageChapters = true,
    )

    override fun search(query: String, page: Int): SearchPage = search(query, page, emptySet())

    override fun search(query: String, page: Int, filters: Set<String>): SearchPage = catalog().search(query, page, filters)

    override fun novel(url: String): NovelDetails = catalog().novel(url)

    override fun chapter(url: String): ChapterContent = throw MangaException("Bu kaynağın bölümleri resimlidir.")

    override fun images(url: String): ChapterImages = catalog().images(url)

    override fun cover(url: String): ByteArray? = catalog().cover(url)

    /** Sağlayıcı dışa açık: site eklentilerini başka uygulamalar çalıştıramasın. */
    private fun catalog(): MangaCatalog {
        if (callingPackage != PluginContract.ECREADER_PACKAGE) throw SecurityException("Bu eklentiyi yalnızca ECReader kullanabilir.")
        return catalog
    }
}
