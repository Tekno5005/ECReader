/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.convert

import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import java.io.OutputStream
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** EPUB'a yazılacak kitap. Bölüm gövdeleri hazır XHTML'dir. */
class DraftBook(
    val title: String,
    val author: String?,
    /** BCP 47 (ör. "tr"); bilinmiyorsa null. */
    val language: String?,
    val chapters: List<DraftChapter>,
    val images: List<DraftImage> = emptyList(),
    /** İçindekiler, kitabın ilk sayfası olarak da görünür. */
    val contentsPage: Boolean = false,
    /** Bütün kitapların stiline eklenir. */
    val css: String = "",
)

/** [title] null ise bölüm içindekilerde görünmez (ör. ilk sayfa ya da uzun bölümün devamı). */
class DraftChapter(
    var title: String? = null,
    var depth: Int = 0,
    val body: StringBuilder = StringBuilder(),
    /** Bölümün dosya numarası; null ise sırası. */
    val file: Int? = null,
) {
    /** Bölümün içinde, içindekilerde de görünen alt başlıklar. */
    val headings = mutableListOf<DraftHeading>()
}

/** @property id başlığın bölüm dosyasındaki kimliği */
class DraftHeading(val title: String, val depth: Int, val id: String)

/** @property bytes yazılırken okunur; resmi bol belgede hepsi aynı anda belleğe alınmaz */
class DraftImage(val name: String, val mediaType: String, val cover: Boolean = false, val bytes: () -> ByteArray)

/** Dosyanın içeriği beklenen biçimde değil. */
class ConvertException(message: String) : Exception(message)

internal fun escapeXml(text: CharSequence): String = buildString(text.length + 16) {
    var i = 0
    while (i < text.length) {
        val c = text[i]
        when {
            c == '&' -> append("&amp;")
            c == '<' -> append("&lt;")
            c == '>' -> append("&gt;")
            c == '"' -> append("&quot;")
            c == '\t' || c == '\n' || c == '\r' -> append(c)
            c.isHighSurrogate() && i + 1 < text.length && text[i + 1].isLowSurrogate() -> {
                append(c).append(text[i + 1])
                i++
            }
            // XML 1.0'da yasak karakterler sayfanın hiç açılmamasına yol açar.
            c < ' ' || c.isSurrogate() || c == '\uFFFE' || c == '\uFFFF' -> Unit
            else -> append(c)
        }
        i++
    }
}

/** En küçük geçerli EPUB 3: Readium'un okuduğu dosyalar dışında bir şey içermez. */
internal object EpubWriter {
    const val IDENTIFIER = "ecreader"

    /** İçindekiler sayfasının kitaptaki adresi. */
    const val CONTENTS = "OEBPS/nav.xhtml"

    /** @param body bölümün gövdesi; büyük kitapta sırası gelince üretilebilir. */
    fun write(book: DraftBook, out: OutputStream, body: (Int) -> CharSequence = { book.chapters[it].body }) {
        ZipOutputStream(out).use { zip ->
            val mimetype = "application/epub+zip".toByteArray()
            zip.putNextEntry(
                ZipEntry("mimetype").apply {
                    method = ZipEntry.STORED
                    size = mimetype.size.toLong()
                    compressedSize = size
                    crc = CRC32().apply { update(mimetype) }.value
                },
            )
            zip.write(mimetype)
            zip.closeEntry()
            zip.text("META-INF/container.xml", CONTAINER)
            zip.text("OEBPS/content.opf", opf(book))
            zip.text(CONTENTS, nav(book))
            zip.text("OEBPS/style.css", CSS + book.css)
            val lang = book.language?.let { " lang=\"${escapeXml(it)}\" xml:lang=\"${escapeXml(it)}\"" }.orEmpty()
            book.chapters.forEachIndexed { i, chapter ->
                zip.text(
                    "OEBPS/${name(book, i)}",
                    "$XML<html xmlns=\"http://www.w3.org/1999/xhtml\"$lang><head><meta charset=\"utf-8\"/>" +
                        "<title>${escapeXml(chapter.title ?: book.title)}</title>" +
                        "<link rel=\"stylesheet\" type=\"text/css\" href=\"style.css\"/></head>" +
                        "<body>${body(i)}</body></html>",
                )
            }
            for (image in book.images) {
                zip.putNextEntry(ZipEntry("OEBPS/${image.name}"))
                zip.write(image.bytes())
                zip.closeEntry()
            }
        }
    }

    private fun name(book: DraftBook, index: Int) = fileName(book.chapters[index].file ?: index)

    fun fileName(index: Int) = "c%05d.xhtml".format(java.util.Locale.ROOT, index + 1)

    /** Bölümün kitaptaki adresi. */
    fun chapterAddress(index: Int) = "OEBPS/${fileName(index)}"

    /** [chapterAddress]'in tersi; adres bölümün değilse null. */
    fun chapterNumber(address: String): Int? = CHAPTER_ADDRESS.matchEntire(address)?.groupValues?.get(1)?.toIntOrNull()?.minus(1)

    private fun ZipOutputStream.text(name: String, content: String) {
        putNextEntry(ZipEntry(name))
        write(content.toByteArray())
        closeEntry()
    }

    private fun opf(book: DraftBook) = buildString {
        append(XML)
        append("<package xmlns=\"http://www.idpf.org/2007/opf\" version=\"3.0\" unique-identifier=\"id\">")
        append("<metadata xmlns:dc=\"http://purl.org/dc/elements/1.1/\"><dc:identifier id=\"id\">$IDENTIFIER</dc:identifier>")
        append("<dc:title>${escapeXml(book.title.ifBlank { string(R.string.untitled_book) })}</dc:title>")
        book.author?.let { append("<dc:creator>${escapeXml(it)}</dc:creator>") }
        append("<dc:language>${escapeXml(book.language ?: "und")}</dc:language></metadata><manifest>")
        append("<item id=\"nav\" href=\"nav.xhtml\" media-type=\"application/xhtml+xml\" properties=\"nav\"/>")
        append("<item id=\"css\" href=\"style.css\" media-type=\"text/css\"/>")
        book.chapters.indices.forEach {
            append("<item id=\"c$it\" href=\"${name(book, it)}\" media-type=\"application/xhtml+xml\"/>")
        }
        book.images.forEachIndexed { i, image ->
            append("<item id=\"i$i\" href=\"${image.name}\" media-type=\"${image.mediaType}\"${if (image.cover) " properties=\"cover-image\"" else ""}/>")
        }
        append("</manifest><spine>")
        if (book.contentsPage) append("<itemref idref=\"nav\"/>")
        book.chapters.indices.forEach { append("<itemref idref=\"c$it\"/>") }
        append("</spine></package>")
    }

    private fun nav(book: DraftBook) = buildString {
        append(XML)
        append("<html xmlns=\"http://www.w3.org/1999/xhtml\" xmlns:epub=\"http://www.idpf.org/2007/ops\">")
        append("<head><meta charset=\"utf-8\"/><title>${escapeXml(string(R.string.contents))}</title>")
        append("<link rel=\"stylesheet\" type=\"text/css\" href=\"style.css\"/></head>")
        append("<body><nav epub:type=\"toc\"><h2>${escapeXml(string(R.string.contents))}</h2>")
        var open = 0 // açık <ol> sayısı; her birinin son <li>'si de açıktır
        fun entry(title: String, depth: Int, href: String) {
            // Düzey atlanamaz: üst başlığı olmayan alt bölüm bir düzey yukarı alınır.
            val level = (depth + 1).coerceIn(1, open + 1)
            if (level > open) {
                append("<ol>")
                open++
            } else {
                append("</li>")
                while (open > level) {
                    append("</ol></li>")
                    open--
                }
            }
            append("<li><a href=\"$href\">${escapeXml(title)}</a>")
        }
        book.chapters.forEachIndexed { i, chapter ->
            chapter.title?.takeIf { it.isNotBlank() }?.let { entry(it, chapter.depth, name(book, i)) }
            chapter.headings.forEach { entry(it.title, it.depth, "${name(book, i)}#${it.id}") }
        }
        repeat(open) { append("</li></ol>") }
        append("</nav></body></html>")
    }

    private val CHAPTER_ADDRESS = Regex("OEBPS/c(\\d{5,})\\.xhtml")
    private const val XML = "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
    private const val CONTAINER = XML +
        "<container version=\"1.0\" xmlns=\"urn:oasis:names:tc:opendocument:xmlns:container\"><rootfiles>" +
        "<rootfile full-path=\"OEBPS/content.opf\" media-type=\"application/oebps-package+xml\"/></rootfiles></container>"
    private const val CSS = "p{margin:0 0 .7em}h1,h2,h3{text-align:center;margin:1.6em 0 1em}" +
        "h4{margin:1.2em 0 .6em}blockquote{margin:1em 0 1em 1.5em}img{max-width:100%}" +
        ".img{text-align:center;margin:1em 0}.v{margin:0}.st{margin:0 0 1em 1.5em}.by{text-align:right;font-style:italic}" +
        "nav ol{list-style:none;margin:0;padding:0}nav ol ol{padding-left:1.2em}nav li{margin:.6em 0}"
}
