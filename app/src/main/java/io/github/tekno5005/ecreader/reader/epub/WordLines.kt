/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader.epub

import android.content.res.AssetManager
import android.view.View
import android.view.ViewGroup
import android.webkit.WebView
import androidx.core.view.descendants
import io.github.tekno5005.ecreader.vocabulary.SavedWords
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONTokener
import kotlin.coroutines.resume

/** words.js'teki draw()'un beklediği düz liste. */
internal fun placesJson(places: List<IntRange>): String =
    JSONArray(places.flatMap { listOf(it.first, it.last + 1) }).toString()

/** Readium'un yüklü bütün bölümlerinde (ekrandaki ve komşuları) kelimelerin altını çizer. */
internal suspend fun View.underlineWords(words: SavedWords) = coroutineScope {
    val script = withContext(Dispatchers.IO) { context.assets.readText("words.js") }
    webViews().forEach { launch { it.underlineWords(words, script) } }
}

private fun View.webViews(): List<WebView> = (this as ViewGroup).descendants.filterIsInstance<WebView>().toList()

/** Bu kelimelerle zaten çizilmiş bölümü atlar; yüklenmesi süren bölüm yüklenince yeniden denenir. */
private suspend fun WebView.underlineWords(words: SavedWords, script: String) {
    val id = System.identityHashCode(words)
    val raw = evaluate("$script;document.readyState!=='complete'||window.ecrWordsId===$id?null:ecrWords.text(document)")
    val text = JSONTokener(raw).nextValue() as? String ?: return
    val places = withContext(Dispatchers.Default) { placesJson(words.find(text)) }
    evaluate("ecrWords.draw(document,$places);window.ecrWordsId=$id")
}

private suspend fun WebView.evaluate(script: String): String = suspendCancellableCoroutine { cont ->
    evaluateJavascript(script) { if (cont.isActive) cont.resume(it) }
}

private fun AssetManager.readText(path: String): String = open(path).bufferedReader().use { it.readText() }
