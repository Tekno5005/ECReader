/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.sync

import android.content.Context
import android.util.AtomicFile
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.IOException

/** @property id cihazın anahtarının özeti (bkz. [DeviceIdentity]) */
data class PairedDevice(val id: String, val name: String, val lastSyncAt: Long)

/**
 * Eşleştirilen cihazlar. Yedeğe ve telefon aktarımına girmeyen klasörde durur: bu cihazın anahtarı da taşınmaz,
 * yeni telefon yeniden eşleştirilir.
 */
class PairedDevices(context: Context) {
    private val file = AtomicFile(File(context.noBackupFilesDir, "paired_devices.json"))
    private val _all = MutableStateFlow(read())
    val all: StateFlow<List<PairedDevice>> = _all

    fun find(id: String): PairedDevice? = all.value.find { it.id == id }

    /** Yeniden eşleştirilen cihazın adı yenilenir. */
    fun add(id: String, name: String) = change { list -> list.filterNot { it.id == id } + PairedDevice(id, name, lastSyncAt = 0) }

    fun remove(id: String) = change { list -> list.filterNot { it.id == id } }

    fun markSynced(id: String, at: Long) = change { list -> list.map { if (it.id == id) it.copy(lastSyncAt = at) else it } }

    @Synchronized
    private fun change(edit: (List<PairedDevice>) -> List<PairedDevice>) {
        val list = edit(all.value)
        val json = JSONArray(list.map { JSONObject().put("id", it.id).put("name", it.name).put("lastSyncAt", it.lastSyncAt) })
        val out = file.startWrite()
        try {
            out.write(json.toString().toByteArray())
            file.finishWrite(out)
        } catch (e: IOException) {
            file.failWrite(out)
            throw e
        }
        _all.value = list
    }

    private fun read(): List<PairedDevice> {
        if (!file.baseFile.exists()) return emptyList()
        return try {
            val json = JSONArray(String(file.readFully()))
            (0 until json.length()).map(json::getJSONObject)
                .map { PairedDevice(it.getString("id"), it.getString("name"), it.getLong("lastSyncAt")) }
        } catch (e: JSONException) {
            // Dosya bozulmuş: cihazlar listede görünmez, yeniden eşleştirilir.
            emptyList()
        }
    }
}
