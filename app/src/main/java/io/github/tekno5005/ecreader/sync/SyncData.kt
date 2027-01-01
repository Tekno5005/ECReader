/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.sync

import android.os.Build
import androidx.room.withTransaction
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.data.AnnotationEntity
import io.github.tekno5005.ecreader.data.AppDatabase
import io.github.tekno5005.ecreader.data.BookMarksEntity
import io.github.tekno5005.ecreader.data.LibraryRepository
import io.github.tekno5005.ecreader.data.NovelTwin
import io.github.tekno5005.ecreader.data.PageProgress
import io.github.tekno5005.ecreader.data.ReadingDayEntity
import io.github.tekno5005.ecreader.data.ReadingPositionEntity
import io.github.tekno5005.ecreader.data.ReplacedBookEntity
import io.github.tekno5005.ecreader.data.SeriesBookEntity
import io.github.tekno5005.ecreader.data.ShelfBookEntity
import io.github.tekno5005.ecreader.data.ShelfEntity
import io.github.tekno5005.ecreader.data.StudyProgressEntity
import io.github.tekno5005.ecreader.data.VocabularyEntity
import io.github.tekno5005.ecreader.data.alignSeriesShelves
import io.github.tekno5005.ecreader.data.isNewer
import io.github.tekno5005.ecreader.data.withNewerMarks
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.offline.OfflineBooks
import io.github.tekno5005.ecreader.offline.SharedNovel
import kotlinx.coroutines.flow.first
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/**
 * Bir cihazdan alınan, buradakinden yeni kayıtların sayısı.
 *
 * @property words kelime, yer imi, not ve vurgu
 * @property marks favori, okunacak ve okundu işaretleri ile raf değişiklikleri
 */
data class Received(val positions: Int = 0, val words: Int = 0, val marks: Int = 0) {
    operator fun plus(other: Received) = Received(positions + other.positions, words + other.words, marks + other.marks)

    /** Ekranda gösterilir. */
    val summary: String get() = string(R.string.sync_summary, positions, words, marks)
}

/**
 * Eşitlenen verinin JSON'a yazılması ve başka cihazdan gelenin birleştirilmesi. Klasörle ve doğrudan eşitleme aynı
 * biçimi kullanır. Birleştirmede kayıt başına en son değişiklik kazanır.
 *
 * Eşitlenen: okuma konumları ve ilerleme (parmak izine göre), kelime defteri ve çalışma ilerlemesi, yer imleri ve
 * notlar ve vurgular (silmeler dahil), kitapların son açılma zamanı, seriler, favori/okunacak/okundu işaretleri, raflar
 * ve okuma süreleri. Kitaba bağlı kayıtlar, kitap bu cihazda olmasa da saklanır; dosyası gelince geçerli olur.
 * Dosyaları yalnızca doğrudan eşitleme taşır ([BookTransfer]).
 *
 * Bir eklentiden iki cihazda da EPUB olarak indirilen kitabın dosyaları farklıdır. Her cihaz kendi dosyasını tutar, diğer
 * dosyanın kayıtlarını kendininkine işler ([NovelTwin]).
 *
 * 0.1.10 ve öncesi bilmediği bölümleri yok sayar, göndermediği bölümler burada değişiklik yapmaz; sürüm bu yüzden 1 kalır.
 */
class SyncData(private val db: AppDatabase, private val library: LibraryRepository, private val offline: OfflineBooks) {
    // --- Dışa aktarma ---

    suspend fun export(deviceId: String): JSONObject {
        val dao = db.libraryDao()
        val vocab = db.vocabularyDao()
        val older = dao.replacedBooks().groupBy({ it.newKey }, { it.oldKey })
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
            .put("marks", JSONArray(db.bookMarksDao().marksForSync().map {
                JSONObject().put("bookKey", it.bookKey)
                    .put("favorite", it.favorite).put("favoriteAt", it.favoriteAt)
                    .put("toRead", it.toRead).put("toReadAt", it.toReadAt)
                    .put("finished", it.finished).put("finishedAt", it.finishedAt)
            }))
            .put("shelves", JSONArray(db.bookMarksDao().shelvesForSync().map {
                JSONObject().put("name", it.name).put("deleted", it.deleted).put("updatedAt", it.updatedAt)
            }))
            .put("shelfBooks", JSONArray(db.bookMarksDao().shelfBooksForSync().map {
                JSONObject().put("shelf", it.shelf).put("bookKey", it.bookKey).put("removed", it.removed).put("updatedAt", it.updatedAt)
            }))
            .put("readingDays", JSONArray(db.readingDaysDao().allForSync(deviceId).map {
                JSONObject().put("device", it.device).put("day", it.day).put("millis", it.millis)
            }))
            .put("novels", JSONArray(offline.sharedNovels().map { it.toJson(replaces = older[it.key].orEmpty()) }))
    }

    // --- Birleştirme ---

    suspend fun merge(json: JSONObject): Received {
        val dao = db.libraryDao()
        val vocab = db.vocabularyDao()
        var positions = 0
        var words = 0
        var marks = 0
        val twins = json.optJSONArray("novels")?.let { joinNovels(it) }.orEmpty()
        db.withTransaction {
            val keys = CurrentKeys(dao.replacedBooks(), twins)
            json.optJSONArray("positions")?.forEachObject { o ->
                val key = keys.of(o.getString("key"))
                // Bölüm bu cihazda yoksa konum diğer cihazda kalır; bölüm inince sonraki eşitlemede gelir.
                val locator = keys.place(o.getString("key"), o.getString("locator")) ?: return@forEachObject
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
                val deleted = o.optBoolean("deleted", false)
                val locator = keys.place(o.getString("bookKey"), o.getString("locator"))
                    ?: if (deleted) o.getString("locator") else return@forEachObject
                db.annotationDao().insert(
                    AnnotationEntity(
                        id = local?.id ?: 0,
                        uid = uid,
                        bookKey = keys.twinOf(o.getString("bookKey")),
                        kind = o.optInt("kind", 0),
                        locator = locator,
                        progress = o.progress(),
                        label = o.optStr("label"),
                        quote = o.optStr("quote"),
                        note = o.optStr("note"),
                        createdAt = o.optLong("createdAt", updatedAt),
                        updatedAt = updatedAt,
                        deleted = deleted,
                        // Eski sürümlü cihaz göndermez.
                        bookTitle = o.optStr("bookTitle") ?: local?.bookTitle,
                    ),
                )
                words++
            }
            json.optJSONArray("books")?.forEachObject { o ->
                dao.raiseLastOpened(keys.twinOf(o.getString("fingerprint")), o.getLong("lastOpenedAt"))
            }
            json.optJSONArray("marks")?.let { marks += mergeMarks(it, keys) }
            json.optJSONArray("shelves")?.let { marks += mergeShelves(it) }
            json.optJSONArray("shelfBooks")?.let { marks += mergeShelfBooks(it, keys) }
            json.optJSONArray("series")?.let { mergeSeries(it, keys) }
            db.alignSeriesShelves()
            json.optJSONArray("readingDays")?.let { mergeReadingDays(it) }
            dao.refreshProgressFromPositions()
        }
        return Received(positions, words, marks)
    }

    /** @return bu cihazda da inmiş ve artık tek kitap olan kitaplar */
    private suspend fun joinNovels(records: JSONArray): List<NovelTwin> {
        val remote = LinkedHashMap<SharedNovel, List<String>>()
        records.forEachObject { o ->
            val replaces = o.getJSONArray("replaces")
            remote[SharedNovel.fromJson(o)] = List(replaces.length()) { replaces.getString(it) }
        }
        return library.joinTwins(offline.twins(remote)).also { offline.refuseCopies(it) }
    }

    private suspend fun mergeMarks(records: JSONArray, keys: CurrentKeys): Int {
        val dao = db.bookMarksDao()
        var changed = 0
        records.forEachObject { o ->
            val remote = BookMarksEntity(
                bookKey = keys.of(o.getString("bookKey")),
                favorite = o.getBoolean("favorite"),
                favoriteAt = o.getLong("favoriteAt"),
                toRead = o.getBoolean("toRead"),
                toReadAt = o.getLong("toReadAt"),
                finished = o.getBoolean("finished"),
                finishedAt = o.getLong("finishedAt"),
            )
            val local = dao.marks(remote.bookKey) ?: BookMarksEntity(bookKey = remote.bookKey)
            val merged = local.withNewerMarks(remote)
            if (merged == local) return@forEachObject
            dao.upsertMarks(merged)
            changed++
        }
        return changed
    }

    private suspend fun mergeShelves(records: JSONArray): Int {
        val dao = db.bookMarksDao()
        var changed = 0
        records.forEachObject { o ->
            val name = o.getString("name").ifBlank { throw JSONException(string(R.string.sync_shelf_unnamed)) }
            val deleted = o.getBoolean("deleted")
            val updatedAt = o.getLong("updatedAt")
            val local = dao.shelfByName(name)
            if (local == null) {
                dao.insertShelf(ShelfEntity(name = name, createdAt = System.currentTimeMillis(), updatedAt = updatedAt, deleted = deleted))
                if (!deleted) changed++
            } else if (isNewer(updatedAt, !deleted, local.updatedAt, !local.deleted)) {
                dao.updateShelf(local.copy(name = name, updatedAt = updatedAt, deleted = deleted))
                if (deleted) dao.emptyShelf(local.id, updatedAt)
                if (deleted != local.deleted || name != local.name) changed++
            }
        }
        return changed
    }

    /** [mergeShelves]'ten sonra çağrılır. */
    private suspend fun mergeShelfBooks(records: JSONArray, keys: CurrentKeys): Int {
        val dao = db.bookMarksDao()
        var changed = 0
        records.forEachObject { o ->
            val shelf = dao.shelfByName(o.getString("shelf")) ?: return@forEachObject
            val remote = ShelfBookEntity(shelf.id, keys.of(o.getString("bookKey")), o.getLong("updatedAt"), o.getBoolean("removed"))
            // Raf burada sonradan silindi.
            if (shelf.deleted && !remote.removed) return@forEachObject
            val local = dao.shelfBook(shelf.id, remote.bookKey)
            if (local != null && !isNewer(remote.updatedAt, !remote.removed, local.updatedAt, !local.removed)) return@forEachObject
            dao.upsertShelfBook(remote)
            if (remote.removed != (local?.removed ?: true)) changed++
        }
        // Rafı diğer cihazda belli olan kitabı burada dosyasındaki seri adı yeniden rafa koymasın.
        dao.createMarksOfShelfBooks()
        dao.decideShelfBooks()
        return changed
    }

    private suspend fun mergeReadingDays(records: JSONArray) {
        records.forEachObject { o ->
            val item = ReadingDayEntity(o.getString("device"), o.getLong("day"), o.getLong("millis"))
            if (item.device.isBlank() || item.day !in 0..MAX_DAY || item.millis !in 0..MAX_DAY_MS) throw JSONException(string(R.string.sync_reading_time_invalid))
            db.readingDaysDao().merge(item)
        }
    }

    private suspend fun mergeSeries(records: JSONArray, keys: CurrentKeys) {
        val dao = db.seriesDao()
        val marksDao = db.bookMarksDao()
        records.forEachObject { o ->
            val remote = SeriesBookEntity(keys.of(o.getString("bookKey")), o.optStr("series"), o.getLong("updatedAt"))
            val local = dao.find(remote.bookKey)
            if (local != null && local.updatedAt >= remote.updatedAt) return@forEachObject
            val index = if (o.has("index")) o.getDouble("index") else null
            // İlk kez paketlenen kitapta diğer cihaz sıra vermediyse burada verilmiş olan kalır.
            if (local != null || index != null) {
                val marks = marksDao.marks(remote.bookKey) ?: BookMarksEntity(bookKey = remote.bookKey)
                marksDao.upsertMarks(marks.copy(customSeriesIndex = index))
            }
            dao.upsert(remote)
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

    /**
     * Gelen kitap anahtarlarının buradaki karşılığı. Dosya bu cihazda yenilendiyse diğer cihaz hâlâ eski anahtarı
     * gönderir; kaydı yeni anahtara işlenir, eski anahtar geri gelip aynı kitabı ikinci kez saydırmaz. İki cihazda ayrı
     * ayrı inmiş kitabın diğer cihazdaki anahtarı da bu cihazınkine çevrilir.
     */
    private class CurrentKeys(replaced: List<ReplacedBookEntity>, twins: List<NovelTwin>) {
        private val newKeys = replaced.associate { it.oldKey to it.newKey }
        private val twins = twins.flatMap { twin -> twin.others.map { it to twin } }.toMap()

        /** Kitap burada da indiyse buradaki dosyanın anahtarı, değilse [key]. */
        fun twinOf(key: String): String = twins[key]?.let { newKeys[it.own] ?: it.own } ?: key

        /** Kaydın yeri, buradaki dosyaya göre; bölüm burada yoksa null. */
        fun place(key: String, locator: String): String? = twins[key].let { if (it == null) locator else it.place(locator) }

        /** @throws JSONException cihaza özgü "uri:" anahtarı; başka cihazda bir şey göstermez */
        fun of(key: String): String {
            if (key.isEmpty() || key.startsWith("uri:")) throw JSONException(string(R.string.sync_key_invalid))
            return twinOf(key).let { newKeys[it] ?: it }
        }
    }

    private fun JSONObject.optStr(name: String): String? = if (has(name) && !isNull(name)) getString(name) else null

    /** SQLite çok uzun bir satırı bir daha okuyamaz; böyle bir kayıt veritabanına girmez. */
    private fun JSONObject.requireShortTexts() {
        for (name in keys()) {
            if ((opt(name) as? String)?.let { it.length > MAX_TEXT } == true) throw JSONException(string(R.string.sync_text_too_long, name))
        }
    }

    private fun JSONObject.progress(): Float {
        val value = optDouble("progress", 0.0).toFloat()
        if (value.isNaN()) throw JSONException(string(R.string.sync_progress_invalid))
        return value.coerceIn(0f, 1f)
    }

    companion object {
        const val FORMAT = "ecreader-sync"
        const val VERSION = 1
        private const val MAX_TEXT = 200_000

        /** 2243 yılı. */
        private const val MAX_DAY = 100_000L

        /** Yaz saatinin bittiği gün 25 saattir. */
        private const val MAX_DAY_MS = 25 * 3_600_000L
    }
}
