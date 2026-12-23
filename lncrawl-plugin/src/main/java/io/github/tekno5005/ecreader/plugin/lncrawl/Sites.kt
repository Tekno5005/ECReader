/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugin.lncrawl

import io.github.tekno5005.ecreader.plugin.api.FilterOption

/** Aranabilen bir kaynak; aynı sitenin birkaç adresi olabilir, aramada ilki kullanılır. */
class Site(val language: String, val domains: List<String>) {
    val id: String get() = domains.first()
}

/**
 * lncrawl v4.14.0'ın arama destekleyen ve reddedilmemiş kaynakları (`sources/_index.json`). Sunucudaki
 * liste ucu kapalı olabildiği için burada tutulur. Yalnızca resimden oluşan çizgi roman sitesi (bato) yok:
 * ECReader bölümleri metin olarak gösterir.
 */
object Sites {
    val all: List<Site> = listOf(
        "Türkçe" to """
            lnmakineceviri.blogspot.com
            turkcenoveloku.blogspot.com
        """,
        "İngilizce" to """
            cangji.net
            ckandawrites.online
            dobytranslations.com
            eatapplepies.com
            f-w-o.com
            gravitytales.com
            home.novel-gate.com
            hyacinthbloom.com
            kaoritranslation.blogspot.com
            ladasblmtl.blogspot.com
            librarynovel.com
            lightnovelheaven.com
            lightnovelpub.org
            noicetranslations.blogspot.com
            novelbuddy.me novelbuddy.io novelbuddy.com
            novelfire.net
            novelhard.com
            novellatte.blogspot.com
            ontimestory.eu
            otakutl.blogspot.com
            readwebnovels.net
            sammyandpassion.com
            vipnovel.com
            wondernovels.com
            woopread.com
            xperimentalhamid.com
            zetrotranslation.com
        """,
        "İspanyolca" to """
            novelaenespanol.com
            skynovels.net
        """,
        "Fransızca" to """
            lightnovelfr.com
            novelfrance.fr
        """,
        "Portekizce" to """
            illusia.com.br
            phoenixnovels.com.br
            tsundoku.com.br
        """,
        "Endonezce" to """
            fuyu-novel.my.id
            wbnovel.com
            webnovelover.com
        """,
        "Rusça" to """
            wuxiaworld.ru
        """,
    ).flatMap { (language, lines) ->
        lines.trimIndent().trim().lines().map { Site(language, it.trim().split(' ')) }
    }

    val options: List<FilterOption> = all.map { FilterOption(it.id, it.id, it.language) }
}
