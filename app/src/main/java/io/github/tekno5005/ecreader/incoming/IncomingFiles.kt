/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.incoming

import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.IntentCompat
import io.github.tekno5005.ecreader.data.BookFormat
import io.github.tekno5005.ecreader.data.LibraryRepository
import io.github.tekno5005.ecreader.data.fileName
import io.github.tekno5005.ecreader.data.openForReading
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.IOException

/** [message] kullanıcıya gösterilir. */
class IncomingFileException(message: String) : Exception(message)

/**
 * Başka uygulamadan "Birlikte aç" veya "Paylaş" ile gelen kitaplar. Gönderenin verdiği okuma izni geçicidir; bu yüzden
 * dosyanın kopyası kütüphaneye konur.
 */
class IncomingFiles(private val context: Context, private val library: LibraryRepository) {
    private val resolver = context.contentResolver

    /**
     * Dosyayı kütüphaneye alır.
     *
     * @return kitabın numarası
     * @throws IncomingFileException okunamadı, kitap değil veya kaydedilemedi
     */
    suspend fun receive(file: Uri): Long = withContext(Dispatchers.IO) {
        // file: adresi izin denetiminden geçmez; uygulamanın kendi özel dosyasını da gösterebilir.
        if (file.scheme != ContentResolver.SCHEME_CONTENT) throw IncomingFileException("Bu dosya adresi desteklenmiyor.")
        try {
            val copy = File.createTempFile("incoming", null, context.cacheDir)
            try {
                copyTo(copy, file)
                val name = resolver.fileName(file)
                val format = BookFormat.detectContent(copy, name, resolver.getType(file)) ?: throw IncomingFileException(
                    "Bu dosya desteklenen bir kitap değil ya da bozuk. ECReader PDF, EPUB, TXT, FB2, CBZ, DOCX, XLSX ve PPTX " +
                        "açar; parola korumalı belgeler ile eski .doc, .xls ve .ppt dosyaları açılmaz.",
                )
                library.addOpenedFile(copy, name, format)
            } finally {
                copy.delete()
            }
        } catch (e: SecurityException) {
            throw IncomingFileException("Dosyayı okuma izni yok. Gönderen uygulamadan yeniden açın.")
        } catch (e: IOException) {
            throw IncomingFileException("Dosya alınamadı: ${e.message}")
        }
    }

    private suspend fun copyTo(target: File, source: Uri) {
        resolver.openForReading(source).use { descriptor ->
            val input = FileInputStream(descriptor.fileDescriptor)
            target.outputStream().use { output ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val count = input.read(buffer)
                    if (count < 0) break
                    output.write(buffer, 0, count)
                }
            }
            // Gönderen uygulama yarıda hata verdiyse (ör. bulut dosyası) kopya eksiktir.
            descriptor.checkError()
        }
    }

    companion object {
        /** Intent'in taşıdığı dosya; uygulama son uygulamalardan açıldıysa eski istek sayılmaz. */
        fun fileOf(intent: Intent): Uri? = when {
            intent.flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0 -> null
            intent.action == Intent.ACTION_VIEW -> intent.data
            intent.action == Intent.ACTION_SEND ->
                IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
            else -> null
        }
    }
}
