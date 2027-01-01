/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.data

import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.OpenableColumns
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import java.io.IOException

/*
 * Kullanıcının seçtiği klasördeki (SAF ağacı) ortak işlemler. Klasörü ve kitapları başka bir uygulama sunar: kart
 * takılı değilse yanıt vermez, istemediği isteği herhangi bir hatayla reddeder. İzin dışındaki sorunların hepsi
 * burada IOException olur; "klasör boş" ile "klasöre ulaşılamadı" karışmaz.
 */

/** Klasörü okuma ve yazma izni. */
const val READ_WRITE = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION

/** Ağacın kök klasörü. */
fun treeRoot(tree: Uri): Uri = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))

class TreeEntry(
    private val tree: Uri,
    val id: String,
    val name: String,
    val mimeType: String?,
    val size: Long,
    val lastModified: Long,
) {
    val uri: Uri get() = DocumentsContract.buildDocumentUriUsingTree(tree, id)
    val isFolder: Boolean get() = mimeType == Document.MIME_TYPE_DIR
}

/** @property complete false: sağlayıcı listenin tamamını veremedi (bulut klasörü yükleniyor veya bağlantı yok) */
class TreeListing(val entries: List<TreeEntry>, val complete: Boolean)

/**
 * Klasörün içindekiler, tek sorguyla (DocumentFile her dosya için ayrı sorgu attığından çok yavaştır).
 *
 * @throws SecurityException izin kaldırılmış
 * @throws IOException klasöre ulaşılamadı
 */
fun ContentResolver.listTree(tree: Uri, folderId: String = DocumentsContract.getTreeDocumentId(tree)): TreeListing = ask {
    query(DocumentsContract.buildChildDocumentsUriUsingTree(tree, folderId), COLUMNS, null, null, null)?.use { c ->
        val entries = ArrayList<TreeEntry>()
        while (c.moveToNext()) {
            val id = c.getString(0) ?: continue
            val name = c.getString(1) ?: continue
            entries += TreeEntry(
                tree = tree,
                id = id,
                name = name,
                mimeType = c.getString(2),
                size = if (c.isNull(3)) 0L else c.getLong(3),
                lastModified = if (c.isNull(4)) 0L else c.getLong(4),
            )
        }
        val extras = c.extras
        TreeListing(
            entries = entries,
            complete = !extras.getBoolean(DocumentsContract.EXTRA_LOADING) && extras.getString(DocumentsContract.EXTRA_ERROR) == null,
        )
    }
}

/**
 * Kök klasörde boş dosya oluşturur.
 *
 * @throws SecurityException izin kaldırılmış
 * @throws IOException oluşturulamadı
 */
fun ContentResolver.createInTree(tree: Uri, mimeType: String, name: String): Uri = ask {
    DocumentsContract.createDocument(this, treeRoot(tree), mimeType, name)
}

/**
 * Kitap dosyasını okumak için açar.
 *
 * @throws SecurityException izin kaldırılmış
 * @throws IOException dosya yok veya kart takılı değil
 */
fun ContentResolver.openForReading(document: Uri): ParcelFileDescriptor = ask { openFileDescriptor(document, "r") }

/**
 * Dosyanın adı; sağlayıcı ad bildirmiyorsa boş.
 *
 * @throws SecurityException izin yok
 * @throws IOException sağlayıcıya ulaşılamıyor
 */
fun ContentResolver.fileName(file: Uri): String = ask {
    query(file, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
        ?.use { c -> if (c.moveToFirst()) c.getString(0).orEmpty() else "" }
}

/**
 * Dosya hâlâ yerinde mi; içeriği okunmaz, bulut dosyası indirilmez.
 *
 * @throws SecurityException izin kaldırılmış
 */
fun ContentResolver.exists(document: Uri): Boolean = try {
    ask { query(document, arrayOf(Document.COLUMN_DOCUMENT_ID), null, null, null)?.use { it.moveToFirst() } }
} catch (e: IOException) {
    false
}

/** Dosya adında kullanılamayan karakterler çıkarılmış ad (uzantısız). */
fun safeFileName(title: String, maxLength: Int): String =
    title.replace(Regex("[\\\\/:*?\"<>|\\p{Cntrl}]"), " ").trim().trim('.').take(maxLength).ifBlank { "Kitap" }

private inline fun <T : Any> ask(request: () -> T?): T {
    val answer = try {
        request()
    } catch (e: SecurityException) {
        throw e
    } catch (e: RuntimeException) {
        throw IOException(e.message, e)
    }
    return answer ?: throw IOException(string(R.string.folder_or_file_unreachable))
}

private val COLUMNS = arrayOf(
    Document.COLUMN_DOCUMENT_ID,
    Document.COLUMN_DISPLAY_NAME,
    Document.COLUMN_MIME_TYPE,
    Document.COLUMN_SIZE,
    Document.COLUMN_LAST_MODIFIED,
)
