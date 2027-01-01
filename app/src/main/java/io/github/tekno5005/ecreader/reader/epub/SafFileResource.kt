/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader.epub

import android.content.ContentResolver
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.system.ErrnoException
import android.system.Os
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.data.openForReading
import io.github.tekno5005.ecreader.language.string
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.readium.r2.shared.util.AbsoluteUrl
import org.readium.r2.shared.util.Try
import org.readium.r2.shared.util.content.ContentResolverError
import org.readium.r2.shared.util.data.ReadError
import org.readium.r2.shared.util.resource.Resource
import java.io.IOException

/**
 * SAF dosyasına rastgele erişim. Readium'un ContentResource'u akış kullanır ve geriye her
 * atlamada dosyayı sağlayıcıdan yeniden açar; burada tek dosya tanıtıcısı açık kalır.
 */
class SafFileResource private constructor(
    private val pfd: ParcelFileDescriptor,
    private val size: Long,
    override val sourceUrl: AbsoluteUrl?,
) : Resource {

    override suspend fun properties(): Try<Resource.Properties, ReadError> = Try.success(Resource.Properties())

    override suspend fun length(): Try<Long, ReadError> = Try.success(size)

    override suspend fun read(range: LongRange?): Try<ByteArray, ReadError> = withContext(Dispatchers.IO) {
        val from = (range?.first ?: 0L).coerceAtLeast(0L)
        val until = if (range == null) size else minOf(range.last + 1, size)
        if (until <= from) return@withContext Try.success(ByteArray(0))
        try {
            Try.success(readBytes(from, Math.toIntExact(until - from)))
        } catch (e: ErrnoException) {
            Try.failure(ReadError.Access(ContentResolverError.IO(IOException(e))))
        } catch (e: IOException) {
            Try.failure(ReadError.Access(ContentResolverError.IO(e)))
        } catch (e: OutOfMemoryError) {
            Try.failure(ReadError.OutOfMemory(e))
        }
    }

    // pread kullanılır: FileChannel, okuyan iş parçacığı kesilirse kalıcı olarak kapanır.
    @Synchronized
    private fun readBytes(from: Long, count: Int): ByteArray {
        val out = ByteArray(count)
        var done = 0
        while (done < count) {
            val n = Os.pread(pfd.fileDescriptor, out, done, count - done, from + done)
            if (n <= 0) throw IOException(string(R.string.file_shorter))
            done += n
        }
        return out
    }

    @Synchronized
    override fun close() {
        try {
            pfd.close()
        } catch (e: IOException) {
            // Yalnızca okuma; kapatma hatası önemsiz.
        }
    }

    companion object {
        /**
         * Sağlayıcı gerçek bir dosya vermiyorsa (ör. bulut akışı) null.
         *
         * @throws SecurityException izin kaldırılmış
         * @throws IOException dosyaya ulaşılamıyor
         */
        fun open(resolver: ContentResolver, uri: Uri, url: AbsoluteUrl?): SafFileResource? {
            val pfd = resolver.openForReading(uri)
            val size = pfd.statSize
            if (size <= 0) {
                pfd.close()
                return null
            }
            return SafFileResource(pfd, size, url)
        }
    }
}
