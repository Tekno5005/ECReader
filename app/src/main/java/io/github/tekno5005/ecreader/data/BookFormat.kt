/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.data

import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import java.io.File
import java.util.zip.ZipException
import java.util.zip.ZipFile

enum class BookFormat {
    PDF,
    EPUB,
    TXT,
    FB2,
    CBZ,
    DOCX,
    XLSX,
    PPTX;

    val extension: String get() = name.lowercase()

    /** Ayarlardaki adı. */
    val label: String
        get() = when (this) {
            PDF, EPUB, FB2 -> name
            TXT -> string(R.string.format_txt)
            CBZ -> string(R.string.format_cbz)
            DOCX -> "Word"
            XLSX -> "Excel"
            PPTX -> "PowerPoint"
        }

    /** Paylaşırken bildirilen tür. */
    val mimeType: String
        get() = when (this) {
            PDF -> "application/pdf"
            EPUB -> "application/epub+zip"
            TXT -> "text/plain"
            FB2 -> "application/x-fictionbook+xml"
            CBZ -> "application/vnd.comicbook+zip"
            DOCX -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            XLSX -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            PPTX -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        }

    companion object {
        /** Önce uzantıya, sonra MIME türüne bakar; bazı sağlayıcılar MIME'ı yanlış bildirir. */
        fun detect(fileName: String, mimeType: String?): BookFormat? {
            val name = fileName.lowercase()
            return when {
                // Word, Excel ve PowerPoint'in açık belgenin yanına koyduğu kilit dosyası.
                name.startsWith("~$") -> null
                name.endsWith(".pdf") -> PDF
                name.endsWith(".epub") -> EPUB
                name.endsWith(".txt") -> TXT
                name.endsWith(".fb2") || name.endsWith(".fb2.zip") -> FB2
                name.endsWith(".cbz") -> CBZ
                name.endsWith(".docx") -> DOCX
                name.endsWith(".xlsx") -> XLSX
                name.endsWith(".pptx") -> PPTX
                mimeType == "application/pdf" -> PDF
                mimeType == "application/epub+zip" -> EPUB
                else -> null
            }
        }

        private const val HEAD_BYTES = 4096
        private const val PDF_HEADER_BYTES = 1024

        /**
         * Başka uygulamadan gelen dosyanın biçimi. Adı ve türü eksik ya da yanlış olabildiğinden içeriğe bakılır; içeriği
         * ayırt edilemeyen TXT ile CBZ'de ada ve türe.
         *
         * @return null: kitap değil ya da bozuk
         */
        fun detectContent(file: File, fileName: String, mimeType: String?): BookFormat? {
            val bytes = ByteArray(HEAD_BYTES)
            val count = file.inputStream().use { it.read(bytes) }
            if (count <= 0) return null
            val head = String(bytes, 0, count, Charsets.ISO_8859_1)
            val named = detect(fileName, mimeType)
            return when {
                "%PDF-" in head.take(PDF_HEADER_BYTES) -> PDF
                head.startsWith("PK\u0003\u0004") -> detectZip(file, named, mimeType)
                "<FictionBook" in head || named == FB2 -> FB2
                named == TXT || mimeType == TXT.mimeType -> TXT
                else -> null
            }
        }

        private fun detectZip(file: File, named: BookFormat?, mimeType: String?): BookFormat? = try {
            // Adlar UTF-8 olmayabilir; burada yalnızca uzantılara bakılır.
            ZipFile(file, Charsets.ISO_8859_1).use { zip ->
                when {
                    zip.getEntry("META-INF/container.xml") != null -> EPUB
                    zip.getEntry("[Content_Types].xml") != null -> detectOffice(zip)
                    zip.entries().asSequence().any { it.name.endsWith(".fb2", ignoreCase = true) } -> FB2
                    named == CBZ || mimeType == CBZ.mimeType || mimeType == "application/x-cbz" -> CBZ
                    else -> null
                }
            }
        } catch (e: ZipException) {
            null
        }

        private fun detectOffice(zip: ZipFile): BookFormat? {
            fun has(folder: String) = zip.entries().asSequence().any { it.name.startsWith("$folder/") }
            return when {
                has("word") -> DOCX
                has("xl") -> XLSX
                has("ppt") -> PPTX
                else -> null
            }
        }
    }
}
