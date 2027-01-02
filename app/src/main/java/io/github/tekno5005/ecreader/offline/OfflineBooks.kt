/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.offline

import android.content.Context
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.data.LibraryRepository
import io.github.tekno5005.ecreader.data.NovelTwin
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.plugin.api.ChapterContent
import io.github.tekno5005.ecreader.plugin.api.ChapterItem
import io.github.tekno5005.ecreader.plugin.api.NovelDetails
import io.github.tekno5005.ecreader.plugins.PluginException
import io.github.tekno5005.ecreader.plugins.PluginRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException
import java.util.UUID

/** Ekranda gösterilen durum. */
data class OfflineState(
    val book: OfflineBook,
    /** İndirilmiş bölüm numarası -> dosya boyu. */
    val sizes: Map<Int, Long>,
) {
    val total: Int get() = book.chapters.size
    val done: Int by lazy { book.chapters.count { it.id in sizes } }
    val bytes: Long by lazy { sizes.values.sum() }
    val missing: Int by lazy { book.missing(sizes.keys).size }
}

/** Eklentilerden indirilen kitaplar: saklama, indirme, yeni bölüm denetimi ve dosyaya yazma. */
class OfflineBooks(
    private val context: Context,
    private val library: LibraryRepository,
    val network: OfflineNetwork,
    private val scope: CoroutineScope,
    plugins: () -> PluginRepository,
) {
    private val plugins by lazy(plugins)
    private val store = OfflineStore(File(context.noBackupFilesDir, "offline"))
    private val exporter = OfflineExporter(context, store, library)

    private val lock = Mutex()
    private var loaded = false
    private val _books = MutableStateFlow<Map<String, OfflineState>>(emptyMap())
    val books: StateFlow<Map<String, OfflineState>> = _books

    /** Şu an üzerinde çalışılan kitap. */
    private val _working = MutableStateFlow<String?>(null)
    val working: StateFlow<String?> = _working

    /** İş, Wi-Fi gelmesini bekliyor. */
    private val _waiting = MutableStateFlow(false)
    val waiting: StateFlow<Boolean> = _waiting

    private val work = Mutex()
    private var job: Job? = null
    private val attempts = HashMap<String, Long>()

    // ------------------------------------------------------------ Okuma

    suspend fun load() = withContext(Dispatchers.IO) { lock.withLock { ensureLoaded() } }

    private fun ensureLoaded() {
        if (loaded) return
        _books.value = store.books().associate { it.id to OfflineState(it, store.sizes(it.id)) }
        loaded = true
    }

    suspend fun find(pkg: String, url: String): OfflineBook? {
        load()
        return _books.value.values.firstOrNull { it.book.pkg == pkg && url in it.book.aliases }?.book
    }

    /** İndirilmiş metin; yoksa null. */
    suspend fun chapter(pkg: String, novelUrl: String, item: ChapterItem): ChapterContent? {
        val book = find(pkg, novelUrl) ?: return null
        val chapter = book.chapters.firstOrNull { it.url == item.url && it.title == item.title } ?: return null
        return withContext(Dispatchers.IO) { store.chapter(book.id, chapter.id) }
    }

    /** Kaynaktan yeni alınan listeyi kitaba işler. */
    suspend fun merge(pkg: String, url: String, fresh: NovelDetails): OfflineBook? {
        val id = find(pkg, url)?.id ?: return null
        val before = _books.value[id]?.book ?: return null
        // Kaynak geçici olarak boş liste verdiyse eldeki korunur.
        if (fresh.chapters.isEmpty()) return before
        val after = change(id) { it.updatedWithNews(fresh, _books.value[id]?.sizes?.keys.orEmpty()).copy(checkedAt = System.currentTimeMillis()) }
            ?: return null
        keepLastChapter(before, after)
        return after
    }

    /** Liste değişince kalınan bölümün sırası kaymış olabilir. */
    private fun keepLastChapter(before: OfflineBook, after: OfflineBook) {
        val i = plugins.lastChapter(before.pkg, before.url) ?: return
        val chapter = before.chapters.getOrNull(i)?.id
        val now = after.chapters.indexOfFirst { it.id == chapter }
        if (now >= 0 && now != i) plugins.setLastChapter(before.pkg, before.url, now)
    }

    private suspend fun change(id: String, block: (OfflineBook) -> OfflineBook): OfflineBook? =
        withContext(NonCancellable + Dispatchers.IO) {
            lock.withLock {
                ensureLoaded()
                val state = _books.value[id] ?: return@withLock null
                val book = block(state.book)
                if (book != state.book) {
                    store.save(book)
                    _books.value += id to state.copy(book = book)
                }
                book
            }
        }

    // ------------------------------------------------------------ Eşitleme

    /** Diğer cihazların tanıyabileceği kitaplar. */
    suspend fun sharedNovels(): List<SharedNovel> = withContext(Dispatchers.IO) {
        load()
        _books.value.values.mapNotNull { it.book.shared(it.sizes.keys) }
    }

    /**
     * Bu cihazda da inmiş olan kitaplar.
     *
     * @param remote diğer cihazın kitapları ve dosyalarının önceki anahtarları
     */
    suspend fun twins(remote: Map<SharedNovel, List<String>>): List<NovelTwin> = withContext(Dispatchers.IO) {
        load()
        val states = _books.value.values.associateBy { it.book.pkg to it.book.url }
        remote.mapNotNull { (other, replaces) ->
            val state = states[other.pkg to other.url] ?: return@mapNotNull null
            val own = state.book.shared(state.sizes.keys) ?: return@mapNotNull null
            NovelTwin(
                own = own.key,
                others = replaces.toSet() + other.key - own.key,
                // Dosya yazılmayı bekliyorsa bölümlerin bir kısmı henüz içinde değildir.
                complete = !state.book.filePending && own.chapters.keys.containsAll(other.chapters.keys),
                chapters = other.chapters.mapNotNull { (id, number) -> own.chapters[id]?.let { number to it } }.toMap(),
            )
        }
    }

    /** Diğer cihazdaki dosyalar bundan sonra istenmez. */
    suspend fun refuseCopies(twins: List<NovelTwin>) {
        for (twin in twins) {
            val id = _books.value.values.firstOrNull { it.book.fileKey == twin.own }?.book?.id ?: continue
            change(id) { it.copy(copies = it.copies + twin.others) }
        }
    }

    /** İstenmeyen dosyaların anahtarı -> bu cihazdaki dosyanınki. */
    suspend fun refusedCopies(): Map<String, String> {
        load()
        return _books.value.values.flatMap { state -> state.book.copies.mapNotNull { copy -> state.book.fileKey?.let { copy to it } } }.toMap()
    }

    private suspend fun shared(pkg: String, url: String): OfflineState? {
        load()
        return _books.value.values.firstOrNull { it.book.pkg == pkg && it.book.url == url }
    }

    /** Bölümleri diğer cihazlara verilebilecek kitaplar. */
    suspend fun sharedChapters(): List<SharedChapters> = withContext(Dispatchers.IO) {
        load()
        _books.value.values.map { (book, sizes) ->
            SharedChapters(book.pkg, book.url, book.format.name, book.fileKey, book.chapterList(sizes.keys).state)
        }
    }

    suspend fun chapterList(novel: SharedChapters): ChapterList? =
        shared(novel.pkg, novel.url)?.let { it.book.chapterList(it.sizes.keys) }

    /** Diğer cihaza verilecek bölümün içeriği; bkz. [addChapters]. */
    suspend fun packedChapter(novel: SharedChapters, chapter: Int): ByteArray? =
        shared(novel.pkg, novel.url)?.let { store.packed(it.book.id, chapter) }

    /** Kitap burada da indirilmiş; dosyası silindiyse yeni bölümler onu geri getirmesin diye sayılmaz. */
    suspend fun canJoin(novel: SharedChapters): Boolean {
        val book = shared(novel.pkg, novel.url)?.book ?: return false
        return book.fileKey == null || !library.isRemoved(book.fileKey)
    }

    /**
     * Diğer cihazdan alınacak bölüm varsa iki listeyi birleştirir.
     *
     * @return alınacak bölümler: diğer cihazdaki numarası -> buradaki
     */
    suspend fun join(novel: SharedChapters, other: ChapterList): Map<Int, Int> {
        val before = shared(novel.pkg, novel.url)?.book ?: return emptyMap()
        var wanted = emptyMap<Int, Int>()
        val after = change(before.id) { book ->
            val have = _books.value[book.id]?.sizes?.keys.orEmpty()
            val joined = book.joined(other, have)
            wanted = joined.wanted(other, have)
            if (wanted.isEmpty()) book else joined
        } ?: return emptyMap()
        keepLastChapter(before, after)
        return wanted
    }

    /**
     * Diğer cihazdan gelen bölümleri kaydeder; dosya [writeReceived] ile yenilenir.
     *
     * @param packed buradaki bölüm numarası -> [packedChapter]
     * @return kaydedilenlerin sayısı; bozuk gelen kaydedilmez
     * @throws IOException yazılamadı
     */
    suspend fun addChapters(novel: SharedChapters, packed: Map<Int, ByteArray>): Int = withContext(Dispatchers.IO) {
        val id = shared(novel.pkg, novel.url)?.book?.id ?: return@withContext 0
        val saved = HashMap<Int, Long>()
        packed.forEach { (chapter, bytes) -> store.unpack(bytes)?.let { saved[chapter] = store.saveChapter(id, chapter, it) } }
        commit(id, saved, emptyMap())
        change(id) { book ->
            val complete = book.missing(_books.value[id]?.sizes?.keys.orEmpty()).isEmpty()
            // Bölüm diğer cihazdan geldi: indirilmeyi ve bildirilmeyi beklemez.
            book.copy(
                news = book.news - saved.keys,
                active = book.active && !complete,
                message = book.message.takeUnless { complete },
            )
        }
        saved.size
    }

    /** Kitap iki cihazda da TXT olarak indirildiyse buradaki dosyanın anahtarı. */
    suspend fun textKey(novel: SharedChapters): String? =
        shared(novel.pkg, novel.url)?.book?.takeIf { it.format == OfflineFormat.TXT && it.format.name == novel.format }?.fileKey

    /** Burada aynı biçimde inmiş kitabın diğer cihazdaki dosyası istenmez. */
    suspend fun refuseCopy(novel: SharedChapters) {
        val book = shared(novel.pkg, novel.url)?.book ?: return
        if (novel.key != null && book.format.name == novel.format) change(book.id) { it.copy(copies = it.copies + novel.key) }
    }

    /** Diğer cihazdan gelen bölümlerle dosyaları yeniler. Süreç o sırada durursa arka plan görevi tamamlar. */
    suspend fun writeReceived() {
        OfflineUpdateJob.schedule(context, needsBackground())
        exportPending()
    }

    // ------------------------------------------------------------ Kullanıcının seçimleri

    /** İndirmeyi başlatır; kitap zaten indirildiyse biçimini ve ayarını değiştirir. */
    suspend fun start(pkg: String, askedUrl: String, novel: NovelDetails, format: OfflineFormat, folder: String?, autoUpdate: Boolean) {
        val id = find(pkg, novel.url)?.id ?: withContext(Dispatchers.IO) {
            val book = OfflineBook.of(UUID.randomUUID().toString(), pkg, askedUrl, novel)
            lock.withLock {
                store.save(book)
                _books.value += book.id to OfflineState(book, emptyMap())
            }
            book.id
        }
        change(id) { b ->
            val sameFile = b.format == format && b.folder == folder
            b.copy(
                aliases = b.aliases + askedUrl,
                format = format,
                folder = folder,
                file = b.file.takeIf { sameFile },
                fileKey = b.fileKey.takeIf { sameFile },
                filePending = format != OfflineFormat.APP && (!sameFile || b.filePending),
                autoUpdate = autoUpdate,
                active = true,
                message = null,
                news = emptySet(),
            )
        }
        run()
    }

    // Kullanıcının başlattığı ya da durdurduğu indirme bildirilmez.
    suspend fun resume(id: String) {
        change(id) { it.copy(active = true, message = null, news = emptySet()) }
        run()
    }

    suspend fun stop(id: String) {
        change(id) { it.copy(active = false, message = null, news = emptySet()) }
    }

    /** İndirilemeyenleri kaynaktan yeniden ister. */
    suspend fun retryFailed(id: String) {
        change(id) { b ->
            b.copy(
                chapters = b.chapters.map { if (it.id in b.failed) it.copy(stale = true) else it },
                failed = emptyMap(),
                active = true,
                message = null,
            )
        }
        run()
    }

    suspend fun setAutoUpdate(id: String, on: Boolean) {
        change(id) { it.copy(autoUpdate = on, news = if (on) it.news else emptySet()) }
        OfflineUpdateJob.schedule(context, needsBackground())
    }

    /** İndirilen metinleri siler; kullanıcının klasörüne yazılmış dosyaya dokunulmaz. */
    suspend fun delete(id: String) {
        withContext(NonCancellable + Dispatchers.IO) {
            lock.withLock {
                _books.value -= id
                store.delete(id)
            }
        }
        OfflineUpdateJob.schedule(context, needsBackground())
    }

    private fun needsBackground() = _books.value.values.any { it.book.autoUpdate || it.book.active || it.book.filePending }

    // ------------------------------------------------------------ İş

    /** Ekran açıkken çağrılır: bildirimli servis, uygulamadan çıkılınca da indirmeyi sürdürür. */
    private fun run() {
        OfflineUpdateJob.schedule(context, needsBackground())
        launchWork()
        OfflineService.start(context)
    }

    @Synchronized
    private fun launchWork() {
        if (job?.isActive == true) {
            // Çalışan iş bitmek üzere olabilir; sıradaki, onun ardından yeniden bakar.
            val running = job
            scope.launch {
                running?.join()
                if (_books.value.values.any { it.book.active && it.book.message == null }) launchWork()
            }
            return
        }
        job = scope.launch(Dispatchers.IO) { workAll() }
    }

    /** Sırada iş kalmayınca döner. */
    suspend fun awaitIdle() {
        while (true) {
            job?.join()
            delay(500) // ardından başlatılan iş varsa
            if (job?.isActive != true) return
        }
    }

    /** Android servisin süresini doldurdu: iş durur, kitap "sürecek" olarak kalır. */
    fun interrupt() {
        job?.cancel()
    }

    /** Uygulama öne gelince: yarım kalanlar sürer, zamanı gelenler denetlenir. */
    fun onForeground() {
        scope.launch(Dispatchers.IO) {
            load()
            if (!needsBackground()) {
                OfflineUpdateJob.schedule(context, false)
                return@launch
            }
            checkForUpdates()
            if (_books.value.values.any { it.book.active }) run() else exportPending()
        }
    }

    /** Arka plan görevi: denetler ve süresi yettiğince indirir. */
    suspend fun background() {
        load()
        checkForUpdates()
        workAll(maxWait = 0)
    }

    private suspend fun checkForUpdates() {
        if (!network.allowed.first()) return
        val now = System.currentTimeMillis()
        for (state in _books.value.values) {
            val book = state.book
            if (!book.autoUpdate || now - book.checkedAt in 0 until CHECK_EVERY) continue
            synchronized(attempts) {
                if (now - (attempts[book.id] ?: 0) < CHECK_RETRY) return@synchronized null
                attempts[book.id] = now
            } ?: continue
            try {
                plugins.novel(book.pkg, book.url, refresh = true)
            } catch (e: PluginException) {
                continue // bağlantı yok ya da kaynak yanıt vermedi; sonraki denetimde
            }
            val after = _books.value[book.id] ?: continue
            // Kullanıcının durdurduğu ilk indirme kendiliğinden başlamaz; yalnızca yeni ve değişen bölümler.
            // Elle yenilemede listeye giren yeni bölümler durdurulmuş sayılmaz.
            val stopped = !book.active && book.missing(state.sizes.keys).any { it.id !in book.news }
            if (after.missing > 0 && !stopped) change(book.id) { it.copy(active = true, message = null) }
        }
    }

    /** @param maxWait Wi-Fi yoksa ne kadar beklenir; arka plan görevinin süresi beklemeyle harcanmaz. */
    private suspend fun workAll(maxWait: Long = MAX_WIFI_WAIT) = work.withLock {
        try {
            val visited = HashSet<String>()
            while (true) {
                val next = _books.value.values.firstOrNull { it.book.active && it.book.id !in visited } ?: break
                visited += next.book.id
                _working.value = next.book.id
                change(next.book.id) { it.copy(message = null) }
                plugins.connected(next.book.pkg) { download(next.book.id, maxWait) }
            }
            exportPending()
        } finally {
            _working.value = null
        }
    }

    /** İzin verilen ağ gelene ya da kitap durdurulana kadar bekler; süre dolarsa false. */
    private suspend fun awaitNetwork(id: String, maxWait: Long): Boolean {
        if (network.allowed.first()) return true
        if (maxWait == 0L) return false
        _waiting.value = true
        try {
            return withTimeoutOrNull(maxWait) {
                combine(network.allowed, _books) { allowed, books -> allowed || books[id]?.book?.active != true }.first { it }
            } != null
        } finally {
            _waiting.value = false
        }
    }

    private suspend fun download(id: String, maxWait: Long) {
        var errors = 0
        var quietSince = System.currentTimeMillis()
        // Hiç başarı olmadan art arda gelen hatalar bölümlerin değil bağlantının sorunudur.
        var succeeded = false
        val suspects = LinkedHashMap<Int, String>()
        while (true) {
            val state = _books.value[id] ?: return
            val book = state.book
            if (!book.active) {
                cancelRemote(book.pkg)
                return
            }
            val missing = book.missing(state.sizes.keys).filter { it.id !in suspects }
            if (missing.isEmpty()) return finish(id, suspects)
            // Her istekten önce: indirme sürerken mobil ağa geçilmiş olabilir.
            if (!network.allowed.first()) {
                if (!awaitNetwork(id, maxWait)) return pause(id, WAITING_FOR_WIFI)
                errors = 0
                quietSince = System.currentTimeMillis()
                continue
            }
            val stale = missing.none { !it.stale }
            val group = missing.filter { it.stale == stale }.take(WINDOW)
            val items = try {
                plugins.download(book.pkg, group.map { it.url }, stale)
            } catch (e: PluginException) {
                if (++errors >= MAX_ERRORS) return pause(id, e.message)
                delay(ERROR_DELAY * errors)
                continue
            }
            errors = 0
            val now = System.currentTimeMillis()
            if (items.isEmpty()) {
                if (now - quietSince > MAX_QUIET) return pause(id, string(R.string.source_silent))
                delay(POLL_DELAY)
                continue
            }
            quietSince = now
            val byUrl = group.associateBy { it.url }
            val saved = HashMap<Int, Long>()
            for (item in items) {
                val chapter = byUrl[item.url] ?: continue
                val content = item.content
                if (content == null) {
                    suspects[chapter.id] = item.error ?: string(R.string.unknown_error)
                    continue
                }
                saved[chapter.id] = try {
                    store.saveChapter(id, chapter.id, content)
                } catch (e: IOException) {
                    return pause(id, string(R.string.offline_not_saved))
                }
            }
            if (saved.isNotEmpty()) succeeded = true
            if (!succeeded && suspects.size >= MAX_SUSPECTS) return pause(id, suspects.values.last())
            commit(id, saved, if (succeeded) suspects else emptyMap())
            if (succeeded) suspects.clear()
        }
    }

    /** Eksik kalmadı: iş biter, otomatik gelen yeni bölümler bildirilir. */
    private suspend fun finish(id: String, suspects: Map<Int, String>) = withContext(NonCancellable) {
        var fresh = 0
        val book = change(id) {
            val have = _books.value[id]?.sizes?.keys.orEmpty()
            val failed = it.failed + suspects
            fresh = it.news.count { c -> c in have }
            it.copy(
                active = false,
                failed = failed,
                chapters = it.chapters.map { c -> if (c.id in suspects) c.copy(stale = false) else c },
                news = it.news.filterTo(HashSet()) { c -> c !in have && c !in failed },
            )
        }
        if (book != null && fresh > 0) NewChapterNotice.show(context, book, fresh)
    }

    private suspend fun commit(id: String, saved: Map<Int, Long>, failed: Map<Int, String>) =
        withContext(NonCancellable + Dispatchers.IO) {
            lock.withLock {
                // Bu arada silindiyse yazılan dosyalar da kalmasın.
                val state = _books.value[id] ?: return@withLock store.delete(id)
                val settled = saved.keys + failed.keys
                val old = state.book
                val book = old.copy(
                    chapters = if (old.chapters.any { it.stale && it.id in settled }) {
                        old.chapters.map { if (it.stale && it.id in settled) it.copy(stale = false) else it }
                    } else {
                        old.chapters
                    },
                    failed = old.failed - saved.keys + failed,
                    filePending = old.filePending || (saved.isNotEmpty() && old.format != OfflineFormat.APP),
                )
                if (book != old) store.save(book)
                _books.value += id to OfflineState(book, state.sizes + saved)
            }
        }

    /** Kitap "sürecek" olarak kalır: uygulama açılınca veya arka plan görevinde yeniden denenir. */
    private suspend fun pause(id: String, message: String?) {
        change(id) { it.copy(message = message ?: string(R.string.unknown_error)) }
    }

    private suspend fun cancelRemote(pkg: String) {
        try {
            plugins.download(pkg, emptyList(), false)
        } catch (e: PluginException) {
            // Sunucudaki iş kendiliğinden biter.
        }
    }

    // ------------------------------------------------------------ Dosyaya yazma

    private val exporting = Mutex()

    private suspend fun exportPending() = exporting.withLock {
        for (state in _books.value.values) {
            val book = state.book
            // Yarım kitap her küçük adımda baştan yazılmasın.
            if (!book.filePending || book.active || state.sizes.isEmpty()) continue
            try {
                val cover = book.coverUrl?.let { plugins.cover(book.pkg, it) }
                val result = withContext(Dispatchers.IO) { exporter.export(book, cover) } ?: continue
                change(book.id) { now ->
                    // Bu arada biçim değiştiyse yeni seçim yazılacak.
                    if (now.format != book.format || now.folder != book.folder) return@change now
                    now.copy(
                        file = result.file,
                        fileKey = result.fileKey,
                        // Yazılırken gelen bölümler dosyada yok.
                        filePending = now.chapters != book.chapters || _books.value[book.id]?.sizes != state.sizes,
                        message = null,
                    )
                }
                library.rescanAll()
            } catch (e: IOException) {
                change(book.id) { it.copy(message = string(R.string.file_not_written_reason, e.message)) }
            }
        }
    }

    /** Okuyucu kapandı: açık olduğu için bekletilen dosya şimdi yazılır. */
    fun onReaderClosed() {
        scope.launch(Dispatchers.IO) {
            delay(READER_GRACE) // okuyucu son konumu kaydetsin
            load()
            if (_books.value.values.any { it.book.filePending && !it.book.active }) exportPending()
        }
    }

    companion object {
        /** Kitapla birlikte saklanan işaret; ekrandaki yazısı ayrıdır ve dile göre değişir. */
        const val WAITING_FOR_WIFI = "Wi-Fi bekleniyor"
        private const val MAX_WIFI_WAIT = 2 * 3_600_000L
        private const val WINDOW = 40
        private const val POLL_DELAY = 3_000L
        private const val ERROR_DELAY = 5_000L
        private const val MAX_ERRORS = 6
        private const val MAX_SUSPECTS = 20
        private const val MAX_QUIET = 30 * 60_000L
        private const val CHECK_EVERY = 12 * 3_600_000L
        private const val CHECK_RETRY = 15 * 60_000L
        private const val READER_GRACE = 3_000L
    }
}
