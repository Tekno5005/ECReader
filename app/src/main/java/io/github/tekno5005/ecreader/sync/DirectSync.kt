/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.sync

import android.content.Context
import android.database.SQLException
import android.net.nsd.NsdServiceInfo
import android.os.Build
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.plural
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicLong
import javax.net.ssl.SSLSocket
import kotlin.math.abs

/** Eşleştirilmiş bir cihazla eşitlemenin durumu. */
sealed interface DirectStatus {
    data object Running : DirectStatus
    /** Kayıtlar eşitlendi, kitap dosyaları aktarılıyor. */
    data class Copying(val book: CopiedBook) : DirectStatus
    /**
     * @property chapters iki cihazda da inmiş kitaplara gelen bölümlerin sayısı
     * @property noSpace yer olmadığı için alınmayan kitap sayısı
     */
    data class Done(val received: Received, val books: Int, val chapters: Int, val noSpace: Int) : DirectStatus
    data class Failed(val message: String) : DirectStatus
}

/** Eşitleme yapılamadı; [message] kullanıcıya gösterilir. */
internal class SyncException(message: String) : IOException(message)

/**
 * Aynı Wi-Fi'daki eşleştirilmiş cihazlarla doğrudan eşitleme; arada sunucu, hesap veya başka uygulama yoktur.
 *
 * Eşleştirilmiş cihaz varsa ve uygulama ekrandaysa cihaz ağda duyurulur, diğerleri aranır ve görünenle hemen
 * eşitlenir. Uygulama arka plana geçerken son durum bir kez daha gönderilir, sonra ağ tamamen bırakılır. Bağlantı
 * iki tarafın da kimliğini gösterdiği TLS'tir; eşleştirilmemiş cihaz el sıkışmada elenir. Bağlantıda iki taraf da
 * verisinin tamamını gönderir ve karşınınkini [SyncData] ile birleştirir; yarım kalan veri hiç işlenmez. Ardından
 * eksik kitap dosyaları aynı bağlantıdan alınır ([BookTransfer]).
 */
class DirectSync(
    context: Context,
    private val data: SyncData,
    val books: BookTransfer,
    private val settings: SettingsRepository,
    val paired: PairedDevices,
    /** Uygulama ömrü boyunca yaşayan kapsam: ekrandan çıkılınca eşitleme yarıda kalmasın. */
    private val scope: CoroutineScope,
) {
    /** İlk kullanımda anahtar üretilir; ana iş parçacığında istenmemeli. */
    val identity: DeviceIdentity by lazy { DeviceIdentity() }
    val nearby = NearbyServices(context)
    val network = LocalNetwork(context)

    /** Bu cihazın eşleştirme ekranında görünen adı; aynı model iki cihaz ayırt edilsin diye kimliğinin başı eklenir. */
    val ownName: String get() = "${Build.MODEL} · ${identity.id.take(4)}"

    private val tls by lazy { identity.tls { paired.find(it) != null } }
    private val foreground = MutableStateFlow(false)
    private var leaving: Job? = null

    /** Büyük bir defteri yazmak ve okumak çok bellek ister; aynı anda süren bağlantılar bunu sırayla yapar. */
    private val heavyWork = Mutex()

    private val _visible = MutableStateFlow<Map<String, NsdServiceInfo>>(emptyMap())

    /** Şu an ağda görünen eşleştirilmiş cihazlar (kimlik -> hizmet). */
    val visible: StateFlow<Map<String, NsdServiceInfo>> = _visible

    private val _status = MutableStateFlow<Map<String, DirectStatus>>(emptyMap())

    /** Kimliğe göre son eşitlemenin sonucu. */
    val status: StateFlow<Map<String, DirectStatus>> = _status

    private val _problem = MutableStateFlow<String?>(null)

    /** Ağda hiç çalışılamıyorsa nedeni. */
    val problem: StateFlow<String?> = _problem

    init {
        scope.launch(Dispatchers.IO) {
            combine(foreground, paired.all) { shown, devices -> shown && devices.isNotEmpty() }
                .distinctUntilChanged()
                .collectLatest { active -> if (active) run() }
        }
    }

    fun onForeground() {
        leaving?.cancel()
        foreground.value = true
    }

    /** Okuyucular konumu kaydettikten sonra son durum görünen cihazlara gönderilir. */
    fun onBackground() {
        leaving = scope.launch(Dispatchers.IO) {
            delay(SAVE_MS)
            withTimeoutOrNull(LEAVE_MS) { visible.value.map { (id, service) -> connectTo(id, service) }.joinAll() }
            foreground.value = false
        }
    }

    /** Kullanıcı istedi: görünmeyen cihaz için nedeni de yazılır. */
    fun syncNow() {
        paired.all.value.forEach { device ->
            if (status.value[device.id] is DirectStatus.Copying) return@forEach
            val service = visible.value[device.id]
            if (service != null) connectTo(device.id, service) else report(device.id, DirectStatus.Failed(NOT_VISIBLE))
        }
    }

    fun unpair(id: String) {
        scope.launch(Dispatchers.IO) {
            paired.remove(id)
            _status.update { it - id }
        }
    }

    private suspend fun run() {
        _problem.value = null
        _status.value = emptyMap()
        try {
            coroutineScope {
                val server = tls.listen()
                val slots = Semaphore(MAX_CONNECTIONS)
                launch {
                    server.serve(network) { socket ->
                        if (!slots.tryAcquire()) {
                            socket.drop()
                        } else {
                            scope.launch(Dispatchers.IO) { exchange(socket as SSLSocket, starter = false) }
                                .invokeOnCompletion { slots.release() }
                        }
                    }
                }
                launch { nearby.announce(NearbyServices.SYNC, serviceName(identity.id), server.localPort).collect {} }
                watch()
            }
        } catch (e: IOException) {
            _problem.value = e.message
        } finally {
            _visible.value = emptyMap()
        }
    }

    /** Görünen cihazları izler ve yeni görünenle eşitlenir. */
    private suspend fun watch() {
        combine(nearby.discover(NearbyServices.SYNC), paired.all) { services, devices ->
            devices.mapNotNull { device ->
                // Ağda aynı ad varsa Android sonuna numara ekler: "ad (2)".
                services.values.find { it.serviceName.startsWith(serviceName(device.id)) }?.let { device.id to it }
            }.toMap()
        }.collect { now ->
            val new = now - _visible.value.keys
            _visible.value = now
            new.forEach { (id, service) -> scope.launch(Dispatchers.IO) { greet(id, service) } }
        }
    }

    /**
     * İki cihaz birbirini aynı anda görür. Aynı veri iki kez gitmesin diye kimliği büyük olan önce diğerini bekler;
     * diğeri onu göremediyse kendisi bağlanır.
     */
    private suspend fun greet(id: String, service: NsdServiceInfo) {
        if (identity.id > id) {
            delay(YIELD_MS)
            if (_status.value[id].let { it != null && it !is DirectStatus.Failed }) return
        }
        connectTo(id, service)
    }

    private fun connectTo(id: String, service: NsdServiceInfo): Job = scope.launch(Dispatchers.IO) {
        report(id, DirectStatus.Running)
        val socket = try {
            tls.wrap(network.connect(nearby.addressOf(service)))
        } catch (e: IOException) {
            report(id, DirectStatus.Failed(string(R.string.sync_connect_failed, e.message, CHECK)))
            return@launch
        }
        exchange(socket, starter = true, expected = id)
    }

    /**
     * Bir bağlantının tamamı. Tanınmayan cihaz TLS el sıkışmasında elenir ve hiçbir ekranda iz bırakmaz.
     *
     * @param expected bağlanılan cihaz; gelen bağlantıda null
     */
    private suspend fun exchange(socket: SSLSocket, starter: Boolean, expected: String? = null) {
        var peer = expected
        var files: FileLists? = null
        var remote = JSONObject()
        // Dosya aktarımı da aynı akışları kullanır: tampondaki veri kaybolmasın.
        val input by lazy { DataInputStream(socket.inputStream.buffered()) }
        val output by lazy { DataOutputStream(socket.outputStream.buffered()) }
        try {
            val merged = socket.within(EXCHANGE_MS) {
                socket.startHandshake()
                val id = DeviceIdentity.peerOf(socket)
                // El sıkışma bilinen her cihazı kabul eder; ağda başkasının adını kullanan burada ayrılır.
                if (paired.find(id) == null || (expected != null && id != expected)) throw SyncException(string(R.string.sync_unexpected_device))
                peer = id
                report(id, DirectStatus.Running)
                val offered = books.offer()
                val novels = books.offerChapters()
                val own = heavyWork.withLock {
                    data.export(settings.deviceId()).put(FILES, offered).put(CHAPTERS, novels).toString().toByteArray()
                }
                // İki taraf aynı anda yazarsa ikisi de karşının okumasını bekleyip kilitlenebilir: başlatan önce yazar.
                if (starter) send(output, own)
                val received = receive(input)
                // Gelen veri uymasa da gönderilir: diğer cihaz nedenini kendisi görüp kullanıcıya söyleyebilsin.
                if (!starter) send(output, own)
                remote = parse(received)
                files = FileLists.of(offered, novels, remote)
                heavyWork.withLock { data.merge(remote) }
            }
            peer?.let { id ->
                paired.markSynced(id, System.currentTimeMillis())
                val copied = files?.let { lists ->
                    copyBooks(id, socket, lists, input, output, starter).also { books.joinTextCopies(lists.remote, lists.remoteNovels) }
                }
                // İlk birleştirmede bölümü burada olmadığı için atlanan konum ve notlar şimdi yerini bulur.
                val late = if (copied != null && copied.chapters > 0) heavyWork.withLock { data.merge(remote) } else Received()
                report(id, DirectStatus.Done(merged + late, copied?.books ?: 0, copied?.chapters ?: 0, copied?.noSpace ?: 0))
            }
        } catch (e: IOException) {
            peer?.let { report(it, DirectStatus.Failed(explain(e))) }
        } catch (e: SQLException) {
            peer?.let { report(it, DirectStatus.Failed(string(R.string.sync_not_saved, e.message))) }
        } finally {
            socket.drop()
        }
    }

    private class FileLists(val own: JSONArray, val ownNovels: JSONArray, val remote: JSONArray, val remoteNovels: JSONArray) {
        companion object {
            /** İki cihazdan biri kitap dosyası aktarmıyorsa null. 0.2.0 dosya aktarır ama bölüm listesi göndermez. */
            fun of(own: JSONArray?, ownNovels: JSONArray?, remote: JSONObject): FileLists? {
                val files = remote.optJSONArray(FILES)
                return if (own != null && ownNovels != null && files != null) {
                    FileLists(own, ownNovels, files, remote.optJSONArray(CHAPTERS) ?: JSONArray())
                } else {
                    null
                }
            }
        }
    }

    private class Copied(val books: Int, val chapters: Int, val noSpace: Int)

    /** İki taraf sırayla alır: başlatan önce. */
    private suspend fun copyBooks(
        id: String,
        socket: SSLSocket,
        files: FileLists,
        input: DataInputStream,
        output: DataOutputStream,
        starter: Boolean,
    ): Copied {
        val moves = AtomicLong()
        var received = 0
        var chapters = 0
        val progress = object : BookTransfer.Progress {
            override fun moved() {
                moves.incrementAndGet()
            }

            override fun show(book: CopiedBook) = report(id, DirectStatus.Copying(book))
        }
        try {
            return socket.whileMoving(IDLE_MS, moves::get) {
                if (!starter) books.serve(files.own, files.ownNovels, input, output, progress)
                val result = books.receive(
                    files.remote, files.remoteNovels, input, output,
                    onReceived = { received++ }, onChapters = { chapters += it }, progress,
                )
                if (starter) books.serve(files.own, files.ownNovels, input, output, progress)
                Copied(result.books, chapters, result.noSpace)
            }
        } catch (e: IOException) {
            val reason = (e as? SyncException)?.message ?: string(R.string.sync_books_interrupted)
            val kept = if (received > 0) plural(R.plurals.sync_books_kept, received, received) + " " else ""
            val added = if (chapters > 0) plural(R.plurals.sync_chapters_received, chapters, chapters) + " " else ""
            throw SyncException("$reason $kept$added" + string(R.string.sync_books_rest))
        } finally {
            if (received > 0 || chapters > 0) books.finish()
        }
    }

    private fun send(output: DataOutputStream, bytes: ByteArray) {
        if (bytes.size > MAX_BYTES) throw SyncException(string(R.string.sync_too_large, bytes.size / 1024 / 1024))
        output.writeInt(bytes.size)
        output.write(bytes)
        output.flush()
    }

    private fun receive(input: DataInputStream): ByteArray {
        val size = input.readInt()
        if (size !in 1..MAX_BYTES) throw SyncException(string(R.string.sync_data_invalid))
        return ByteArray(size).also(input::readFully)
    }

    private fun parse(bytes: ByteArray): JSONObject {
        val json = try {
            JSONObject(String(bytes))
        } catch (e: JSONException) {
            throw SyncException(string(R.string.sync_data_unreadable))
        }
        if (json.optString("format") != SyncData.FORMAT || json.optInt("version") != SyncData.VERSION) {
            throw SyncException(string(R.string.sync_other_format))
        }
        // En son değişiklik kazandığı için saati ileri olan cihaz diğerinin yeni kayıtlarını ezerdi.
        if (abs(System.currentTimeMillis() - json.optLong("writtenAt")) > MAX_CLOCK_DIFFERENCE_MS) {
            throw SyncException(string(R.string.sync_clock))
        }
        return json
    }

    private fun explain(e: IOException): String = when (e) {
        is SyncException -> e.message.orEmpty()
        is SocketTimeoutException -> string(R.string.sync_timeout, CHECK)
        else -> string(R.string.sync_disconnected, CHECK)
    }

    private fun report(id: String, status: DirectStatus) = _status.update { it + (id to status) }

    /** Ağda model adı veya kişisel bilgi duyurulmaz. */
    private fun serviceName(id: String) = id.take(16)

    private companion object {
        const val SAVE_MS = 1_500L
        const val LEAVE_MS = 10_000L
        const val YIELD_MS = 3_000L
        const val EXCHANGE_MS = 60_000L
        const val IDLE_MS = 120_000L
        const val MAX_CONNECTIONS = 4
        const val FILES = "files"
        const val CHAPTERS = "chapters"
        const val MAX_BYTES = 16 * 1024 * 1024
        const val MAX_CLOCK_DIFFERENCE_MS = 10 * 60 * 1000L
        val CHECK get() = string(R.string.sync_check)
        val NOT_VISIBLE get() = string(R.string.sync_not_visible, CHECK)
    }
}
