/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: Apache-2.0
 */
package io.github.tekno5005.ecreader.plugin.api

/**
 * Kelime çalışma eklentisi sözleşmesi.
 *
 * Eklenti ayrı bir APK'dır ve ECReader'ın "Sözlüğüm" ekranından açılan, dışa açık bir Activity tanımlar:
 *
 * ```xml
 * <queries>
 *     <provider android:authorities="io.github.tekno5005.ecreader.vocabulary" />
 * </queries>
 *
 * <activity
 *     android:name=".StudyActivity"
 *     android:exported="true">
 *     <intent-filter>
 *         <action android:name="io.github.tekno5005.ecreader.STUDY_PLUGIN" />
 *         <category android:name="android.intent.category.DEFAULT" />
 *     </intent-filter>
 *     <meta-data
 *         android:name="io.github.tekno5005.ecreader.PLUGIN_API"
 *         android:value="1" />
 * </activity>
 * ```
 *
 * Yön kaynak eklentilerinin tersidir: eklenti ECReader'ı çağırır ([StudyClient]). ECReader yalnızca kullanıcının
 * etkinleştirdiği çalışma eklentisine yanıt verir; eklenti kelimeleri okur ve yalnızca çalışma ilerlemesini yazar.
 */
object StudyContract {
    const val ACTION = "io.github.tekno5005.ecreader.STUDY_PLUGIN"

    /** ECReader'daki sağlayıcı. */
    const val AUTHORITY = "io.github.tekno5005.ecreader.deneme.vocabulary"

    /** Yanıt [KEY_WORDS] içinde, gzip edilmiş JSON'dur. */
    const val METHOD_WORDS = "words"
    /** arg: [StudyWord.key]; [EXTRA_STATE] ve [EXTRA_LEARNED] ile. */
    const val METHOD_SAVE = "saveProgress"

    const val EXTRA_STATE = "state"
    const val EXTRA_LEARNED = "learned"
    const val KEY_WORDS = "words"

    /** Activity'yi açan intent'te [StudyColors]. */
    const val EXTRA_COLORS = "io.github.tekno5005.ecreader.COLORS"

    const val MAX_STATE_CHARS = 1_000
}
