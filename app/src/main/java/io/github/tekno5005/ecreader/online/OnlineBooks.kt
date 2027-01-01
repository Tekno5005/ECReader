/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.online

import android.content.Context
import android.graphics.Bitmap
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.reader.pdf.CbzDocument
import io.github.tekno5005.ecreader.scanner.BookMetadataExtractor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** Aramada bulunan kitap. */
data class OnlineBook(
    val title: String,
    val author: String?,
    /** Yayınevi ve tarih. */
    val published: String?,
    val coverId: Long?,
)

/** Mesajı kullanıcıya gösterilir. */
class OnlineException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** Kapak boyu; [code] adrese yazılır. */
enum class CoverSize(val code: String) { LIST("M"), LIBRARY("L") }

/**
 * Open Library'de (openlibrary.org) kitap ve kapak arar. Uygulamanın yerel ağın dışına çıktığı yerlerden biridir (hepsi
 * docs/gelistirme.md, bölüm 1'de); burası yalnızca kullanıcı "Ara"ya basınca çalışır. Aranan başlık, yazar ya da ISBN dışında bir bilgi gönderilmez.
 */
class OnlineBooks(context: Context) {
    private val dir = File(context.cacheDir, "online_covers")
    private val slots = Semaphore(4)

    /**
     * @param title başlık ya da ISBN; ISBN ise [author] aranmaz
     * @throws OnlineException
     */
    suspend fun search(title: String, author: String): List<OnlineBook> = withContext(Dispatchers.IO) {
        deleteOldCovers()
        try {
            parse(JSONObject(get(searchAddress(title.trim(), author.trim())).decodeToString()))
        } catch (e: JSONException) {
            throw OnlineException(string(R.string.open_library_unreadable), e)
        }
    }

    /**
     * Kapağı indirir; bir kez inen kapak önbellekten gelir.
     *
     * @throws OnlineException
     */
    suspend fun cover(id: Long, size: CoverSize): File = withContext(Dispatchers.IO) {
        val file = File(dir, "$id-${size.code}.jpg")
        if (file.exists()) return@withContext file
        val bytes = slots.withPermit { get("https://covers.openlibrary.org/b/id/$id-${size.code}.jpg?default=false") }
        val image = CbzDocument.decode(bytes, BookMetadataExtractor.COVER_WIDTH) ?: throw OnlineException(string(R.string.cover_not_opened))
        try {
            save(image, file)
        } catch (e: IOException) {
            throw OnlineException(string(R.string.cover_not_saved_to_phone), e)
        }
        file
    }

    private fun save(image: Bitmap, file: File) {
        dir.mkdirs()
        val part = File.createTempFile("cover", null, dir)
        part.outputStream().use { image.compress(Bitmap.CompressFormat.JPEG, 85, it) }
        if (!part.renameTo(file)) throw IOException(string(R.string.cover_not_saved))
    }

    private fun deleteOldCovers() {
        val limit = System.currentTimeMillis() - KEEP_COVERS_MS
        dir.listFiles().orEmpty().filter { it.lastModified() < limit }.forEach { it.delete() }
    }

    private fun searchAddress(title: String, author: String): String {
        val isbn = title.filterNot { it == '-' || it == ' ' }
        val wanted = if (ISBN.matches(isbn)) {
            listOf("isbn" to isbn)
        } else {
            listOf("title" to title, "author" to author).filter { it.second.isNotEmpty() }
        }
        // lang sonuçları elemez; eserin Türkçe baskısı varsa onu öne alır.
        val options = listOf("lang" to "tr", "limit" to "20", "fields" to FIELDS)
        return "https://openlibrary.org/search.json?" +
            (wanted + options).joinToString("&") { (name, value) -> "$name=${URLEncoder.encode(value, "UTF-8")}" }
    }

    /** Her sonuç bir eserdir; aramaya en çok uyan baskısı içinde gelir. */
    private fun parse(answer: JSONObject): List<OnlineBook> = answer.getJSONArray("docs").objects().mapNotNull { work ->
        val edition = work.optJSONObject("editions")?.optJSONArray("docs")?.objects()?.firstOrNull() ?: JSONObject()
        OnlineBook(
            title = edition.text("title") ?: work.text("title") ?: return@mapNotNull null,
            author = work.texts("author_name").take(3).joinToString(", ").ifEmpty { null },
            published = listOfNotNull(edition.texts("publisher").firstOrNull(), edition.texts("publish_date").firstOrNull())
                .joinToString(", ").ifEmpty { null },
            // Baskının kapağı yoksa eserinki gösterilir; başka dildeki baskının kapağı olabilir.
            coverId = edition.coverId() ?: work.coverId(),
        )
    }

    private fun JSONArray.objects(): List<JSONObject> = (0 until length()).mapNotNull { optJSONObject(it) }

    private fun JSONObject.text(name: String): String? = clean(opt(name))

    private fun JSONObject.texts(name: String): List<String> =
        optJSONArray(name)?.let { list -> (0 until list.length()).mapNotNull { clean(list.opt(it)) } }.orEmpty()

    private fun clean(value: Any?): String? = (value as? String)?.trim()?.take(MAX_TEXT)?.ifEmpty { null }

    private fun JSONObject.coverId(): Long? = optLong("cover_i").takeIf { it > 0 }

    private fun get(address: String): ByteArray {
        // Yönlendirme izlenir (kapaklar archive.org'da da durur); HttpURLConnection https'ten http'ye geçmez.
        val c = URL(address).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            // Varsayılan değer telefonun modelini de yazar.
            c.setRequestProperty("User-Agent", "ECReader")
            val code = c.responseCode
            if (code == 200) return c.read()
            c.disconnect()
            throw OnlineException(
                if (code == 403 || code == 429) {
                    string(R.string.open_library_busy)
                } else {
                    string(R.string.open_library_failed, code)
                },
            )
        } catch (e: IOException) {
            c.disconnect()
            throw OnlineException(string(R.string.open_library_unreachable), e)
        }
    }

    private fun HttpURLConnection.read(): ByteArray {
        val out = ByteArrayOutputStream()
        inputStream.use { input ->
            val buffer = ByteArray(16 * 1024)
            while (true) {
                val n = input.read(buffer)
                if (n < 0) break
                out.write(buffer, 0, n)
                if (out.size() > MAX_BYTES) throw IOException(string(R.string.answer_too_large))
            }
        }
        return out.toByteArray()
    }

    private companion object {
        /** 13 haneli ya da sonu X olabilen 10 haneli. */
        val ISBN = Regex("\\d{13}|\\d{9}[\\dXx]")
        const val FIELDS = "title,author_name,cover_i,editions,editions.title,editions.cover_i,editions.publisher,editions.publish_date"
        const val MAX_TEXT = 300
        const val MAX_BYTES = 8 * 1024 * 1024
        const val KEEP_COVERS_MS = 24 * 60 * 60 * 1000L
    }
}
