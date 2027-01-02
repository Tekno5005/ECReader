/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.speech

import android.media.MediaDataSource
import android.media.MediaPlayer
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.online.ApiException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Kullanıcının servisinden gelen sesle okur. Sıradaki metinler, aralarında boşluk kalmasın diye okunan bitmeden istenir.
 *
 * @param scope ana iş parçacığında çalışır, içindeki bir işin hatası onu kapatmaz
 */
internal class ApiSpeaker(private val api: SpeechApi, private val scope: CoroutineScope, private val listener: Speaker.Listener) : Speaker {
    private class Line(val id: String, val request: Request)
    private data class Request(val text: String, val voice: String)

    private var lines = Channel<Line>(Channel.UNLIMITED)
    private var work: Job? = null
    private var speed = 1f

    /** Son istenen sesler: duraklatıp sürdürünce ya da bir cümle geri dönünce servise yeniden ödenmesin. */
    private val clips = LinkedHashMap<Request, Deferred<ByteArray>>(KEPT, 0.75f, true)

    override val splitsDialogue = api.dialogueVoice.isNotEmpty() && api.dialogueVoice != api.voice

    override fun say(id: String, part: SpeechPart) {
        if (work == null) start()
        val voice = if (part.dialogue) api.dialogueVoice.ifEmpty { api.voice } else api.voice
        lines.trySend(Line(id, Request(part.text, voice)))
    }

    override fun stop() {
        work?.cancel()
        work = null
    }

    override fun setSpeed(speed: Float) {
        this.speed = speed
    }

    override fun close() {
        stop()
        clips.values.forEach { it.cancel() }
        clips.clear()
    }

    private fun start() {
        val waiting = Channel<Line>(Channel.UNLIMITED)
        lines = waiting
        work = scope.launch {
            val ready = Channel<Pair<Line, Deferred<ByteArray>>>(Channel.UNLIMITED)
            launch {
                for (line in waiting) {
                    val clip = clipOf(line.request)
                    ready.send(line to clip)
                    // Aynı anda tek istek; biri olmadıysa sonrakiler de istenmez.
                    clip.join()
                    if (clip.isCancelled) break
                }
            }
            for ((line, clip) in ready) {
                val audio = try {
                    clip.await()
                } catch (e: ApiException) {
                    listener.onError(line.id, e.message)
                    continue
                }
                if (play(audio, onStart = { listener.onStart(line.id) })) {
                    listener.onDone(line.id)
                } else {
                    listener.onError(line.id, string(R.string.speech_api_not_audio))
                }
            }
        }
    }

    private fun clipOf(request: Request): Deferred<ByteArray> {
        clips[request]?.takeIf { !it.isCancelled }?.let { return it }
        val clip = scope.async { api.audio(request.text, request.voice) }
        clips[request] = clip
        if (clips.size > KEPT) clips.remove(clips.keys.first())
        return clip
    }

    /** @return ses çalınamadıysa false */
    private suspend fun play(audio: ByteArray, onStart: () -> Unit): Boolean = suspendCancellableCoroutine { done ->
        val player = MediaPlayer()
        done.invokeOnCancellation { player.release() }
        fun finish(played: Boolean) {
            player.release()
            done.resume(played)
        }
        player.setAudioAttributes(SPEECH_AUDIO)
        player.setDataSource(Bytes(audio))
        player.setOnPreparedListener {
            it.playbackParams = it.playbackParams.setSpeed(speed)
            it.start()
            onStart()
        }
        player.setOnCompletionListener { finish(played = true) }
        player.setOnErrorListener { _, _, _ ->
            finish(played = false)
            true
        }
        player.prepareAsync()
    }

    private class Bytes(private val bytes: ByteArray) : MediaDataSource() {
        override fun getSize(): Long = bytes.size.toLong()

        override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
            if (position >= bytes.size) return -1
            val count = minOf(size, bytes.size - position.toInt())
            bytes.copyInto(buffer, offset, position.toInt(), position.toInt() + count)
            return count
        }

        override fun close() = Unit
    }

    private companion object {
        const val KEPT = 8
    }
}
