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
    /** @property noSpace yer olmadığı için alınmayan kitap sayısı */
    data class Done(val received: Received, val books: Int, val noSpace: Int) : DirectStatus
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
            report(id, DirectStatus.Failed("Cihaza bağlanılamadı: ${e.message}. $CHECK"))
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
        // Dosya aktarımı da aynı akışları kullanır: tampondaki veri kaybolmasın.
        val input by lazy { DataInputStream(socket.inputStream.buffered()) }
        val output by lazy { DataOutputStream(socket.outputStream.buffered()) }
        try {
            val merged = socket.within(EXCHANGE_MS) {
                socket.startHandshake()
                val id = DeviceIdentity.peerOf(socket)
                // El sıkışma bilinen her cihazı kabul eder; ağda başkasının adını kullanan burada ayrılır.
                if (paired.find(id) == null || (expected != null && id != expected)) throw SyncException("Beklenmeyen cihaz.")
                peer = id
                report(id, DirectStatus.Running)
                val offered = books.offer()
                val own = heavyWork.withLock { data.export(settings.deviceId()).put(FILES, offered).toString().toByteArray() }
                // İki taraf aynı anda yazarsa ikisi de karşının okumasını bekleyip kilitlenebilir: başlatan önce yazar.
                if (starter) send(output, own)
                val received = receive(input)
                // Gelen veri uymasa da gönderilir: diğer cihaz nedenini kendisi görüp kullanıcıya söyleyebilsin.
                if (!starter) send(output, own)
                val remote = parse(received)
                files = FileLists.of(offered, remote.optJSONArray(FILES))
                heavyWork.withLock { data.merge(remote) }
            }
            peer?.let { id ->
                paired.markSynced(id, System.currentTimeMillis())
                val copied = files?.let { copyBooks(id, socket, it, input, output, starter) }
                report(id, DirectStatus.Done(merged, copied?.books ?: 0, copied?.noSpace ?: 0))
            }
        } catch (e: IOException) {
            peer?.let { report(it, DirectStatus.Failed(explain(e))) }
        } catch (e: SQLException) {
            peer?.let { report(it, DirectStatus.Failed("Gelen veri kaydedilemedi: ${e.message}")) }
        } finally {
            socket.drop()
        }
    }

    private class FileLists(val own: JSONArray, val remote: JSONArray) {
        companion object {
            /** İki cihazdan biri kitap dosyası aktarmıyorsa null. */
            fun of(own: JSONArray?, remote: JSONArray?) = if (own != null && remote != null) FileLists(own, remote) else null
        }
    }

    /** İki taraf sırayla alır: başlatan önce. */
    private suspend fun copyBooks(
        id: String,
        socket: SSLSocket,
        files: FileLists,
        input: DataInputStream,
        output: DataOutputStream,
        starter: Boolean,
    ): BookTransfer.Result {
        val moves = AtomicLong()
        var received = 0
        val progress = object : BookTransfer.Progress {
            override fun moved() {
                moves.incrementAndGet()
            }

            override fun show(book: CopiedBook) = report(id, DirectStatus.Copying(book))
        }
        try {
            return socket.whileMoving(IDLE_MS, moves::get) {
                if (!starter) books.serve(files.own, input, output, progress)
                val result = books.receive(files.remote, input, output, onReceived = { received++ }, progress)
                if (starter) books.serve(files.own, input, output, progress)
                result
            }
        } catch (e: IOException) {
            val reason = (e as? SyncException)?.message ?: "Kitap aktarımı yarıda kaldı."
            val kept = if (received > 0) "Gelen $received kitap kütüphanede. " else ""
            throw SyncException("$reason ${kept}Kalanlar sonraki eşitlemede gelir; o sırada ECReader iki cihazda da açık kalmalı.")
        } finally {
            if (received > 0) books.finish()
        }
    }

    private fun send(output: DataOutputStream, bytes: ByteArray) {
        if (bytes.size > MAX_BYTES) throw SyncException("Eşitlenecek veri çok büyük (${bytes.size / 1024 / 1024} MB).")
        output.writeInt(bytes.size)
        output.write(bytes)
        output.flush()
    }

    private fun receive(input: DataInputStream): ByteArray {
        val size = input.readInt()
        if (size !in 1..MAX_BYTES) throw SyncException("Diğer cihazın gönderdiği veri geçersiz.")
        return ByteArray(size).also(input::readFully)
    }

    private fun parse(bytes: ByteArray): JSONObject {
        val json = try {
            JSONObject(String(bytes))
        } catch (e: JSONException) {
            throw SyncException("Diğer cihazın gönderdiği veri okunamadı.")
        }
        if (json.optString("format") != SyncData.FORMAT || json.optInt("version") != SyncData.VERSION) {
            throw SyncException("Diğer cihazdaki ECReader farklı bir eşitleme biçimi kullanıyor. İkisini de güncelleyin.")
        }
        // En son değişiklik kazandığı için saati ileri olan cihaz diğerinin yeni kayıtlarını ezerdi.
        if (abs(System.currentTimeMillis() - json.optLong("writtenAt")) > MAX_CLOCK_DIFFERENCE_MS) {
            throw SyncException("İki cihazın saati farklı. İkisinde de tarih ve saati otomatik yapıp yeniden deneyin.")
        }
        return json
    }

    private fun explain(e: IOException): String = when (e) {
        is SyncException -> e.message.orEmpty()
        is SocketTimeoutException -> "Diğer cihaz zamanında yanıt vermedi. $CHECK"
        else -> "Bağlantı kesildi, yarım gelen veri kullanılmadı. $CHECK Sürerse eşleştirmeyi iki cihazda da kaldırıp yeniden eşleştirin."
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
        const val MAX_BYTES = 16 * 1024 * 1024
        const val MAX_CLOCK_DIFFERENCE_MS = 10 * 60 * 1000L
        const val CHECK = "İki cihaz da aynı Wi-Fi'da ve ECReader ikisinde de açık olmalı."
        const val NOT_VISIBLE = "Cihaz ağda görünmüyor. $CHECK"
    }
}
