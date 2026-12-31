/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugin.calis

import io.github.tekno5005.ecreader.plugin.api.StudySentence
import io.github.tekno5005.ecreader.plugin.api.StudyWord
import org.json.JSONObject

/** Aralığı bu kadar günü geçen kelime öğrenildi sayılır; kitaplardaki alt çizgisi kalkar. */
const val LEARNED_DAYS = 90

/** Bir günde en çok, günlük yeni kelimenin bu katı kadar kart sorulur; ara verilen günlerin kartları tek güne yığılmaz. */
const val CARDS_PER_NEW_WORD = 10

/**
 * Bir kelimenin tekrar bilgisi. Günler epoch günüdür (yerel takvim). ECReader'da [toJson] biçiminde saklanır.
 *
 * @param lastGrade son cevap; eklentinin 1.0 sürümü yazmıyordu, onun kayıtlarında null
 */
data class Schedule(val memory: Memory, val firstDay: Long, val lastDay: Long, val dueDay: Long, val lastGrade: Grade?) {
    val learned: Boolean get() = dueDay - lastDay > LEARNED_DAYS

    fun toJson(): String = JSONObject()
        .put("stability", memory.stability).put("difficulty", memory.difficulty)
        .put("first", firstDay).put("last", lastDay).put("due", dueDay)
        .put("grade", lastGrade?.rating)
        .toString()

    companion object {
        fun parse(json: String): Schedule {
            val o = JSONObject(json)
            return Schedule(
                Memory(o.getDouble("stability"), o.getDouble("difficulty")),
                o.getLong("first"), o.getLong("last"), o.getLong("due"),
                if (o.has("grade")) o.getInt("grade").let { rating -> Grade.entries.first { it.rating == rating } } else null,
            )
        }
    }
}

/** @param schedule hiç çalışılmadıysa null */
class StudyCard(val word: StudyWord, val schedule: Schedule?) {

    /** Birden çok cümlesi olan kelime her gün başka bir cümleyle sorulur. */
    fun sentence(today: Long): StudySentence = word.sentences[(today % word.sentences.size).toInt()]

    /** [grade] cevabından sonraki tekrar bilgisi. */
    fun answered(grade: Grade, today: Long): Schedule {
        val memory = if (schedule == null) {
            Fsrs.first(grade)
        } else {
            // Saat ya da saat dilimi geri alındıysa gün eksiye düşmesin.
            Fsrs.next(schedule.memory, (today - schedule.lastDay).toInt().coerceAtLeast(0), grade)
        }
        return Schedule(memory, schedule?.firstDay ?: today, today, today + Fsrs.interval(memory), grade)
    }

    /** Günü geldi ya da son çalışmadan sonra yeniden sözlüğe eklendi: yani unutuldu. */
    fun isDue(today: Long): Boolean =
        schedule != null && (schedule.dueDay <= today || word.addedAt > requireNotNull(word.progress).updatedAt)
}

/** Bugünün kartları ve genel durum. */
class StudyPlan(
    val cards: List<StudyCard>,
    /** Bugün cevaplanan kelimeler ([StudyWord.key]) ve son cevapları; eşitlenen diğer cihazdakiler dahil. */
    val answers: Map<String, Grade>,
    val total: Int,
    val learned: Int,
    /** Henüz hiç sorulmamış, bugüne de girmeyen kelimeler. */
    val waiting: Int,
    /** Günlük sınıra takılıp sonraki günlere kalan tekrarlar. */
    val postponed: Int,
    /** Sıradaki tekrarın günü; yoksa null. */
    val nextDay: Long?,
    /** Türkçe karşılığı olmadığı için sorulmayanlar. */
    val untranslated: Int,
)

/** Önce günü gelen tekrarlar (en çok gecikenden başlayarak), sonra en eski eklenenden yeni kelimeler. */
fun planDay(words: List<StudyWord>, today: Long, newPerDay: Int): StudyPlan {
    val cards = words.filter { it.senses.isNotEmpty() }.map { w -> StudyCard(w, w.progress?.let { Schedule.parse(it.state) }) }
    val seen = cards.filter { it.schedule != null }
    val doneToday = seen.count { it.schedule?.lastDay == today }
    val newToday = seen.count { it.schedule?.firstDay == today }

    val due = seen.filter { it.isDue(today) }.sortedBy { it.schedule?.dueDay }
    val reviews = due.take((newPerDay * CARDS_PER_NEW_WORD - doneToday).coerceAtLeast(0))
    val fresh = cards.filter { it.schedule == null }.sortedBy { it.word.addedAt }
    val room = newPerDay * CARDS_PER_NEW_WORD - doneToday - reviews.size
    val new = fresh.take(minOf(newPerDay - newToday, room).coerceAtLeast(0))
    return StudyPlan(
        cards = reviews + new,
        answers = seen.filter { it.schedule?.lastDay == today }
            .mapNotNull { card -> card.schedule?.lastGrade?.let { card.word.key to it } }.toMap(),
        total = cards.size,
        learned = seen.count { it.schedule?.learned == true },
        waiting = fresh.size - new.size,
        postponed = due.size - reviews.size,
        nextDay = seen.mapNotNull { it.schedule?.dueDay }.filter { it > today }.minOrNull(),
        untranslated = words.size - cards.size,
    )
}
