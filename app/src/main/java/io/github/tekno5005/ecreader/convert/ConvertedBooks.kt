/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.convert

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.util.Xml
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.data.BookEntity
import io.github.tekno5005.ecreader.data.BookFormat
import io.github.tekno5005.ecreader.data.openForReading
import io.github.tekno5005.ecreader.language.AppLanguage
import io.github.tekno5005.ecreader.language.string
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * TXT, FB2 ve Office belgelerini cacheDir'de EPUB'a çevirir; okuyucu, notlar, yer imleri ve sesli okuma
 * böylece aynı kodla çalışır. Özgün dosyaya dokunulmaz, önbellek silinirse yeniden çevrilir.
 */
class ConvertedBooks(context: Context) {
    private val resolver = context.contentResolver
    private val dir = File(context.cacheDir, "converted")

    /**
     * Okuyucunun açacağı adres; EPUB'da kitabın kendisi.
     *
     * @throws ConvertException dosya çevrilemiyor
     * @throws IOException okunamıyor
     */
    @Synchronized
    fun epubUri(book: BookEntity): Uri {
        if (book.format == BookFormat.EPUB) return Uri.parse(book.documentUri)
        val prefix = hash(book.documentUri)
        val file = File(dir, "$prefix-${book.sizeBytes}-${book.lastModified}-v$VERSION.epub")
        if (!file.isFile) {
            dir.mkdirs()
            val tmp = File.createTempFile("new", ".tmp", dir)
            try {
                convert(book) { draft -> EpubWriter.write(draft, tmp.outputStream().buffered()) }
                // Aynı kitabın eski hâlleri.
                dir.listFiles { f -> f.name.startsWith("$prefix-") }?.forEach { it.delete() }
                if (!tmp.renameTo(file)) throw IOException(string(R.string.convert_not_written))
            } catch (e: OutOfMemoryError) {
                throw ConvertException(string(R.string.file_too_large))
            } finally {
                tmp.delete()
            }
        }
        return Uri.fromFile(file)
    }

    /** FB2'nin başlık, yazar ve kapağı; metni çevirmeden. */
    internal fun fb2Header(book: BookEntity): Fb2Parser.Header =
        openFb2(book) { Fb2Parser(it, book.title).header() }

    /** @param write çevrilen kitabı yazar; Office belgesinin resimleri bu sırada, dosya açıkken okunur */
    private fun convert(book: BookEntity, write: (DraftBook) -> Unit) = when (book.format) {
        BookFormat.TXT -> write(TxtParser.parse(open(book) { it.readLimited() }, book.title))
        BookFormat.FB2 -> write(openFb2(book) { Fb2Parser(it, book.title).parse() })
        BookFormat.DOCX -> openOffice(book) { write(DocxParser(it, book.title).parse()) }
        BookFormat.XLSX -> openOffice(book) { write(XlsxParser(it, book.title, AppLanguage.device).parse()) }
        BookFormat.PPTX -> openOffice(book) { write(PptxParser(it, book.title).parse()) }
        BookFormat.PDF, BookFormat.EPUB, BookFormat.CBZ -> throw ConvertException(string(R.string.convert_not_this_format))
    }

    /** Zip'in parçalarına sırasız erişmek gerekir; sağlayıcının akışı önce geçici dosyaya kopyalanır. */
    private fun openOffice(book: BookEntity, block: (OfficeFile) -> Unit) {
        val copy = File.createTempFile("office", ".tmp", dir)
        try {
            open(book) { input -> copy.outputStream().use { input.copyTo(it) } }
            OfficeFile.open(copy, ::newParser, block)
        } finally {
            copy.delete()
        }
    }

    /** DOCTYPE işlenmez: Android'in okuyucusu o zaman karakter adı tanımlatmaz, iç içe tanımlar da belleği doldurabilirdi. */
    private fun newParser(): XmlPullParser = Xml.newPullParser().apply {
        setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
        setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
    }

    private fun <T> openFb2(book: BookEntity, block: (XmlPullParser) -> T): T = open(book) { raw ->
        val input = BufferedInputStream(raw)
        input.mark(4)
        val zipped = input.read() == 'P'.code && input.read() == 'K'.code
        input.reset()
        val source: InputStream = if (zipped) {
            // Dosya adı UTF-8 olmayabilir (eski Rusça arşivler); burada yalnızca uzantısına bakılır.
            ZipInputStream(input, Charsets.ISO_8859_1).apply {
                while (true) {
                    val entry = nextEntry ?: throw ConvertException(string(R.string.fb2_missing_in_zip))
                    if (entry.name.endsWith(".fb2", ignoreCase = true)) break
                }
            }
        } else {
            input
        }
        val parser = newParser()
        try {
            parser.setInput(source, null) // kodlama XML bildiriminden
        } catch (e: XmlPullParserException) {
            throw ConvertException(string(R.string.fb2_damaged_or_encoding))
        }
        // FB2'de tanımsız ama sık rastlanan HTML adları.
        ENTITIES.forEach { (name, value) -> parser.defineEntityReplacementText(name, value) }
        block(parser)
    }

    private fun <T> open(book: BookEntity, block: (InputStream) -> T): T =
        ParcelFileDescriptor.AutoCloseInputStream(resolver.openForReading(Uri.parse(book.documentUri))).use(block)

    private fun InputStream.readLimited(): ByteArray {
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(64 * 1024)
        while (true) {
            val n = read(buffer)
            if (n < 0) return out.toByteArray()
            out.write(buffer, 0, n)
            if (out.size() > MAX_TEXT) throw ConvertException(string(R.string.file_too_large))
        }
    }

    private fun hash(text: String) = MessageDigest.getInstance("SHA-256").digest(text.toByteArray())
        .take(8).joinToString("") { "%02x".format(it) }

    private companion object {
        /** Çevirici değişince artırılır; eski önbellek kullanılmaz. */
        const val VERSION = 1
        const val MAX_TEXT = 40 * 1024 * 1024
        val ENTITIES = mapOf(
            "nbsp" to "\u00A0", "mdash" to "—", "ndash" to "–", "hellip" to "…",
            "laquo" to "«", "raquo" to "»", "ldquo" to "“", "rdquo" to "”", "lsquo" to "‘", "rsquo" to "’",
        )
    }
}
