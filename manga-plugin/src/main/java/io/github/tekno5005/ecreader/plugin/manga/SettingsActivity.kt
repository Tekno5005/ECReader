/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugin.manga

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.IOException
import kotlin.concurrent.thread

/** Site eklentilerini kurma, güncelleme ve kaldırma. */
class SettingsActivity : Activity() {
    private lateinit var pick: Button
    private lateinit var status: TextView
    private lateinit var list: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = dp(20)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        column.add(TextView(this).apply {
            text = "Site eklentileri"
            textSize = 22f
        })
        column.add(TextView(this).apply {
            text = "Telefonunuza indirdiğiniz bir Mihon site eklentisini (APK, sürüm 1.4 veya 1.6) seçin. Eklentinin kodu bu " +
                "uygulamanın içinde çalışır ve internete çıkar; yalnızca güvendiğiniz kaynaktan kurun."
            setPadding(0, dp(12), 0, dp(12))
        })
        pick = Button(this).apply {
            text = "Eklenti dosyası seç"
            setOnClickListener { pick() }
        }
        column.add(pick)
        status = TextView(this).apply { setPadding(0, dp(12), 0, dp(12)) }
        column.add(status)
        list = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        column.add(list)
        column.add(Button(this).apply {
            text = "Lisanslar"
            setOnClickListener { showLicenses() }
        })
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(column)
        })
        work("Yükleniyor…") { "" }
    }

    private fun showLicenses() {
        val text = assets.open("licenses.txt").bufferedReader().use { it.readText() }
        AlertDialog.Builder(this).setTitle("Lisanslar").setMessage(text).setPositiveButton("Kapat", null).show()
    }

    private fun pick() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
        startActivityForResult(intent, PICK)
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val uri = data?.data
        if (requestCode == PICK && resultCode == RESULT_OK && uri != null) check(uri)
    }

    private fun check(uri: Uri) = work("Dosya denetleniyor…") {
        val input = contentResolver.openInputStream(uri) ?: throw IOException("Dosya açılamadı")
        val extensions = Extensions.get(this)
        val info = input.use { extensions.prepare(it) }
        val current = extensions.installed(info.packageName)
        runOnUiThread { confirmInstall(info, current) }
        ""
    }

    private fun confirmInstall(info: ExtensionPackage, current: ExtensionPackage?) {
        if (isFinishing || isDestroyed) return
        fun discard() {
            thread { Extensions.get(this).discard(info) }
        }
        AlertDialog.Builder(this)
            .setTitle(if (current == null) "Eklenti kurulsun mu?" else "Eklenti güncellensin mi?")
            .setMessage(
                "${info.name}\n\nPaket: ${info.packageName}\nSürüm: " +
                    (if (current == null) "" else "${current.versionName} → ") + "${info.versionName}\n\n" +
                    "İmza (SHA-256):\n${fingerprint(info)}" +
                    if (current == null) "" else "\n\nİmza kurulu olanla aynı.",
            )
            .setPositiveButton(if (current == null) "Kur" else "Güncelle") { _, _ ->
                work("Kuruluyor…") { extensionStatus(Extensions.get(this).install(info)) }
            }
            .setNegativeButton("Vazgeç") { _, _ -> discard() }
            .setOnCancelListener { discard() }
            .show()
    }

    private fun confirmRemove(info: ExtensionPackage) {
        AlertDialog.Builder(this)
            .setTitle("Eklenti kaldırılsın mı?")
            .setMessage("${info.name} kaldırılacak; siteleri aramada görünmeyecek.")
            .setPositiveButton("Kaldır") { _, _ ->
                work("Kaldırılıyor…") {
                    Extensions.get(this).remove(info.packageName)
                    "${info.name} kaldırıldı."
                }
            }
            .setNegativeButton("Vazgeç", null)
            .show()
    }

    /** [action] arka planda çalışır; sonunda liste yenilenir ve döndürdüğü yazı gösterilir. */
    private fun work(message: String, action: () -> String) {
        pick.isEnabled = false
        status.text = message
        thread(name = "manga-settings") {
            val result = try {
                action()
            } catch (e: MangaException) {
                e.message.orEmpty()
            } catch (e: IOException) {
                "Dosya okunamadı: ${e.message}"
            } catch (e: SecurityException) {
                "Dosya okunamadı: ${e.message}"
            }
            val installed = Extensions.get(this).all()
            runOnUiThread {
                status.text = result
                status.visibility = if (result.isEmpty()) View.GONE else View.VISIBLE
                pick.isEnabled = true
                show(installed)
            }
        }
        status.visibility = View.VISIBLE
    }

    private fun show(installed: List<InstalledExtension>) {
        list.removeAllViews()
        if (installed.isEmpty()) list.add(TextView(this).apply { text = "Kurulu site eklentisi yok." })
        installed.forEach { extension ->
            val info = extension.info
            list.add(TextView(this).apply {
                text = info.name
                textSize = 18f
                setPadding(0, dp(16), 0, 0)
            })
            list.add(TextView(this).apply {
                text = "${info.packageName} · ${info.versionName}\n${extensionStatus(extension)}\n" +
                    "İmza (SHA-256):\n${fingerprint(info)}"
                setTextIsSelectable(true)
            })
            list.add(Button(this).apply {
                text = "Kaldır"
                contentDescription = "${info.name} eklentisini kaldır"
                setOnClickListener { confirmRemove(info) }
            })
        }
    }

    private fun extensionStatus(extension: InstalledExtension): String = extension.error
        ?: extension.sites.map { it.label }.let { names ->
            "Siteler: " + names.take(MAX_NAMES).joinToString() + if (names.size > MAX_NAMES) " ve ${names.size - MAX_NAMES} site daha" else ""
        }

    private fun fingerprint(info: ExtensionPackage) =
        info.signatures.joinToString("\n\n") { it.chunked(4).joinToString(" ") }

    private fun LinearLayout.add(view: View) =
        addView(view, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private companion object {
        const val PICK = 1
        const val MAX_NAMES = 8
    }
}
