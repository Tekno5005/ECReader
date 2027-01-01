/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.sync

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.net.InetSocketAddress
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/**
 * Aynı ağdaki ECReader'ları bulur (mDNS, Android'in [NsdManager]'ı). Ağdaki herkes aynı duyuruyu yapabilir:
 * buradan gelen ad ve adres yalnızca bağlanmaya yarar, cihazın kim olduğunu TLS gösterir.
 */
class NearbyServices(context: Context) {
    private val nsd = context.getSystemService(NsdManager::class.java)
    private val wifi = context.applicationContext.getSystemService(WifiManager::class.java)

    /** Android'in eski sürümleri aynı anda tek adres sorgusu kabul eder. */
    private val resolving = Mutex()

    /** Toplandığı sürece [port]'taki hizmeti duyurur; ağda aldığı adı verir (aynı ad varsa Android numara ekler). */
    fun announce(type: String, name: String, port: Int): Flow<String> = callbackFlow {
        val info = NsdServiceInfo().apply {
            serviceType = type
            serviceName = name
            setPort(port)
        }
        var active = true
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(registered: NsdServiceInfo) {
                trySend(registered.serviceName)
            }

            override fun onRegistrationFailed(info: NsdServiceInfo, error: Int) {
                active = false
                close(IOException(string(R.string.sync_announce_failed, error)))
            }

            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(info: NsdServiceInfo, error: Int) = Unit
        }
        val lock = receiveMulticast()
        nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
        awaitClose {
            if (active) nsd.unregisterService(listener)
            lock.release()
        }
    }

    /** Toplandığı sürece arar; her değişiklikte görünen hizmetlerin tamamını (ad -> hizmet) verir. */
    fun discover(type: String): Flow<Map<String, NsdServiceInfo>> = callbackFlow {
        val found = LinkedHashMap<String, NsdServiceInfo>()
        var active = true
        val listener = object : NsdManager.DiscoveryListener {
            override fun onServiceFound(info: NsdServiceInfo) = publish { found[info.serviceName] = info }
            override fun onServiceLost(info: NsdServiceInfo) = publish { found.remove(info.serviceName) }

            override fun onStartDiscoveryFailed(type: String, error: Int) {
                active = false
                close(IOException(string(R.string.sync_discover_failed, error)))
            }

            override fun onDiscoveryStarted(type: String) = Unit
            override fun onDiscoveryStopped(type: String) = Unit
            override fun onStopDiscoveryFailed(type: String, error: Int) = Unit

            private fun publish(change: () -> Unit) {
                change()
                trySend(LinkedHashMap(found))
            }
        }
        val lock = receiveMulticast()
        nsd.discoverServices(type, NsdManager.PROTOCOL_DNS_SD, listener)
        awaitClose {
            if (active) nsd.stopServiceDiscovery(listener)
            lock.release()
        }
    }

    /** @throws IOException cihaz yanıt vermedi */
    @Suppress("DEPRECATION") // Yerine gelen yöntem Android 14'te başlar; bütün sürümlerde aynı yol kullanılır.
    suspend fun addressOf(service: NsdServiceInfo): InetSocketAddress = resolving.withLock {
        withTimeoutOrNull(RESOLVE_MS) {
            suspendCancellableCoroutine { result -> nsd.resolveService(service, Resolved(result)) }
        } ?: throw IOException(string(R.string.sync_no_address))
    }

    @Suppress("DEPRECATION") // Bkz. addressOf
    private class Resolved(private val result: CancellableContinuation<InetSocketAddress>) : NsdManager.ResolveListener {
        override fun onServiceResolved(info: NsdServiceInfo) = result.resume(InetSocketAddress(info.host, info.port))
        override fun onResolveFailed(info: NsdServiceInfo, error: Int) =
            result.resumeWithException(IOException(string(R.string.sync_no_address_error, error)))
    }

    /** Android, pil için Wi-Fi'daki çoklu yayını uygulamaya vermez; mDNS onunla çalışır. */
    private fun receiveMulticast(): WifiManager.MulticastLock =
        wifi.createMulticastLock("ecreader-sync").apply { acquire() }

    companion object {
        const val SYNC = "_ecreader._tcp"
        const val PAIR = "_ecreader-pair._tcp"
        private const val RESOLVE_MS = 8_000L
    }
}
