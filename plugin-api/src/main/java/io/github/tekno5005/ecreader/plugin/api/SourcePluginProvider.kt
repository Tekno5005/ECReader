/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugin.api

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Bundle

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

    final override fun call(method: String, arg: String?, extras: Bundle?): Bundle {
        val result = Bundle()
        try {
            val json = when (method) {
                PluginContract.METHOD_INFO -> PluginJson.info(info())
                PluginContract.METHOD_SEARCH ->
                    PluginJson.searchPage(search(arg.orEmpty(), extras?.getInt(PluginContract.EXTRA_PAGE, 1) ?: 1))
                PluginContract.METHOD_NOVEL -> PluginJson.novel(novel(requireNotNull(arg) { "url eksik" }))
                PluginContract.METHOD_CHAPTER -> {
                    val content = chapter(requireNotNull(arg) { "url eksik" })
                    PluginJson.chapter(trim(content))
                }
                else -> throw IllegalArgumentException("Bilinmeyen yöntem: $method")
            }
            result.putString(PluginContract.KEY_JSON, json.toString())
        } catch (e: Exception) {
            result.putString(PluginContract.KEY_ERROR, e.message ?: e.javaClass.simpleName)
        }
        return result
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
