/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: Apache-2.0
 */
package io.github.tekno5005.ecreader.plugin.api

import java.io.File
import java.io.FileNotFoundException
import java.io.IOException

internal object ImageFiles {
    /**
     * [dir] içindeki [name] dosyası. Ad klasörden dışarı çıkamaz: yol ayracı ve ".." kabul edilmez, klasörün dışını
     * gösteren bağlantı izlenmez.
     *
     * @throws FileNotFoundException geçersiz ad veya olmayan dosya
     */
    fun resolve(dir: File, name: String): File {
        try {
            val root = dir.canonicalFile
            val file = File(root, name).canonicalFile
            if (file.parentFile == root && file.name == name && file.isFile) return file
        } catch (e: IOException) {
            // Adda dosya sisteminin kabul etmediği karakter var.
        }
        throw FileNotFoundException("Dosya yok")
    }
}
