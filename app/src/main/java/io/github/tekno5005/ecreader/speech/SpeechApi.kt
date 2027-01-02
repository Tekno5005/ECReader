/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.speech

import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.online.ApiException
import io.github.tekno5005.ecreader.online.UserApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject

/**
 * Kullanıcının kendi ses servisi: OpenAI'ın /audio/speech biçimi (https://developers.openai.com/api/reference/resources/audio/subresources/speech/methods/create);
 * OpenRouter ve başka servisler de bunu sunar (https://openrouter.ai/docs/guides/overview/multimodal/tts).
 * Yalnızca kullanıcı bu sesi seçince bağlanılır. Bilerek data class değildir: [key] bir kayda ya da hata yazısına karışmasın.
 *
 * @param address sonunda / olmayan https adresi
 * @param key boş olabilir
 * @param voice servisteki ses adı; boşsa servisin varsayılanı
 * @param dialogueVoice konuşmaların sesi; boşsa [voice]
 */
class SpeechApi private constructor(val address: String, val key: String, val model: String, val voice: String, val dialogueVoice: String) {
    /**
     * [text]'in ses dosyası.
     *
     * @param voice boşsa servisin varsayılanı
     * @throws ApiException
     */
    suspend fun audio(text: String, voice: String): ByteArray = withContext(Dispatchers.IO) {
        val body = JSONObject().put("model", model).put("input", text).put("response_format", "mp3")
        if (voice.isNotEmpty()) body.put("voice", voice)
        val answer = UserApi.post("$address/audio/speech", body, if (key.isEmpty()) null else "Bearer $key", R.string.speech_api_failed)
        if (answer.bytes.isEmpty() || answer.type.startsWith("text/") || answer.type.startsWith("application/json")) {
            throw ApiException(string(R.string.speech_api_not_audio))
        }
        answer.bytes
    }

    fun toJson(): JSONObject = JSONObject()
        .put("address", address).put("key", key).put("model", model).put("voice", voice).put("dialogueVoice", dialogueVoice)

    companion object {
        const val DEFAULT_ADDRESS = "https://openrouter.ai/api/v1"

        /** @throws ApiException yazılanlar eksik ya da yanlışsa */
        fun of(address: String, key: String, model: String, voice: String, dialogueVoice: String): SpeechApi {
            val cleanAddress = UserApi.checkAddress(address)
            val cleanKey = UserApi.checkKey(key)
            if (model.isBlank()) throw ApiException(string(R.string.translation_model_missing))
            return SpeechApi(cleanAddress, cleanKey, model.trim(), voice.trim(), dialogueVoice.trim())
        }

        /** [toJson]'un yazdığı. */
        fun fromJson(json: JSONObject) = SpeechApi(
            json.getString("address"),
            json.getString("key"),
            json.getString("model"),
            json.getString("voice"),
            json.getString("dialogueVoice"),
        )
    }
}
