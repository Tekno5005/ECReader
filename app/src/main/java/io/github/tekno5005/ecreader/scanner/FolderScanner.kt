/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.scanner

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract.Document
import io.github.tekno5005.ecreader.data.BookFormat
import io.github.tekno5005.ecreader.data.TreeListing
import io.github.tekno5005.ecreader.data.listTree
import io.github.tekno5005.ecreader.data.treeRoot
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.io.IOException

/** Kullanıcının klasöründeki kitap dosyalarını alt klasörleriyle birlikte bulur. */
class FolderScanner(private val resolver: ContentResolver) {

    class FoundFile(
        val documentUri: String,
        val name: String,
        val format: BookFormat,
        val size: Long,
        val lastModified: Long,
    )

    /** @property complete false: klasörün bir bölümü okunamadı; listede olmayan dosya silinmiş sayılmaz */
    class Result(val files: List<FoundFile>, val complete: Boolean)

    /**
     * @throws SecurityException izin kaldırılmış
     * @throws IOException klasöre ulaşılamadı (kart takılı değil, klasör silinmiş)
     */
    suspend fun scan(treeUri: Uri): Result {
        val files = mutableListOf<FoundFile>()
        val folders = ArrayDeque<String>()
        var complete = true

        fun take(listing: TreeListing) {
            if (!listing.complete) complete = false
            for (entry in listing.entries) {
                if (entry.isFolder) {
                    // Gizli klasörleri (.thumbnails, .trash vb.) atla.
                    if (!entry.name.startsWith(".")) folders += entry.id
                    continue
                }
                val format = BookFormat.detect(entry.name, entry.mimeType) ?: continue
                files += FoundFile(entry.uri.toString(), entry.name, format, entry.size, entry.lastModified)
            }
        }

        take(resolver.listTree(treeUri))
        while (folders.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            try {
                take(resolver.listTree(treeUri, folders.removeFirst()))
            } catch (e: IOException) {
                complete = false
            }
        }
        return Result(files, complete)
    }

    fun displayName(treeUri: Uri): String? =
        resolver.query(treeRoot(treeUri), arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
}
