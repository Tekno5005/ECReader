/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.data

import android.content.Context
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import java.io.File
import java.io.FileNotFoundException

private const val ROOT = "opened"

/** Başka uygulamalardan açılan dosyaların klasörü. */
val OPENED_FILES: Uri = DocumentsContract.buildTreeDocumentUri("io.github.tekno5005.ecreader.opened", ROOT)

val FolderEntity.isOpenedFiles: Boolean get() = treeUri == OPENED_FILES.toString()

/** Klasörün ekrandaki adı; uygulamanın kendi klasörü seçili dilde görünür. */
val FolderEntity.shownName: String get() = if (isOpenedFiles) string(R.string.opened_files) else displayName

/** Android'in 25 MB'lık yedeğine girmez; kitaplar yedeği doldurup okuma konumlarını da dışarıda bırakırdı. */
fun openedFilesDir(context: Context): File = File(context.noBackupFilesDir, "opened").apply { mkdirs() }

/**
 * [openedFilesDir]'i, kullanıcının seçtiği klasörlerle aynı arayüzden sunar; tarama, okuma, paylaşma ve silme iki tür
 * klasörde de aynı koddur. Dosya seçicide görünmez.
 */
class OpenedFilesProvider : DocumentsProvider() {

    private val dir: File get() = openedFilesDir(context!!)

    override fun onCreate(): Boolean = true

    override fun queryRoots(projection: Array<String>?): Cursor = MatrixCursor(projection ?: arrayOf(Root.COLUMN_ROOT_ID))

    override fun queryDocument(documentId: String, projection: Array<String>?): Cursor =
        MatrixCursor(projection ?: COLUMNS).apply {
            if (documentId == ROOT) addRoot() else addFile(find(documentId))
        }

    override fun queryChildDocuments(parentDocumentId: String, projection: Array<String>?, sortOrder: String?): Cursor {
        if (parentDocumentId != ROOT) throw FileNotFoundException(parentDocumentId)
        val files = dir.listFiles() ?: throw FileNotFoundException(dir.path)
        return MatrixCursor(projection ?: COLUMNS).apply { files.forEach { addFile(it) } }
    }

    override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean =
        parentDocumentId == ROOT && documentId != ROOT

    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor {
        if (mode != "r") throw FileNotFoundException("Salt okunur")
        return ParcelFileDescriptor.open(find(documentId), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    override fun deleteDocument(documentId: String) {
        if (!find(documentId).delete()) throw FileNotFoundException(documentId)
    }

    /** Belge kimliği dosyanın adıdır; klasörün dışına çıkan ad bulunmaz. */
    private fun find(documentId: String): File =
        dir.listFiles()?.firstOrNull { it.name == documentId } ?: throw FileNotFoundException(documentId)

    private fun MatrixCursor.addRoot() {
        newRow()
            .add(Document.COLUMN_DOCUMENT_ID, ROOT)
            .add(Document.COLUMN_DISPLAY_NAME, ROOT)
            .add(Document.COLUMN_MIME_TYPE, Document.MIME_TYPE_DIR)
            .add(Document.COLUMN_FLAGS, 0)
    }

    private fun MatrixCursor.addFile(file: File) {
        newRow()
            .add(Document.COLUMN_DOCUMENT_ID, file.name)
            .add(Document.COLUMN_DISPLAY_NAME, file.name)
            .add(Document.COLUMN_MIME_TYPE, BookFormat.detect(file.name, null)?.mimeType ?: "application/octet-stream")
            .add(Document.COLUMN_SIZE, file.length())
            .add(Document.COLUMN_LAST_MODIFIED, file.lastModified())
            .add(Document.COLUMN_FLAGS, Document.FLAG_SUPPORTS_DELETE)
    }

    private companion object {
        val COLUMNS = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE,
            Document.COLUMN_LAST_MODIFIED,
            Document.COLUMN_FLAGS,
        )
    }
}
