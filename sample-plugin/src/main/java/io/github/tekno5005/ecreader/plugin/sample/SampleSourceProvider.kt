/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugin.sample

import io.github.tekno5005.ecreader.plugin.api.ChapterContent
import io.github.tekno5005.ecreader.plugin.api.ChapterImages
import io.github.tekno5005.ecreader.plugin.api.ChapterItem
import io.github.tekno5005.ecreader.plugin.api.NovelDetails
import io.github.tekno5005.ecreader.plugin.api.NovelItem
import io.github.tekno5005.ecreader.plugin.api.PluginInfo
import io.github.tekno5005.ecreader.plugin.api.SearchPage
import io.github.tekno5005.ecreader.plugin.api.SourcePluginProvider

/**
 * Altyapıyı denemek için çevrimdışı örnek kaynak. Gerçek bir site yerine APK içindeki
 * kamu malı metni (Alice's Adventures in Wonderland, Project Gutenberg #11) sunar.
 * Site eklentileri aynı dört yöntemi ağ istekleriyle uygular. Resimli bölümler için, telefonda çizilen
 * beş uzun resimlik bir çizgi roman bölümü de vardır.
 */
class SampleSourceProvider : SourcePluginProvider() {
    private val comic by lazy { SampleComic(imagesDir) }

    override fun info() = PluginInfo(
        id = "sample-offline",
        name = "Örnek kaynak (çevrimdışı)",
        language = "en",
        imageChapters = true,
    )

    override fun search(query: String, page: Int): SearchPage {
        val q = query.trim()
        val items = listOf(NovelItem(NOVEL_URL, TITLE, AUTHOR), NovelItem(COMIC_URL, COMIC_TITLE))
            .filter { item -> q.isEmpty() || listOfNotNull(item.title, item.author).any { it.contains(q, ignoreCase = true) } }
        return SearchPage(if (page == 1) items else emptyList(), hasNextPage = false)
    }

    override fun novel(url: String): NovelDetails {
        if (url == COMIC_URL) {
            return NovelDetails(
                url = COMIC_URL,
                title = COMIC_TITLE,
                description = "Telefonda çizilen beş uzun resim. Resimli bölümleri denemek içindir.",
                chapters = listOf(ChapterItem(COMIC_CHAPTER, "Bölüm 1")),
            )
        }
        require(url == NOVEL_URL) { "Bilinmeyen kitap: $url" }
        val chapters = (1..CHAPTERS).map { n -> ChapterItem("$NOVEL_URL/$n", firstLine(n)) }
        return NovelDetails(
            url = NOVEL_URL,
            title = TITLE,
            author = AUTHOR,
            description = "Kamu malı metin, Project Gutenberg eKitap #11. ECReader eklenti altyapısını denemek içindir.",
            chapters = chapters,
        )
    }

    override fun chapter(url: String): ChapterContent {
        val n = url.removePrefix("$NOVEL_URL/").toIntOrNull()?.takeIf { it in 1..CHAPTERS }
            ?: throw IllegalArgumentException("Bilinmeyen bölüm: $url")
        val lines = read(n)
        return ChapterContent(title = lines.first(), paragraphs = lines.drop(1))
    }

    override fun images(url: String): ChapterImages? = when (url) {
        COMIC_CHAPTER -> comic.prepare()
        "" -> {
            comic.stop()
            null
        }
        else -> null
    }

    private fun read(n: Int): List<String> =
        requireNotNull(context).assets.open("alice/%02d.txt".format(n)).bufferedReader().readLines()
            .filter { it.isNotBlank() }

    private fun firstLine(n: Int): String = read(n).first()

    private companion object {
        const val NOVEL_URL = "sample://alice"
        const val TITLE = "Alice's Adventures in Wonderland"
        const val AUTHOR = "Lewis Carroll"
        const val CHAPTERS = 12
        const val COMIC_URL = "sample://comic"
        const val COMIC_TITLE = "Örnek çizgi roman"
        const val COMIC_CHAPTER = "$COMIC_URL/1"
    }
}
