/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.data

enum class BookFormat {
    PDF,
    EPUB;

    companion object {
        /** Önce uzantıya, sonra MIME türüne bakar; bazı sağlayıcılar MIME'ı yanlış bildirir. */
        fun detect(fileName: String, mimeType: String?): BookFormat? {
            val ext = fileName.substringAfterLast('.', "").lowercase()
            return when {
                ext == "pdf" -> PDF
                ext == "epub" -> EPUB
                mimeType == "application/pdf" -> PDF
                mimeType == "application/epub+zip" -> EPUB
                else -> null
            }
        }
    }
}
