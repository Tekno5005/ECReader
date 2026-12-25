/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.themes

import android.content.Context
import android.net.Uri
import android.os.ParcelFileDescriptor
import io.github.tekno5005.ecreader.data.openForReading
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

/** @property theme null: dosya sonradan bozulmuş; yalnızca kaldırılabilir. */
data class InstalledTheme(val id: String, val theme: AppTheme?) {
    val look: ThemeLook? get() = theme?.let { ThemeLook(id, it.name) }
}

/** Kullanıcının kurduğu temalar. Seçilen dosya kopyalanır; özgünü silinse de tema kalır. */
class ThemeStore(private val context: Context) {
    private val dir = File(context.filesDir, "themes")

    private val _all = MutableStateFlow(dir.list().orEmpty().map(::load).sorted())
    val all: StateFlow<List<InstalledTheme>> = _all

    /**
     * Dosyayı denetleyip kurar. Aynı adlı tema varsa yerine geçer: düzeltilen dosya yeniden kurulabilsin.
     *
     * @throws ThemeException dosya kurulamıyor
     */
    suspend fun install(document: Uri): InstalledTheme {
        val installed = withContext(Dispatchers.IO) {
            val text = read(document)
            val theme = parseTheme(text)
            // Ad dosya yolunda kullanılamayacak karakterler taşıyabilir.
            val id = UUID.nameUUIDFromBytes(theme.name.toByteArray()).toString()
            save(id, text)
            InstalledTheme(id, theme)
        }
        _all.value = (_all.value.filter { it.id != installed.id } + installed).sorted()
        return installed
    }

    suspend fun remove(theme: InstalledTheme) {
        _all.value -= theme
        withContext(Dispatchers.IO) { File(dir, theme.id).delete() }
    }

    private fun load(id: String): InstalledTheme = InstalledTheme(
        id,
        try {
            parseTheme(File(dir, id).readText())
        } catch (e: ThemeException) {
            null
        } catch (e: IOException) {
            null
        },
    )

    private fun save(id: String, text: String) {
        val copy = File.createTempFile("theme", null, context.cacheDir)
        try {
            dir.mkdirs()
            copy.writeText(text)
            if (!copy.renameTo(File(dir, id))) throw ThemeException("Tema kaydedilemedi.")
        } catch (e: IOException) {
            throw ThemeException("Tema kaydedilemedi: ${e.message}")
        } finally {
            copy.delete()
        }
    }

    private fun read(document: Uri): String = try {
        ParcelFileDescriptor.AutoCloseInputStream(context.contentResolver.openForReading(document)).use { input ->
            val bytes = ByteArray(MAX_BYTES + 1)
            var size = 0
            while (size < bytes.size) {
                val n = input.read(bytes, size, bytes.size - size)
                if (n < 0) break
                size += n
            }
            if (size > MAX_BYTES) throw ThemeException("Dosya çok büyük; tema dosyası en çok ${MAX_BYTES / 1024} KB olabilir.")
            String(bytes, 0, size)
        }
    } catch (e: IOException) {
        throw ThemeException("Dosya okunamadı: ${e.message}")
    } catch (e: SecurityException) {
        throw ThemeException("Dosyayı okuma izni alınamadı.")
    }

    private fun List<InstalledTheme>.sorted() = sortedBy { it.theme?.name?.lowercase() }

    private companion object {
        const val MAX_BYTES = 64 * 1024
    }
}
