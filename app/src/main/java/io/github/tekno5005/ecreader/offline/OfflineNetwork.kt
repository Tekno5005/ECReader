/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.offline

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import io.github.tekno5005.ecreader.settings.SettingsRepository
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged

/**
 * İndirmeye hangi ağda izin verildiği. "Ölçülü" ağ bilgisine değil bağlantının türüne bakılır: ölçülü
 * sayılan Wi-Fi (ör. telefon paylaşımı) da Wi-Fi'dir.
 */
class OfflineNetwork(context: Context, private val settings: SettingsRepository) {
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)

    val wifiOnly: Flow<Boolean> = settings.downloadWifiOnly

    suspend fun setWifiOnly(on: Boolean) = settings.setDownloadWifiOnly(on)

    /** Şu an indirilebilir mi; ağ veya ayar değişince yenilenir. */
    val allowed: Flow<Boolean> =
        combine(wifiOnly, wifi()) { only, onWifi -> !only || onWifi }.distinctUntilChanged()

    private fun wifi(): Flow<Boolean> = callbackFlow {
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onCapabilitiesChanged(network: Network, capabilities: NetworkCapabilities) {
                trySend(capabilities.isWifi())
            }

            /** Yerine başka ağ geçmeden bağlantı koptu. */
            override fun onLost(network: Network) {
                trySend(false)
            }
        }
        trySend(isOnWifi())
        connectivity.registerDefaultNetworkCallback(callback)
        awaitClose { connectivity.unregisterNetworkCallback(callback) }
    }.conflate().distinctUntilChanged()

    /** Telefonun kullandığı bağlantı Wi-Fi mi; Wi-Fi'ye bağlı ama interneti mobil ağdan alıyorsa değildir. */
    private fun isOnWifi(): Boolean =
        connectivity.activeNetwork?.let(connectivity::getNetworkCapabilities)?.isWifi() == true

    /** VPN altındaki bağlantının türünü de taşır. Kablolu ağ da mobil kota harcamaz. */
    private fun NetworkCapabilities.isWifi() =
        hasTransport(NetworkCapabilities.TRANSPORT_WIFI) || hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
}
