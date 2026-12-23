/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: Apache-2.0
 */
package io.github.tekno5005.ecreader.plugin.api

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.os.ParcelFileDescriptor
import org.json.JSONArray
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileNotFoundException
import java.util.zip.GZIPOutputStream

/**
 * Kaynak eklentilerinin temel sınıfı. Eklenti yazarı yalnızca dört yöntemi uygular;
 * ECReader'dan gelen çağrıların çözülmesi ve JSON dönüşümü burada yapılır.
 *
 * Yöntemler bağlayıcı (binder) iş parçacığında çağrılır; ağ isteği yapmak serbesttir.
 * Hata durumunda istisna fırlatın, mesajı kullanıcıya gösterilir.
 */
abstract class SourcePluginProvider : ContentProvider() {

    abstract fun info(): PluginInfo
    abstract fun search(query: String, page: Int): SearchPage
    abstract fun novel(url: String): NovelDetails
    abstract fun chapter(url: String): ChapterContent

    /** [filters]: kullanıcının seçtiği [PluginInfo.filters] kimlikleri; boşsa filtre yok. */
    open fun search(query: String, page: Int, filters: Set<String>): SearchPage = search(query, page)

    /** [refresh]: kullanıcı yenile düğmesine bastı. Önbellek tutan eklentiler bunu uygular. */
    open fun novel(url: String, refresh: Boolean): NovelDetails = novel(url)

    /**
     * Arama sonuçlarının sonradan gelen bilgileri ([PluginInfo.supportsDetails]). [urls] şu an ekranda
     * olan sonuçlardır. Uzun iş beklenmez: hazır olanlar döndürülür, eksikler için iş başlatılır ve
     * ECReader yeniden sorar. Bilgisi hiç bulunamayacak sonuç da (boş alanlarla) döndürülmelidir.
     * Boş liste "artık gerekmiyor" demektir; süren işler durdurulmalıdır.
     */
    open fun details(urls: List<String>): List<NovelSummary> = urls.map { NovelSummary(it) }

    /**
     * Çevrimdışı okuma için bölümler. [urls] sıradaki eksik bölümlerdir; hazır olanlar döndürülür, eksikler
     * ECReader'ın sonraki çağrısında yeniden gelir. Uzun iş beklenmeden boş liste de döndürülebilir. Boş [urls]
     * "indirme durdu" demektir. [fresh]: bölüm kaynakta değişmiş, eldeki kopya kullanılmasın.
     * Bağlantı hatasında istisna fırlatın; yalnızca o bölüme özgü hata [DownloadedChapter.error] ile bildirilir.
     *
     * Varsayılan uygulama bölümleri [chapter] ile birer birer alır.
     */
    open fun download(urls: List<String>, fresh: Boolean): List<DownloadedChapter> {
        val url = urls.firstOrNull() ?: return emptyList()
        return listOf(
            try {
                DownloadedChapter(url, chapter(url))
            } catch (e: RuntimeException) {
                DownloadedChapter(url, error = e.message ?: e.javaClass.simpleName)
            },
        )
    }

    /** [NovelItem.coverUrl] resminin baytları (JPEG, PNG, WebP…); yoksa null. Küçültme burada yapılır. */
    open fun cover(url: String): ByteArray? = null

    /**
     * Resimli bölüm ([PluginInfo.imageChapters]). Beklemeden döner: hazır değilse hazırlamayı başlatır ve o anki
     * durumu verir; ECReader hazır olana dek yeniden sorar. Hazır bölüm [imagesDir] içinde bir zip dosyasıdır.
     * Boş [url] hazırlamayı durdurur. null: bu bölüm metindir, [chapter] ile alınır.
     */
    open fun images(url: String): ChapterImages? = null

    /** Hazır bölümlerin klasörü; [openFile] yalnızca buradaki dosyaları açar. */
    protected val imagesDir: File get() = File(requireNotNull(context).cacheDir, PluginContract.PATH_IMAGES)

    final override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        if (callingPackage != PluginContract.ECREADER_PACKAGE) throw SecurityException("Bu eklentiyi yalnızca ECReader kullanabilir.")
        if (mode != "r") throw SecurityException("Dosyalar yalnızca okunabilir.")
        val path = uri.pathSegments
        val name = path.getOrNull(1)
        if (path.size != 2 || path[0] != PluginContract.PATH_IMAGES || name == null) throw FileNotFoundException("Geçersiz adres")
        return ParcelFileDescriptor.open(ImageFiles.resolve(imagesDir, name), ParcelFileDescriptor.MODE_READ_ONLY)
    }

    final override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val result = Bundle()
        try {
            if (method == PluginContract.METHOD_COVER) {
                result.putByteArray(PluginContract.KEY_BYTES, cover(requireNotNull(arg) { "url eksik" })?.let(::shrink))
                return result
            }
            val json = when (method) {
                PluginContract.METHOD_INFO -> PluginJson.info(info())
                PluginContract.METHOD_SEARCH -> PluginJson.searchPage(
                    search(
                        arg.orEmpty(),
                        extras?.getInt(PluginContract.EXTRA_PAGE, 1) ?: 1,
                        extras?.getStringArray(PluginContract.EXTRA_FILTERS).orEmpty().toSet(),
                    ),
                )
                PluginContract.METHOD_NOVEL -> PluginJson.novel(
                    novel(requireNotNull(arg) { "url eksik" }, extras?.getBoolean(PluginContract.EXTRA_REFRESH) ?: false),
                )
                PluginContract.METHOD_CHAPTER -> {
                    val content = chapter(requireNotNull(arg) { "url eksik" })
                    PluginJson.chapter(trim(content))
                }
                PluginContract.METHOD_IMAGES -> PluginJson.images(images(arg.orEmpty()))
                PluginContract.METHOD_DETAILS ->
                    PluginJson.summaries(details(PluginJson.urls(JSONArray(requireNotNull(arg) { "url eksik" }))))
                PluginContract.METHOD_DOWNLOAD -> PluginJson.downloads(
                    fit(
                        download(
                            PluginJson.urls(JSONArray(requireNotNull(arg) { "url eksik" })),
                            extras?.getBoolean(PluginContract.EXTRA_FRESH) ?: false,
                        ),
                    ),
                )
                else -> throw IllegalArgumentException("Bilinmeyen yöntem: $method")
            }
            val text = json.toString()
            if (text.length > PluginContract.GZIP_THRESHOLD_CHARS && extras?.getBoolean(PluginContract.EXTRA_ACCEPT_GZIP) == true) {
                result.putByteArray(PluginContract.KEY_JSON_GZIP, gzip(text))
            } else {
                result.putString(PluginContract.KEY_JSON, text)
            }
        } catch (e: Exception) {
            result.putString(PluginContract.KEY_ERROR, e.message ?: e.javaClass.simpleName)
        }
        return result
    }

    /** Resim eklentinin sürecinde çözülür; ECReader'a küçük bir JPEG gider. */
    private fun shrink(image: ByteArray): ByteArray? {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(image, 0, image.size, options)
        if (options.outWidth <= 0 || options.outHeight <= 0) return null
        options.inJustDecodeBounds = false
        options.inSampleSize = 1
        while (options.outWidth / (options.inSampleSize * 2) >= PluginContract.COVER_WIDTH) options.inSampleSize *= 2
        val decoded = BitmapFactory.decodeByteArray(image, 0, image.size, options) ?: return null
        val width = minOf(decoded.width, PluginContract.COVER_WIDTH)
        // Kapak olmayan çok uzun şeritler binder sınırını aşmasın.
        val height = (decoded.height.toLong() * width / decoded.width).coerceIn(1, 4L * PluginContract.COVER_WIDTH).toInt()
        val out = ByteArrayOutputStream()
        Bitmap.createScaledBitmap(decoded, width, height, true).compress(Bitmap.CompressFormat.JPEG, 85, out)
        return out.toByteArray()
    }

    private fun gzip(text: String): ByteArray {
        val out = ByteArrayOutputStream()
        GZIPOutputStream(out).use { it.write(text.toByteArray()) }
        return out.toByteArray()
    }

    private fun fit(items: List<DownloadedChapter>): List<DownloadedChapter> {
        var total = 0
        return items.map { d -> d.copy(content = d.content?.let(::trim)) }.filterIndexed { i, d ->
            total += d.content?.paragraphs?.sumOf { it.length } ?: 0
            i == 0 || total <= PluginContract.MAX_DOWNLOAD_CHARS
        }
    }

    private fun trim(c: ChapterContent): ChapterContent {
        var total = 0
        val kept = c.paragraphs.takeWhile { total += it.length; total <= PluginContract.MAX_CHAPTER_CHARS }
        return if (kept.size == c.paragraphs.size) c else c.copy(paragraphs = kept + "[Bölüm kısaltıldı]")
    }

    override fun onCreate(): Boolean = true
    final override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    final override fun getType(uri: Uri): String? = null
    final override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    final override fun delete(uri: Uri, s: String?, a: Array<out String>?): Int = 0
    final override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?): Int = 0
}
