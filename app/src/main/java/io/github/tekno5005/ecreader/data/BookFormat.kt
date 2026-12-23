/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.data

enum class BookFormat {
    PDF,
    EPUB,
    TXT,
    FB2,
    CBZ;

    /** Paylaşırken bildirilen tür. */
    val mimeType: String
        get() = when (this) {
            PDF -> "application/pdf"
            EPUB -> "application/epub+zip"
            TXT -> "text/plain"
            FB2 -> "application/x-fictionbook+xml"
            CBZ -> "application/vnd.comicbook+zip"
        }

    companion object {
        /** Önce uzantıya, sonra MIME türüne bakar; bazı sağlayıcılar MIME'ı yanlış bildirir. */
        fun detect(fileName: String, mimeType: String?): BookFormat? {
            val name = fileName.lowercase()
            return when {
                name.endsWith(".pdf") -> PDF
                name.endsWith(".epub") -> EPUB
                name.endsWith(".txt") -> TXT
                name.endsWith(".fb2") || name.endsWith(".fb2.zip") -> FB2
                name.endsWith(".cbz") -> CBZ
                mimeType == "application/pdf" -> PDF
                mimeType == "application/epub+zip" -> EPUB
                else -> null
            }
        }
    }
}
