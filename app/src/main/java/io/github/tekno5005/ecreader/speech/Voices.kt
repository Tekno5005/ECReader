/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.speech

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.speech.tts.TextToSpeech
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.online.ApiStore
import io.github.tekno5005.ecreader.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/** Bir dilin okuma sesi. */
sealed interface VoiceChoice {
    /** Telefonun metin okuma ayarındaki motor ve ses. */
    data object Automatic : VoiceChoice

    /** @param engine motorun paketi */
    data class Device(val engine: String, val name: String) : VoiceChoice

    /** Kullanıcının kendi ses servisi (bkz. [SpeechApi]). */
    data object Api : VoiceChoice

    /** Ayarlarda saklanan hâli; [Automatic] için null. Paket adında / bulunmaz. */
    val saved: String?
        get() = when (this) {
            Automatic -> null
            is Device -> "$engine/$name"
            Api -> API
        }

    companion object {
        private const val API = "api"

        fun of(saved: String?): VoiceChoice = when (saved) {
            null -> Automatic
            API -> Api
            else -> Device(saved.substringBefore('/'), saved.substringAfter('/'))
        }
    }
}

/**
 * Telefondaki bir motorun sesi.
 *
 * @param engine motorun görünen adı
 * @param network ses motorun sunucusunda üretilir; okunan metin oraya gider
 */
class DeviceVoice(val choice: VoiceChoice.Device, val engine: String, val locale: Locale, val network: Boolean) {
    /** bkz. [languageCode] */
    val language: String = languageCode(locale)
}

/** @param loading henüz açılmamış motor var */
class VoiceList(val voices: List<DeviceVoice>, val loading: Boolean)

/** Sesli okumanın sesleri ve her dil için seçilen ses. */
class Voices(private val context: Context, private val settings: SettingsRepository) {
    /** Telefondaki bütün motorların yüklü ve internet sesleri; motorlar açıldıkça gelir. */
    val available: Flow<VoiceList> = channelFlow {
        val engines = engines()
        val found = mutableMapOf<String, List<DeviceVoice>>()
        fun list() = VoiceList(engines.flatMap { (engine, _) -> found[engine].orEmpty() }, loading = found.size < engines.size)
        send(list())
        engines.forEach { (engine, label) ->
            launch {
                val voices = voicesOf(engine, label)
                found[engine] = voices
                send(list())
            }
        }
    }.flowOn(Dispatchers.Main)

    /** İnternet sesleri kullanılabilsin mi; kullanıcı açana kadar kapalıdır. */
    val network: Flow<Boolean> = settings.networkVoices

    suspend fun allowNetwork(on: Boolean) = settings.setNetworkVoices(on)

    private val store = ApiStore(context.noBackupFilesDir, "speech_api.json", SpeechApi::toJson, SpeechApi.Companion::fromJson)

    /** Kullanıcının ses servisi; girilmemişse null. */
    val api: Flow<SpeechApi?> = store.saved

    suspend fun saveApi(api: SpeechApi) = store.save(api)

    suspend fun removeApi() = store.remove()

    fun choice(language: String): Flow<VoiceChoice> = settings.speechVoice(language).map(VoiceChoice::of)

    /** Konuşmaların sesi; null = anlatıcınınki. Yalnızca [VoiceChoice.Device] seçiliyken vardır ve onunla aynı motordandır. */
    fun dialogue(language: String): Flow<VoiceChoice.Device?> =
        settings.speechDialogueVoice(language).map { VoiceChoice.of(it) as? VoiceChoice.Device }

    /** Anlatıcının motoru değişirse ya da konuşmaların sesi seçilirse konuşmalar da anlatıcının sesiyle okunur. */
    suspend fun select(language: String, choice: VoiceChoice) {
        val dialogue = dialogue(language).first()?.takeIf { it != choice && it.engine == (choice as? VoiceChoice.Device)?.engine }
        settings.setSpeechVoices(language, choice.saved, dialogue?.saved)
    }

    suspend fun selectDialogue(language: String, voice: VoiceChoice.Device?) =
        settings.setSpeechVoices(language, choice(language).first().saved, voice?.saved)

    /** [locale] için seçili seslerle okur. */
    internal suspend fun open(locale: Locale, scope: CoroutineScope, listener: Speaker.Listener): Speaker {
        val language = languageCode(locale)
        return open(locale, choice(language).first(), dialogue(language).first(), scope, listener)
    }

    /**
     * @param dialogue konuşmaların sesi; null = [choice]. [VoiceChoice.Api]'de servisin kendi ayarındadır
     * @param scope servisten gelen sesin çalındığı yer (bkz. [ApiSpeaker])
     * @throws SpeechException
     */
    internal suspend fun open(
        locale: Locale,
        choice: VoiceChoice,
        dialogue: VoiceChoice.Device?,
        scope: CoroutineScope,
        listener: Speaker.Listener,
    ): Speaker {
        val speed = settings.speechSpeed.first().toFloat()
        val speaker = if (choice == VoiceChoice.Api) {
            ApiSpeaker(api.first() ?: throw SpeechException(string(R.string.speech_api_missing)), scope, listener)
        } else {
            DeviceSpeaker.open(context, locale, choice, dialogue, network.first(), listener)
        }
        speaker.setSpeed(speed)
        return speaker
    }

    /** Motorların paketi ve görünen adı. */
    private suspend fun engines(): Map<String, String> = withContext(Dispatchers.Default) {
        val packages = context.packageManager
        packages.queryIntentServices(Intent(TextToSpeech.Engine.INTENT_ACTION_TTS_SERVICE), PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.serviceInfo }
            .associate { it.packageName to it.loadLabel(packages).toString() }
    }

    private suspend fun voicesOf(engine: String, label: String): List<DeviceVoice> {
        val tts = openEngine(context, engine) ?: return emptyList()
        try {
            return withContext(Dispatchers.Default) { tts.installedVoices() }
                .map { DeviceVoice(VoiceChoice.Device(engine, it.name), label, it.locale, it.isNetworkConnectionRequired) }
                .sortedWith(compareBy({ it.network }, { it.locale.country }, { it.choice.name }))
        } finally {
            tts.shutdown()
        }
    }
}

/** Dilin üç harfli kodu: motorlar aynı dili iki ("tr") ya da üç harfle ("tur") bildirebilir. */
internal fun languageCode(locale: Locale): String = runCatching { locale.isO3Language }.getOrDefault(locale.language)

private val shortCodes by lazy { Locale.getISOLanguages().associateBy { languageCode(Locale.forLanguageTag(it)) } }

/** [languageCode]'un dili; adı ve tarihi yazılabilsin diye varsa iki harfli koduyla. */
internal fun localeOf(language: String): Locale = Locale.forLanguageTag(shortCodes[language] ?: language)
