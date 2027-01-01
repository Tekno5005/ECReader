/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.language

import android.app.LocaleManager
import android.content.ComponentCallbacks
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.LocaleList
import androidx.annotation.PluralsRes
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.neverEqualPolicy
import androidx.compose.runtime.setValue
import io.github.tekno5005.ecreader.BuildConfig
import java.util.Locale

/**
 * Arayüzün yazısı, gösterilen dilde. Ekranda da arka planda da yazı bununla okunur; Compose içinde okunan yazı dil değişince
 * kendiliğinden yenilenir, Activity yeniden kurulmaz ve açık kitap yerinde kalır.
 */
fun string(@StringRes id: Int, vararg args: Any?): String = with(AppLanguage.context.resources) {
    // Argümansız yazıdaki % işareti biçim sanılmasın.
    if (args.isEmpty()) getString(id) else getString(id, *args)
}

/** [string] gibi; yazı [count] sayısına göre tekil ya da çoğuldur. */
fun plural(@PluralsRes id: Int, count: Int, vararg args: Any?): String =
    AppLanguage.context.resources.getQuantityString(id, count, *args)

/**
 * Arayüz dili. Android 13'ten beri seçimi sistem saklar ve uygulamanın kaynaklarına kendisi uygular (telefonun ayarlarından da
 * değiştirilebilir); öncesinde seçim burada saklanır ve yazılar o dile ayarlanmış bir bağlamdan okunur.
 */
object AppLanguage {
    /** Çevirisi olan diller; listeyi app/build.gradle.kts klasörlerden çıkarır. İlki, cihazın dilinde çeviri yoksa gösterilendir. */
    val all: List<String> = BuildConfig.LANGUAGES.split(',')

    private const val PREFS = "language"
    private const val KEY = "language"

    private lateinit var app: Context

    /** [context]'in kurulduğu sıradaki cihaz ya da uygulama dilleri. */
    private var locales: LocaleList? = null

    private val shown = mutableStateOf<Context?>(null, neverEqualPolicy())

    /** Yazıların okunduğu bağlam. */
    val context: Context get() = checkNotNull(shown.value)

    /** [all] içinden seçilen; null = cihazın dili. */
    var selected: String? by mutableStateOf(null)
        private set

    /** Uygulamanın kabı kurulurken, her yazıdan önce çağrılır. */
    fun start(context: Context) {
        app = context
        refresh(context.resources.configuration)
        context.registerComponentCallbacks(object : ComponentCallbacks {
            override fun onConfigurationChanged(newConfig: Configuration) {
                if (newConfig.locales != locales) refresh(newConfig)
            }

            @Deprecated("Deprecated in Java")
            override fun onLowMemory() = Unit
        })
    }

    /** @param language [all] içinden; null = cihazın dili */
    fun select(language: String?) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            app.getSystemService(LocaleManager::class.java).applicationLocales = LocaleList.forLanguageTags(language.orEmpty())
        } else {
            app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, language).apply()
        }
        refresh(app.resources.configuration)
    }

    private fun refresh(configuration: Configuration) {
        locales = configuration.locales
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            selected = supported(app.getSystemService(LocaleManager::class.java).applicationLocales.toLanguageTags())
            shown.value = app
        } else {
            val language = supported(app.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null).orEmpty())
            selected = language
            shown.value = if (language == null) app else {
                app.createConfigurationContext(Configuration().apply { setLocale(Locale.forLanguageTag(language)) })
            }
        }
    }

    /** Telefonun ayarlarında bölgesiyle seçilen dil ("en-GB") de [all] içindekine bağlanır. */
    private fun supported(tags: String): String? =
        if (tags.isEmpty()) null else Locale.lookup(Locale.LanguageRange.parse(tags), all.map(Locale::forLanguageTag))?.toLanguageTag()

    /** Dilin kendi dilindeki adı. */
    fun nameOf(language: String): String {
        val locale = Locale.forLanguageTag(language)
        return locale.getDisplayName(locale).replaceFirstChar { it.titlecase(locale) }
    }

    /** Tarihlerin ve sayıların yazılışı: gösterilen dil; cihaz da o dildeyse cihazın bölgesiyle. */
    val locale: Locale
        get() {
            val wanted = context.resources.configuration.locales
            val languages = all.map { Locale.forLanguageTag(it).language }
            return (0 until wanted.size()).map(wanted::get).firstOrNull { it.language in languages } ?: Locale.forLanguageTag(all.first())
        }

    /** Cihazın dili; kitabın içeriğiyle ilgili işler arayüz diline bağlı değildir. */
    val device: Locale
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            app.getSystemService(LocaleManager::class.java).systemLocales[0]
        } else {
            Locale.getDefault()
        }
}
