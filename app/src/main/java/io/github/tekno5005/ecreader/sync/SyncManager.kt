/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.sync

import android.content.Context
import android.net.Uri
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.data.READ_WRITE
import io.github.tekno5005.ecreader.data.createInTree
import io.github.tekno5005.ecreader.data.listTree
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.settings.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

sealed interface SyncStatus {
    /** Klasör seçilmedi veya henüz eşitlenmedi. */
    data object Idle : SyncStatus
    data object Running : SyncStatus
    data class Done(val devices: Int, val received: Received) : SyncStatus
    data class Failed(val message: String) : SyncStatus
}

/** Klasörde, bu kurulumdan önce yazılmış dosyadaki ayarlar. [settings] için bkz. [SettingsRepository.backup]. */
data class SettingsBackup(val deviceId: String, val deviceName: String, val writtenAt: Long, val settings: JSONObject)

/**
 * Klasör tabanlı eşitleme. Ücretli bir sunucu yerine kullanıcının seçtiği bir klasör
 * kullanılır; klasörü cihazlar arasında Syncthing, Nextcloud, FolderSync vb. taşır.
 *
 * Her cihaz yalnızca kendi dosyasını yazar ("ecreader-sync-<cihaz>.json"), diğerlerini
 * okur. Böylece aynı dosyaya iki cihazın yazdığı çakışmalar oluşmaz. Neyin nasıl
 * birleştiği [SyncData]'dadır.
 *
 * Dosyaya cihazın ayarları da yazılır ama eşitlemeyle hiçbir cihaza uygulanmaz: uygulama silinip yeniden kurulunca
 * kullanıcı eski dosyadakileri kendisi geri getirir ([oldSettings]). Doğrudan eşitleme ayarları göndermez.
 */
class SyncManager(
    private val context: Context,
    private val data: SyncData,
    private val settings: SettingsRepository,
    /** Uygulama ömrü boyunca yaşayan kapsam: ekrandan çıkılınca eşitleme yarıda kalmasın. */
    private val scope: CoroutineScope,
    /** Klasör iznini bırakır; başka kullanan varsa izin kalır. */
    private val releaseFolder: suspend (treeUri: String) -> Unit,
) {
    private val mutex = Mutex()
    private val _status = MutableStateFlow<SyncStatus>(SyncStatus.Idle)
    val status: StateFlow<SyncStatus> = _status

    private val _oldSettings = MutableStateFlow<List<SettingsBackup>>(emptyList())

    /**
     * Geri getirilebilecek ayarlar, yenisi önce. Yalnızca bu kurulumdan önce yazılan dosyalardakiler: kullanılan diğer cihaz
     * dosyasını her açılışında yeniler, onunki burada kalmaz.
     */
    val oldSettings: StateFlow<List<SettingsBackup>> = _oldSettings

    private val resolver get() = context.contentResolver

    /** Klasör seçildi: kalıcı okuma/yazma izni alınır ve hemen eşitlenir. null: eşitleme kapanır. */
    fun setFolder(treeUri: Uri?) {
        scope.launch {
            mutex.withLock {
                try {
                    treeUri?.let { resolver.takePersistableUriPermission(it, READ_WRITE) }
                } catch (e: SecurityException) {
                    _status.value = SyncStatus.Failed(string(R.string.sync_folder_permission_failed))
                    return@launch
                }
                val old = settings.syncFolder.first()
                settings.setSyncFolder(treeUri?.toString())
                if (old != null && old != treeUri?.toString()) releaseFolder(old)
            }
            syncNow()
        }
    }

    /** Uygulama açılınca, arka plana geçince ve kullanıcı isteyince çağrılır; klasör yoksa bir şey yapmaz. */
    fun syncInBackground(delayMs: Long = 0) {
        scope.launch {
            if (delayMs > 0) delay(delayMs)
            syncNow()
        }
    }

    private suspend fun syncNow() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val folder = settings.syncFolder.first()
            if (folder == null) {
                _status.value = SyncStatus.Idle
                _oldSettings.value = emptyList()
                return@withLock
            }
            _status.value = SyncStatus.Running
            _status.value = try {
                run(Uri.parse(folder))
            } catch (e: CancellationException) {
                throw e
            } catch (e: SecurityException) {
                SyncStatus.Failed(string(R.string.sync_folder_no_permission))
            } catch (e: IOException) {
                SyncStatus.Failed(string(R.string.sync_folder_io_failed, e.message))
            } catch (e: RuntimeException) {
                // Klasörü sunan uygulamanın hatası; eşitleme sonra yeniden denenir.
                SyncStatus.Failed(string(R.string.sync_failed, e.message))
            }
        }
    }

    private suspend fun run(tree: Uri): SyncStatus {
        val deviceId = settings.deviceId()
        val ownName = "$PREFIX$deviceId.json"
        val listing = resolver.listTree(tree)
        val files = listing.entries.filterNot { it.isFolder }

        var devices = 0
        var received = Received()
        val backups = mutableListOf<SettingsBackup>()
        for (file in files) {
            if (file.name == ownName || !file.name.startsWith(PREFIX) || !file.name.contains(".json")) continue
            val json = try {
                resolver.openInputStream(file.uri)?.bufferedReader()?.use { it.readText() }?.let(::JSONObject)
            } catch (e: JSONException) {
                null // yarım eşitlenmiş dosya; bir sonraki sefere
            } ?: continue
            if (json.optString("format") != SyncData.FORMAT || json.optString("deviceId") == deviceId) continue
            received += data.merge(json)
            devices++
            val saved = json.optJSONObject(SETTINGS) ?: continue
            if (saved.length() > 0) backups += SettingsBackup(json.optString("deviceId"), json.optString("deviceName"), json.optLong("writtenAt"), saved)
        }
        val installedAt = settings.deviceIdCreatedAt()
        _oldSettings.value = backups.filter { it.writtenAt in 1 until installedAt }.sortedByDescending { it.writtenAt }.distinctBy { it.deviceId }

        // Birleşik durumu kendi dosyamıza yaz.
        val own = files.firstOrNull { it.name == ownName }?.uri
        // Dosyamız listede henüz görünmüyor olabilir; ikincisi oluşturulmaz.
        if (own == null && !listing.complete) throw IOException(string(R.string.sync_folder_not_loaded))
        val target = own ?: resolver.createInTree(tree, "application/json", ownName)
        val payload = data.export(deviceId).put(SETTINGS, settings.backup()).toString()
        resolver.openOutputStream(target, "wt")?.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            ?: throw IOException(string(R.string.sync_file_not_written))

        settings.setLastSyncAt(System.currentTimeMillis())
        return SyncStatus.Done(devices, received)
    }

    private companion object {
        const val PREFIX = "ecreader-sync-"
        const val SETTINGS = "settings"
    }
}
