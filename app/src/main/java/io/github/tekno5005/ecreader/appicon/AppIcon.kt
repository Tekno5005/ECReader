/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.appicon

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string

/**
 * Ana ekrandaki simge. Girişler AndroidManifest.xml'de birer activity-alias'tır; seçimi Android saklar, güncellemede kalır.
 *
 * @param aliases manifestteki adlar, ilki seçilince açılan; yayımlandıktan sonra değişmez ve silinmez
 */
enum class AppIcon(@param:StringRes private val labelId: Int, @param:DrawableRes val icon: Int, private vararg val aliases: String) {
    PAGES(R.string.icon_pages, R.mipmap.ic_icon_pages, DEFAULT_ALIAS, "IconPages"),
    BOOK(R.string.icon_book, R.mipmap.ic_launcher, "IconBook"),
    ;

    val label: String get() = string(labelId)

    companion object {
        fun current(context: Context): AppIcon = entries.first { icon -> icon.aliases.any { isEnabled(context, it) } }

        /** Önce yenisi açılır: uygulama bir an bile girişsiz kalırsa ana ekran simgesini siler. */
        fun select(context: Context, icon: AppIcon) {
            val selected = icon.aliases.first()
            setEnabled(context, selected, true)
            entries.flatMap { it.aliases.asList() }.filter { it != selected }.forEach { setEnabled(context, it, false) }
        }
    }
}

/** Manifestte açık olan tek giriş. */
private const val DEFAULT_ALIAS = "MainActivity"

private fun component(context: Context, alias: String) = ComponentName(context, "io.github.tekno5005.ecreader.$alias")

private fun isEnabled(context: Context, alias: String): Boolean =
    when (val state = context.packageManager.getComponentEnabledSetting(component(context, alias))) {
        PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> alias == DEFAULT_ALIAS
        else -> state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
    }

private fun setEnabled(context: Context, alias: String, enabled: Boolean) = context.packageManager.setComponentEnabledSetting(
    component(context, alias),
    if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
    PackageManager.DONT_KILL_APP,
)
