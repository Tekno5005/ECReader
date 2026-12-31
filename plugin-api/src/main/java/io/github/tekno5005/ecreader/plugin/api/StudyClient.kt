/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: Apache-2.0
 */
package io.github.tekno5005.ecreader.plugin.api

import android.content.Context
import android.os.Bundle
import android.os.RemoteException

/** Mesajı kullanıcıya gösterilebilir. */
class StudyException(message: String) : RuntimeException(message)

/**
 * Çalışma eklentisinin ECReader'a erişimi. Yöntemler bekletir; ana iş parçacığında çağrılmamalı.
 *
 * @throws StudyException ECReader yok ya da eski, eklenti etkin değil, kayıt yapılamadı
 */
class StudyClient(private val context: Context) {

    fun words(): List<StudyWord> {
        val result = call(StudyContract.METHOD_WORDS, null, null)
        return StudyJson.unpack(result.getByteArray(StudyContract.KEY_WORDS) ?: throw StudyException("ECReader boş yanıt verdi."))
    }

    fun save(key: String, state: String, learned: Boolean) {
        call(
            StudyContract.METHOD_SAVE, key,
            Bundle().apply {
                putString(StudyContract.EXTRA_STATE, state)
                putBoolean(StudyContract.EXTRA_LEARNED, learned)
            },
        )
    }

    private fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        // Aynı adı alan başka bir uygulamaya ilerleme gönderilmez.
        if (context.packageManager.resolveContentProvider(StudyContract.AUTHORITY, 0)?.packageName != PluginContract.ECREADER_PACKAGE) {
            throw StudyException("ECReader kurulu değil ya da bu eklenti için eski. ECReader'ı güncelleyin.")
        }
        // "Unstable" istemci: ECReader kapanırsa eklentinin süreci etkilenmez.
        val client = context.contentResolver.acquireUnstableContentProviderClient(StudyContract.AUTHORITY)
            ?: throw StudyException("ECReader'a bağlanılamadı.")
        try {
            val result = client.call(method, arg, extras) ?: throw StudyException("ECReader boş yanıt verdi.")
            result.getString(PluginContract.KEY_ERROR)?.let { throw StudyException(it) }
            return result
        } catch (e: RemoteException) {
            throw StudyException("ECReader yanıt vermedi.")
        } finally {
            client.close()
        }
    }
}
