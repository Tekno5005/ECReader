/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.sync

import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.offline.ChapterList
import io.github.tekno5005.ecreader.offline.OfflineBooks
import io.github.tekno5005.ecreader.offline.SharedChapters
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException

/**
 * Bir eklentiden iki cihazda da indirilen kitabın eksik bölümlerinin taşınması. Kitap dosyası taşınmaz: her cihaz gelen
 * bölümleri indirdiklerinin yanına koyar ve kendi dosyasını onlarla yeniden yazar.
 *
 * [BookTransfer]'in bağlantısında, onun istekleri arasında çalışır. İstek bir JSON'dur: [CHAPTERS] varsa numaraları
 * verilen bölümler, yoksa kitabın listesi istenir. Yanıttaki her parça uzunluk + içeriktir; uzunluk 0 ise parça artık
 * yoktur. Gelen bölümler öbek öbek kaydedilir, bağlantı koparsa kalanlar sonraki eşitlemede istenir.
 */
class ChapterTransfer(private val offline: OfflineBooks, private val enabled: Flow<Boolean>) {

    suspend fun offer(): JSONArray = JSONArray(offline.sharedChapters().map { it.toJson() })

    /**
     * Diğer cihazın [offered] kitaplarından burada eksik olan bölümleri alır.
     *
     * @param onReceived her öbekten sonra, kaydedilen bölüm sayısıyla
     * @throws IOException bağlantı koptu ya da bölüm kaydedilemedi
     */
    suspend fun receive(
        offered: JSONArray,
        input: DataInputStream,
        output: DataOutputStream,
        onReceived: (Int) -> Unit,
        progress: BookTransfer.Progress,
    ) {
        for (index in 0 until offered.length()) {
            val novel = offered.novel(index) ?: continue
            if (!offline.canJoin(novel)) continue
            // Bir bölüm alınamasa da istenmez: dosya ikinci bir kitap olurdu, bölüm sonraki eşitlemede yeniden istenir.
            offline.refuseCopy(novel)
            if (offline.chapterList(novel)?.state == novel.state) continue
            val list = requestList(index, input, output) ?: continue
            val wanted = offline.join(novel, list).toList()
            val name = offline.find(novel.pkg, novel.url)?.title.orEmpty()
            for ((i, part) in wanted.chunked(PART).withIndex()) {
                if (!enabled.first()) return
                val percent = i * PART * 100 / wanted.size
                progress.show(CopiedBook(name, incoming = true, percent, chapters = true))
                val packed = requestTexts(index, percent, part, input, output, progress)
                val saved = try {
                    offline.addChapters(novel, packed)
                } catch (e: IOException) {
                    throw SyncException(string(R.string.sync_book_not_written, e.message))
                }
                onReceived(saved)
            }
        }
    }

    /** İki cihazda da TXT olarak inmiş kitaplar: buradaki dosyanın anahtarı -> diğer cihazdakinin. */
    suspend fun textTwins(offered: JSONArray): Map<String, String> = (0 until offered.length()).mapNotNull { index ->
        val novel = offered.novel(index) ?: return@mapNotNull null
        val own = offline.textKey(novel) ?: return@mapNotNull null
        novel.key?.let { own to it }
    }.toMap()

    /** Bozuk kayıtta null. */
    private fun JSONArray.novel(index: Int): SharedChapters? = try {
        SharedChapters.fromJson(getJSONObject(index))
    } catch (e: JSONException) {
        null
    }

    private fun requestList(index: Int, input: DataInputStream, output: DataOutputStream): ChapterList? {
        output.writeUTF(JSONObject().put(NOVEL, index).toString())
        output.flush()
        val bytes = input.readPart() ?: return null
        return try {
            ChapterList.fromJson(JSONObject(String(bytes)))
        } catch (e: JSONException) {
            throw SyncException(string(R.string.sync_book_invalid))
        }
    }

    /** @return buradaki numarası -> içeriği */
    private fun requestTexts(
        index: Int,
        percent: Int,
        chapters: List<Pair<Int, Int>>,
        input: DataInputStream,
        output: DataOutputStream,
        progress: BookTransfer.Progress,
    ): Map<Int, ByteArray> {
        val request = JSONObject().put(NOVEL, index).put(PERCENT, percent).put(CHAPTERS, JSONArray(chapters.map { it.first }))
        output.writeUTF(request.toString())
        output.flush()
        val packed = HashMap<Int, ByteArray>()
        for ((_, own) in chapters) {
            input.readPart()?.let { packed[own] = it }
            progress.moved()
        }
        return packed
    }

    /** Dosya isteği parmak izidir, JSON'a benzemez. */
    fun handles(request: String): Boolean = request.startsWith("{")

    /**
     * Diğer cihazın bir isteğini yanıtlar.
     *
     * @param own diğer cihaza verilen kayıtlar; dışındaki bir kitap verilmez
     */
    suspend fun serve(own: JSONArray, request: String, output: DataOutputStream, progress: BookTransfer.Progress) {
        val (novel, chapters, percent) = try {
            val o = JSONObject(request)
            val numbers = o.optJSONArray(CHAPTERS)
            Triple(SharedChapters.fromJson(own.getJSONObject(o.getInt(NOVEL))), numbers?.let { List(it.length(), it::getInt) }, o.optInt(PERCENT))
        } catch (e: JSONException) {
            throw SyncException(string(R.string.sync_book_not_offered))
        }
        if (chapters == null) {
            output.writePart(offline.chapterList(novel)?.toJson()?.toString()?.toByteArray())
        } else {
            val name = offline.find(novel.pkg, novel.url)?.title.orEmpty()
            progress.show(CopiedBook(name, incoming = false, percent, chapters = true))
            for (chapter in chapters) {
                output.writePart(offline.packedChapter(novel, chapter))
                progress.moved()
            }
        }
        output.flush()
    }

    private fun DataOutputStream.writePart(bytes: ByteArray?) {
        writeInt(bytes?.size ?: 0)
        bytes?.let(::write)
    }

    private fun DataInputStream.readPart(): ByteArray? {
        val size = readInt()
        if (size !in 0..MAX_PART_BYTES) throw SyncException(string(R.string.sync_book_invalid))
        return if (size == 0) null else ByteArray(size).also(::readFully)
    }

    private companion object {
        const val NOVEL = "novel"
        const val CHAPTERS = "chapters"

        /** Gönderen cihazda gösterilmek üzere, alınanın ne kadarının geçtiği. */
        const val PERCENT = "percent"

        /** Bir istekteki bölüm sayısı. */
        const val PART = 50
        const val MAX_PART_BYTES = 16 * 1024 * 1024
    }
}
