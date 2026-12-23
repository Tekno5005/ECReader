/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.sync

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.room.withTransaction
import io.github.tekno5005.ecreader.data.AnnotationEntity
import io.github.tekno5005.ecreader.data.AppDatabase
import io.github.tekno5005.ecreader.data.PageProgress
import io.github.tekno5005.ecreader.data.ReadingPositionEntity
import io.github.tekno5005.ecreader.data.VocabularyEntity
import io.github.tekno5005.ecreader.data.createInTree
import io.github.tekno5005.ecreader.data.listTree
import io.github.tekno5005.ecreader.settings.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException

sealed interface SyncStatus {
    /** Klasör seçilmedi veya henüz eşitlenmedi. */
    data object Idle : SyncStatus
    data object Running : SyncStatus
    data class Done(val devices: Int, val positions: Int, val words: Int) : SyncStatus
    data class Failed(val message: String) : SyncStatus
}

/**
 * Klasör tabanlı eşitleme. Ücretli bir sunucu yerine kullanıcının seçtiği bir klasör
 * kullanılır; klasörü cihazlar arasında Syncthing, Nextcloud, FolderSync vb. taşır.
 *
 * Her cihaz yalnızca kendi dosyasını yazar ("ecreader-sync-<cihaz>.json"), diğerlerini
 * okur. Böylece aynı dosyaya iki cihazın yazdığı çakışmalar oluşmaz. Birleştirmede
 * kayıt başına en son değişiklik kazanır.
 *
 * Eşitlenen: okuma konumları ve ilerleme (parmak izine göre), kelime defteri, yer imleri ve
 * notlar (silmeler dahil), kitapların son açılma zamanı. Kitap dosyalarının kendisi eşitlenmez.
 */
class SyncManager(
    private val context: Context,
    private val db: AppDatabase,
    private val settings: SettingsRepository,
    /** Uygulama ömrü boyunca yaşayan kapsam: ekrandan çıkılınca eşitleme yarıda kalmasın. */
    private val scope: CoroutineScope,
    /** Klasör iznini bırakır; başka kullanan varsa izin kalır. */
    private val releaseFolder: suspend (treeUri: String) -> Unit,
) {
    private val mutex = Mutex()
    private val _status = MutableStateFlow<SyncStatus>(SyncStatus.Idle)
    val status: StateFlow<SyncStatus> = _status

    private val resolver get() = context.contentResolver

    /** Klasör seçildi: kalıcı okuma/yazma izni alınır ve hemen eşitlenir. null: eşitleme kapanır. */
    fun setFolder(treeUri: Uri?) {
        scope.launch {
            mutex.withLock {
                try {
                    treeUri?.let {
                        resolver.takePersistableUriPermission(
                            it, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                        )
                    }
                } catch (e: SecurityException) {
                    _status.value = SyncStatus.Failed("Klasöre erişim izni alınamadı. Başka bir klasör seçin.")
                    return@launch
                }
                val old = settings.syncFolder.first()
                settings.setSyncFolder(treeUri?.toString())
                if (old != null && old != treeUri?.toString()) releaseFolder(old)
            }
            syncNow()
        }
    }

    /** Uygulama açılınca, arka plana geçince ve kullanıcı isteyince çağrılır; klasör yoksa bir şey yapmaz. */
    fun syncInBackground(delayMs: Long = 0) {
        scope.launch {
            if (delayMs > 0) delay(delayMs)
            syncNow()
        }
    }

    private suspend fun syncNow() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val folder = settings.syncFolder.first()
            if (folder == null) {
                _status.value = SyncStatus.Idle
                return@withLock
            }
            _status.value = SyncStatus.Running
            _status.value = try {
                run(Uri.parse(folder))
            } catch (e: CancellationException) {
                throw e
            } catch (e: SecurityException) {
                SyncStatus.Failed("Klasöre erişim izni yok. Klasörü yeniden seçin.")
            } catch (e: IOException) {
                SyncStatus.Failed("Dosya okunamadı/yazılamadı: ${e.message}")
            } catch (e: RuntimeException) {
                // Klasörü sunan uygulamanın hatası; eşitleme sonra yeniden denenir.
                SyncStatus.Failed("Eşitlenemedi: ${e.message}")
            }
        }
    }

    private suspend fun run(tree: Uri): SyncStatus {
        val deviceId = settings.deviceId()
        val ownName = "$PREFIX$deviceId.json"
        val listing = resolver.listTree(tree)
        val files = listing.entries.filterNot { it.isFolder }

        var devices = 0
        var positions = 0
        var words = 0
        for (file in files) {
            if (file.name == ownName || !file.name.startsWith(PREFIX) || !file.name.contains(".json")) continue
            val json = try {
                resolver.openInputStream(file.uri)?.bufferedReader()?.use { it.readText() }?.let(::JSONObject)
            } catch (e: JSONException) {
                null // yarım eşitlenmiş dosya; bir sonraki sefere
            } ?: continue
            if (json.optString("format") != FORMAT || json.optString("deviceId") == deviceId) continue
            val (p, w) = merge(json)
            positions += p
            words += w
            devices++
        }

        // Birleşik durumu kendi dosyamıza yaz.
        val own = files.firstOrNull { it.name == ownName }?.uri
        // Dosyamız listede henüz görünmüyor olabilir; ikincisi oluşturulmaz.
        if (own == null && !listing.complete) throw IOException("Klasörün içeriği henüz yüklenmedi.")
        val target = own ?: resolver.createInTree(tree, "application/json", ownName)
        val payload = export(deviceId).toString()
        resolver.openOutputStream(target, "wt")?.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            ?: throw IOException("Eşitleme dosyası yazılamadı")

        settings.setLastSyncAt(System.currentTimeMillis())
        return SyncStatus.Done(devices, positions, words)
    }

    // --- Dışa aktarma ---

    private suspend fun export(deviceId: String): JSONObject {
        val dao = db.libraryDao()
        val vocab = db.vocabularyDao()
        return JSONObject()
            .put("format", FORMAT)
            .put("version", 1)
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
            .put("annotations", JSONArray(db.annotationDao().allForSync().filterNot { it.bookKey.startsWith("uri:") }.map {
                JSONObject().put("uid", it.uid).put("bookKey", it.bookKey).put("kind", it.kind)
                    .put("locator", it.locator).put("progress", it.progress.toDouble()).put("label", it.label)
                    .put("quote", it.quote).put("note", it.note)
                    .put("createdAt", it.createdAt).put("updatedAt", it.updatedAt).put("deleted", it.deleted)
            }))
            .put("books", JSONArray(dao.openedByFingerprint().map {
                JSONObject().put("fingerprint", it.fingerprint).put("lastOpenedAt", it.lastOpenedAt)
            }))
    }

    // --- Birleştirme ---

    /** @return (alınan konum sayısı, alınan kelime sayısı) */
    private suspend fun merge(json: JSONObject): Pair<Int, Int> {
        val dao = db.libraryDao()
        val vocab = db.vocabularyDao()
        var positions = 0
        var words = 0
        db.withTransaction {
            json.optJSONArray("positions")?.forEachObject { o ->
                val key = o.getString("key")
                if (key.startsWith("uri:")) return@forEachObject
                val locator = o.getString("locator")
                val progress = o.optDouble("progress", 0.0).toFloat()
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
                        progress = o.optDouble("progress", 0.0).toFloat(),
                        label = o.optStr("label"),
                        quote = o.optStr("quote"),
                        note = o.optStr("note"),
                        createdAt = o.optLong("createdAt", updatedAt),
                        updatedAt = updatedAt,
                        deleted = o.optBoolean("deleted", false),
                    ),
                )
                words++
            }
            json.optJSONArray("books")?.forEachObject { o ->
                dao.raiseLastOpened(o.getString("fingerprint"), o.getLong("lastOpenedAt"))
            }
            dao.refreshProgressFromPositions()
        }
        return positions to words
    }

    private inline fun JSONArray.forEachObject(block: (JSONObject) -> Unit) {
        for (i in 0 until length()) {
            val o = optJSONObject(i) ?: continue
            try {
                block(o)
            } catch (e: JSONException) {
                // Bozuk kayıt atlanır.
            }
        }
    }

    private fun JSONObject.optStr(name: String): String? = if (has(name) && !isNull(name)) getString(name) else null

    private companion object {
        const val FORMAT = "ecreader-sync"
        const val PREFIX = "ecreader-sync-"
    }
}
