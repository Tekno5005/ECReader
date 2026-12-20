/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader.epub

import android.content.Context
import android.net.Uri
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.http.DefaultHttpClient
import org.readium.r2.shared.util.toAbsoluteUrl
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser

class EpubOpenException(message: String) : Exception(message)

/**
 * Readium'un açma bileşenleri; uygulama başına tek örnek. PDF'ler Readium ile
 * değil PdfRenderer ile açıldığı için pdfFactory verilmiyor.
 */
class ReadiumServices(context: Context) {
    private val appContext = context.applicationContext
    private val httpClient = DefaultHttpClient()
    private val assetRetriever = AssetRetriever(appContext.contentResolver, httpClient)
    private val opener = PublicationOpener(
        publicationParser = DefaultPublicationParser(
            appContext,
            httpClient = httpClient,
            assetRetriever = assetRetriever,
            pdfFactory = null,
        ),
    )

    /** Çağıran, işi bitince [Publication.close] çağırmalı. */
    suspend fun open(uri: Uri): Publication {
        val url = uri.toAbsoluteUrl() ?: throw EpubOpenException("Geçersiz dosya adresi.")
        val asset = assetRetriever.retrieve(url)
            .getOrElse { throw EpubOpenException(it.message) }
        return opener.open(asset, allowUserInteraction = false)
            .getOrElse {
                asset.close()
                throw EpubOpenException(it.message)
            }
    }
}
