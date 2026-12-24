/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugin.manga

import eu.kanade.tachiyomi.source.model.Page
import eu.kanade.tachiyomi.source.model.SChapter
import eu.kanade.tachiyomi.source.online.HttpSource
import io.github.tekno5005.ecreader.plugin.api.ChapterImages
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicInteger
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream

/**
 * Bölümlerin sayfalarını [dir] içine indirir ve tek zip dosyası yapar. Aynı anda bir bölüm hazırlanır; başka bölüm
 * istenince önceki durur, inmiş sayfaları kalır ve bölüm yeniden istenince kaldığı yerden sürer.
 */
class ChapterStore(private val dir: File, private val scope: CoroutineScope) {
    private class Work(val key: String) {
        var job: Job? = null
        val done = AtomicInteger()
        @Volatile var total = 0
        var error: MangaException? = null
    }

    private var work: Work? = null

    /** Beklemez. Hata bir kez bildirilir; sonraki çağrı yeniden dener. */
    @Synchronized
    fun images(site: Site, chapter: SChapter): ChapterImages {
        val key = key(site, chapter)
        val file = File(dir, "$key.zip")
        if (file.isFile) {
            file.setLastModified(System.currentTimeMillis()) // son okunanlar saklanır
            val pages = ZipFile(file).use { it.size() }
            return ChapterImages(true, pages, pages, file.name)
        }
        work?.takeIf { it.key == key }?.let { current ->
            current.error?.let {
                work = null
                throw it
            }
            return ChapterImages(false, current.done.get(), current.total)
        }
        stop()
        val next = Work(key)
        work = next
        next.job = scope.launch { run(next, site.source, chapter, file) }
        return ChapterImages(false, 0, 0)
    }

    @Synchronized
    fun stop() {
        work?.job?.cancel()
        work = null
    }

    private suspend fun run(current: Work, source: HttpSource, chapter: SChapter, file: File) {
        val error = try {
            download(current, source, chapter, file)
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: MangaException) {
            e
        } catch (e: IOException) {
            MangaException("Bölüm kaydedilemedi: ${e.message}")
        }
        synchronized(this) {
            if (error == null) trim()
            if (work === current) {
                if (error == null) work = null else current.error = error
            }
        }
    }

    private suspend fun download(current: Work, source: HttpSource, chapter: SChapter, file: File) = coroutineScope {
        val pages = askSite { source.getPageList(chapter) }
        if (pages.isEmpty()) throw MangaException("Bölümde sayfa yok.")
        val folder = File(dir, current.key)
        folder.mkdirs()
        folder.listFiles { f -> f.name.endsWith(PART) }?.forEach { it.delete() }
        current.total = pages.size
        val slots = Semaphore(PARALLEL)
        coroutineScope {
            pages.forEachIndexed { i, page ->
                launch {
                    slots.withPermit { page(source, page, i + 1, folder) }
                    current.done.incrementAndGet()
                }
            }
        }
        val part = File.createTempFile("bolum", PART, dir)
        try {
            ZipOutputStream(part.outputStream().buffered()).use { zip ->
                zip.setLevel(0) // resimler zaten sıkıştırılmış
                for (i in 1..pages.size) {
                    ensureActive()
                    zip.putNextEntry(ZipEntry(name(i)))
                    File(folder, name(i)).inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
            if (!part.renameTo(file)) throw IOException("dosya adlandırılamadı")
        } finally {
            part.delete()
        }
        folder.deleteRecursively()
    }

    private suspend fun page(source: HttpSource, page: Page, number: Int, folder: File) {
        val target = File(folder, name(number))
        if (target.isFile) return
        try {
            fetch(source, page, target)
        } catch (e: MangaException) {
            delay(RETRY_MS)
            try {
                fetch(source, page, target)
            } catch (e: MangaException) {
                throw MangaException("$number. sayfa inmedi. ${e.message}")
            }
        }
    }

    private suspend fun fetch(source: HttpSource, page: Page, target: File) = askSite {
        if (page.imageUrl.isNullOrEmpty()) page.imageUrl = source.getImageUrl(page)
        source.getImage(page).use { response ->
            if (response.body.contentType()?.subtype == "html") throw MangaException("Site resim yerine web sayfası gönderdi.")
            val part = File.createTempFile(target.name, PART, target.parentFile)
            try {
                // Bölümden vazgeçilince süren okuma da kesilir.
                runInterruptible { part.outputStream().use { out -> response.body.byteStream().copyTo(out) } }
                if (part.length() == 0L) throw MangaException("Site boş resim gönderdi.")
                if (!part.renameTo(target)) throw MangaException("Sayfa kaydedilemedi.")
            } finally {
                part.delete()
            }
        }
    }

    /** En son okunan ya da hazırlanan [KEEP] bölüm kalır; yarım kalanlar da sayılır. */
    private fun trim() {
        dir.listFiles().orEmpty().groupBy { it.name.substringBefore('.') }.values
            .sortedByDescending { files -> files.maxOf { it.lastModified() } }
            .drop(KEEP)
            .forEach { files -> files.forEach { it.deleteRecursively() } }
    }

    private fun name(number: Int) = number.toString().padStart(4, '0')

    private fun key(site: Site, chapter: SChapter): String =
        MessageDigest.getInstance("SHA-256").digest("${site.id}\n${chapter.url}".toByteArray())
            .take(16).joinToString("") { "%02x".format(it) }

    private companion object {
        const val PARALLEL = 3
        const val KEEP = 3
        const val RETRY_MS = 1000L
        const val PART = ".part"
    }
}
