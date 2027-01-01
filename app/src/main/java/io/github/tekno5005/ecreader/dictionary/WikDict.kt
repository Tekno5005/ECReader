/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.dictionary

import android.util.Xml
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL

/** Mesajı kullanıcıya gösterilir. */
class DictionaryException(message: String, cause: Throwable? = null) : Exception(message, cause)

/** @param size sitenin yazdığı boyut: "20 MB" */
class OnlineDictionary(val languages: LanguagePair, val size: String)

/**
 * wikdict.com'un sözlükleri: Vikisözlük'ten derlenir, CC BY-SA 4.0. Yalnızca kullanıcı dilleri göstermeye ya da indirmeye
 * basınca bağlanır; kelime aramak internet istemez.
 */
class WikDict {
    /** @throws DictionaryException */
    suspend fun list(): List<OnlineDictionary> = withContext(Dispatchers.IO) {
        val page = request("") { it.readBytes().decodeToString() }
        ROW.findAll(page).mapNotNull { row ->
            val (name, size, unit) = row.destructured
            // Uygulamanın adını bilmediği, sonradan eklenmiş bir dil atlanır.
            LanguagePair.parse(name)?.let { OnlineDictionary(it, "$size ${unit}B") }
        }.toList().ifEmpty { throw DictionaryException(string(R.string.wikdict_unreadable)) }
    }

    /**
     * Sözlüğü indirirken okur.
     *
     * @throws DictionaryException
     */
    suspend fun read(languages: LanguagePair, block: suspend (TeiReader) -> Unit) = withContext(Dispatchers.IO) {
        try {
            request("$languages.tei") { input ->
                val xml = Xml.newPullParser()
                xml.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, true)
                xml.setFeature(XmlPullParser.FEATURE_PROCESS_DOCDECL, false)
                xml.setInput(input, "UTF-8")
                block(TeiReader(xml))
            }
        } catch (e: XmlPullParserException) {
            throw DictionaryException(string(R.string.wikdict_unreadable), e)
        }
    }

    private suspend fun <T> request(file: String, read: suspend (InputStream) -> T): T {
        val c = URL(ADDRESS + file).openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 20_000
            // Varsayılan değer telefonun modelini de yazar.
            c.setRequestProperty("User-Agent", "ECReader")
            val code = c.responseCode
            if (code != 200) throw DictionaryException(string(R.string.wikdict_failed, code))
            return c.inputStream.buffered().use { read(it) }
        } catch (e: IOException) {
            throw DictionaryException(string(R.string.wikdict_unreachable), e)
        } finally {
            c.disconnect()
        }
    }

    private companion object {
        /** Klasörün sayfası dosyaları boyutlarıyla listeler. 4000 maddeden küçük sözlükler bu listede değildir. */
        const val ADDRESS = "https://download.wikdict.com/dictionaries/tei/recommended/"

        /** nginx'in satırı: <a href="deu-tur.tei">deu-tur.tei</a>      26-Nov-2026 09:15     20M */
        val ROW = Regex("""<a href="([a-z]{3}-[a-z]{3})\.tei">[^<]*</a>\s+\S+\s+\S+\s+(\d+)([KMG])""")
    }
}
