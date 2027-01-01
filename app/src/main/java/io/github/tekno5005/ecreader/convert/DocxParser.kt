/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.convert

import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import org.xmlpull.v1.XmlPullParser

/**
 * Word belgesi -> [DraftBook]. "Başlık 1" yeni bölüm açar, alt başlıklar içindekilerde görünür. Sayfa düzeni
 * (üst/alt bilgi, sayfa sonu, renk, yazı tipi) taşınmaz: metin okuyucunun ayarlarıyla akar.
 */
internal class DocxParser(private val office: OfficeFile, private val title: String) {

    private class Note(val kind: String, val id: String)

    private val drawing = OfficeDrawing(office)
    private val main = office.main
    private var relations = office.relations(main)
    private val styles = DocxStyles(office, part("styles"))
    private val numbering = DocxNumbering(office, part("numbering"))

    private val chapters = mutableListOf(DraftChapter())
    private var out = chapters.last().body
    private var nested = 0            // tablo, metin kutusu, dipnot: burada bölüm açılmaz
    private var headings = 0
    private var blank = true          // art arda boş paragraflar teke iner
    private val anchors = HashMap<String, String>()
    private var pendingAnchors = ""
    private var floating = StringBuilder() // metin kutuları, içinde durdukları paragraftan sonra yazılır
    private val notes = mutableListOf<Note>()
    private var noteMark = ""
    private val fields = ArrayDeque<StringBuilder>() // açık alanların (TOC, PAGEREF) komutları

    fun parse(): DraftBook {
        office.read(main) { xml ->
            if (xml.name != "document") throw ConvertException(string(R.string.not_word))
            xml.children { if (it == "body") blocks(xml) }
        }
        flushAnchors()
        if (notes.isNotEmpty()) notes()
        val filled = chapters.filter { it.body.isNotBlank() }
        if (filled.isEmpty()) throw ConvertException(string(R.string.document_no_text))
        resolveLinks(filled)
        val sample = filled.asSequence().map { TAG.replace(it.body.take(60_000), "") }.joinToString(" ")
        return DraftBook(title, null, TxtParser.guessLanguage(sample), filled, drawing.images, css = OFFICE_CSS)
    }

    private fun part(type: String) = relations.values.firstOrNull { it.type == type && !it.external }?.target

    // ---------------------------------------------------------------- paragraf ve tablo

    private fun blocks(xml: XmlPullParser) = xml.children { block(xml, it) }

    private fun block(xml: XmlPullParser, tag: String) {
        when (tag) {
            "p" -> paragraph(xml)
            "tbl" -> table(xml)
            "bookmarkStart" -> anchor(xml)
            // Silinmiş (del, moveFrom) metin gösterilmez, eklenmiş metin gösterilir.
            "sdt", "sdtContent", "customXml", "ins", "moveTo", "AlternateContent", "Choice" -> blocks(xml)
        }
    }

    private fun paragraph(xml: XmlPullParser) {
        val line = Line()
        var style = styles.paragraph(null)
        var format = style.paragraph
        var text = style.text
        xml.children { tag ->
            if (tag == "pPr") {
                var id: String? = null
                val own = DocxStyles.readParagraph(xml) { if (it == "pStyle") id = xml.attribute("val") }
                style = styles.paragraph(id)
                format = own.over(style.paragraph)
                // Başlık zaten kalındır.
                text = if (format.outline in 0..8) style.text.copy(bold = null) else style.text
            } else {
                inline(xml, tag, line, text)
            }
        }
        // "0" numaralı liste, stilden gelen numarayı kaldırır.
        val mark = format.list?.let { numbering.next(it, format.listLevel, style.id) }
        val level = format.outline?.takeIf { it in 0..8 && nested == 0 && line.plain.isNotBlank() }
        when {
            level != null -> heading(line, level, mark?.text, format.align)
            line.filled -> {
                if (nested == 0 && out.length > MAX_CHAPTER) newChapter()
                val indent = if (mark != null) (mark.level + 1) * 1.5 else format.indent ?: 0.0
                val tag = if (style.isTitle && nested == 0) "h1" else "p"
                write(OfficeDrawing.block(tag, noteMark + line.html(), mark?.text, indent, format.align))
                noteMark = ""
                blank = false
            }
            !blank -> {
                out.append("<p>&#160;</p>\n")
                blank = true
            }
        }
        if (floating.isNotEmpty()) {
            val html = floating
            floating = StringBuilder()
            write(html)
        }
    }

    private fun heading(line: Line, level: Int, mark: String?, align: String?) {
        val name = listOfNotNull(mark, line.plain.trim().replace(SPACES, " ")).joinToString(" ")
        if (out.isNotBlank() && (level == 0 || out.length > MAX_WITH_HEADINGS)) newChapter()
        val chapter = chapters.last()
        val html = OfficeDrawing.block("h${(level + 1).coerceAtMost(4)}", line.html(), mark, 0.0, align, id = "h${++headings}")
        if (out.isBlank()) {
            chapter.title = name
            chapter.depth = level
        } else {
            chapter.headings += DraftHeading(name, level, "h$headings")
        }
        write(html)
        blank = true
    }

    private fun newChapter() {
        chapters += DraftChapter()
        out = chapters.last().body
        blank = true
    }

    private fun write(html: CharSequence) {
        flushAnchors()
        out.append(html)
    }

    private fun flushAnchors() {
        out.append(pendingAnchors)
        pendingAnchors = ""
    }

    private class Cell(val column: Int, val span: Int, val html: String, val continues: Boolean) {
        var rows = 1
    }

    private fun table(xml: XmlPullParser) {
        val rows = mutableListOf<List<Cell>>()
        flushAnchors()
        fun visit(tag: String) {
            when (tag) {
                "tr" -> rows += row(xml)
                "sdt", "sdtContent", "customXml", "ins" -> xml.children(::visit)
            }
        }
        xml.children(::visit)
        // Dikey birleşen hücreler üstlerindekine katılır.
        val above = HashMap<Int, Cell>()
        val kept = rows.map { row ->
            row.filter { cell ->
                val top = above[cell.column]
                if (cell.continues && top != null) {
                    top.rows++
                    false
                } else {
                    above[cell.column] = cell
                    true
                }
            }
        }
        out.append(OfficeDrawing.tableStart(rows.flatten().maxOfOrNull { it.column + it.span } ?: 0))
        for (row in kept) {
            out.append("<tr>")
            for (cell in row) {
                out.append("<td")
                if (cell.span > 1) out.append(" colspan=\"${cell.span}\"")
                if (cell.rows > 1) out.append(" rowspan=\"${cell.rows}\"")
                out.append('>').append(cell.html).append("</td>")
            }
            out.append("</tr>")
        }
        out.append("</table>\n")
        blank = false
    }

    private fun row(xml: XmlPullParser): List<Cell> {
        val cells = mutableListOf<Cell>()
        var column = 0
        fun visit(tag: String) {
            when (tag) {
                "trPr" -> xml.children { if (it == "gridBefore") column = xml.attribute("val")?.toIntOrNull() ?: 0 }
                "tc" -> {
                    var span = 1
                    var continues = false
                    val html = inside {
                        xml.children {
                            if (it == "tcPr") {
                                xml.children { property ->
                                    if (property == "gridSpan") span = (xml.attribute("val")?.toIntOrNull() ?: 1).coerceIn(1, 100)
                                    if (property == "vMerge") continues = xml.attribute("val") != "restart"
                                }
                            } else {
                                block(xml, it)
                            }
                        }
                    }
                    cells += Cell(column, span, html, continues)
                    column += span
                }
                "sdt", "sdtContent", "customXml", "ins" -> xml.children(::visit)
            }
        }
        xml.children(::visit)
        return cells
    }

    /** İç içe içeriği (hücre, metin kutusu, dipnot) ayrı yazar. */
    private inline fun inside(content: () -> Unit): String {
        val outer = out
        val outerFloating = floating
        out = StringBuilder()
        floating = StringBuilder()
        nested++
        blank = true
        content()
        flushAnchors()
        nested--
        val html = out.toString()
        out = outer
        floating = outerFloating
        return html.trimEnd().removeSuffix("<p>&#160;</p>")
    }

    // ---------------------------------------------------------------- satır içi

    private fun inline(xml: XmlPullParser, tag: String, line: Line, base: TextFormat) {
        when (tag) {
            "r" -> run(xml, line, base)
            "hyperlink" -> {
                val href = xml.attribute("anchor")?.let { "#" + anchorId(it) } ?: relations[xml.relation("id")].webAddress()
                line.link(href) { xml.children { inline(xml, it, line, base) } }
            }
            "fldSimple" -> if (!isPageReference(xml.attribute("instr").orEmpty())) xml.children { inline(xml, it, line, base) }
            "bookmarkStart" -> anchor(xml)
            "ins", "moveTo", "smartTag", "customXml", "dir", "bdo", "sdt", "sdtContent", "AlternateContent", "Choice" ->
                xml.children { inline(xml, it, line, base) }
            else -> OfficeDrawing.math(xml, tag, line)
        }
    }

    private fun run(xml: XmlPullParser, line: Line, base: TextFormat) {
        var format = base
        xml.children { tag ->
            when (tag) {
                "rPr" -> {
                    var style: String? = null
                    val own = DocxStyles.readText(xml) { if (it == "rStyle") style = xml.attribute("val") }
                    format = own.over(style?.let(styles::character)?.over(base) ?: base)
                }
                "fldChar" -> when (xml.attribute("fldCharType")) {
                    "begin" -> fields.addLast(StringBuilder())
                    "end" -> fields.removeLastOrNull()
                }
                "instrText" -> fields.lastOrNull()?.append(xml.text())
                "footnoteReference", "endnoteReference" -> xml.attribute("id")?.let { id ->
                    notes += Note(tag.removeSuffix("Reference"), id)
                    val n = notes.size
                    line.raw("<sup><a id=\"r$n\" href=\"#n$n\">$n</a></sup>")
                }
                else -> if (fields.none { isPageReference(it) }) content(xml, tag, line, format)
            }
        }
    }

    // Ekranda sayfa yok: içindekiler tablosundaki basılı sayfa numaraları gösterilmez.
    private fun isPageReference(command: CharSequence) = command.trimStart().startsWith("PAGEREF", ignoreCase = true)

    private fun content(xml: XmlPullParser, tag: String, line: Line, format: TextFormat) {
        when (tag) {
            "t" -> line.text(xml.text(), format)
            "tab" -> line.text(TAB, format)
            "br" -> if (xml.attribute("type") !in listOf("page", "column")) line.lineBreak()
            "cr" -> line.lineBreak()
            "noBreakHyphen" -> line.text("\u2011", format)
            "softHyphen" -> line.text("\u00AD", format)
            "sym" -> line.text(SYMBOLS[xml.attribute("char")?.uppercase()] ?: "□", format)
            "drawing", "pict", "object", "AlternateContent" -> shape(xml, line)
        }
    }

    /** Çizimin içindekiler; Fallback aynı şeklin eski Word için kopyasıdır. */
    private fun shape(xml: XmlPullParser, line: Line) {
        xml.children { tag ->
            when (tag) {
                "Fallback" -> Unit
                "pic", "spPr" -> line.raw(drawing.picture(xml, relations))
                "txbxContent" -> {
                    val html = inside { blocks(xml) }
                    floating.append(html)
                }
                "chart" -> line.raw(missing(string(R.string.book_chart)))
                "relIds" -> floating.append(drawing.smartArt(xml, relations))
                "imagedata" -> xml.relation("id")?.let { line.raw(drawing.image(relations[it], width = null)) }
                else -> shape(xml, line)
            }
        }
    }

    // ---------------------------------------------------------------- bağlantı ve dipnotlar

    private fun anchor(xml: XmlPullParser) {
        val name = xml.attribute("name") ?: return
        pendingAnchors += "<a id=\"${anchorId(name)}\"></a>"
    }

    /** Yer imi adlarında boşluk ve Türkçe harf olabilir; adres için düz kimlik verilir. */
    private fun anchorId(name: String) = anchors.getOrPut(name) { "b${anchors.size + 1}" }

    private fun notes() {
        val texts = HashMap<Pair<String, String>, String>()
        val numbers = notes.withIndex().associate { (i, note) -> (note.kind to note.id) to i + 1 }
        for (kind in listOf("footnote", "endnote")) {
            val part = part("${kind}s") ?: continue
            val outer = relations
            relations = office.relations(part)
            office.read(part) { xml ->
                xml.children { tag ->
                    val key = kind to xml.attribute("id").orEmpty()
                    val n = numbers[key]
                    if (tag == kind && n != null) {
                        noteMark = "<a id=\"n$n\" href=\"#r$n\">$n.</a> "
                        texts[key] = inside { blocks(xml) }
                        noteMark = ""
                    }
                }
            }
            relations = outer
        }
        chapters += DraftChapter(title = NOTES)
        out = chapters.last().body
        out.append("<h2 class=\"doc\">${escapeXml(NOTES)}</h2>\n")
        for ((key, _) in numbers.entries.sortedBy { it.value }) texts[key]?.let(out::append)
    }

    /** Belge içi bağlantılar, hedefin düştüğü bölümün dosyasına çevrilir; hedefi olmayan kaldırılır. */
    private fun resolveLinks(chapters: List<DraftChapter>) {
        val places = HashMap<String, Int>()
        chapters.forEachIndexed { i, chapter -> ID.findAll(chapter.body).forEach { places.putIfAbsent(it.groupValues[1], i) } }
        for (chapter in chapters) {
            val linked = LINK.replace(chapter.body) { m ->
                places[m.groupValues[1]]?.let { " href=\"${EpubWriter.fileName(it)}#${m.groupValues[1]}\"" }.orEmpty()
            }
            chapter.body.setLength(0)
            chapter.body.append(linked)
        }
    }

    private companion object {
        val NOTES get() = string(R.string.book_footnotes)
        const val MAX_CHAPTER = 200_000
        const val MAX_WITH_HEADINGS = 60_000
        val SPACES = Regex("\\s+")
        val TAG = Regex("<[^>]*>")
        val ID = Regex(" id=\"([^\"]+)\"")
        val LINK = Regex(" href=\"#([^\"]*)\"")

        /** Word'ün kendiliğinden koyduğu Wingdings işaretleri; ötekiler "□" görünür. */
        val SYMBOLS = mapOf(
            "F0E0" to "→", "F0DF" to "←", "F0F3" to "⇔", "F0E8" to "➔", "F04A" to "☺", "F04C" to "☹",
            "F0FC" to "✓", "F0FB" to "✗", "F0FE" to "☑", "F0A8" to "☐", "F06F" to "☐", "F0B7" to "•", "F0A7" to "▪",
        )
    }
}
