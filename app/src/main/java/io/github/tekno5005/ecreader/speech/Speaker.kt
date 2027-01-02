/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.speech

import android.media.AudioAttributes

/** Okumanın başlayamama nedeni; mesajı kullanıcıya gösterilir. [missingVoice]: telefona ses yüklemek çözebilir. */
class SpeechException(message: String, val missingVoice: Boolean = false) : Exception(message)

/** Verilen metinleri sırayla seslendirir. Ana iş parçacığında kullanılır, bildirimleri de oradadır. */
internal interface Speaker {
    /** Konuşmaların ayrı sesi var; yoksa cümleler bölünmeden verilir. */
    val splitsDialogue: Boolean

    /** [part]'ı sıranın sonuna ekler. */
    fun say(id: String, part: SpeechPart)

    /** Sesi keser ve sırayı boşaltır. */
    fun stop()

    /** Bundan sonra eklenecek metinlerin hızı. */
    fun setSpeed(speed: Float)

    fun close()

    interface Listener {
        fun onStart(id: String)
        fun onDone(id: String)

        /** @param reason okumayı durduran sorun; null = yalnızca bu metin okunamadı */
        fun onError(id: String, reason: String? = null)
    }
}

internal val SPEECH_AUDIO: AudioAttributes = AudioAttributes.Builder()
    .setUsage(AudioAttributes.USAGE_MEDIA)
    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
    .build()
