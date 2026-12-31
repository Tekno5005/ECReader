/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.sync

import android.os.Build
import androidx.room.withTransaction
import io.github.tekno5005.ecreader.data.AnnotationEntity
import io.github.tekno5005.ecreader.data.AppDatabase
import io.github.tekno5005.ecreader.data.BookMarksEntity
import io.github.tekno5005.ecreader.data.PageProgress
import io.github.tekno5005.ecreader.data.ReadingPositionEntity
import io.github.tekno5005.ecreader.data.SeriesBookEntity
import io.github.tekno5005.ecreader.data.StudyProgressEntity
import io.github.tekno5005.ecreader.data.VocabularyEntity
import io.github.tekno5005.ecreader.data.putInSeries
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Eşitlenen verinin JSON'a yazılması ve başka cihazdan gelenin birleştirilmesi. Klasörle ve doğrudan eşitleme aynı
 * biçimi kullanır. Birleştirmede kayıt başına en son değişiklik kazanır.
 *
 * Eşitlenen: okuma konumları ve ilerleme (parmak izine göre), kelime defteri ve çalışma ilerlemesi, yer imleri ve
 * notlar ve vurgular (silmeler dahil), kitapların son açılma zamanı, seriler. Kitap dosyalarının kendisi eşitlenmez.
 */
class SyncData(private val db: AppDatabase) {
    // --- Dışa aktarma ---

    suspend fun export(deviceId: String): JSONObject {
        val dao = db.libraryDao()
        val vocab = db.vocabularyDao()
        return JSONObject()
            .put("format", FORMAT)
            .put("version", VERSION)
            .put("deviceId", deviceId)
            .put("deviceName", Build.MODEL)
            .put("writtenAt", System.currentTimeMillis())
            .put("positions", JSONArray(dao.syncablePositions().map {
                JSONObject().put("key", it.key).put("locator", it.locator)
                    .put("progress", it.progress.toDouble()).put("updatedAt", it.updatedAt)
                    .put("page", it.page).put("pageCount", it.pageCount)
            }))
            .put("vocabulary", JSONArray(vocab.allForSync().map {
                JSONObject().put("uid", it.uid).put("word", it.word).put("normalized", it.normalized)
                    .put("headword", it.headword).put("translation", it.translation).put("sentence", it.sentence)
                    .put("bookTitle", it.bookTitle).put("location", it.location)
                    .put("createdAt", it.createdAt).put("updatedAt", it.updatedAt).put("deleted", it.deleted)
            }))
            .put("study", JSONArray(vocab.observeProgress().first().map {
                JSONObject().put("word", it.word).put("state", it.state).put("learned", it.learned).put("updatedAt", it.updatedAt)
            }))
            .put("annotations", JSONArray(db.annotationDao().allForSync().filterNot { it.bookKey.startsWith("uri:") }.map {
                JSONObject().put("uid", it.uid).put("bookKey", it.bookKey).put("kind", it.kind)
                    .put("locator", it.locator).put("progress", it.progress.toDouble()).put("label", it.label)
                    .put("quote", it.quote).put("note", it.note).put("bookTitle", it.bookTitle)
                    .put("createdAt", it.createdAt).put("updatedAt", it.updatedAt).put("deleted", it.deleted)
            }))
            .put("books", JSONArray(dao.openedByFingerprint().map {
                JSONObject().put("fingerprint", it.fingerprint).put("lastOpenedAt", it.lastOpenedAt)
            }))
            .put("series", JSONArray(db.seriesDao().allForSync().map {
                JSONObject().put("bookKey", it.bookKey).put("series", it.series).put("updatedAt", it.updatedAt)
                    .put("index", db.bookMarksDao().marks(it.bookKey)?.customSeriesIndex)
            }))
    }

    // --- Birleştirme ---

    /** @return (alınan konum sayısı, alınan kelime sayısı) */
    suspend fun merge(json: JSONObject): Pair<Int, Int> {
        val dao = db.libraryDao()
        val vocab = db.vocabularyDao()
        var positions = 0
        var words = 0
        db.withTransaction {
            json.optJSONArray("positions")?.forEachObject { o ->
                val key = o.getString("key")
                if (key.startsWith("uri:")) return@forEachObject
                val locator = o.getString("locator")
                val progress = o.progress()
                // Eski sürümlü cihaz sayfa göndermez.
                val pages = o.optInt("pageCount", 0).takeIf { it > 0 }
                    ?.let { count -> PageProgress(o.optInt("page", 1).coerceIn(1, count), count) }
                    ?: PageProgress.derive(locator, progress)
                val remote = ReadingPositionEntity(
                    key = key,
                    locator = locator,
                    progress = progress,
                    updatedAt = o.getLong("updatedAt"),
                    page = pages?.page,
                    pageCount = pages?.count,
                )
                val local = dao.position(key)
                if (local == null || remote.updatedAt > local.updatedAt) {
                    dao.upsertPosition(remote)
                    positions++
                }
            }
            json.optJSONArray("vocabulary")?.forEachObject { o ->
                val uid = o.getString("uid")
                val updatedAt = o.getLong("updatedAt")
                val local = vocab.byUid(uid)
                if (local != null && local.updatedAt >= updatedAt) return@forEachObject
                vocab.insert(
                    VocabularyEntity(
                        id = local?.id ?: 0,
                        uid = uid,
                        word = o.getString("word"),
                        normalized = o.getString("normalized"),
                        headword = o.optStr("headword"),
                        translation = o.optStr("translation"),
                        sentence = o.optString("sentence"),
                        // Kitap kimliği cihaza özgüdür; yerel kayıt varsa o korunur.
                        bookId = local?.bookId,
                        bookTitle = o.optStr("bookTitle"),
                        location = o.optStr("location"),
                        createdAt = o.optLong("createdAt", updatedAt),
                        updatedAt = updatedAt,
                        deleted = o.optBoolean("deleted", false),
                    ),
                )
                words++
            }
            // 0.1.7 ve öncesi göndermez, gelirse yok sayar; bu cihazdaki ilerleme öyle bir eşitlemede değişmez.
            json.optJSONArray("study")?.forEachObject { o ->
                val remote = StudyProgressEntity(o.getString("word"), o.getString("state"), o.getBoolean("learned"), o.getLong("updatedAt"))
                val local = vocab.progress(remote.word)
                if (local == null || remote.updatedAt > local.updatedAt) vocab.upsertProgress(remote)
            }
            json.optJSONArray("annotations")?.forEachObject { o ->
                val uid = o.getString("uid")
                val updatedAt = o.getLong("updatedAt")
                val local = db.annotationDao().byUid(uid)
                if (local != null && local.updatedAt >= updatedAt) return@forEachObject
                db.annotationDao().insert(
                    AnnotationEntity(
                        id = local?.id ?: 0,
                        uid = uid,
                        bookKey = o.getString("bookKey"),
                        kind = o.optInt("kind", 0),
                        locator = o.getString("locator"),
                        progress = o.progress(),
                        label = o.optStr("label"),
                        quote = o.optStr("quote"),
                        note = o.optStr("note"),
                        createdAt = o.optLong("createdAt", updatedAt),
                        updatedAt = updatedAt,
                        deleted = o.optBoolean("deleted", false),
                        // Eski sürümlü cihaz göndermez.
                        bookTitle = o.optStr("bookTitle") ?: local?.bookTitle,
                    ),
                )
                words++
            }
            json.optJSONArray("books")?.forEachObject { o ->
                dao.raiseLastOpened(o.getString("fingerprint"), o.getLong("lastOpenedAt"))
            }
            json.optJSONArray("series")?.let { mergeSeries(it) }
            dao.refreshProgressFromPositions()
        }
        return positions to words
    }

    private suspend fun mergeSeries(records: JSONArray) {
        val dao = db.seriesDao()
        val marksDao = db.bookMarksDao()
        val newer = mutableListOf<SeriesBookEntity>()
        records.forEachObject { o ->
            val remote = SeriesBookEntity(o.getString("bookKey"), o.optStr("series"), o.getLong("updatedAt"))
            val local = dao.find(remote.bookKey)
            if (local != null && local.updatedAt >= remote.updatedAt) return@forEachObject
            val index = if (o.has("index")) o.getDouble("index") else null
            // İlk kez paketlenen kitapta diğer cihaz sıra vermediyse burada verilmiş olan kalır.
            if (local != null || index != null) {
                val marks = marksDao.marks(remote.bookKey) ?: BookMarksEntity(bookKey = remote.bookKey)
                marksDao.upsertMarks(marks.copy(customSeriesIndex = index))
            }
            newer += remote
        }
        newer.groupBy { it.series }.forEach { (series, books) ->
            if (series == null) books.forEach { dao.upsert(it) } else db.putInSeries(books)
        }
    }

    private inline fun JSONArray.forEachObject(block: (JSONObject) -> Unit) {
        for (i in 0 until length()) {
            val o = optJSONObject(i) ?: continue
            try {
                o.requireShortTexts()
                block(o)
            } catch (e: JSONException) {
                // Bozuk kayıt atlanır.
            }
        }
    }

    private fun JSONObject.optStr(name: String): String? = if (has(name) && !isNull(name)) getString(name) else null

    /** SQLite çok uzun bir satırı bir daha okuyamaz; böyle bir kayıt veritabanına girmez. */
    private fun JSONObject.requireShortTexts() {
        for (name in keys()) {
            if ((opt(name) as? String)?.let { it.length > MAX_TEXT } == true) throw JSONException("Çok uzun: $name")
        }
    }

    private fun JSONObject.progress(): Float {
        val value = optDouble("progress", 0.0).toFloat()
        if (value.isNaN()) throw JSONException("Geçersiz ilerleme")
        return value.coerceIn(0f, 1f)
    }

    companion object {
        const val FORMAT = "ecreader-sync"
        const val VERSION = 1
        private const val MAX_TEXT = 200_000
    }
}
