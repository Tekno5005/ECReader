/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.sync

import android.net.nsd.NsdServiceInfo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import javax.net.ssl.SSLSocket

/** Eşleştirme ekranının adımı. */
sealed interface PairingStep {
    data object Searching : PairingStep
    data class Connecting(val name: String) : PairingStep

    /** Kod iki ekranda karşılaştırılıyor. [answered]: bu cihazda onaylandı, diğeri bekleniyor. */
    data class Compare(val name: String, val code: String, val answered: Boolean = false) : PairingStep
    data class Paired(val name: String) : PairingStep
}

/**
 * Yeni cihaz eşleştirme. Yalnızca eşleştirme ekranı açıkken ([open]) çalışır; o sırada cihaz model adıyla ağda görünür
 * ve tanımadığı cihazın bağlanmasına izin verir. Bağlanan cihaz, iki ekrandaki kod kullanıcı tarafından
 * karşılaştırılıp ikisinde de onaylanmadan kaydedilmez (bkz. [PairingTalk]).
 */
class Pairing(private val direct: DirectSync) {
    private val _step = MutableStateFlow<PairingStep>(PairingStep.Searching)
    val step: StateFlow<PairingStep> = _step

    private val _nearby = MutableStateFlow<Map<String, NsdServiceInfo>>(emptyMap())

    /** Eşleştirme ekranı açık olan diğer cihazlar (ad -> hizmet). */
    val nearby: StateFlow<Map<String, NsdServiceInfo>> = _nearby

    private val _ownName = MutableStateFlow<String?>(null)

    /** Bu cihazın diğerinde görünen adı; ağa duyurulunca belli olur. */
    val ownName: StateFlow<String?> = _ownName

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error

    /** Aynı anda tek eşleştirme sürer; tamamlanınca ekran kapanana kadar yenisi başlamaz. */
    private val busy = AtomicBoolean()

    /** Kullanıcının karşılaştırma sonucu. */
    @Volatile private var answer = CompletableDeferred<Boolean>()

    /** Ekran açıkken eşleştirmelerin yürüdüğü kapsam. */
    @Volatile private var session: CoroutineScope? = null

    /** Ekran görünür olduğu sürece çağrılır; iptal edilince süren eşleştirme de bırakılır. */
    suspend fun open() = withContext(Dispatchers.IO) {
        try {
            coroutineScope {
                session = this
                val server = direct.identity.tls { true }.listen()
                launch {
                    server.serve(direct.network) { socket ->
                        if (!start(invited = false) { talk(socket as SSLSocket, initiator = false) }) socket.drop()
                    }
                }
                launch {
                    direct.nearby.announce(NearbyServices.PAIR, direct.ownName, server.localPort).collect { _ownName.value = it }
                }
                launch { direct.nearby.discover(NearbyServices.PAIR).collect { _nearby.value = it } }
            }
        } catch (e: IOException) {
            _error.value = e.message
        } finally {
            session = null
            busy.set(false)
            _step.value = PairingStep.Searching
            _nearby.value = emptyMap()
            _ownName.value = null
        }
    }

    /** Kullanıcı listeden bir cihaz seçti. */
    fun choose(service: NsdServiceInfo) {
        start(invited = true) {
            _error.value = null
            _step.value = PairingStep.Connecting(PairingTalk.displayName(service.serviceName))
            val socket = direct.network.connect(direct.nearby.addressOf(service))
            talk(direct.identity.tls { true }.wrap(socket), initiator = true)
        }
    }

    fun answer(same: Boolean) {
        answer.complete(same)
    }

    /**
     * @param invited kullanıcı mı başlattı; değilse kod ekrana gelmeden çıkan hata gösterilmez (ağdaki herkes bağlanabilir)
     * @return başka eşleştirme sürüyorsa false
     */
    private fun start(invited: Boolean, work: suspend () -> Unit): Boolean {
        val scope = session ?: return false
        if (!busy.compareAndSet(false, true)) return false
        scope.launch {
            try {
                work()
            } catch (e: IOException) {
                val shown = _step.value
                if (invited || shown is PairingStep.Compare) _error.value = explain(e, compared = shown is PairingStep.Compare)
                _step.value = PairingStep.Searching
                busy.set(false)
            }
        }
        return true
    }

    private suspend fun talk(socket: SSLSocket, initiator: Boolean) = try {
        socket.within(PAIRING_MS) {
            // Kod ekrana gelene kadar karşıdaki hızlı yanıt vermeli; sonrası kullanıcıların hızına bağlı.
            socket.soTimeout = STEP_MS
            socket.startHandshake()
            val id = DeviceIdentity.peerOf(socket)
            val talk = PairingTalk(
                DataInputStream(socket.inputStream), DataOutputStream(socket.outputStream), direct.identity.id, id, initiator,
            )
            val code = talk.agreeOnCode()
            val name = talk.exchangeNames(direct.ownName)
            socket.soTimeout = 0
            compare(socket, talk, name, code)
            direct.paired.add(id, name)
            _step.value = PairingStep.Paired(name)
        }
    } finally {
        socket.drop()
    }

    /** İki cihazda da onaylanınca döner. */
    private suspend fun compare(socket: SSLSocket, talk: PairingTalk, name: String, code: String) = coroutineScope {
        val mine = CompletableDeferred<Boolean>()
        answer = mine
        _error.value = null
        _step.value = PairingStep.Compare(name, code)
        // Diğer cihazın yanıtı: onayladıysa null. Bizimkinden önce ret gelirse beklemeden bırakılır.
        val refusal = async {
            try {
                if (talk.receiveAnswer()) null else PairingException("Diğer cihazda onaylanmadı.")
            } catch (e: IOException) {
                e
            }
        }
        launch { refusal.await()?.let(mine::completeExceptionally) }
        val same = mine.await()
        talk.sendAnswer(same)
        if (!same) {
            socket.drop()
            throw PairingException(REFUSED)
        }
        _step.value = PairingStep.Compare(name, code, answered = true)
        refusal.await()?.let { throw it }
    }

    private fun explain(e: IOException, compared: Boolean): String = when {
        e is PairingException -> e.message.orEmpty()
        e is SocketTimeoutException && compared -> "Süre doldu, eşleştirme tamamlanmadı."
        compared -> "Bağlantı kesildi, eşleştirme tamamlanmadı."
        else -> "Cihaza bağlanılamadı (${e.message}). Bu ekran iki cihazda da açık olmalı ve yalnızca birinde diğerinin adına dokunulmalı."
    }

    private companion object {
        const val STEP_MS = 10_000
        const val PAIRING_MS = 3 * 60_000L
        const val REFUSED = "Eşleştirilmedi. Kodlar farklıysa ağda araya giren biri olabilir; güvendiğiniz bir Wi-Fi'da yeniden deneyin."
    }
}
