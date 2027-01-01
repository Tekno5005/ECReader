/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.data

import android.content.Context
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import java.io.File
import java.io.IOException

/**
 * Kullanıcının kitaba seçtiği kapaklar: filesDir/chosen_covers/<parmak izi>@<zaman>.jpg. Dosyadan üretilen kapaktan
 * (filesDir/covers) ayrı durur: kitap yeniden taransa, taşınsa ya da içeriği yenilense de seçim kalır.
 */
class ChosenCovers(context: Context) {
    private val dir = File(context.filesDir, "chosen_covers")
    private val changes = MutableStateFlow(0)

    /** Parmak izine göre kapaklar; değişince yeniden gelir. */
    val files: Flow<Map<String, File>> = changes.map { all() }.flowOn(Dispatchers.IO)

    fun all(): Map<String, File> =
        // Yarıda kalmış bir değişiklikten iki dosya kaldıysa yenisi geçerlidir.
        dir.listFiles { file -> file.extension == "jpg" }.orEmpty().sortedBy { it.name }.associateBy { it.name.substringBefore('@') }

    /**
     * @param image kopyalanacak resim; null = seçim kalkar
     * @throws IOException kaydedilemedi, önceki kapak durur
     */
    fun set(key: String, image: File?) {
        val old = dir.listFiles { file -> file.name.startsWith("$key@") }.orEmpty()
        if (image != null) {
            dir.mkdirs()
            val part = image.copyTo(File(dir, "$key.part"), overwrite = true)
            // Ad her seferinde değişir: resim önbelleği eski kapağı göstermesin.
            if (!part.renameTo(File(dir, "$key@${System.currentTimeMillis()}.jpg"))) throw IOException(string(R.string.file_not_written))
        }
        old.forEach { it.delete() }
        changes.update { it + 1 }
    }

    /** Kitabın parmak izi değişti. Yeni parmak izinin kendi kapağı varsa o kalır. */
    fun move(from: String, to: String) {
        val covers = all()
        val file = covers[from] ?: return
        if (to in covers) file.delete() else file.renameTo(File(dir, to + file.name.removePrefix(from)))
        changes.update { it + 1 }
    }
}
