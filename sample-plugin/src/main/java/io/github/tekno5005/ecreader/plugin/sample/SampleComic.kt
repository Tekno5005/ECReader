/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugin.sample

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import io.github.tekno5005.ecreader.plugin.api.ChapterImages
import java.io.File
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.concurrent.thread

/** Ağ kullanmayan resimli bölüm: resimler arka planda çizilir, bitince [dir] içinde tek zip olur. */
class SampleComic(private val dir: File) {
    private val file = File(dir, "ornek-1.zip")
    private var worker: Thread? = null
    private var done = 0
    private var error: String? = null

    @Synchronized
    fun prepare(): ChapterImages {
        error?.let {
            error = null
            throw IllegalStateException(it)
        }
        if (file.isFile) return ChapterImages(true, HEIGHTS.size, HEIGHTS.size, file.name)
        if (worker == null) {
            done = 0
            worker = thread(name = "sample-comic") { draw() }
        }
        return ChapterImages(false, done, HEIGHTS.size)
    }

    @Synchronized
    fun stop() {
        worker?.interrupt()
        worker = null
    }

    /** Durdurulan iş, yerine başlayanın sayacına ve dosyasına dokunmaz. */
    @Synchronized
    private fun ifCurrent(action: () -> Unit): Boolean {
        if (worker !== Thread.currentThread()) return false
        action()
        return true
    }

    private fun draw() {
        var part: File? = null
        try {
            dir.mkdirs()
            part = File.createTempFile("ornek", ".part", dir)
            ZipOutputStream(part.outputStream().buffered()).use { zip ->
                zip.setLevel(0)
                HEIGHTS.forEachIndexed { i, height ->
                    zip.putNextEntry(ZipEntry("%04d".format(i + 1)))
                    val page = page(i + 1, height)
                    page.compress(Bitmap.CompressFormat.JPEG, 85, zip)
                    page.recycle()
                    zip.closeEntry()
                    if (!ifCurrent { done = i + 1 }) return
                }
            }
            ifCurrent {
                if (!part.renameTo(file)) error = "Örnek bölüm kaydedilemedi."
            }
        } catch (e: IOException) {
            ifCurrent { error = "Örnek bölüm hazırlanamadı: ${e.message}" }
        } finally {
            part?.delete()
            ifCurrent { worker = null }
        }
    }

    /** Her 500 pikselde yüksekliği yazan sayfa; kayma, boşluk ve bulanıklık kolay görülür. */
    private fun page(number: Int, height: Int): Bitmap {
        val bitmap = Bitmap.createBitmap(WIDTH, height, Bitmap.Config.RGB_565)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        for (top in 0 until height step BAND) {
            paint.color = if (top / BAND % 2 == 0) Color.rgb(236, 236, 236) else Color.rgb(208, 208, 208)
            canvas.drawRect(0f, top.toFloat(), WIDTH.toFloat(), (top + BAND).toFloat(), paint)
            paint.color = Color.BLACK
            paint.textSize = 48f
            canvas.drawText("Resim $number / ${HEIGHTS.size}", 40f, top + 80f, paint)
            paint.textSize = 30f
            canvas.drawText("$top / $height piksel", 40f, top + 130f, paint)
        }
        return bitmap
    }

    private companion object {
        const val WIDTH = 800
        const val BAND = 500
        /** Üçüncüsü 15.000 pikseli aşar. */
        val HEIGHTS = listOf(4000, 6000, 16000, 5000, 3000)
    }
}
