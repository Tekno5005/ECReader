/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.sync

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.InterfaceAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Cihazın bağlı olduğu Wi-Fi ya da kendi açtığı erişim noktası. Doğrudan eşitleme yalnızca buradaki adreslerle
 * konuşur: yerel ağın dışına bağlanmaz ve dışarıdan bağlantı kabul etmez.
 */
class LocalNetwork(context: Context) {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    /** [address] aynı alt ağda mı? */
    operator fun contains(address: InetAddress): Boolean = addresses().any { it.sameSubnet(address) }

    /** @throws IOException adres yerel ağda değil ya da bağlanılamadı */
    fun connect(address: InetSocketAddress): Socket {
        if (address.address !in this) throw IOException(string(R.string.sync_address_outside))
        val socket = Socket()
        try {
            // Wi-Fi'da internet yoksa Android bağlantıyı mobil ağdan kurmaya çalışır; Wi-Fi'ya bağlanır.
            networkOf(address.address)?.bindSocket(socket)
            socket.connect(address, CONNECT_MS)
        } catch (e: IOException) {
            socket.drop()
            throw IOException(string(if (throughVpn()) R.string.sync_vpn_on else R.string.sync_device_silent), e)
        }
        return socket
    }

    /**
     * Bu cihazda uygulamanın trafiği VPN'den mi geçiyor? VPN'lerin çoğu uygulamayı yerel ağdan iki yönde de keser.
     * Diğer cihazın VPN'i buradan görülmez.
     */
    private fun throughVpn(): Boolean =
        connectivity.getNetworkCapabilities(connectivity.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true

    /** Mobil ağ ve VPN dışındaki arayüzlerin adresleri. */
    private fun addresses(): List<InterfaceAddress> {
        val remote = networks { it.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) || it.hasTransport(NetworkCapabilities.TRANSPORT_VPN) }
            .mapNotNull { connectivity.getLinkProperties(it)?.interfaceName }
        return NetworkInterface.getNetworkInterfaces().toList()
            .filter { it.isUp && !it.isLoopback && !it.isPointToPoint && it.name !in remote }
            .flatMap { it.interfaceAddresses }
    }

    /** Erişim noktasını bu cihaz açtıysa null: o ağ Android'in listesinde yoktur, bağlantı kendiliğinden oraya gider. */
    private fun networkOf(address: InetAddress): Network? =
        networks { it.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) }.firstOrNull { network ->
            connectivity.getLinkProperties(network)?.linkAddresses.orEmpty().any { sameSubnet(it.address, it.prefixLength, address) }
        }

    @Suppress("DEPRECATION") // Yerine önerilen geri çağrı sürekli dinleme ister; burada bağlanırken bir kez bakılır.
    private fun networks(match: (NetworkCapabilities) -> Boolean): List<Network> =
        connectivity.allNetworks.filter { network -> connectivity.getNetworkCapabilities(network)?.let(match) == true }

    private fun InterfaceAddress.sameSubnet(other: InetAddress) = sameSubnet(address, networkPrefixLength.toInt(), other)

    private companion object {
        const val CONNECT_MS = 5_000
    }
}

private fun sameSubnet(own: InetAddress, prefix: Int, other: InetAddress): Boolean {
    val a = own.address
    val b = other.address
    if (a.size != b.size) return false
    return (0 until prefix).all { bit ->
        val mask = 0x80 shr (bit % 8)
        (a[bit / 8].toInt() and mask) == (b[bit / 8].toInt() and mask)
    }
}

/** Soketi kapatır. Kapanırken çıkan hata yok sayılır: bağlantı zaten bırakılıyor. */
fun Socket.drop() {
    try {
        close()
    } catch (e: IOException) {
        // Karşı taraf önce kapatmış.
    }
}

/**
 * [work] sürerken [ms] dolarsa ya da iş iptal edilirse soketi kapatır; engelleyen okuma başka türlü yarıda kesilemez.
 * İş bitince soketi çağıran kapatır.
 *
 * @throws SocketTimeoutException süre doldu
 */
suspend fun <T> Socket.within(ms: Long, work: suspend () -> T): T = guarded(expire = { delay(ms) }, work)

/**
 * [within] gibi, ama süre toplam değildir: [moved] değişmeden [idleMs] geçerse soketi kapatır. Ne kadar süreceği belli
 * olmayan dosya aktarımı için.
 *
 * @throws SocketTimeoutException veri akışı durdu
 */
suspend fun <T> Socket.whileMoving(idleMs: Long, moved: () -> Long, work: suspend () -> T): T = guarded(
    expire = {
        var last: Long
        do {
            last = moved()
            delay(idleMs)
        } while (moved() != last)
    },
    work = work,
)

private suspend fun <T> Socket.guarded(expire: suspend () -> Unit, work: suspend () -> T): T = coroutineScope {
    val finished = AtomicBoolean()
    val expired = AtomicBoolean()
    val guard = launch(start = CoroutineStart.UNDISPATCHED) {
        try {
            expire()
            expired.set(true)
        } finally {
            if (!finished.get()) drop()
        }
    }
    try {
        work()
    } catch (e: IOException) {
        ensureActive()
        throw if (expired.get()) SocketTimeoutException(string(R.string.sync_time_up)) else e
    } finally {
        finished.set(true)
        guard.cancel()
    }
}

/** Gelen bağlantıları [handle]'a verir, yerel ağ dışından geleni kapatır. İptal edilince dinlemeyi bırakır. */
suspend fun ServerSocket.serve(network: LocalNetwork, handle: (Socket) -> Unit): Unit = coroutineScope {
    launch(start = CoroutineStart.UNDISPATCHED) {
        try {
            awaitCancellation()
        } finally {
            close()
        }
    }
    try {
        while (true) {
            val socket = accept()
            if (socket.inetAddress in network) handle(socket) else socket.drop()
        }
    } catch (e: IOException) {
        ensureActive()
        throw e
    }
}
