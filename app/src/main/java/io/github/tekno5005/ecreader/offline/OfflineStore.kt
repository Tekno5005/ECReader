/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.offline

import android.util.Log
import io.github.tekno5005.ecreader.plugin.api.ChapterContent
import io.github.tekno5005.ecreader.plugin.api.PluginJson
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/** Kitap başına bir klasör: book.json ve bölüm başına sıkıştırılmış bir dosya. */
internal class OfflineStore(private val root: File) {

    fun books(): List<OfflineBook> = root.listFiles().orEmpty().mapNotNull { dir ->
        readOrNull { OfflineBook.fromJson(JSONObject(File(dir, BOOK).readText())) }
    }

    /** Bölüm numarası -> dosya boyu. */
    fun sizes(id: String): Map<Int, Long> = File(root, id).listFiles().orEmpty().mapNotNull { f ->
        f.name.removeSuffix(CHAPTER).takeIf { f.name.endsWith(CHAPTER) }?.toIntOrNull()?.let { it to f.length() }
    }.toMap()

    /** Yer kalmadıysa kayıt bellekte sürer; kullanıcıya bölüm kaydedilirken bildirilir. */
    fun save(book: OfflineBook) {
        try {
            write(File(root, book.id), BOOK) { it.writeText(book.toJson().toString()) }
        } catch (e: IOException) {
            Log.w("ECReader", "İndirme kaydı yazılamadı", e)
        }
    }

    fun saveChapter(id: String, chapter: Int, content: ChapterContent): Long {
        val dir = File(root, id)
        val name = "$chapter$CHAPTER"
        write(dir, name) { file ->
            GZIPOutputStream(file.outputStream()).bufferedWriter().use { it.write(PluginJson.chapter(content).toString()) }
        }
        return File(dir, name).length()
    }

    /** İndirilmemişse veya okunamıyorsa null. */
    fun chapter(id: String, chapter: Int): ChapterContent? {
        val file = file(id, chapter)
        return if (file.isFile) readOrNull { read(file.inputStream()) } else null
    }

    /** Bölüm dosyasının içeriği, diğer cihaza verilmek üzere; indirilmemişse veya okunamıyorsa null. */
    fun packed(id: String, chapter: Int): ByteArray? {
        val file = file(id, chapter)
        return if (file.isFile) readOrNull { file.readBytes() } else null
    }

    /** Diğer cihazın [packed] ile verdiği bölüm; bozuksa null. */
    fun unpack(bytes: ByteArray): ChapterContent? = readOrNull { read(bytes.inputStream()) }

    private fun file(id: String, chapter: Int) = File(File(root, id), "$chapter$CHAPTER")

    private fun read(packed: InputStream): ChapterContent =
        PluginJson.chapter(JSONObject(GZIPInputStream(packed).bufferedReader().use { it.readText() }))

    fun delete(id: String) {
        File(root, id).deleteRecursively()
    }

    /** Dosya yoksa veya bozuksa null. */
    private inline fun <T> readOrNull(read: () -> T): T? = try {
        read()
    } catch (e: IOException) {
        null
    } catch (e: JSONException) {
        null
    }

    private fun write(dir: File, name: String, block: (File) -> Unit) {
        dir.mkdirs()
        val part = File(dir, "$name.part")
        try {
            block(part)
            Files.move(part.toPath(), File(dir, name).toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } finally {
            part.delete()
        }
    }

    private companion object {
        const val BOOK = "book.json"
        const val CHAPTER = ".json.gz"
    }
}
