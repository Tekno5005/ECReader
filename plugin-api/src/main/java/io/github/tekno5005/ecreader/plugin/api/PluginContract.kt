/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: Apache-2.0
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
 * sürecinde çalışır; ECReader'a yalnızca düz metin, bağlantı ve resim döndürür.
 */
object PluginContract {
    const val ACTION = "io.github.tekno5005.ecreader.SOURCE_PLUGIN"
    const val META_API = "io.github.tekno5005.ecreader.PLUGIN_API"
    const val API_VERSION = 1

    /** Eklentiyi çağıran uygulama. */
    const val ECREADER_PACKAGE = "io.github.tekno5005.ecreader.deneme"

    /**
     * İsteğe bağlı ayar ekranı: eklenti bu eylemi karşılayan, dışa açık bir Activity tanımlarsa
     * ECReader kaynak ekranında ayar düğmesi gösterir.
     */
    const val ACTION_SETTINGS = "io.github.tekno5005.ecreader.PLUGIN_SETTINGS"

    const val METHOD_INFO = "info"
    const val METHOD_SEARCH = "search"
    const val METHOD_NOVEL = "novel"
    const val METHOD_CHAPTER = "chapter"
    /** İsteğe bağlı; arg: JSON adres dizisi. Bkz. [SourcePluginProvider.details]. */
    const val METHOD_DETAILS = "details"
    /** Çevrimdışı okuma için toplu indirme; arg: JSON adres dizisi. Bkz. [SourcePluginProvider.download]. */
    const val METHOD_DOWNLOAD = "download"
    /** İsteğe bağlı; yanıt [KEY_BYTES] içinde küçültülmüş resimdir. */
    const val METHOD_COVER = "cover"

    /** İsteğe bağlı; resimli bölüm. Boş arg hazırlamayı durdurur. Bkz. [SourcePluginProvider.images]. */
    const val METHOD_IMAGES = "images"
    /** Hazır bölümün dosyası `content://<authority>/images/<ad>` adresinden salt okunur açılır. */
    const val PATH_IMAGES = "images"

    const val EXTRA_PAGE = "page"
    /** search: seçili [FilterOption.id] değerleri (String dizisi). */
    const val EXTRA_FILTERS = "filters"
    /** download: true ise kaynaktaki eski kopya kullanılmaz. */
    const val EXTRA_FRESH = "fresh"
    /** novel: true ise bölüm listesi kaynaktan yeniden alınır. */
    const val EXTRA_REFRESH = "refresh"
    /** Çağıran, [KEY_JSON_GZIP] yanıtını okuyabiliyor. */
    const val EXTRA_ACCEPT_GZIP = "acceptGzip"
    const val KEY_JSON = "json"
    /** Uzun yanıtlar (binlerce bölüm) binder sınırını aşmasın diye gzip edilmiş UTF-8 JSON. */
    const val KEY_JSON_GZIP = "jsonGzip"
    const val GZIP_THRESHOLD_CHARS = 50_000
    const val KEY_BYTES = "bytes"
    const val KEY_ERROR = "error"

    /** Kapaklar en çok bu genişlikte (piksel) gönderilir. */
    const val COVER_WIDTH = 360

    /** Binder işlem sınırı (~1 MB) için bölüm metni üst sınırı. */
    const val MAX_CHAPTER_CHARS = 300_000

    /** Bir toplu indirme yanıtındaki toplam metin; kalanı ECReader yeniden ister. */
    const val MAX_DOWNLOAD_CHARS = 600_000
}
