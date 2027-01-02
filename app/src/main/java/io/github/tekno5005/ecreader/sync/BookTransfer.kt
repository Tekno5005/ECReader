/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.sync

import android.content.Context
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.data.BookFormat
import io.github.tekno5005.ecreader.data.LibraryRepository
import io.github.tekno5005.ecreader.data.SharedFile
import io.github.tekno5005.ecreader.data.openForReading
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.offline.OfflineBooks
import io.github.tekno5005.ecreader.settings.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.IOException
import java.io.InputStream

/**
 * Aktarılan kitap.
 *
 * @property percent bu dosyanın ne kadarının geçtiği
 * @property count alınacak kitap sayısı; gönderirken bilinmez, 0'dır
 * @property chapters dosya değil, kitabın eksik bölümleri aktarılıyor; sıra ve sayı verilmez
 */
data class CopiedBook(
    val name: String,
    val incoming: Boolean,
    val percent: Int,
    val number: Int = 0,
    val count: Int = 0,
    val chapters: Boolean = false,
)

/**
 * Kitap dosyalarının eşleştirilmiş iki cihaz arasında taşınması.
 *
 * Kayıtlar birleştikten sonra aynı bağlantıda çalışır. Her cihaz elindeki dosyaların listesini kayıtlarla birlikte
 * gönderir; eksik olanları teker teker kendisi ister, istenmeyen dosya gönderilmez. Listeyi yalnızca bu bölümü bilen ve
 * ayarı açık cihaz gönderir; 0.1.10 ve öncesi ile bu bölüm hiç başlamaz.
 *
 * İstek: anahtar (UTF); boş anahtar "bitti" demektir. Yanıt: parçalar (uzunluk + içerik), sonra [END] ya da [FAILED].
 * Dosya önce geçici klasöre iner, tamamı gelip parmak izi tutunca kütüphaneye girer: bağlantı kopsa da kütüphanede yarım
 * kitap olmaz. Kalanlar sonraki eşitlemede istenir. Silme hiçbir zaman taşınmaz.
 *
 * Bir eklentiden iki cihazda da indirilen kitabın eksik bölümleri dosyalardan önce istenir ([ChapterTransfer]).
 */
class BookTransfer(context: Context, private val library: LibraryRepository, private val offline: OfflineBooks, private val settings: SettingsRepository) {
    private val resolver = context.contentResolver
    private val temporary = context.cacheDir

    /** Aynı kitap iki bağlantıdan birden inmesin. */
    private val receiving = Mutex()

    val enabled: Flow<Boolean> = settings.syncBooks

    private val chapters = ChapterTransfer(offline, enabled)

    /** Aktarımı açar ya da kapatır; süren aktarım o anki kitaptan sonra durur. */
    suspend fun setEnabled(on: Boolean) = settings.setSyncBooks(on)

    /** Bu cihazda silindiği için istenmeyen kitapların sayısı. */
    val removedCount: Flow<Int> = library.removedCount

    /** Silinenler de sonraki eşitlemede istenir. */
    suspend fun takeRemovedAgain() = library.forgetRemoved()

    /** Bu cihazın verebileceği dosyalar; ayar kapalıysa null. */
    suspend fun offer(): JSONArray? {
        if (!enabled.first()) return null
        return JSONArray(library.sharedFiles().map {
            JSONObject().put("key", it.key).put("name", it.name).put("format", it.format.name).put("size", it.size)
                .put("replaces", JSONArray(it.replaces))
        })
    }

    /** Bu cihazın bölümlerini verebileceği kitaplar; ayar kapalıysa null. */
    suspend fun offerChapters(): JSONArray? = if (enabled.first()) chapters.offer() else null

    /** Yeni sürümün tanımadığımız biçimdeki ve bozuk kayıtları atlanır. */
    private fun parse(offered: JSONArray): List<SharedFile> = (0 until offered.length()).mapNotNull { i ->
        try {
            val o = offered.getJSONObject(i)
            val replaces = o.getJSONArray("replaces")
            SharedFile(
                key = o.getString("key"),
                name = o.getString("name"),
                format = BookFormat.entries.firstOrNull { it.name == o.getString("format") } ?: return@mapNotNull null,
                size = o.getLong("size"),
                replaces = (0 until replaces.length()).map(replaces::getString),
            ).takeIf { it.size > 0 }
        } catch (e: JSONException) {
            null
        }
    }

    /** Aktarımın gidişi; iki yöntem de dosya okunurken çağrılır. */
    interface Progress {
        /** Dosyanın bir parçası daha geçti. */
        fun moved()

        /** Yeni kitaba geçildi ya da yüzde değişti. */
        fun show(book: CopiedBook)
    }

    /** @property noSpace yer olmadığı için alınmayan kitap sayısı */
    data class Result(val books: Int, val noSpace: Int)

    /**
     * [offered] içinden eksik olanları ister ve alır. Ardından [finish] çağrılmalıdır.
     *
     * @param novels diğer cihazın bölüm verebileceği kitaplar; bölümleri tanımayan sürümde boş
     * @param onReceived her kitap kütüphaneye girince
     * @param onChapters her kaydedilen bölüm öbeğinden sonra, sayısıyla
     * @throws IOException bağlantı koptu ya da dosya kaydedilemedi; o ana kadar gelenler kütüphanededir
     */
    suspend fun receive(
        offered: JSONArray,
        novels: JSONArray,
        input: DataInputStream,
        output: DataOutputStream,
        onReceived: () -> Unit,
        onChapters: (Int) -> Unit,
        progress: Progress,
    ): Result {
        var books = 0
        var noSpace = 0
        if (receiving.tryLock()) {
            try {
                // Uygulama aktarırken kapatılmışsa kalan yarım dosya.
                temporary.listFiles { file -> file.name.startsWith(PREFIX) }?.forEach { it.delete() }
                chapters.receive(novels, input, output, onChapters, progress)
                val missing = missing(parse(offered))
                for ((i, file) in missing.withIndex()) {
                    if (!enabled.first()) break
                    if (library.freeSpace() < file.size + RESERVED_BYTES) {
                        noSpace++
                        continue
                    }
                    output.writeUTF(file.key)
                    output.flush()
                    val copy = File.createTempFile(PREFIX, null, temporary)
                    try {
                        val meter = Meter(file.size, progress) { CopiedBook(file.name, incoming = true, percent = it, number = i + 1, count = missing.size) }
                        val complete = download(input, copy, meter)
                        if (complete && library.addSharedFile(copy, file)) {
                            books++
                            onReceived()
                        }
                    } finally {
                        copy.delete()
                    }
                }
            } finally {
                receiving.unlock()
            }
        }
        output.writeUTF("")
        output.flush()
        return Result(books, noSpace)
    }

    /** Gelen bölümler kitapların dosyalarına yazılır, gelen kitapların kapakları ve bilgileri dosyalarından okunur. */
    suspend fun finish() {
        offline.writeReceived()
        library.rescanAll()
    }

    /** İki cihazda da TXT olarak inmiş kitapların daha önce dosya olarak gelmiş kopyaları kaldırılır; [finish]'ten sonra çağrılır. */
    suspend fun joinTextCopies(offered: JSONArray, novels: JSONArray) {
        val older = parse(offered).associate { it.key to it.replaces }
        chapters.textTwins(novels).forEach { (own, other) -> library.joinTextCopies(own, older[other].orEmpty().toSet() + other) }
    }

    /** Kullanıcının klasörüne yeni kopyaladığı kitap ikinci kez inmesin diye istemeden önce klasörlere bakılır. */
    private suspend fun missing(offered: List<SharedFile>): List<SharedFile> {
        val copies = offline.refusedCopies()
        if (library.missingFiles(offered, copies).isEmpty()) return emptyList()
        library.rescanWithKeys()
        return library.missingFiles(offered, copies)
    }

    /** @return dosyanın tamamı geldiyse true, diğer cihaz okuyamadıysa false */
    private fun download(input: DataInputStream, target: File, meter: Meter): Boolean {
        val buffer = ByteArray(CHUNK_BYTES)
        target.outputStream().use { file ->
            while (true) {
                val count = input.readInt()
                if (count == FAILED) return false
                if (count == END) break
                if (count !in 1..CHUNK_BYTES || meter.done + count > meter.size) throw SyncException(string(R.string.sync_book_invalid))
                input.readFully(buffer, 0, count)
                try {
                    file.write(buffer, 0, count)
                } catch (e: IOException) {
                    throw SyncException(string(R.string.sync_book_not_written, e.message))
                }
                meter.add(count)
            }
            // Kayıt veritabanına girdikten sonra güç kesilirse dosya boş kalmasın.
            file.fd.sync()
        }
        return meter.isFull
    }

    /**
     * Diğer cihazın istediklerini gönderir; o bitirene kadar sürer.
     *
     * @param own diğer cihaza verilen liste; dışındaki bir dosya gönderilmez
     * @param novels diğer cihaza verilen [offerChapters]
     */
    suspend fun serve(own: JSONArray, novels: JSONArray, input: DataInputStream, output: DataOutputStream, progress: Progress) {
        val offered = parse(own).associateBy { it.key }
        var number = 0
        while (true) {
            val key = input.readUTF().ifEmpty { return }
            if (chapters.handles(key)) {
                chapters.serve(novels, key, output, progress)
                continue
            }
            val file = offered[key] ?: throw SyncException(string(R.string.sync_book_not_offered))
            number++
            val sent = number
            val meter = Meter(file.size, progress) { CopiedBook(file.name, incoming = false, percent = it, number = sent, count = 0) }
            val complete = upload(file, output, meter)
            output.writeInt(if (complete) END else FAILED)
            output.flush()
        }
    }

    /** @return dosya listedeki boyuyla tamamen gönderildiyse true */
    private suspend fun upload(file: SharedFile, output: DataOutputStream, meter: Meter): Boolean {
        val descriptor = try {
            resolver.openForReading(library.fileOf(file.key) ?: return false)
        } catch (e: IOException) {
            return false
        } catch (e: SecurityException) {
            return false
        }
        return descriptor.use {
            val source = FileInputStream(it.fileDescriptor)
            val buffer = ByteArray(CHUNK_BYTES)
            while (true) {
                val count = source.readOrFail(buffer)
                // Dosya okunamadı ya da listeden sonra büyüdü.
                if (count == FAILED || meter.done + count > meter.size) return false
                if (count == END) break
                output.writeInt(count)
                output.write(buffer, 0, count)
                meter.add(count)
            }
            meter.isFull
        }
    }

    /** @return okunan bayt sayısı; dosya bittiyse [END], okunamadıysa [FAILED] */
    private fun InputStream.readOrFail(buffer: ByteArray): Int = try {
        read(buffer).let { if (it < 0) END else it }
    } catch (e: IOException) {
        FAILED
    }

    /** Bir dosyanın geçen baytlarını sayar ve bildirir. */
    private class Meter(val size: Long, private val progress: Progress, private val book: (percent: Int) -> CopiedBook) {
        var done = 0L
            private set
        val isFull: Boolean get() = done == size
        private var percent = -1

        init {
            add(0)
        }

        fun add(count: Int) {
            done += count
            progress.moved()
            val now = (done * 100 / size).toInt()
            if (now != percent) {
                percent = now
                progress.show(book(now))
            }
        }
    }

    private companion object {
        const val PREFIX = "sync-"
        const val CHUNK_BYTES = 64 * 1024
        const val END = 0
        const val FAILED = -1

        /** Cihaz dolana kadar doldurulmaz. */
        const val RESERVED_BYTES = 300L * 1024 * 1024
    }
}
