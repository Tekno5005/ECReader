/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugin.calis

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import io.github.tekno5005.ecreader.plugin.api.StudyClient
import io.github.tekno5005.ecreader.plugin.api.StudyException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONException
import java.time.LocalDate

sealed interface StudyState {
    data object Loading : StudyState
    data class Failed(val message: String) : StudyState

    /**
     * @param left bugün kalan kartlar; ilki sorulandır
     * @param answers bkz. [StudyPlan.answers]
     * @param saving cevap kaydediliyor
     */
    data class Asking(
        val left: List<StudyCard>,
        val answers: Map<String, Grade>,
        val today: Long,
        val revealed: Boolean = false,
        val saving: Boolean = false,
    ) : StudyState {
        val card: StudyCard get() = left.first()
    }

    data class Done(val plan: StudyPlan) : StudyState
}

class StudyViewModel(app: Application) : AndroidViewModel(app) {
    private val client = StudyClient(app)
    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)

    /** Ekranda aynı anda tek iş sürer; işler sırayla biter. */
    private var busy = false

    var state by mutableStateOf<StudyState>(StudyState.Loading)
        private set

    /** Günlük yeni kelime; bu cihazın ayarıdır, eşitlenmez. */
    var newPerDay by mutableIntStateOf(prefs.getInt(KEY_NEW, DEFAULT_NEW))
        private set

    fun changeNewPerDay(count: Int) {
        newPerDay = count
        prefs.edit().putInt(KEY_NEW, count).apply()
    }

    /** Kelimeleri ECReader'dan alır. Açık kart varsa önyüzüne döner. */
    fun load() = work { today() }

    fun reveal() {
        (state as? StudyState.Asking)?.let { state = it.copy(revealed = true) }
    }

    /** Sonraki karta ancak ilerleme ECReader'a kaydedilince geçilir. */
    fun answer(grade: Grade) {
        val asking = state as? StudyState.Asking ?: return
        if (busy) return
        state = asking.copy(saving = true)
        work {
            val next = asking.card.answered(grade, asking.today)
            client.save(asking.card.word.key, next.toJson(), next.learned)
            if (asking.left.size > 1) {
                StudyState.Asking(asking.left.drop(1), asking.answers + (asking.card.word.key to grade), asking.today)
            } else {
                today()
            }
        }
    }

    private fun today(): StudyState {
        val today = LocalDate.now().toEpochDay()
        val plan = planDay(client.words(), today, newPerDay)
        return if (plan.cards.isEmpty()) StudyState.Done(plan) else StudyState.Asking(plan.cards, plan.answers, today)
    }

    private fun work(block: () -> StudyState) {
        if (busy) return
        busy = true
        viewModelScope.launch {
            state = try {
                withContext(Dispatchers.IO) { block() }
            } catch (e: StudyException) {
                StudyState.Failed(e.message.orEmpty())
            } catch (e: JSONException) {
                StudyState.Failed("ECReader'dan gelen kayıt okunamadı: ${e.message}")
            }
            busy = false
        }
    }

    companion object {
        const val DEFAULT_NEW = 5
        const val MAX_NEW = 50
        private const val KEY_NEW = "newPerDay"
    }
}
