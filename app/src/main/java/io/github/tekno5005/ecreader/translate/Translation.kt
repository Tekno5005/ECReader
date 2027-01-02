/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.translate

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.online.ApiStore
import io.github.tekno5005.ecreader.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** Seçilen metni alabilen, cihazda kurulu uygulama (çeviri, sözlük). */
data class TextApp(val component: ComponentName, val label: String)

/** Seçilen metnin çevirisi: telefondaki başka bir uygulamada ya da kullanıcının kendi servisiyle. */
class Translation(private val context: Context, private val settings: SettingsRepository) {
    private val store = ApiStore(context.noBackupFilesDir, "translation_api.json", TranslationApi::toJson, TranslationApi.Companion::fromJson)

    /** Kullanıcının servisi; girilmemişse null. */
    val api: Flow<TranslationApi?> = store.saved

    suspend fun save(api: TranslationApi) = store.save(api)

    suspend fun removeApi() = store.remove()

    /** Kullanıcının seçtiği uygulama; seçilmediyse null. */
    val app: Flow<ComponentName?> = settings.translationApp.map { it?.let(ComponentName::unflattenFromString) }

    suspend fun selectApp(app: TextApp?) = settings.setTranslationApp(app?.component?.flattenToString())

    /** Metin seçince çıkan menüye kendini ekleyen uygulamalar. */
    suspend fun apps(): List<TextApp> = withContext(Dispatchers.IO) {
        val packages = context.packageManager
        packages.queryIntentActivities(processText(), 0).map { it.activityInfo }
            .filter { it.exported && it.packageName != context.packageName }
            .map { activity ->
                val app = activity.applicationInfo.loadLabel(packages).toString()
                val action = activity.loadLabel(packages).toString()
                // Bir uygulamanın birden çok işi olabilir.
                TextApp(ComponentName(activity.packageName, activity.name), if (action == app) app else "$app ($action)")
            }
            .sortedBy { it.label.lowercase() }
    }

    /**
     * @param activity metnin üstünde açılacağı ekran
     * @return açılamadıysa nedeni
     */
    fun open(activity: Context, app: TextApp, text: String): String? = try {
        activity.startActivity(
            processText().setComponent(app.component)
                .putExtra(Intent.EXTRA_PROCESS_TEXT, text)
                .putExtra(Intent.EXTRA_PROCESS_TEXT_READONLY, true),
        )
        null
    } catch (e: ActivityNotFoundException) {
        string(R.string.translation_app_failed, app.label)
    } catch (e: SecurityException) {
        string(R.string.translation_app_failed, app.label)
    }

    private fun processText() = Intent(Intent.ACTION_PROCESS_TEXT).setType("text/plain")
}
