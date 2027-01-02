/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.online

import android.util.AtomicFile
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URI
import java.net.URISyntaxException
import java.net.URL

/** Kullanıcının girdiği servisin sorunu; mesajı kullanıcıya gösterilir. */
class ApiException(message: String, cause: Throwable? = null) : Exception(message, cause)

/**
 * Kullanıcının girdiği servisin bilgileri, anahtarıyla. [folder] noBackupFilesDir'dir: Android'in yedeğine ve telefon
 * aktarımına girmez, eşitleme ve klasör yedeği de onu okumaz.
 */
class ApiStore<T : Any>(folder: File, name: String, private val toJson: (T) -> JSONObject, private val fromJson: (JSONObject) -> T) {
    private val file = AtomicFile(File(folder, name))
    private val changes = MutableStateFlow(0)

    /** Girilmemişse null. */
    val saved: Flow<T?> = changes.map {
        val bytes = try {
            file.readFully()
        } catch (e: FileNotFoundException) {
            null
        }
        bytes?.let { fromJson(JSONObject(it.decodeToString())) }
    }.flowOn(Dispatchers.IO)

    suspend fun save(api: T) {
        withContext(Dispatchers.IO) {
            val out = file.startWrite()
            out.write(toJson(api).toString().toByteArray())
            file.finishWrite(out)
        }
        changes.update { it + 1 }
    }

    suspend fun remove() {
        withContext(Dispatchers.IO) { file.delete() }
        changes.update { it + 1 }
    }
}

/** @param type Content-Type; yoksa boş */
internal class ApiAnswer(val bytes: ByteArray, val type: String)

/** Kullanıcının servislerine ortak istek ve denetimler. */
internal object UserApi {
    private const val MAX_REASON = 300

    /** @return sonunda / olmayan https adresi */
    fun checkAddress(address: String): String {
        val uri = try {
            URI(address.trim().trimEnd('/'))
        } catch (e: URISyntaxException) {
            throw ApiException(string(R.string.translation_address_invalid), e)
        }
        if (uri.scheme != "https" || uri.host == null || uri.query != null) {
            throw ApiException(string(R.string.translation_address_invalid))
        }
        return uri.toString()
    }

    fun checkKey(key: String): String {
        val clean = key.trim()
        // Başlığa yazılamayan karakter; yanlış yapıştırılmış anahtar.
        if (clean.any { it !in '!'..'~' }) throw ApiException(string(R.string.translation_key_invalid))
        return clean
    }

    /**
     * İş parçacığını bekletir.
     *
     * @param failed beklenmeyen HTTP kodunun yazısı
     * @throws ApiException
     */
    fun post(url: String, body: JSONObject, authorization: String?, failed: Int): ApiAnswer {
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = "POST"
            c.connectTimeout = 10_000
            // Dil ve ses modelleri uzun metinde yavaştır.
            c.readTimeout = 60_000
            // Anahtar ve metin, yazılan adresten başka yere gitmesin.
            c.instanceFollowRedirects = false
            c.doOutput = true
            // Varsayılan değer telefonun modelini de yazar.
            c.setRequestProperty("User-Agent", "ECReader")
            c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
            authorization?.let { c.setRequestProperty("Authorization", it) }
            c.outputStream.use { it.write(body.toString().toByteArray()) }
            val code = c.responseCode
            if (code == 200) return ApiAnswer(c.inputStream.use { it.readBytes() }, c.contentType.orEmpty())
            throw failure(code, c.errorStream?.use { it.readBytes() }?.decodeToString().orEmpty(), failed)
        } catch (e: IOException) {
            throw ApiException(string(R.string.translation_unreachable, URL(url).host), e)
        } finally {
            c.disconnect()
        }
    }

    private fun failure(code: Int, answer: String, failed: Int) = ApiException(
        when (code) {
            401, 403 -> string(R.string.translation_key_rejected)
            // 402: bakiye bitti; 456: DeepL'in aylık sınırı
            402, 429, 456 -> string(R.string.translation_limit)
            else -> string(failed, code)
        } + reason(answer)?.let { "\n$it" }.orEmpty(),
    )

    /** Servisin kendi açıklaması: {"error": {"message": …}}, {"message": …} ya da {"error": …}. */
    private fun reason(answer: String): String? {
        val json = try {
            JSONObject(answer)
        } catch (e: JSONException) {
            return null
        }
        val text = json.optJSONObject("error")?.opt("message") ?: json.opt("message") ?: json.opt("error")
        return (text as? String)?.take(MAX_REASON)?.ifBlank { null }
    }
}
