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
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.EOFException
import java.io.File
import java.io.FilterInputStream
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipException
import java.util.zip.ZipFile

/**
 * Office Open XML paketi (docx, xlsx, pptx): zip içindeki XML parçaları ve aralarındaki bağlantılar.
 * Açılmış boyutlar sınırlıdır; küçük bir zip belleği ya da işlemciyi tüketemez.
 */
internal class OfficeFile private constructor(
    private val zip: ZipFile,
    /** Ad alanlarını işleyen yeni bir okuyucu. */
    private val newParser: () -> XmlPullParser,
) : Closeable {

    class Relation(val type: String, val target: String, val external: Boolean)

    // Parça adlarında büyük/küçük harf ayrımı yoktur.
    private val entries: Map<String, ZipEntry> = zip.entries().asSequence().associateBy { key(it.name) }
    private var budget = MAX_TOTAL

    /** Belgenin asıl parçası (ör. word/document.xml). */
    val main: String = relations("").values.firstOrNull { it.type == "officeDocument" }?.target
        ?: throw ConvertException(string(R.string.office_damaged))

    /** [part] içindeki kimlikler (r:id) → hedefleri. Hiç bağlantısı yoksa boş. */
    fun relations(part: String): Map<String, Relation> {
        val folder = part.substringBeforeLast('/', "")
        val rels = "$folder/_rels/${part.substringAfterLast('/')}.rels".removePrefix("/")
        if (key(rels) !in entries) return emptyMap()
        val found = HashMap<String, Relation>()
        read(rels) { xml ->
            xml.children { tag ->
                val id = xml.attribute("Id")
                val target = xml.attribute("Target")
                if (tag == "Relationship" && id != null && target != null) {
                    val external = xml.attribute("TargetMode") == "External"
                    val type = xml.attribute("Type").orEmpty().substringAfterLast('/')
                    found[id] = Relation(type, if (external) target else resolve(folder, target), external)
                }
            }
        }
        return found
    }

    /** Parçayı kök etiketinde durmuş okuyucuyla verir. */
    fun <T> read(part: String, block: (XmlPullParser) -> T): T = open(part, MAX_XML).use { input ->
        val xml = newParser()
        xml.setInput(input, null) // kodlama XML bildiriminden
        while (xml.eventType != XmlPullParser.START_TAG) {
            if (xml.advance() == XmlPullParser.END_DOCUMENT) throw ConvertException(string(R.string.file_damaged))
        }
        block(xml)
    }

    fun bytes(part: String): ByteArray = open(part, MAX_IMAGE).use { it.readBytes() }

    /** İlk [count] bayt; parça daha kısaysa ya da pakette yoksa eldeki kadarı. */
    fun head(part: String, count: Int): ByteArray {
        if (key(part) !in entries) return ByteArray(0)
        val out = ByteArrayOutputStream()
        open(part, MAX_IMAGE).use { input ->
            while (out.size() < count) {
                val b = input.read()
                if (b < 0) break
                out.write(b)
            }
        }
        return out.toByteArray()
    }

    override fun close() = zip.close()

    private fun open(part: String, limit: Long): InputStream {
        val entry = entries[key(part)] ?: throw ConvertException(string(R.string.office_part_missing, part))
        return Limited(zip.getInputStream(entry), limit)
    }

    private inner class Limited(input: InputStream, private var left: Long) : FilterInputStream(input) {
        override fun read(): Int = super.read().also { if (it >= 0) count(1) }
        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { if (it > 0) count(it) }

        private fun count(n: Int) {
            left -= n
            budget -= n
            if (left < 0 || budget < 0) throw ConvertException(string(R.string.file_too_large))
        }
    }

    companion object {
        private const val MAX_XML = 64L * 1024 * 1024
        private const val MAX_IMAGE = 32L * 1024 * 1024
        private const val MAX_TOTAL = 512L * 1024 * 1024
        private val OLE = byteArrayOf(0xD0.toByte(), 0xCF.toByte(), 0x11, 0xE0.toByte())

        /** @throws ConvertException şifreli, eski biçimde, bozuk ya da çok büyük */
        fun <T> open(file: File, newParser: () -> XmlPullParser, block: (OfficeFile) -> T): T {
            // Parola korumalı belge ve eski biçimler aynı kapsayıcıyı (OLE) kullanır.
            if (file.inputStream().use { input -> OLE.all { input.read().toByte() == it } }) {
                throw ConvertException(
                    string(R.string.office_locked_or_old),
                )
            }
            try {
                return ZipFile(file, Charsets.ISO_8859_1).use { zip -> block(OfficeFile(zip, newParser)) }
            } catch (e: ZipException) {
                throw ConvertException(string(R.string.file_damaged))
            } catch (e: EOFException) {
                throw ConvertException(string(R.string.file_damaged))
            } catch (e: XmlPullParserException) {
                throw ConvertException(string(R.string.file_damaged))
            }
        }

        private fun key(name: String) = name.replace('\\', '/').lowercase()

        private fun resolve(folder: String, target: String): String {
            val path = ArrayDeque<String>()
            val full = if (target.startsWith("/")) target else "$folder/$target"
            for (step in full.split('/')) {
                when (step) {
                    "", "." -> Unit
                    ".." -> path.removeLastOrNull()
                    else -> path.addLast(step)
                }
            }
            return path.joinToString("/")
        }
    }
}

private const val MAX_DEPTH = 256

/**
 * Bulunulan etiketin çocuklarını sırayla verir, bitince etiketin kapanışında durur.
 * [block] çocuğun içini okumak zorunda değildir; okunmayan kısım atlanır.
 */
internal inline fun XmlPullParser.children(block: (String) -> Unit) {
    val parent = depth
    while (true) {
        when (advance()) {
            XmlPullParser.END_DOCUMENT -> throw XmlPullParserException("beklenmeyen son")
            XmlPullParser.END_TAG -> if (depth == parent) return
            XmlPullParser.START_TAG -> {
                val child = depth
                checkDepth(child)
                block(name)
                while (!(eventType == XmlPullParser.END_TAG && depth == child)) {
                    if (advance() == XmlPullParser.END_DOCUMENT) throw XmlPullParserException("beklenmeyen son")
                }
            }
        }
    }
}

/** [XmlPullParser.next]; okuyucu tanımsız ad alanı önekinde XML hatası yerine RuntimeException atar. */
internal fun XmlPullParser.advance(): Int = try {
    next()
} catch (e: RuntimeException) {
    throw XmlPullParserException(e.message)
}

/** Okuma özyinelemelidir; kötü niyetli iç içe etiketler yığını taşırmasın. */
internal fun checkDepth(depth: Int) {
    if (depth > MAX_DEPTH) throw ConvertException(string(R.string.file_damaged))
}

/** Etiketin içindeki bütün metin. */
internal fun XmlPullParser.text(): String {
    val end = depth
    val text = StringBuilder()
    while (!(advance() == XmlPullParser.END_TAG && depth == end)) {
        if (eventType == XmlPullParser.END_DOCUMENT) throw XmlPullParserException("beklenmeyen son")
        if (eventType == XmlPullParser.TEXT) text.append(this.text)
    }
    return text.toString()
}

/** Öneki ne olursa olsun yerel adıyla; aynı adlı bağlantı kimliği (r:id) sayılmaz. */
internal fun XmlPullParser.attribute(name: String): String? = attribute(name, relation = false)

/** Bağlantı kimliği: r:id, r:embed vb. */
internal fun XmlPullParser.relation(name: String): String? = attribute(name, relation = true)

private fun XmlPullParser.attribute(name: String, relation: Boolean): String? {
    for (i in 0 until attributeCount) {
        if (getAttributeName(i) == name && getAttributeNamespace(i).orEmpty().endsWith("/relationships") == relation) {
            return getAttributeValue(i)
        }
    }
    return null
}
