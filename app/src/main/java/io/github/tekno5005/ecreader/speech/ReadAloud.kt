/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.speech

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import androidx.core.content.ContextCompat
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.convert.TxtParser
import io.github.tekno5005.ecreader.language.AppLanguage
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.settings.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/** Okunan parça; [place] okuyucunun metindeki yeri bulması içindir. */
class Sentence(val text: String, val place: Any, val startsParagraph: Boolean) {
    /** Anlatı ve konuşma parçaları; birim yüklenince [Dialogue] ayırır. */
    internal var parts: List<SpeechPart> = listOf(SpeechPart(text, dialogue = false))
}

/** Seslendirilen kitap. Birim: EPUB'da ve web romanda bölüm, PDF'te sayfa. */
interface SpeechSource {
    /** Hangi ekranın okuması olduğunu belirler. */
    val key: String
    val title: String

    /** Kütüphanedeki kitabın numarası; kendi penceresi olabilir. Web romanda null. */
    val bookId: Long?
    val locale: Locale?
    val unitCount: Int

    suspend fun sentences(unit: Int): List<Sentence>

    /** Ekran görünmezken okunan yer; görünürken konumu okuyucu kaydeder. */
    fun save(unit: Int, sentence: Sentence) = Unit
}

class Spoken(val unit: Int, val index: Int, val sentence: Sentence)

data class SpeechState(
    val key: String,
    val title: String,
    val bookId: Long?,
    val playing: Boolean,
    val current: Spoken? = null,
    /** Okunan metnin dili (bkz. [languageCode]); ses hazırlanana kadar null. */
    val language: String? = null,
    /** Okuma bir sorunla durduysa. */
    val message: String? = null,
    val missingVoice: Boolean = false,
)

/** Dinletilen örnek. [message]: çalınamadıysa nedeni. */
class VoicePreview(val choice: VoiceChoice, val message: String? = null)

/**
 * Kitabı Android'in metin okuma motorlarıyla seslendirir. Kitabın metni, kullanıcı internet seslerine izin verip
 * böyle bir ses ya da kendi ses servisini seçmedikçe cihazdan çıkmaz.
 *
 * Bütün durum ana iş parçacığındadır. Ekran kapalıyken [ReadAloudService] süreci ayakta tutar.
 */
class ReadAloud(private val context: Context, private val settings: SettingsRepository, val voices: Voices) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val main = Handler(Looper.getMainLooper())
    private val audio = context.getSystemService(AudioManager::class.java)
    private val wakeLock = context.getSystemService(PowerManager::class.java)
        .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "ECReader:okuma").apply { setReferenceCounted(false) }

    private val _state = MutableStateFlow<SpeechState?>(null)
    val state: StateFlow<SpeechState?> = _state

    /** Ekrandaki okuyucuların [SpeechSource.key]'leri; okunan kitabınki yoksa konumu okuma kaydeder. */
    val viewers = mutableListOf<String>()

    private var source: SpeechSource? = null
    private var speaker: Speaker? = null
    private val units = HashMap<Int, List<Sentence>>()

    // Motora verilmiş, bitmemiş parçalar (sırayla).
    private val queued = LinkedHashMap<String, Spoken>()
    private var last: Spoken? = null
    private var ended = false
    private var endMessage: String? = null
    private var sequence = 0
    private var errors = 0

    private var startJob: Job? = null
    private var feedJob: Job? = null
    private var seekJob: Job? = null
    private var idleJob: Job? = null

    /** [pick], birimdeki başlangıç cümlesini seçer; liste sonunu verirse sonraki birimden başlanır. */
    fun start(source: SpeechSource, unit: Int, pick: (List<Sentence>) -> Int) {
        stop()
        this.source = source
        _state.value = SpeechState(source.key, source.title, source.bookId, playing = true)
        ReadAloudService.start(context)
        startJob = scope.launch {
            try {
                val list = load(unit)
                val index = if (list.isEmpty()) 0 else pick(list).coerceIn(0, list.size)
                val from = list.getOrNull(index)?.let { Spoken(unit, index, it) } ?: firstAfter(unit)
                if (from == null) {
                    fail(string(R.string.speech_no_text))
                    return@launch
                }
                _state.value = _state.value?.copy(current = from)
                begin(from)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(e.message ?: string(R.string.speech_text_unreadable))
            }
        }
    }

    fun toggle() {
        if (_state.value?.playing == true) pause() else resume()
    }

    fun pause() {
        val s = _state.value ?: return
        halt()
        dropFocus()
        _state.value = s.copy(playing = false)
        closeWhenIdle()
    }

    fun resume() {
        val s = _state.value ?: return
        if (s.playing) return
        stopPreview()
        // Henüz hazırlanıyor; hazır olunca kendisi başlar.
        if (startJob?.isActive == true && s.message == null) {
            idleJob?.cancel()
            _state.value = s.copy(playing = true)
            return
        }
        val from = s.current ?: return
        _state.value = s.copy(playing = true, message = null, missingVoice = false)
        ReadAloudService.start(context)
        startJob = scope.launch { begin(from) }
    }

    /** Ses hazırlanırken okuma duraklatılmış ya da başka cümleye geçilmiş olabilir. */
    private suspend fun begin(from: Spoken) {
        if (!prepare(from)) return
        val s = _state.value ?: return
        if (s.playing) play(s.current ?: from)
    }

    fun next() = seek { nextOf(it) }

    fun previous() = seek { previousOf(it) }

    private fun seek(target: suspend (Spoken) -> Spoken?) {
        val from = _state.value?.current ?: return
        seekJob?.cancel()
        seekJob = scope.launch {
            val to = try {
                target(from)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            } ?: return@launch
            val s = _state.value ?: return@launch
            if (s.playing && speaker != null) play(to) else _state.value = s.copy(current = to)
        }
    }

    fun setSpeed(speed: Double) {
        scope.launch {
            settings.setSpeechSpeed(speed)
            speaker?.setSpeed(speed.toFloat())
            val s = _state.value ?: return@launch
            // Hız yalnızca yeni parçalara uygulanır; okunan cümle yeni hızla baştan alınır.
            if (s.playing && speaker != null) s.current?.let(::play)
        }
    }

    /** [language] dilinin sesini değiştirir; süren okuma bulunduğu cümleden yeni sesle devam eder. */
    fun selectVoice(language: String, choice: VoiceChoice) {
        scope.launch {
            voices.select(language, choice)
            if (_state.value?.language == language) reopen()
        }
    }

    /** [language] dilinde konuşmaların sesi; null = anlatıcınınki. */
    fun selectDialogueVoice(language: String, voice: VoiceChoice.Device?) {
        scope.launch {
            voices.selectDialogue(language, voice)
            if (_state.value?.language == language) reopen()
        }
    }

    /** İnternet seslerini açar ya da kapatır; kapanınca öyle bir sesle süren okuma durur. */
    fun allowNetworkVoices(on: Boolean) {
        scope.launch {
            voices.allowNetwork(on)
            if (!on) reopen()
        }
    }

    /** Kullanıcının ses servisini kaydeder ([api] null ise siler); onunla süren okuma yeni hâliyle devam eder. */
    fun saveApi(api: SpeechApi?) {
        scope.launch {
            if (api == null) voices.removeApi() else voices.saveApi(api)
            if (speaker is ApiSpeaker) reopen()
        }
    }

    private fun reopen() {
        val s = _state.value ?: return
        halt()
        closeSpeaker()
        val from = s.current ?: return
        // Hazırlanan eski ses de bırakılır; duraklatılmış okuma yenisini sürdürülünce açar.
        startJob?.cancel()
        if (s.playing) {
            startJob = scope.launch { begin(from) }
        } else {
            _state.value = s.copy(message = null, missingVoice = false)
        }
    }

    /** Yalnızca [key] okunuyorsa kapatır; ekran kapanırken başka kitabın okuması durmasın. */
    fun stop(key: String) {
        if (_state.value?.key == key) stop()
    }

    fun stop() {
        stopPreview()
        startJob?.cancel()
        seekJob?.cancel()
        idleJob?.cancel()
        halt()
        dropFocus()
        closeSpeaker()
        source = null
        units.clear()
        _state.value = null
    }

    // ---------------------------------------------------------------- okuma

    private fun play(from: Spoken) {
        halt()
        idleJob?.cancel()
        if (!takeFocus()) {
            _state.value = _state.value?.copy(playing = false)
            closeWhenIdle()
            return
        }
        ended = false
        endMessage = null
        errors = 0
        last = from
        wakeLock.acquire(WAKE_MS)
        _state.value = _state.value?.copy(playing = true, current = from)
        speak(from)
        feed()
    }

    /** Sesi keser; motordan gelecek eski bildirimler artık [queued] içinde bulunmaz. */
    private fun halt() {
        feedJob?.cancel()
        queued.clear()
        speaker?.stop()
        if (wakeLock.isHeld) wakeLock.release()
    }

    private fun speak(item: Spoken) {
        val speaker = speaker ?: return
        val parts = if (speaker.splitsDialogue) item.sentence.parts else listOf(SpeechPart(item.sentence.text, dialogue = false))
        for (part in parts) {
            val id = "s${sequence++}"
            queued[id] = item
            speaker.say(id, part)
        }
    }

    /** Cümleler arasında boşluk kalmasın diye motorda hep birkaç cümle hazır bekler. */
    private fun feed() {
        if (feedJob?.isActive == true) return
        feedJob = scope.launch {
            while (!ended && queued.size < AHEAD) {
                val item = try {
                    last?.let { nextOf(it) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    endMessage = e.message ?: string(R.string.speech_next_unreadable)
                    null
                }
                if (item == null) {
                    ended = true
                } else {
                    last = item
                    speak(item)
                }
            }
            if (ended && queued.isEmpty()) finish()
        }
    }

    private fun finish() {
        val message = endMessage
        if (message == null) stop() else fail(message)
    }

    private fun onStarted(id: String) {
        val item = queued[id] ?: return
        wakeLock.acquire(WAKE_MS)
        _state.value = _state.value?.copy(current = item)
        source?.let { if (it.key !in viewers) it.save(item.unit, item.sentence) }
        units.keys.retainAll { it in item.unit - 1..item.unit + 1 }
    }

    private fun onFinished(id: String, failed: Boolean) {
        if (queued.remove(id) == null) return
        // Ses çıkışı açılamadığında motor cümleyi "başladı" deyip hatayla bitirir; art arda hatalar sayılır.
        errors = if (failed) errors + 1 else 0
        if (errors >= MAX_ERRORS) {
            fail(string(R.string.speech_engine_failed))
        } else if (ended && queued.isEmpty()) {
            finish()
        } else {
            feed()
        }
    }

    private fun fail(message: String, missingVoice: Boolean = false) {
        halt()
        dropFocus()
        _state.value = _state.value?.copy(playing = false, message = message, missingVoice = missingVoice)
    }

    private suspend fun load(unit: Int): List<Sentence> =
        units[unit] ?: source?.sentences(unit).orEmpty().also { list ->
            val parts = withContext(Dispatchers.Default) { Dialogue.split(list) }
            list.forEachIndexed { i, sentence -> sentence.parts = parts[i] }
            units[unit] = list
        }

    private suspend fun nextOf(item: Spoken): Spoken? =
        load(item.unit).getOrNull(item.index + 1)?.let { Spoken(item.unit, item.index + 1, it) } ?: firstAfter(item.unit)

    private suspend fun firstAfter(unit: Int): Spoken? {
        for (u in unit + 1 until (source?.unitCount ?: 0)) load(u).firstOrNull()?.let { return Spoken(u, 0, it) }
        return null
    }

    private suspend fun previousOf(item: Spoken): Spoken? {
        if (item.index > 0) return Spoken(item.unit, item.index - 1, load(item.unit)[item.index - 1])
        for (u in item.unit - 1 downTo 0) {
            val list = load(u)
            if (list.isNotEmpty()) return Spoken(u, list.lastIndex, list.last())
        }
        return null
    }

    // ---------------------------------------------------------------- ses motoru

    /** Kitabın dilinde seçili sesi hazırlar; olmazsa nedenini bildirir. */
    private suspend fun prepare(from: Spoken): Boolean {
        if (speaker != null) return true
        val locale = languageOf(load(from.unit))
        _state.value = _state.value?.copy(language = languageCode(locale))
        try {
            speaker = voices.open(locale, scope, progress)
        } catch (e: SpeechException) {
            fail(e.message.orEmpty(), e.missingVoice)
            return false
        }
        return true
    }

    private fun closeSpeaker() {
        speaker?.close()
        speaker = null
    }

    /** Dosyadaki dil bilgisi sık sık yanlıştır; metin belirginse ona güvenilir. */
    private fun languageOf(sentences: List<Sentence>): Locale {
        val declared = source?.locale?.takeIf { it.language.isNotEmpty() && it.language != "und" }
        val guess = TxtParser.guessLanguage(sentences.asSequence().map { it.text }.take(400).joinToString(" "))
        return when {
            guess == null -> declared ?: AppLanguage.device
            declared?.language == guess -> declared
            else -> Locale.forLanguageTag(guess)
        }
    }

    private val progress = object : Speaker.Listener {
        override fun onStart(id: String) = onStarted(id)
        override fun onDone(id: String) = onFinished(id, failed = false)
        override fun onError(id: String, reason: String?) {
            if (reason == null || id !in queued) return onFinished(id, failed = true)
            // Okuma, bitmemiş ilk cümlede kalır; sürdürülünce oradan başlar.
            _state.value = _state.value?.copy(current = queued.values.first())
            fail(reason)
            // Sürdürülünce motor ve ses yeniden denetlenir.
            closeSpeaker()
        }
    }

    // ---------------------------------------------------------------- örnek dinletme

    private val _preview = MutableStateFlow<VoicePreview?>(null)
    val preview: StateFlow<VoicePreview?> = _preview
    private var previewJob: Job? = null
    private var previewSpeaker: Speaker? = null
    private var previewId = ""

    /** Sesi kısa bir örnekle dinletir; süren okumayı duraklatır. Örnek kitabın metni değildir. */
    fun preview(language: String, choice: VoiceChoice) {
        stopPreview()
        pause()
        if (!takeFocus()) return
        _preview.value = VoicePreview(choice)
        previewId = "preview${sequence++}"
        // Kesilen örneğin geç gelen bildirimi yenisini etkilemez.
        val listener = object : Speaker.Listener {
            override fun onStart(id: String) = Unit
            override fun onDone(id: String) {
                if (id == previewId) stopPreview()
            }

            override fun onError(id: String, reason: String?) {
                if (id == previewId) failPreview(choice, reason ?: string(R.string.speech_engine_failed))
            }
        }
        previewJob = scope.launch {
            try {
                val locale = localeOf(language)
                val opened = voices.open(locale, choice, dialogue = null, scope, listener)
                previewSpeaker = opened
                opened.say(previewId, SpeechPart(sampleOf(locale), dialogue = false))
            } catch (e: SpeechException) {
                failPreview(choice, e.message.orEmpty())
            }
        }
    }

    fun stopPreview() {
        _preview.value = null
        val job = previewJob ?: return
        previewJob = null
        job.cancel()
        previewSpeaker?.close()
        previewSpeaker = null
        dropFocus()
    }

    private fun failPreview(choice: VoiceChoice, message: String) {
        stopPreview()
        _preview.value = VoicePreview(choice, message)
    }

    /** Her dilde okunabilen bir metin: dilin adı ve bugünün tarihi. */
    private fun sampleOf(locale: Locale): String =
        "${locale.getDisplayLanguage(locale)}. ${DateFormat.getDateInstance(DateFormat.FULL, locale).format(Date())}."

    // ---------------------------------------------------------------- diğer seslerle uyum

    private var focused = false
    private var resumeOnGain = false

    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(SPEECH_AUDIO)
        .setWillPauseWhenDucked(true)
        .setOnAudioFocusChangeListener({ change ->
            if (change != AudioManager.AUDIOFOCUS_GAIN) stopPreview()
            when (change) {
                AudioManager.AUDIOFOCUS_GAIN -> if (resumeOnGain) {
                    resumeOnGain = false
                    resume()
                }
                AudioManager.AUDIOFOCUS_LOSS -> pause()
                // Bildirim, arama: ses geri verilince kaldığı cümleden sürer.
                else -> _state.value?.takeIf { it.playing }?.let {
                    halt()
                    resumeOnGain = true
                    _state.value = it.copy(playing = false)
                    closeWhenIdle()
                }
            }
        }, main)
        .build()

    /** Kulaklık çıkınca hoparlörden okumasın. */
    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            stopPreview()
            pause()
        }
    }

    private fun takeFocus(): Boolean {
        resumeOnGain = false
        if (focused) return true
        if (audio.requestAudioFocus(focusRequest) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return false
        focused = true
        ContextCompat.registerReceiver(
            context, noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        return true
    }

    private fun dropFocus() {
        resumeOnGain = false
        if (!focused) return
        focused = false
        audio.abandonAudioFocusRequest(focusRequest)
        context.unregisterReceiver(noisy)
    }

    /** Uzun süre duraklatılmış okuma bildirimi ve motoru açık tutmasın. */
    private fun closeWhenIdle() {
        idleJob?.cancel()
        idleJob = scope.launch {
            delay(IDLE_MS)
            stop()
        }
    }

    private companion object {
        const val AHEAD = 3
        const val MAX_ERRORS = 3
        const val WAKE_MS = 5 * 60_000L
        const val IDLE_MS = 15 * 60_000L
    }
}
