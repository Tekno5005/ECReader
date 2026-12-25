package test.gonderen

import android.app.Activity
import android.content.ContentProvider
import android.content.ContentValues
import android.content.Intent
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.concurrent.thread

/** am start -n test.gonderen/.SendActivity --es id pdf --es type application/pdf [--ez send true] [--ez nogrant true] */
class SendActivity : Activity() {
    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        go(intent)
    }
    override fun onNewIntent(i: Intent) { super.onNewIntent(i); go(i) }
    private fun go(i: Intent) {
        val uri = Uri.parse("content://test.gonderen.media/item/" + i.getStringExtra("id"))
        val type = i.getStringExtra("type")
        val out = if (i.getBooleanExtra("send", false)) Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri)
        else Intent(Intent.ACTION_VIEW).setDataAndType(uri, type)
        if (!i.getBooleanExtra("nogrant", false)) out.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        out.setPackage("io.github.tekno5005.ecreader")
        startActivity(out)
    }
}

class SendProvider : ContentProvider() {
    private class Item(val name: String?, val type: String?, val bytes: () -> ByteArray)
    private fun asset(n: String) = context!!.assets.open(n).use { it.readBytes() }
    private fun zip(vararg e: Pair<String, ByteArray>) = java.io.ByteArrayOutputStream().also { o ->
        ZipOutputStream(o).use { z -> e.forEach { (n, b) -> z.putNextEntry(ZipEntry(n)); z.write(b); z.closeEntry() } }
    }.toByteArray()
    private val png by lazy {
        val b = android.graphics.Bitmap.createBitmap(300, 450, android.graphics.Bitmap.Config.ARGB_8888).apply { eraseColor(0xff3366cc.toInt()) }
        java.io.ByteArrayOutputStream().also { b.compress(android.graphics.Bitmap.CompressFormat.PNG, 90, it) }.toByteArray()
    }
    private val fb2 = "<?xml version=\"1.0\" encoding=\"utf-8\"?><FictionBook xmlns=\"http://www.gribuser.ru/xml/fictionbook/2.0\"><description><title-info><book-title>Deneme FB2</book-title></title-info></description><body><section><title><p>Bir</p></title><p>FB2 metni burada.</p></section></body></FictionBook>"
    private val items = mapOf(
        "pdf" to Item("Ders notu.pdf", "application/pdf") { asset("alice-ch1-2.pdf") },
        "pdfagain" to Item("Baska ad.pdf", "application/pdf") { asset("alice-ch1-2.pdf") },
        "pdf2" to Item("Ders notu.pdf", "application/pdf") { asset("alice-ch1-2.pdf") + "\n%ikinci\n".toByteArray() },
        "noname" to Item(null, "application/octet-stream") { asset("alice-ch1-2.pdf") + "\n%adsiz dosya\n".toByteArray() },
        "epubaspdf" to Item("yanlis.pdf", "application/pdf") { asset("alice.epub") },
        "broken" to Item("bozuk.pdf", "application/pdf") { "bu bir pdf degil".toByteArray() },
        "empty" to Item("bos.pdf", "application/pdf") { ByteArray(0) },
        "docx" to Item("belge.epub", "application/epub+zip") { zip("word/document.xml" to "x".toByteArray(), "word/media/a.png" to png) },
        "txt" to Item("Notlar şğü.txt", "text/plain") { ("Bölüm 1\n\nTürkçe düz yazı ğüşıöç.\n\n").repeat(20).toByteArray() },
        "cbz" to Item("Cizgi.cbz", "application/x-cbz") { zip("1.png" to png, "2.png" to png) },
        "fb2zip" to Item("roman.fb2.zip", "application/x-fictionbook+xml") { zip("roman.fb2" to fb2.toByteArray()) },
        "evil" to Item("../../databases/" + "çok uzun ad ".repeat(30) + "漢字".repeat(60) + ".pdf", "application/pdf") { asset("alice-ch1-2.pdf") + "\n%kotu ad\n".toByteArray() },
        "pipefail" to Item("yarim.pdf", "application/pdf") { asset("alice-ch1-2.pdf") + "\n%yarim\n".toByteArray() },
        "slow" to Item("yavas.pdf", "application/pdf") { asset("alice-ch1-2.pdf") + "\n%yavas\n".toByteArray() },
    )
    private fun item(id: String) = items[id] ?: Item(id, when (id.substringAfterLast('.')) {
        "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        else -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
    }) { asset(id) }
    override fun onCreate() = true
    override fun getType(uri: Uri) = item(uri.lastPathSegment!!).type
    override fun query(uri: Uri, p: Array<String>?, s: String?, a: Array<String>?, o: String?): Cursor {
        val item = item(uri.lastPathSegment!!)
        if (item.name == null) return MatrixCursor(emptyArray())
        return MatrixCursor(p ?: arrayOf(OpenableColumns.DISPLAY_NAME)).apply { newRow().add(OpenableColumns.DISPLAY_NAME, item.name) }
    }
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        val id = uri.lastPathSegment!!
        val bytes = item(id).bytes()
        if (id == "pipefail" || id == "slow") {
            val (r, w) = ParcelFileDescriptor.createReliablePipe()
            thread {
                val out = java.io.FileOutputStream(w.fileDescriptor)
                if (id == "pipefail") {
                    out.write(bytes, 0, bytes.size / 2); w.closeWithError("baglanti koptu")
                } else {
                    Thread.sleep(8000); out.write(bytes); w.close()
                }
            }
            return r
        }
        val f = File(context!!.cacheDir, id).apply { writeBytes(bytes) }
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY)
    }
    override fun insert(uri: Uri, v: ContentValues?) = null
    override fun delete(uri: Uri, s: String?, a: Array<String>?) = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<String>?) = 0
}
