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
import io.github.tekno5005.ecreader.R

/**
 * Ana ekrandaki simge. Her biri AndroidManifest.xml'de bir activity-alias'tır; seçimi Android saklar, güncellemede kalır.
 *
 * @param alias manifestteki ad; yayımlandıktan sonra değişmez ve silinmez
 */
enum class AppIcon(private val alias: String, val label: String, @param:DrawableRes val icon: Int) {
    BOOK("MainActivity", "Kitap", R.mipmap.ic_launcher),
    PAGES("IconPages", "Akan sayfalar", R.mipmap.ic_icon_pages),
    ;

    private fun component(context: Context) = ComponentName(context, "io.github.tekno5005.ecreader.$alias")

    private fun isEnabled(context: Context): Boolean =
        when (val state = context.packageManager.getComponentEnabledSetting(component(context))) {
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> this == DEFAULT
            else -> state == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
        }

    private fun setEnabled(context: Context, enabled: Boolean) = context.packageManager.setComponentEnabledSetting(
        component(context),
        if (enabled) PackageManager.COMPONENT_ENABLED_STATE_ENABLED else PackageManager.COMPONENT_ENABLED_STATE_DISABLED,
        PackageManager.DONT_KILL_APP,
    )

    companion object {
        /** Manifestte açık olan tek giriş. */
        private val DEFAULT = BOOK

        fun current(context: Context): AppIcon = entries.first { it.isEnabled(context) }

        /** Önce yenisi açılır: uygulama bir an bile girişsiz kalırsa ana ekran simgesini siler. */
        fun select(context: Context, icon: AppIcon) {
            icon.setEnabled(context, true)
            entries.filter { it != icon }.forEach { it.setEnabled(context, false) }
        }
    }
}
