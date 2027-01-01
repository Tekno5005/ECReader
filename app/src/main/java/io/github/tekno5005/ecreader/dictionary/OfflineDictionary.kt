/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.dictionary

import android.content.Context
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Uygulamayla gelen çevrimdışı İngilizce → Türkçe sözlük (FreeDict eng-tur, GPL).
 * assets/dict/eng-tur.tsv: her satır "madde<TAB>anlam1 | anlam2 ...".
 * İlk aramada belleğe yüklenir (~34 bin madde).
 */
class OfflineDictionary(private val context: Context) : Dictionary {
    override val id get() = "freedict"
    override val title get() = string(R.string.dictionary_name)

    private val mutex = Mutex()
    private var index: Map<String, String>? = null

    private suspend fun load(): Map<String, String> = mutex.withLock {
        index ?: withContext(Dispatchers.IO) {
            val map = HashMap<String, String>(48_000)
            context.assets.open(ASSET).bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.forEach { line ->
                    val tab = line.indexOf('\t')
                    if (tab > 0) map[line.substring(0, tab).lowercase(Locale.ENGLISH)] = line
                }
            }
            map
        }.also { index = it }
    }

    /** Kelimeyi doğrudan, bulamazsa çekim eklerini atarak arar (running → run, tried → try). */
    override suspend fun lookup(raw: String): List<DictionaryEntry> {
        val word = TextTools.normalize(raw)
        if (word.isEmpty()) return emptyList()
        val map = load()
        for (candidate in candidates(word)) {
            val line = map[candidate] ?: continue
            val tab = line.indexOf('\t')
            return listOf(DictionaryEntry(
                headword = line.substring(0, tab),
                senses = line.substring(tab + 1).split(" | ").filter { it.isNotBlank() },
            ))
        }
        return emptyList()
    }

    companion object {
        private const val ASSET = "dict/eng-tur.tsv"

        internal fun candidates(w: String): List<String> = buildList {
            add(w)
            val base = w.removeSuffix("'s").removeSuffix("s'")
            if (base != w) add(base)
            fun stem(suffix: String, vararg repl: String) {
                if (base.length > suffix.length + 1 && base.endsWith(suffix)) {
                    val root = base.dropLast(suffix.length)
                    repl.forEach { add(root + it) }
                    // Çift ünsüz: stopped → stop, running → run, bigger → big
                    if (root.length >= 3 && root.last() == root[root.length - 2] && root.last() !in "aeiou") {
                        add(root.dropLast(1))
                    }
                }
            }
            stem("ies", "y")
            stem("ied", "y")
            stem("iest", "y")
            stem("ier", "y")
            stem("ily", "y")
            stem("ing", "", "e")
            stem("ed", "", "e")
            stem("est", "", "e")
            stem("er", "", "e")
            stem("es", "")
            if (!base.endsWith("ss")) stem("s", "")
            stem("ly", "", "le")
            stem("ness", "")
        }.distinct()
    }
}
