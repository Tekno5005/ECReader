/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.convert

import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import org.xmlpull.v1.XmlPullParser
import java.util.Locale

/**
 * Excel kitabı -> [DraftBook]. Her sayfa bir bölümdür ve tablo olarak gösterilir; uzun sayfa parçalara bölünür.
 * Formül çalıştırılmaz: dosyada kayıtlı son sonuç yazılır. Gizli sayfa, satır ve sütunlar atlanır.
 */
internal class XlsxParser(private val office: OfficeFile, private val title: String, private val locale: Locale) {

    private class Style(val format: CellFormat, val bold: Boolean)

    private class Cell(val text: String, val number: Boolean, val bold: Boolean)

    private class Merge(val top: Int, val left: Int, val bottom: Int, val right: Int) {
        var html = ""
        var number = false
    }

    /** Sayfanın ilk okunuşunda çıkarılan düzen; birleşmiş hücreler dosyada hücrelerden sonra yazılıdır. */
    private class Layout {
        val rows = ArrayList<Int>()                 // dolu ve görünen satırlar, sıralı
        val longest = sortedMapOf<Int, Int>()       // dolu sütun -> en uzun metni
        val enclosed = HashMap<Int, Int>()          // aynısı, yalnızca sağındaki hücre dolu olanlardan
        val widths = HashMap<Int, Double>()         // sütun -> dosyada yazan genişlik, karakter
        val hidden = HashSet<Int>()
        val merges = ArrayList<Merge>()
        var drawing: String? = null
    }

    private val drawing = OfficeDrawing(office)
    private val relations = office.relations(office.main)
    private val strings = mutableListOf<String>()
    private val styles = mutableListOf<Style>()
    private var date1904 = false
    private val chapters = mutableListOf<DraftChapter>()
    private var cells = 0

    fun parse(): DraftBook {
        val sheets = mutableListOf<Pair<String, OfficeFile.Relation>>()
        office.read(office.main) { xml ->
            if (xml.name != "workbook") throw ConvertException(string(R.string.not_excel))
            xml.children { tag ->
                when (tag) {
                    "workbookPr" -> date1904 = xml.attribute("date1904")?.let(xml::isOn) == true
                    "sheets" -> xml.children {
                        val sheet = relations[xml.relation("id")]
                        if (sheet != null && (xml.attribute("state") ?: "visible") == "visible") {
                            sheets += xml.attribute("name").orEmpty() to sheet
                        }
                    }
                }
            }
        }
        part("sharedStrings")?.let { part -> office.read(part) { xml -> xml.children { strings += richText(xml) } } }
        part("styles")?.let(::readStyles)
        for ((name, sheet) in sheets) {
            val chapter = DraftChapter(title = name)
            chapter.body.append("<h2 class=\"doc\">").append(escapeXml(name)).append("</h2>\n")
            chapters += chapter
            if (sheet.type == "worksheet") sheet(sheet.target) else chapter.body.append("<p>").append(missing(string(R.string.book_chart))).append("</p>")
        }
        if (chapters.isEmpty()) throw ConvertException(string(R.string.workbook_no_sheets))
        val sample = strings.asSequence().take(5_000).joinToString(" ")
        return DraftBook(title, null, TxtParser.guessLanguage(sample), chapters, drawing.images, css = OFFICE_CSS + WIDE)
    }

    private fun part(type: String) = relations.values.firstOrNull { it.type == type }?.target

    /** Hücre metni; biçimli parçalar birleşir, okunuş (rPh) alınmaz. */
    private fun richText(xml: XmlPullParser): String {
        val text = StringBuilder()
        fun visit(tag: String) {
            if (tag == "t") text.append(xml.text()) else if (tag != "rPh") xml.children(::visit)
        }
        xml.children(::visit)
        return text.toString()
    }

    private fun readStyles(part: String) {
        val codes = HashMap<Int, String>()
        val bold = mutableListOf<Boolean>()
        val formats = HashMap<Int, CellFormat>()
        office.read(part) { xml ->
            xml.children { tag ->
                when (tag) {
                    "numFmts" -> xml.children {
                        val id = xml.attribute("numFmtId")?.toIntOrNull()
                        if (id != null) codes[id] = xml.attribute("formatCode").orEmpty()
                    }
                    "fonts" -> xml.children {
                        var on = false
                        xml.children { if (it == "b") on = xml.isOn() }
                        bold += on
                    }
                    "cellXfs" -> xml.children {
                        val id = xml.attribute("numFmtId")?.toIntOrNull() ?: 0
                        val format = formats.getOrPut(id) { CellFormat(codes[id] ?: CellFormat.builtIn(id, locale), date1904, locale) }
                        styles += Style(format, bold.getOrNull(xml.attribute("fontId")?.toIntOrNull() ?: 0) == true)
                    }
                }
            }
        }
    }

    private val plain = CellFormat("General", false, locale)

    // ---------------------------------------------------------------- hücreler

    /** Sayfanın görünen satırlarını sırayla verir; boş hücreler yer almaz. */
    private fun rows(xml: XmlPullParser, row: (Int, Map<Int, Cell>) -> Unit) {
        var number = 0
        xml.children {
            number = xml.attribute("r")?.toIntOrNull() ?: (number + 1)
            val hidden = xml.attribute("hidden")?.let(xml::isOn) == true
            val found = LinkedHashMap<Int, Cell>()
            var column = 0
            if (!hidden) xml.children { tag ->
                if (tag == "c") {
                    column = xml.attribute("r")?.let(::column) ?: (column + 1)
                    cell(xml)?.let { found[column] = it }
                }
            }
            if (found.isNotEmpty()) row(number, found)
        }
    }

    private fun cell(xml: XmlPullParser): Cell? {
        val type = xml.attribute("t") ?: "n"
        val style = xml.attribute("s")?.toIntOrNull()?.let(styles::getOrNull)
        var value: String? = null
        var formula: String? = null
        xml.children { tag ->
            when (tag) {
                "v" -> value = xml.text()
                "is" -> value = richText(xml)
                "f" -> formula = xml.text()
            }
        }
        val raw = value?.takeIf { it.isNotEmpty() }
        val text = when {
            // Sonucu hesaplanmamış formül (dosyayı Excel yazmamış): formülün kendisi gösterilir. Boş metin sonucu (str) boştur.
            raw == null -> formula?.takeIf { it.isNotEmpty() && type == "n" }?.let { "=$it" }
            type == "s" -> raw.trim().toIntOrNull()?.let(strings::getOrNull)
            type == "b" -> if (raw == "1") string(R.string.cell_true) else string(R.string.cell_false)
            type == "n" -> (style?.format ?: plain).format(raw.trim())
            else -> raw
        }
        if (text.isNullOrBlank()) return null
        return Cell(text, number = type == "n" && raw != null, bold = style?.bold == true)
    }

    /** "BC12" -> 55 */
    private fun column(reference: String): Int = reference.takeWhile { it.isLetter() }.fold(0) { n, c -> n * 26 + (c.uppercaseChar() - 'A' + 1) }

    // ---------------------------------------------------------------- sayfa

    private fun sheet(part: String) {
        val layout = layout(part)
        val links = office.relations(part)
        if (layout.rows.isNotEmpty()) table(part, layout)
        layout.drawing?.let { links[it] }?.let { drawings(it.target) }
        if (layout.rows.isEmpty() && layout.drawing == null) chapters.last().body.append("<p class=\"none\">${escapeXml(string(R.string.book_sheet_empty))}</p>")
    }

    private fun layout(part: String): Layout {
        val layout = Layout()
        office.read(part) { xml ->
            xml.children { tag ->
                when (tag) {
                    "cols" -> xml.children {
                        val first = xml.attribute("min")?.toIntOrNull() ?: 1
                        val last = (xml.attribute("max")?.toIntOrNull() ?: first).coerceAtMost(MAX_COLUMN)
                        val width = xml.attribute("width")?.toDoubleOrNull()?.takeIf { xml.attribute("customWidth")?.let(xml::isOn) == true }
                        val hidden = xml.attribute("hidden")?.let(xml::isOn) == true
                        for (column in first..last) {
                            if (hidden) layout.hidden += column
                            if (width != null) layout.widths[column] = width
                        }
                    }
                    "sheetData" -> rows(xml) { number, cells ->
                        if (cells.keys.any { it !in layout.hidden }) layout.rows += number
                        for ((column, cell) in cells) {
                            if (column in layout.hidden) continue
                            val length = longestLine(cell.text)
                            layout.longest.merge(column, length, ::maxOf)
                            if (cell.number || column + 1 in cells) layout.enclosed.merge(column, length, ::maxOf)
                        }
                    }
                    "mergeCells" -> xml.children { xml.attribute("ref")?.let(::merge)?.let(layout.merges::add) }
                    "drawing" -> layout.drawing = xml.relation("id")
                }
            }
        }
        return layout
    }

    private fun longestLine(text: String) = text.lineSequence().maxOf { it.length }

    /** "A1:C2"; bozuksa ya da tek hücreyse null. */
    private fun merge(reference: String): Merge? {
        val (from, to) = reference.split(':').takeIf { it.size == 2 } ?: return null
        fun row(cell: String) = cell.dropWhile { it.isLetter() }.toIntOrNull()
        return Merge(row(from) ?: return null, column(from), row(to) ?: return null, column(to))
    }

    private fun table(part: String, layout: Layout) {
        val columns = layout.longest.keys.toIntArray()
        val widths = DoubleArray(columns.size) { i ->
            val column = columns[i]
            // Sağı boş metin (başlık satırı gibi) yana taşabilir, sütunu genişletmez.
            val needed = layout.enclosed[column] ?: layout.longest.getValue(column)
            (layout.widths[column]?.coerceIn(3.0, 60.0) ?: needed.toDouble().coerceIn(6.0, 28.0)) * EM_PER_CHARACTER + CELL_PADDING
        }
        val waiting = ArrayDeque(layout.merges.sortedBy { it.top })
        val active = mutableListOf<Merge>()
        var inPart = 0
        var previous = 0
        var full = false
        fun out() = chapters.last().body

        fun begin() {
            out().append("<div class=\"shw\"><table class=\"sh\" style=\"width:").append(em(widths.sum())).append("\"><colgroup>")
            for (width in widths) out().append("<col style=\"width:").append(em(width)).append("\"/>")
            out().append("</colgroup><tbody>")
        }

        fun end() {
            out().append("</tbody></table></div>\n")
        }

        begin()
        office.read(part) { xml ->
            xml.children { tag ->
                if (tag == "sheetData") rows(xml) { number, cells ->
                    if (full || cells.keys.none { it !in layout.hidden }) return@rows
                    if (this.cells + cells.size > MAX_CELLS) {
                        full = true
                        end()
                        out().append("<p class=\"none\">${escapeXml(string(R.string.book_table_cut, number))}</p>\n")
                        return@rows
                    }
                    this.cells += cells.size
                    active.removeAll { it.bottom < number }
                    while (waiting.isNotEmpty() && waiting.first().top <= number) waiting.removeFirst().let { if (it.bottom >= number) active += it }
                    if (inPart >= PART_ROWS) {
                        end()
                        chapters += DraftChapter()
                        begin()
                        inPart = 0
                    }
                    // Aradaki boş satırlar tek satıra iner.
                    if (inPart > 0 && number > previous + 1 && active.none { it.top <= previous }) {
                        out().append("<tr><td colspan=\"").append(columns.size).append("\">&#160;</td></tr>")
                    }
                    row(out(), number, cells, columns, widths, active, layout.rows, first = inPart == 0)
                    previous = number
                    inPart++
                }
            }
        }
        if (!full) end()
    }

    private fun row(
        out: StringBuilder,
        number: Int,
        cells: Map<Int, Cell>,
        columns: IntArray,
        widths: DoubleArray,
        merges: List<Merge>,
        rows: List<Int>,
        first: Boolean,
    ) {
        out.append("<tr>")
        var i = 0
        while (i < columns.size) {
            val merge = merges.firstOrNull { columns[i] in it.left..it.right }
            if (merge != null) {
                var span = 1
                while (i + span < columns.size && columns[i + span] <= merge.right) span++
                if (number == merge.top) {
                    merge.html = cells[merge.left]?.let(::html).orEmpty()
                    merge.number = cells[merge.left]?.number == true
                }
                // Yeni parçada, önceki parçada başlayan birleşmiş hücre yinelenir.
                if (first || number == merge.top || rows[index(rows, merge.top)] == number) {
                    cell(out, merge.html, span, index(rows, merge.bottom + 1) - index(rows, number), merge.number)
                }
                i += span
                continue
            }
            val cell = cells[columns[i]]
            var span = 1
            if (cell != null && !cell.number) {
                // Excel'de uzun metin yanındaki boş hücrelerin üstüne taşar.
                var room = widths[i]
                val wanted = longestLine(cell.text) * EM_PER_CHARACTER
                while (room < wanted && i + span < columns.size && columns[i + span] !in cells && merges.none { columns[i + span] in it.left..it.right }) {
                    room += widths[i + span]
                    span++
                }
            }
            cell(out, cell?.let(::html).orEmpty(), span, 1, cell?.number == true)
            i += span
        }
        out.append("</tr>")
    }

    /** [row] ya da ondan sonraki ilk dolu satırın sırası. */
    private fun index(rows: List<Int>, row: Int): Int = rows.binarySearch(row).let { if (it >= 0) it else -it - 1 }

    private fun html(cell: Cell): String {
        val text = escapeXml(cell.text).replace("\r\n", "\n").replace("\n", "<br/>")
        return if (cell.bold) "<b>$text</b>" else text
    }

    private fun cell(out: StringBuilder, html: String, columns: Int, rows: Int, number: Boolean) {
        out.append("<td")
        if (number) out.append(" class=\"nu\"")
        if (columns > 1) out.append(" colspan=\"").append(columns).append('"')
        if (rows > 1) out.append(" rowspan=\"").append(rows).append('"')
        out.append('>').append(html).append("</td>")
    }

    private fun em(value: Double) = String.format(Locale.ROOT, "%.1fem", value)

    /** Sayfanın üstünde duran resim, grafik ve metin kutuları; tablonun altında sıralanır. */
    private fun drawings(part: String) {
        val links = office.relations(part)
        val out = chapters.last().body
        office.read(part) { xml ->
            fun visit(tag: String) {
                when (tag) {
                    "Fallback" -> Unit
                    "pic" -> out.append("<div class=\"img\">").append(drawing.picture(xml, links)).append("</div>\n")
                    "chart" -> out.append("<p>").append(missing(string(R.string.book_chart))).append("</p>\n")
                    "relIds" -> out.append(drawing.smartArt(xml, links))
                    "txBody" -> out.append(drawing.textBody(xml, links) { false })
                    else -> xml.children(::visit)
                }
            }
            xml.children(::visit)
        }
    }

    private companion object {
        const val MAX_COLUMN = 16_384
        const val MAX_CELLS = 200_000
        const val PART_ROWS = 200
        const val EM_PER_CHARACTER = 0.6
        const val CELL_PADDING = 0.8

        // ReadiumCSS satırı 40rem ile sınırlar; tablo geniş ekranın tamamını kullanır.
        const val WIDE = "html:root body{max-width:none!important}"
    }
}
