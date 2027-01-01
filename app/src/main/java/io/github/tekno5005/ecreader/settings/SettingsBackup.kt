/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.settings

import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import org.json.JSONException
import org.json.JSONObject

/**
 * Klasör yedeğine giren bir ayar. Dosyadaki adı [key]'in adıdır.
 *
 * @param valid kayıttaki değerin geçerli hâli; bu sürümün tanımadığı ya da bozuk değerde null
 */
internal class SavedSetting<T : Any>(private val key: Preferences.Key<T>, private val valid: (Any?) -> T?) {
    fun write(prefs: Preferences, backup: JSONObject) {
        backup.put(key.name, valid(prefs[key]))
    }

    /** Yedekte olmayan ya da geçersiz olan ayar varsayılanına döner. */
    fun restore(backup: JSONObject, prefs: MutablePreferences) {
        val value = valid(backup.opt(key.name))
        if (value == null) prefs.remove(key) else prefs[key] = value
    }
}

internal inline fun <reified E : Enum<E>> savedChoice(key: Preferences.Key<String>) =
    SavedSetting(key) { value -> enumValues<E>().firstOrNull { it.name == value }?.name }

internal fun savedSwitch(key: Preferences.Key<Boolean>) = SavedSetting(key) { it as? Boolean }

internal fun savedNumber(key: Preferences.Key<Double>, range: ClosedRange<Double>) =
    SavedSetting(key) { value -> (value as? Number)?.toDouble()?.takeIf { it in range } }

/** @param parse metni okuyup yeniden yazar; okuyamazsa null ya da [JSONException] */
internal fun savedText(key: Preferences.Key<String>, parse: (String) -> String?) = SavedSetting(key) { value ->
    try {
        (value as? String)?.let(parse)
    } catch (e: JSONException) {
        null
    }
}
