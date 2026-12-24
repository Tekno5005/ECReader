/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugin.lncrawl

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Hesap bilgileri ve oturum anahtarı. Android Keystore'da üretilen ve telefondan çıkarılamayan
 * bir anahtarla (AES-GCM) şifrelenip eklentinin özel alanında saklanır; yedeklere girmez.
 */
class AccountStore(context: Context) : TokenStore, ActiveJob, Shelf, InfoStore {
    private val infos = context.applicationContext.getSharedPreferences("infos", Context.MODE_PRIVATE)
    private val shelf = context.applicationContext.getSharedPreferences("books", Context.MODE_PRIVATE)
    private val prefs = context.applicationContext.getSharedPreferences("account", Context.MODE_PRIVATE)

    fun load(): Account? = try {
        decrypt("account")?.let {
            val o = JSONObject(it)
            Account(o.getString("server"), o.getString("user"), o.getString("password"), savedSites(o), o.optString("readerKey"))
        }
    } catch (e: JSONException) {
        null
    }

    fun save(account: Account, token: String?) {
        // Kitap kimlikleri sunucuya özeldir.
        if (load()?.server != account.server) shelf.edit().clear().apply()
        val json = JSONObject().put("server", account.server).put("user", account.user)
            .put("password", account.password).put("sites", JSONArray(account.sites))
            .put("readerKey", account.readerKey)
        prefs.edit().clear()
            .putString("account", encrypt(json.toString()))
            .putString("token", token?.let(::encrypt))
            .putInt("revision", revision + 1)
            .apply()
    }

    /** 0.1.0'da tek site saklanırdı ("site"). */
    private fun savedSites(o: JSONObject): List<String> {
        val sites = o.optJSONArray("sites") ?: return listOfNotNull(o.text("site"))
        return (0 until sites.length()).map(sites::getString)
    }

    fun clear() {
        shelf.edit().clear().apply()
        infos.edit().clear().apply()
        prefs.edit().clear().putInt("revision", revision + 1).apply()
        try {
            KeyStore.getInstance(KEYSTORE).apply { load(null) }.deleteEntry(ALIAS)
        } catch (e: GeneralSecurityException) {
            // Şifreli veri silindi; kullanılmayan anahtarın kalması sorun değil.
        }
    }

    /** Ayarlar her değiştiğinde artar. */
    val revision: Int get() = prefs.getInt("revision", 0)

    override var token: String?
        get() = decrypt("token")
        set(value) = prefs.edit().putString("token", value?.let(::encrypt)).apply()

    override var id: String?
        get() = prefs.getString("job", null)
        set(value) = prefs.edit().putString("job", value).apply()

    override fun books(): List<Book> = shelf.all.values.mapNotNull { value ->
        try {
            val o = JSONObject(value as String)
            o.getLong("at") to
                Book(o.getString("url"), o.getString("id"), o.getString("title"), o.text("author"), o.getInt("chapters"))
        } catch (e: JSONException) {
            null
        }
    }.sortedByDescending { it.first }.map { it.second }

    override fun put(book: Book) {
        val json = JSONObject().put("url", book.url).put("id", book.id).put("title", book.title)
            .put("author", book.author).put("chapters", book.chapters).put("at", System.currentTimeMillis())
        shelf.edit().putString(book.url, json.toString()).apply()
    }

    override fun info(url: String): NovelInfo? = try {
        infos.getString(url, null)?.let {
            val o = JSONObject(it)
            NovelInfo(o.text("author"), o.text("description"), o.text("cover"), o.optInt("chapters"))
        }
    } catch (e: JSONException) {
        null
    }

    override fun putInfo(url: String, info: NovelInfo) {
        val edit = infos.edit()
        val all = infos.all
        if (all.size >= MAX_INFOS) {
            all.entries.sortedBy { (_, v) -> Regex("\"at\":(\\d+)").find(v.toString())?.groupValues?.get(1)?.toLong() ?: 0 }
                .take(MAX_INFOS / 4).forEach { edit.remove(it.key) }
        }
        val json = JSONObject().put("author", info.author).put("description", info.description)
            .put("cover", info.coverUrl).put("chapters", info.chapters).put("at", System.currentTimeMillis())
        edit.putString(url, json.toString()).apply()
    }

    private fun key(): SecretKey {
        val store = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (store.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val spec = KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
            .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
            .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
            .setKeySize(256)
            .build()
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE).apply { init(spec) }.generateKey()
    }

    private fun encrypt(text: String): String {
        val cipher = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, key()) }
        return Base64.encodeToString(cipher.iv + cipher.doFinal(text.toByteArray()), Base64.NO_WRAP)
    }

    /** Anahtar kaybolmuşsa (ör. telefon sıfırlaması) bilgiler yok sayılır, yeniden girilir. */
    private fun decrypt(name: String): String? {
        val data = prefs.getString(name, null) ?: return null
        return try {
            val bytes = Base64.decode(data, Base64.NO_WRAP)
            val cipher = Cipher.getInstance(TRANSFORMATION)
            cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes, 0, IV_BYTES))
            String(cipher.doFinal(bytes, IV_BYTES, bytes.size - IV_BYTES))
        } catch (e: GeneralSecurityException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "lncrawl-account"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val IV_BYTES = 12
        const val MAX_INFOS = 400
    }
}
