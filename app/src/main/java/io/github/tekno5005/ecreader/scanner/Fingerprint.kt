/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.scanner

import android.content.ContentResolver
import android.net.Uri
import java.security.MessageDigest

object Fingerprint {
    private const val SAMPLE_BYTES = 64 * 1024

    /** "boyut-sha256(ilk 64 KB)[0..12]"; okunamazsa null. */
    fun of(resolver: ContentResolver, uri: Uri, size: Long): String? = try {
        resolver.openInputStream(uri)?.use { input ->
            val md = MessageDigest.getInstance("SHA-256")
            val buf = ByteArray(8192)
            var remaining = SAMPLE_BYTES
            while (remaining > 0) {
                val n = input.read(buf, 0, minOf(buf.size, remaining))
                if (n < 0) break
                md.update(buf, 0, n)
                remaining -= n
            }
            size.toString() + "-" + md.digest().take(12).joinToString("") { "%02x".format(it) }
        }
    } catch (e: Exception) {
        null
    }
}
