/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.vocabulary

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle
import io.github.tekno5005.ecreader.AppContainer
import io.github.tekno5005.ecreader.plugin.api.PluginContract
import io.github.tekno5005.ecreader.plugin.api.StudyContract
import io.github.tekno5005.ecreader.plugin.api.StudyJson
import kotlinx.coroutines.runBlocking

/**
 * "Sözlüğüm"ü çalışma eklentisine açar (bkz. [StudyContract]). Eklenti kelimeleri okur ve yalnızca ilerleme yazar;
 * kelime ekleyemez, değiştiremez, silemez.
 */
class StudyWordsProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val result = Bundle()
        try {
            // Android bu adı çağıranın kimliğiyle karşılaştırır; uygulama başkasının adını veremez.
            val caller = callingPackage
            val container = AppContainer.of(requireNotNull(context))
            // Binder iş parçacığındayız; beklemek arayüzü durdurmaz.
            runBlocking {
                container.plugins.requireStudyPlugin(caller)
                when (method) {
                    StudyContract.METHOD_WORDS ->
                        result.putByteArray(StudyContract.KEY_WORDS, StudyJson.pack(container.words.studyWords()))
                    StudyContract.METHOD_SAVE -> container.words.saveProgress(
                        key = requireNotNull(arg) { "Kelime eksik" },
                        state = requireNotNull(extras?.getString(StudyContract.EXTRA_STATE)) { "İlerleme eksik" },
                        learned = extras.getBoolean(StudyContract.EXTRA_LEARNED),
                    )
                    else -> throw IllegalArgumentException("Bilinmeyen yöntem: $method")
                }
            }
        } catch (e: Exception) {
            result.putString(PluginContract.KEY_ERROR, e.message ?: e.javaClass.simpleName)
        }
        return result
    }

    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?): Int = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?): Int = 0
}
