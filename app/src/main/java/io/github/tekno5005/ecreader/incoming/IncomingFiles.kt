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
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.data.BookFormat
import io.github.tekno5005.ecreader.data.LibraryRepository
import io.github.tekno5005.ecreader.data.fileName
import io.github.tekno5005.ecreader.data.openForReading
import io.github.tekno5005.ecreader.language.string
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
     * [intent]'in taşıdığı dosyayı kütüphaneye alır.
     *
     * @return kitabın numarası
     * @throws IncomingFileException okunamadı, kitap değil veya kaydedilemedi
     */
    suspend fun receive(intent: Intent): Long = withContext(Dispatchers.IO) {
        val file = fileOf(intent) ?: throw IncomingFileException(string(R.string.file_unreadable))
        // file: adresi izin denetiminden geçmez; uygulamanın kendi özel dosyasını da gösterebilir.
        if (file.scheme != ContentResolver.SCHEME_CONTENT) throw IncomingFileException(string(R.string.incoming_address_unsupported))
        try {
            val copy = File.createTempFile("incoming", null, context.cacheDir)
            try {
                copyTo(copy, file)
                val name = resolver.fileName(file)
                val format = BookFormat.detectContent(copy, name, resolver.getType(file)) ?: throw IncomingFileException(
                    string(R.string.incoming_unsupported),
                )
                library.addOpenedFile(copy, name, format)
            } finally {
                copy.delete()
            }
        } catch (e: SecurityException) {
            throw IncomingFileException(string(R.string.incoming_no_permission))
        } catch (e: IOException) {
            throw IncomingFileException(string(R.string.incoming_failed, e.message))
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

    private fun fileOf(intent: Intent): Uri? = when (intent.action) {
        Intent.ACTION_VIEW -> intent.data
        Intent.ACTION_SEND -> IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        else -> null
    }
}
