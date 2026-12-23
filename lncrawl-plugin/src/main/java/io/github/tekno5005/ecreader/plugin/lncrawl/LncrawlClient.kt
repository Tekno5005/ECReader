/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugin.lncrawl

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import org.json.JSONTokener
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.UnknownHostException
import javax.net.ssl.SSLException

/** Kullanıcıya gösterilecek hata. */
class LncrawlException(message: String, val code: Int = 0) : RuntimeException(message)

class Reply(val code: Int, val body: String)

fun interface Transport {
    @Throws(IOException::class)
    fun send(method: String, url: String, headers: Map<String, String>, body: String?): Reply
}

/** Yalnızca HTTPS. Yönlendirme izlenmez: giriş bilgisi başka bir adrese taşınmasın. */
class HttpsTransport : Transport {
    override fun send(method: String, url: String, headers: Map<String, String>, body: String?): Reply {
        require(url.startsWith("https://"))
        val c = URL(url).openConnection() as HttpURLConnection
        try {
            c.requestMethod = method
            c.connectTimeout = 15_000
            c.readTimeout = 45_000
            c.instanceFollowRedirects = false
            c.setRequestProperty("Accept", "application/json")
            headers.forEach { (name, value) -> c.setRequestProperty(name, value) }
            if (body != null) {
                c.doOutput = true
                c.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                c.outputStream.use { it.write(body.toByteArray()) }
            }
            val code = c.responseCode
            val stream = if (code < 400) c.inputStream else c.errorStream
            return Reply(code, stream?.bufferedReader()?.use { it.readText() }.orEmpty())
        } finally {
            // Akış sonuna kadar okunduğunda bağlantı havuzda kalır; burada kesilmez.
            if (Thread.currentThread().isInterrupted) c.disconnect()
        }
    }
}

data class Account(
    val server: String,
    val user: String,
    val password: String,
    /** Önce aranacak site, örn. "novelbuddy.me"; boşsa hepsi. */
    val site: String,
    /** Sunucunun önündeki vekil her istekte bunu ister; boşsa gönderilmez. */
    val readerKey: String = "",
)

/** Oturum anahtarının saklandığı yer. */
interface TokenStore {
    var token: String?
}

/** lncrawl v4.14 REST API'si (`lncrawl/server/api`). */
class LncrawlClient(
    val account: Account,
    private val tokens: TokenStore,
    private val transport: Transport,
) {
    /** @return yeni oturum anahtarı; saklanır da */
    fun login(): String {
        val body = JSONObject().put("email", account.user).put("password", account.password)
        val reply = send("POST", "/auth/login", null, body.toString())
        if (reply.code == 401 || reply.code == 404 && error(reply).contains("user", ignoreCase = true)) {
            throw LncrawlException("Kullanıcı adı veya şifre yanlış.", reply.code)
        }
        // Anahtar eksik veya yanlışsa vekil 404 döndürür.
        if (reply.code == 404) throw LncrawlException("Gizli anahtar veya sunucu adresi yanlış.", 404)
        val token = (parse(reply) as? JSONObject)?.optString("token").orEmpty()
        if (token.isEmpty()) throw LncrawlException(UNEXPECTED)
        tokens.token = token
        return token
    }

    fun get(path: String): JSONObject = call("GET", path, null)

    fun post(path: String, body: JSONObject? = null): JSONObject = call("POST", path, body)

    private fun call(method: String, path: String, body: JSONObject?): JSONObject {
        fun attempt(token: String) = send(method, path, token, body?.toString())
        var reply = attempt(tokens.token ?: login())
        // Süresi dolan anahtar 401 veya "Token expired" / "Invalid token" ile 403 döndürür.
        if (reply.code == 401 || reply.code == 403 && error(reply).contains("token", ignoreCase = true)) {
            reply = attempt(login())
        }
        // Bazı uçlar yalnızca true döndürür.
        return parse(reply) as? JSONObject ?: JSONObject()
    }

    private fun send(method: String, path: String, token: String?, body: String?): Reply = try {
        val headers = buildMap {
            if (account.readerKey.isNotEmpty()) put("X-Reader-Key", account.readerKey)
            if (token != null) put("Authorization", "Bearer $token")
        }
        transport.send(method, account.server + "/api" + path, headers, body)
    } catch (e: UnknownHostException) {
        throw LncrawlException("Sunucu bulunamadı. İnternet bağlantısını ve adresi denetleyin.")
    } catch (e: SocketTimeoutException) {
        throw LncrawlException("Sunucu zamanında yanıt vermedi.")
    } catch (e: SSLException) {
        throw LncrawlException("Sunucuyla güvenli bağlantı kurulamadı (sertifika sorunu olabilir).")
    } catch (e: IOException) {
        throw LncrawlException("Sunucuya bağlanılamadı.")
    }

    private fun parse(reply: Reply): Any? {
        when (reply.code) {
            in 200..299 -> Unit
            in 300..399 -> throw LncrawlException("Sunucu başka bir adrese yönlendiriyor; ayarlara son adresi yazın.", reply.code)
            404 -> throw LncrawlException(
                error(reply).let {
                    if (it.isEmpty()) "Sunucu isteği tanımadı (404). Gizli anahtar değişmiş veya bu işlem sunucuda kapalı olabilir."
                    else "Sunucuda bulunamadı: $it"
                },
                404,
            )
            429 -> throw LncrawlException("Sunucudaki iş sınırı dolu. Biraz sonra yeniden deneyin.", 429)
            502, 503, 504 -> throw LncrawlException("lncrawl sunucusu şu an çalışmıyor (${reply.code}).", reply.code)
            else -> throw LncrawlException("Sunucu hatası ${reply.code}: ${error(reply).ifEmpty { "bilinmiyor" }}", reply.code)
        }
        return try {
            JSONTokener(reply.body).nextValue()
                .also { if (it is String) throw LncrawlException(UNEXPECTED) }
        } catch (e: JSONException) {
            throw LncrawlException(UNEXPECTED)
        }
    }

    /** Hata gövdesi: {"error": "...", "detail": "..."} */
    private fun error(reply: Reply): String = try {
        val o = JSONObject(reply.body)
        listOf("error", "detail").mapNotNull { key ->
            o.opt(key)?.takeIf { it is String && it.isNotEmpty() }?.toString()
        }.joinToString(" - ").take(200)
    } catch (e: JSONException) {
        ""
    }

    private companion object {
        const val UNEXPECTED = "Bu adresten lncrawl yanıtı gelmedi. Sunucu adresini denetleyin."
    }
}

internal fun JSONObject.text(name: String): String? =
    if (isNull(name)) null else optString(name).takeIf { it.isNotBlank() }

internal fun JSONArray?.objects(): List<JSONObject> =
    if (this == null) emptyList() else (0 until length()).mapNotNull { optJSONObject(it) }
