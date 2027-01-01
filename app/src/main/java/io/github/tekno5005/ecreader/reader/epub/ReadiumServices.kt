/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader.epub

import android.content.Context
import android.net.Uri
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.settings.UserFont
import io.github.tekno5005.ecreader.settings.UserFonts
import org.readium.r2.shared.publication.Link
import org.readium.r2.shared.publication.Publication
import org.readium.r2.shared.publication.services.PositionsService
import org.readium.r2.shared.publication.services.positionsServiceFactory
import org.readium.r2.shared.util.AbsoluteUrl
import org.readium.r2.shared.util.FileExtension
import org.readium.r2.shared.util.Url
import org.readium.r2.shared.util.asset.Asset
import org.readium.r2.shared.util.asset.AssetRetriever
import org.readium.r2.shared.util.data.Container
import org.readium.r2.shared.util.file.FileResource
import org.readium.r2.shared.util.format.Format
import org.readium.r2.shared.util.format.FormatSpecification
import org.readium.r2.shared.util.format.Specification
import org.readium.r2.shared.util.getOrElse
import org.readium.r2.shared.util.mediatype.MediaType
import org.readium.r2.shared.util.resource.Resource
import org.readium.r2.shared.util.toAbsoluteUrl
import org.readium.r2.shared.util.zip.ZipArchiveOpener
import org.readium.r2.streamer.PublicationOpener
import org.readium.r2.streamer.parser.DefaultPublicationParser
import java.io.File

class EpubOpenException(message: String) : Exception(message)

/** [toc] ayrı taşınır; [publication] içindeki içindekiler listesi boştur (bkz. [ReadiumServices.open]). */
class OpenedEpub(val publication: Publication, val toc: List<Link>)

/**
 * Readium'un açma bileşenleri; uygulama başına tek örnek. PDF'ler Readium ile
 * değil PdfRenderer ile açıldığı için pdfFactory verilmiyor.
 */
class ReadiumServices(context: Context, private val userFonts: UserFonts) {
    private val appContext = context.applicationContext
    private val assetRetriever = AssetRetriever(appContext.contentResolver, NoHttp)
    private val zipOpener = ZipArchiveOpener()
    private val positionsCache = PositionsCache(File(appContext.cacheDir, "positions"))
    private val opener = PublicationOpener(
        publicationParser = DefaultPublicationParser(
            appContext,
            httpClient = NoHttp,
            assetRetriever = assetRetriever,
            pdfFactory = null,
        ),
    )

    /**
     * Çağıran, işi bitince [Publication.close] çağırmalı. XML ayrıştırması çağıranın iş
     * parçacığında sürdüğü için ana iş parçacığından çağrılmamalı.
     *
     * @param positionsKey konum listesinin önbellek anahtarı (parmak izi); null ise saklanmaz.
     * @throws EpubOpenException EPUB değil veya bozuk
     * @throws SecurityException izin kaldırılmış
     * @throws java.io.IOException dosyaya ulaşılamıyor
     */
    suspend fun open(uri: Uri, positionsKey: String? = null, timing: OpenTiming? = null): OpenedEpub {
        val url = uri.toAbsoluteUrl() ?: throw EpubOpenException(string(R.string.file_address_invalid))
        val direct = openDirect(uri, url)
        val asset = direct
            ?: assetRetriever.retrieve(url).getOrElse { throw EpubOpenException(it.message) }
        timing?.mark(if (direct != null) "dosya ve zip dizini" else "dosya ve zip dizini (yavaş yol)")

        var toc: List<Link>? = null
        val publication = opener.open(
            asset,
            allowUserInteraction = false,
            onCreatePublication = create@{
                // Readium 3.4.0 bunu iki kez çağırır; ikincisinde liste artık boştur.
                if (toc != null) return@create
                // İçindekiler burada alınıp navigator'dan saklanır; yoksa ilk sayfada ana iş
                // parçacığında karesel bir başlık haritası kurar. Başlıklar konumlara eklenir.
                val links = manifest.tableOfContents
                toc = links
                container = WithUserFonts(container, userFonts)
                val titles = titlesByFile(links)
                manifest = manifest.copy(tableOfContents = emptyList())
                servicesBuilder.positionsServiceFactory?.let { originalFactory ->
                    servicesBuilder.positionsServiceFactory = { context ->
                        (originalFactory(context) as? PositionsService)?.let { original ->
                            StoredPositionsService(
                                context.manifest.readingOrder, titles, original, positionsCache, positionsKey,
                                contentsPage(context.manifest),
                            )
                        }
                    }
                }
            },
        ).getOrElse {
            asset.close()
            throw EpubOpenException(it.message)
        }
        timing?.mark("OPF ve içindekiler")
        return OpenedEpub(publication, toc.orEmpty())
    }

    /** Zip dosyasını (CBZ) rastgele erişimle açar; çağıran kapatır. Hataları [open] ile aynıdır. */
    suspend fun openZip(uri: Uri): Container<Resource> {
        val url = uri.toAbsoluteUrl() ?: throw EpubOpenException(string(R.string.file_address_invalid))
        // content: adresi bildirilmez: Readium onu görünce, yalnızca başı istenen resmi de baştan sona okur.
        val file = SafFileResource.open(appContext.contentResolver, uri, url.takeUnless { it.isContent })
            ?: throw EpubOpenException(string(R.string.file_unreadable))
        return zipOpener.open(ZIP, file).getOrElse {
            file.close()
            throw EpubOpenException(it.message)
        }.container
    }

    /**
     * Biçim araması yapmadan, tek dosya tanıtıcısıyla açar. EPUB'a benzemeyen veya DRM'li
     * dosyada null döner; Readium'un genel yolu doğru hatayı verir.
     */
    private suspend fun openDirect(uri: Uri, url: AbsoluteUrl): Asset? {
        val file = SafFileResource.open(appContext.contentResolver, uri, url) ?: return null
        val asset = zipOpener.open(EPUB, file).getOrElse {
            file.close()
            return null
        }
        val entries = asset.container.entries
        if (CONTAINER_XML !in entries || DRM_FILES.any { it in entries }) {
            asset.close()
            return null
        }
        return asset
    }

    private companion object {
        val EPUB = Format(
            specification = FormatSpecification(Specification.Zip, Specification.Epub),
            mediaType = MediaType.EPUB,
            fileExtension = FileExtension("epub"),
        )
        val ZIP = Format(
            specification = FormatSpecification(Specification.Zip),
            mediaType = MediaType.ZIP,
            fileExtension = FileExtension("zip"),
        )
        val CONTAINER_XML = Url("META-INF/container.xml")!!
        val DRM_FILES = listOf(Url("META-INF/license.lcpl")!!, Url("META-INF/rights.xml")!!)
    }
}

/** Yazı tipi dosyasının Readium sayfalarındaki adresi. Bölümlerle aynı sunucu adı: WebView başka yerden yazı tipi almaz. */
internal fun userFontUrl(font: UserFont): Url = Url("$USER_FONTS${Uri.encode(font.name)}")!!

/** Kitabın dosyaları ve kullanıcının yazı tipleri; Readium uygulama dışındaki dosyaları yalnızca kitabın içinden sunar. */
private class WithUserFonts(
    private val book: Container<Resource>,
    private val userFonts: UserFonts,
) : Container<Resource> by book {
    override fun get(url: Url): Resource? {
        val name = url.toString().takeIf { it.startsWith(USER_FONTS) }?.removePrefix(USER_FONTS)?.let(Uri::decode) ?: return book[url]
        return userFonts.all.value.firstOrNull { it.name == name }?.let { FileResource(userFonts.file(it)) }
    }
}

private const val USER_FONTS = "https://readium_package/ecreader-user-fonts/"
