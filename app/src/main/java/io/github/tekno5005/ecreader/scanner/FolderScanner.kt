/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.scanner

import android.content.ContentResolver
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import io.github.tekno5005.ecreader.data.BookFormat
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

/**
 * SAF ağacını DocumentsContract sorgularıyla gezer. DocumentFile her dosya için ayrı
 * sorgu attığından büyük klasörlerde çok yavaş; burada her klasör tek sorgu.
 */
class FolderScanner(private val resolver: ContentResolver) {

    data class FoundFile(
        val documentUri: String,
        val name: String,
        val format: BookFormat,
        val size: Long,
        val lastModified: Long,
    )

    /** İzin kaldırılmışsa SecurityException fırlatır. */
    suspend fun scan(treeUri: Uri): List<FoundFile> {
        val result = mutableListOf<FoundFile>()
        val queue = ArrayDeque<String>()
        queue.add(DocumentsContract.getTreeDocumentId(treeUri))

        while (queue.isNotEmpty()) {
            currentCoroutineContext().ensureActive()
            val parentId = queue.removeFirst()
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentId)
            resolver.query(childrenUri, PROJECTION, null, null, null)?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1) ?: continue
                    val mime = c.getString(2)
                    if (mime == Document.MIME_TYPE_DIR) {
                        // Gizli klasörleri (.thumbnails, .trash vb.) atla.
                        if (!name.startsWith(".")) queue.add(id)
                        continue
                    }
                    val format = BookFormat.detect(name, mime) ?: continue
                    result += FoundFile(
                        documentUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id).toString(),
                        name = name,
                        format = format,
                        size = if (c.isNull(3)) 0L else c.getLong(3),
                        lastModified = if (c.isNull(4)) 0L else c.getLong(4),
                    )
                }
            }
        }
        return result
    }

    fun displayName(treeUri: Uri): String? {
        val docUri = DocumentsContract.buildDocumentUriUsingTree(
            treeUri,
            DocumentsContract.getTreeDocumentId(treeUri),
        )
        return resolver.query(docUri, arrayOf(Document.COLUMN_DISPLAY_NAME), null, null, null)
            ?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
    }

    private companion object {
        val PROJECTION = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE,
            Document.COLUMN_LAST_MODIFIED,
        )
    }
}
