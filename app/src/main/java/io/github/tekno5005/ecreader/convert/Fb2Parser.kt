/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.convert

import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import java.util.Base64

/** FictionBook 2 -> [DraftBook]. Her başlıklı <section> ayrı bölüm olur, dipnot bağlantıları korunur. */
internal class Fb2Parser(private val xml: XmlPullParser, private val fallbackTitle: String) {

    class Header(val title: String?, val author: String?, val cover: ByteArray?)

    private var title: String? = null
    private val authors = mutableListOf<String>()
    private var language: String? = null
    private var coverId: String? = null

    private val chapters = mutableListOf(DraftChapter())
    private val ids = HashMap<String, Int>()
    private val pendingIds = mutableListOf<String>()
    private val imageNames = LinkedHashMap<String, String>()
    private val images = mutableListOf<DraftImage>()

    private val body get() = chapters.last().body

    /** Yalnızca kütüphane bilgisi: metin çevrilmez. */
    fun header(): Header {
        var cover: ByteArray? = null
        try {
            while (xml.next() != XmlPullParser.END_DOCUMENT) {
                if (xml.eventType != XmlPullParser.START_TAG) continue
                when (xml.name) {
                    "description" -> {
                        description()
                        if (coverId == null) break
                    }
                    "binary" -> if (attribute("id") == coverId) {
                        cover = decode(xml.nextText())
                        break
                    }
                }
            }
        } catch (e: XmlPullParserException) {
            // Bozuk dosyada bulunabilen kadarı kullanılır.
        }
        return Header(title, authorText(), cover)
    }

    fun parse(): DraftBook {
        var found = false
        try {
            while (xml.next() != XmlPullParser.END_DOCUMENT) {
                if (xml.eventType != XmlPullParser.START_TAG) continue
                when (xml.name) {
                    "FictionBook" -> found = true
                    "description" -> {
                        description()
                        coverId?.let { body.append("<div class=\"img\">").append(image(it)).append("</div>") }
                    }
                    "body" -> body(notes = attribute("name") != null)
                    "binary" -> binary()
                }
            }
        } catch (e: XmlPullParserException) {
            // Sonu bozuk dosyada o ana kadar okunan bölümler gösterilir.
            if (!found || chapters.all { it.body.isBlank() }) throw ConvertException(string(R.string.fb2_damaged))
        }
        if (!found) throw ConvertException(string(R.string.not_fb2))
        flushIds()
        val present = images.mapTo(HashSet()) { it.name }
        val filled = chapters.filter { it.body.isNotBlank() }
        if (filled.isEmpty()) throw ConvertException(string(R.string.file_no_text))
        val index = filled.withIndex().associate { (i, c) -> c to i }
        for (chapter in filled) {
            val linked = LINK.replace(chapter.body) { m ->
                val target = ids[m.groupValues[1]]?.let { index[chapters[it]] }
                if (target == null) "" else " href=\"${EpubWriter.fileName(target)}#${m.groupValues[1]}\""
            }
            val clean = IMAGE.replace(linked) { m -> if (m.groupValues[1] in present) m.value else "" }
            chapter.body.setLength(0)
            chapter.body.append(clean)
        }
        return DraftBook(title ?: fallbackTitle, authorText(), language, filled, images)
    }

    private fun authorText() = authors.distinct().joinToString(", ").ifEmpty { null }

    /** xlink öneki dosyadan dosyaya değişir; yalnızca yerel ada bakılır. */
    private fun attribute(name: String): String? =
        (0 until xml.attributeCount).firstOrNull { xml.getAttributeName(it).substringAfter(':') == name }
            ?.let(xml::getAttributeValue)

    // <description> içinde src-title-info ve document-info da var; yalnızca title-info okunur.
    private fun description() {
        val end = xml.depth
        var inTitleInfo = false
        val name = mutableListOf<String>()
        while (!(xml.next() == XmlPullParser.END_TAG && xml.depth == end)) {
            if (xml.eventType == XmlPullParser.END_DOCUMENT) return
            if (xml.eventType == XmlPullParser.END_TAG) {
                if (xml.name == "title-info") inTitleInfo = false
                if (xml.name == "author" && inTitleInfo && name.isNotEmpty()) {
                    authors += name.joinToString(" ")
                    name.clear()
                }
                continue
            }
            if (xml.eventType != XmlPullParser.START_TAG) continue
            if (xml.name == "title-info") inTitleInfo = true
            if (!inTitleInfo) continue
            when (xml.name) {
                "author" -> name.clear()
                "book-title" -> title = inner().ifBlank { null }
                "first-name", "middle-name", "last-name" -> inner().takeIf { it.isNotBlank() }?.let { name += it }
                "nickname" -> inner().takeIf { it.isNotBlank() && name.isEmpty() }?.let { name += it }
                "lang" -> language = inner().lowercase().takeIf { LANGUAGE.matches(it) }
                "image" -> if (coverId == null) coverId = attribute("href")?.removePrefix("#")
            }
        }
    }

    /** Etiketin içindeki düz metin; iç içe etiketlerde de hata vermez. */
    private fun inner(): String {
        val end = xml.depth
        val text = StringBuilder()
        while (!(xml.next() == XmlPullParser.END_TAG && xml.depth == end)) {
            if (xml.eventType == XmlPullParser.END_DOCUMENT) break
            if (xml.eventType == XmlPullParser.TEXT) text.append(xml.text)
        }
        return text.trim().replace(SPACES, " ")
    }

    private fun body(notes: Boolean) {
        val end = xml.depth
        val open = ArrayDeque<String>() // yazılmış, kapanmayı bekleyen etiketler; "" = yazılmadı
        var written = 0
        var inline = 0
        var sections = 0
        var heading: StringBuilder? = null
        if (notes) newChapter(string(R.string.book_notes), 0)

        fun emit(tag: String, attributes: String = "") {
            flushIds()
            body.append('<').append(tag).append(attributes).append('>')
            open.addLast(tag)
            written++
        }

        while (true) {
            when (xml.next()) {
                XmlPullParser.END_DOCUMENT -> return
                XmlPullParser.TEXT -> if (inline > 0) {
                    val text = xml.text
                    heading?.append(text)
                    if (text.isNotEmpty()) flushIds()
                    body.append(escapeXml(text))
                }
                XmlPullParser.START_TAG -> {
                    val tag = xml.name
                    attribute("id")?.let { pendingIds += it }
                    when (tag) {
                        "section" -> {
                            sections++
                            open.addLast("")
                        }
                        "title" -> {
                            if (sections > 0 && !notes && written == 0) newChapter(null, sections - 1)
                            heading = StringBuilder()
                            emit(if (notes) "h4" else "h${(sections + 1).coerceIn(1, 3)}")
                        }
                        "p", "v", "subtitle", "text-author", "date" -> {
                            if (heading != null) {
                                if (heading.isNotBlank()) {
                                    heading.append(' ')
                                    body.append("<br/>")
                                }
                                open.addLast("")
                            } else {
                                if (written == 0 && body.length > MAX_CHAPTER) newChapter(null, 0)
                                when (tag) {
                                    "v" -> emit("p", " class=\"v\"")
                                    "subtitle" -> emit("h4")
                                    "text-author" -> emit("p", " class=\"by\"")
                                    else -> emit("p")
                                }
                            }
                            inline++
                        }
                        "epigraph", "cite", "annotation" -> emit("blockquote")
                        "poem", "stanza" -> emit("div", " class=\"st\"")
                        "emphasis" -> emit("em")
                        "strong", "sub", "sup", "code", "table", "tr" -> emit(tag)
                        "strikethrough" -> emit("del")
                        "th", "td" -> {
                            emit(tag)
                            inline++
                        }
                        "a" -> {
                            val href = attribute("href").orEmpty()
                            emit("a", if (href.isEmpty()) "" else " href=\"${escapeXml(href)}\"")
                        }
                        "image" -> {
                            flushIds()
                            val img = attribute("href")?.let { image(it.removePrefix("#")) }.orEmpty()
                            if (inline > 0) body.append(img) else body.append("<div class=\"img\">").append(img).append("</div>")
                            open.addLast("")
                        }
                        "empty-line" -> {
                            if (heading == null) body.append("<p>&#160;</p>")
                            open.addLast("")
                        }
                        else -> open.addLast("")
                    }
                }
                XmlPullParser.END_TAG -> {
                    if (xml.depth == end) return
                    val tag = open.removeLast()
                    if (tag.isNotEmpty()) {
                        body.append("</").append(tag).append('>')
                        written--
                    }
                    when (xml.name) {
                        "section" -> sections--
                        "p", "v", "subtitle", "text-author", "date", "th", "td" -> inline--
                        "title" -> {
                            val text = heading?.trim()?.replace(SPACES, " ").orEmpty()
                            if (sections > 0 && !notes && text.isNotEmpty() && chapters.last().title == null) {
                                chapters.last().title = text
                            }
                            heading = null
                        }
                    }
                }
            }
        }
    }

    private fun newChapter(title: String?, depth: Int) {
        if (body.isBlank()) {
            chapters.last().title = title
            chapters.last().depth = depth
        } else {
            chapters += DraftChapter(title, depth)
        }
    }

    /** Bağlantı hedefleri, bölüm kesinleştikten sonra ilk içeriğin önüne yazılır. */
    private fun flushIds() {
        for (id in pendingIds) {
            if (ids.putIfAbsent(id, chapters.lastIndex) == null) body.append("<a id=\"${escapeXml(id)}\"></a>")
        }
        pendingIds.clear()
    }

    private fun image(id: String): String {
        val name = imageNames.getOrPut(id) { "img${imageNames.size + 1}" }
        return "<img src=\"$name\" alt=\"\"/>"
    }

    private fun binary() {
        val name = imageNames[attribute("id")] ?: return
        val bytes = decode(xml.nextText()) ?: return
        val type = when {
            bytes.size > 3 && bytes[0] == 0x89.toByte() && bytes[1] == 'P'.code.toByte() -> "image/png"
            bytes.size > 3 && bytes[0] == 'G'.code.toByte() && bytes[1] == 'I'.code.toByte() -> "image/gif"
            bytes.size > 11 && bytes[0] == 'R'.code.toByte() && bytes[8] == 'W'.code.toByte() -> "image/webp"
            else -> "image/jpeg"
        }
        images += DraftImage(name, type) { bytes }
    }

    private fun decode(text: String): ByteArray? = try {
        Base64.getMimeDecoder().decode(text).takeIf { it.isNotEmpty() }
    } catch (e: IllegalArgumentException) {
        null
    }

    private companion object {
        const val MAX_CHAPTER = 200_000
        val SPACES = Regex("\\s+")
        val LANGUAGE = Regex("[a-z]{2,3}(-[a-z0-9]{2,8})*")
        val LINK = Regex(" href=\"#([^\"]*)\"")
        val IMAGE = Regex("<img src=\"([^\"]*)\" alt=\"\"/>")
    }
}
