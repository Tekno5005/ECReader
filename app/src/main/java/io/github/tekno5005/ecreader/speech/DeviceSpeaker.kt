/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.speech

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.AppLanguage
import io.github.tekno5005.ecreader.language.string
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import java.util.Locale

/**
 * Telefondaki metin okuma motoru ve onun bir ya da iki sesi.
 *
 * @param narrator [tts]'te seçili ses; [dialogue] yoksa null olabilir
 * @param dialogue konuşmaların sesi; null = hepsi aynı sesle
 */
internal class DeviceSpeaker private constructor(
    private val tts: TextToSpeech,
    private val narrator: Voice?,
    private val dialogue: Voice?,
    private val listener: Speaker.Listener,
) : Speaker {
    private val main = Handler(Looper.getMainLooper())
    private var current = narrator
    override val splitsDialogue = dialogue != null

    init {
        tts.setOnUtteranceProgressListener(Progress())
        tts.setAudioAttributes(SPEECH_AUDIO)
    }

    override fun say(id: String, part: SpeechPart) {
        val voice = if (part.dialogue) dialogue else narrator
        // Ses, sıraya bundan sonra eklenenlere uygulanır; sıradakiler kendi sesiyle kalır.
        if (voice != null && voice != current) {
            if (tts.setVoice(voice) != TextToSpeech.SUCCESS) {
                main.post { listener.onError(id, string(R.string.voice_gone)) }
                return
            }
            current = voice
        }
        if (tts.speak(part.text, TextToSpeech.QUEUE_ADD, null, id) != TextToSpeech.SUCCESS) main.post { listener.onError(id) }
    }

    override fun stop() {
        tts.stop()
    }

    override fun setSpeed(speed: Float) {
        tts.setSpeechRate(speed)
    }

    override fun close() = tts.shutdown()

    /** Motor bunları kendi iş parçacığından bildirir. */
    private inner class Progress : UtteranceProgressListener() {
        override fun onStart(id: String) {
            main.post { listener.onStart(id) }
        }

        override fun onDone(id: String) {
            main.post { listener.onDone(id) }
        }

        @Deprecated("Deprecated in Java")
        override fun onError(id: String) {
            main.post { listener.onError(id) }
        }

        override fun onError(id: String, errorCode: Int) {
            val offline = errorCode == TextToSpeech.ERROR_NETWORK || errorCode == TextToSpeech.ERROR_NETWORK_TIMEOUT
            main.post { listener.onError(id, if (offline) string(R.string.voice_network_failed) else null) }
        }
    }

    companion object {
        /**
         * @param choice [VoiceChoice.Automatic] ya da [VoiceChoice.Device]
         * @param dialogue [choice] ile aynı motordan
         * @param network internet sesine izin var mı
         * @throws SpeechException motor ya da ses kullanılamıyorsa; yerine başka ses seçilmez
         */
        suspend fun open(
            context: Context,
            locale: Locale,
            choice: VoiceChoice,
            dialogue: VoiceChoice.Device?,
            network: Boolean,
            listener: Speaker.Listener,
        ): Speaker {
            val tts = openEngine(context, (choice as? VoiceChoice.Device)?.engine)
                ?: throw SpeechException(string(R.string.speech_no_engine), missingVoice = true)
            try {
                if (choice !is VoiceChoice.Device) {
                    chooseVoice(tts, locale)
                    return DeviceSpeaker(tts, narrator = null, dialogue = null, listener)
                }
                val narrator = find(tts, choice, network)
                if (tts.setVoice(narrator) != TextToSpeech.SUCCESS) throw SpeechException(string(R.string.voice_gone))
                return DeviceSpeaker(tts, narrator, dialogue?.let { findForDialogue(tts, it, network) }, listener)
            } catch (e: SpeechException) {
                tts.shutdown()
                throw e
            }
        }

        private fun find(tts: TextToSpeech, choice: VoiceChoice.Device, network: Boolean): Voice {
            // Seçilen motor kaldırıldıysa Android varsayılan motoru açar; onda bu ses bulunmaz.
            val voice = tts.installedVoices().firstOrNull { it.name == choice.name } ?: throw SpeechException(string(R.string.voice_gone))
            if (voice.isNetworkConnectionRequired && !network) throw SpeechException(string(R.string.voice_network_off))
            return voice
        }

        private fun findForDialogue(tts: TextToSpeech, choice: VoiceChoice.Device, network: Boolean): Voice = try {
            find(tts, choice, network)
        } catch (e: SpeechException) {
            throw SpeechException(string(R.string.dialogue_voice_unavailable))
        }

        private fun chooseVoice(tts: TextToSpeech, locale: Locale) {
            if (!chooseOfflineVoice(tts, locale)) {
                throw SpeechException(string(R.string.speech_no_voice, locale.getDisplayLanguage(AppLanguage.locale)), missingVoice = true)
            }
        }

        private fun chooseOfflineVoice(tts: TextToSpeech, locale: Locale): Boolean {
            val available = tts.setLanguage(locale) >= TextToSpeech.LANG_AVAILABLE
            // Kullanıcının sistem ayarında seçtiği ses önce gelir.
            tts.voice?.takeIf { available && it.speaks(locale) && it.offline() }?.let { return true }
            val voices = tts.voicesOrNull() ?: return available && tts.voice == null
            val best = voices.filter { it.speaks(locale) && it.offline() }
                .maxWithOrNull(compareBy<Voice>({ it.locale.country == locale.country }, { it.quality })) ?: return false
            return tts.setVoice(best) == TextToSpeech.SUCCESS
        }

        private fun Voice.offline() = !isNetworkConnectionRequired && installed()

        private fun Voice.speaks(other: Locale) = languageCode(locale) == languageCode(other)
    }
}

/** @param engine motorun paketi; null = telefonun ayarındaki motor. Kapatmak çağıranın işidir. Motor açılamazsa null. */
internal suspend fun openEngine(context: Context, engine: String?): TextToSpeech? {
    val status = CompletableDeferred<Int>()
    val tts = TextToSpeech(context, { status.complete(it) }, engine)
    val ready = try {
        status.await() == TextToSpeech.SUCCESS
    } catch (e: CancellationException) {
        tts.shutdown()
        throw e
    }
    if (ready) return tts
    tts.shutdown()
    return null
}

internal fun TextToSpeech.installedVoices(): List<Voice> = voicesOrNull().orEmpty().filter { it.installed() }

private fun TextToSpeech.voicesOrNull(): Set<Voice>? = try {
    voices
} catch (e: RuntimeException) {
    null // bazı motorlar listeyi veremez
}

private fun Voice.installed() = TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in features.orEmpty()
