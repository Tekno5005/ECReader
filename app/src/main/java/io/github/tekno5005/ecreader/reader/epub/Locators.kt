/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader.epub

import io.github.tekno5005.ecreader.convert.EpubWriter
import org.json.JSONObject
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Locator
import org.readium.r2.shared.publication.Manifest

/** Kayıtlı konum; EPUB konumu değilse (bozuk ya da PDF'ten kalma) null. */
internal fun parseLocator(json: String): Locator? = runCatching { Locator.fromJSON(JSONObject(json)) }.getOrNull()

/** Bölüm dosyasının adresi: [Locator.href]'in # öncesi. */
internal val Locator.chapterHref: String get() = href.toString().substringBefore('#')
internal val Link.chapterHref: String get() = url().toString().substringBefore('#')

/** ECReader'ın yazdığı EPUB'un başındaki içindekiler sayfası; konum sayılmaz ve seslendirilmez. */
internal fun contentsPage(manifest: Manifest): Link? = manifest.readingOrder.firstOrNull()
    ?.takeIf { manifest.metadata.identifier == EpubWriter.IDENTIFIER && it.chapterHref == EpubWriter.CONTENTS }

/** Bölüm dosyasının adresi → okuma sırasındaki yeri. */
internal fun chapterIndexes(readingOrder: List<Link>): Map<String, Int> =
    readingOrder.withIndex().associate { (i, link) -> link.url().toString() to i }
