/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugin.api

/**
 * ECReader kaynak eklentisi sözleşmesi.
 *
 * Eklenti ayrı bir APK'dır ve [SourcePluginProvider]'dan türeyen, dışa açık bir
 * ContentProvider tanımlar:
 *
 * ```xml
 * <provider
 *     android:name=".MySourceProvider"
 *     android:authorities="com.example.mysource.ecreader"
 *     android:exported="true">
 *     <intent-filter>
 *         <action android:name="io.github.tekno5005.ecreader.SOURCE_PLUGIN" />
 *     </intent-filter>
 *     <meta-data
 *         android:name="io.github.tekno5005.ecreader.PLUGIN_API"
 *         android:value="1" />
 * </provider>
 * ```
 *
 * ECReader eklentiyi yalnızca kullanıcı etkinleştirdikten sonra çağırır. Eklenti kendi
 * sürecinde çalışır; ECReader'a yalnızca düz metin ve bağlantı döndürür.
 */
object PluginContract {
    const val ACTION = "io.github.tekno5005.ecreader.SOURCE_PLUGIN"
    const val META_API = "io.github.tekno5005.ecreader.PLUGIN_API"
    const val API_VERSION = 1

    const val METHOD_INFO = "info"
    const val METHOD_SEARCH = "search"
    const val METHOD_NOVEL = "novel"
    const val METHOD_CHAPTER = "chapter"

    const val EXTRA_PAGE = "page"
    const val KEY_JSON = "json"
    const val KEY_ERROR = "error"

    /** Binder işlem sınırı (~1 MB) için bölüm metni üst sınırı. */
    const val MAX_CHAPTER_CHARS = 300_000
}
