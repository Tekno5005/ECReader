/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugin.lncrawl

import android.app.Activity
import android.app.AlertDialog
import android.os.Bundle
import android.text.InputType
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import kotlin.concurrent.thread

/** Sunucu adresi ve giriş bilgileri. Bilgiler ancak sunucuya giriş başarılı olursa kaydedilir. */
class SettingsActivity : Activity() {
    private val store by lazy { AccountStore(this) }
    private lateinit var server: EditText
    private lateinit var user: EditText
    private lateinit var password: EditText
    private lateinit var readerKey: EditText
    private lateinit var sites: EditText
    private lateinit var status: TextView
    private lateinit var save: Button
    private lateinit var clear: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        val saved = store.load()
        val pad = dp(20)
        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        column.add(TextView(this).apply {
            text = "lncrawl sunucusu"
            textSize = 22f
        })
        val uri = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI
        server = column.field("Sunucu adresi (https://…)", uri, saved?.server)
        user = column.field(
            "Kullanıcı adı veya e-posta",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS,
            saved?.user,
        ).apply { setAutofillHints(View.AUTOFILL_HINT_USERNAME) }
        password = column.field(
            if (saved == null) "Şifre" else "Şifre (kayıtlı; değiştirmek için yazın)",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
            null,
        ).apply {
            setAutofillHints(View.AUTOFILL_HINT_PASSWORD)
            isSaveEnabled = false
        }
        readerKey = column.field(
            if (saved?.readerKey.isNullOrEmpty()) "Gizli anahtar (sunucu istiyorsa)" else "Gizli anahtar (kayıtlı; değiştirmek için yazın)",
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD,
            null,
        ).apply {
            importantForAutofill = View.IMPORTANT_FOR_AUTOFILL_NO
            isSaveEnabled = false
        }
        sites = column.field(
            "Aranacak siteler (her satıra bir adres; boş bırakılırsa sunucudaki bütün siteler)",
            uri or InputType.TYPE_TEXT_FLAG_MULTI_LINE,
            saved?.sites?.joinToString("\n"),
        )
        status = TextView(this).apply { setPadding(0, dp(16), 0, 0) }
        save = Button(this).apply {
            text = "Kaydet ve bağlan"
            setOnClickListener { save() }
        }
        clear = Button(this).apply {
            text = "Bilgileri sil"
            isEnabled = saved != null
            setOnClickListener { clear() }
        }
        column.add(status)
        column.add(save)
        column.add(clear)
        column.add(TextView(this).apply {
            text = "Bilgiler bu telefonda, Android Keystore anahtarıyla şifrelenmiş olarak saklanır ve yalnızca " +
                "yukarıdaki sunucuya gönderilir."
            setPadding(0, dp(12), 0, 0)
        })
        column.add(Button(this).apply {
            text = "Lisanslar"
            setOnClickListener { showLicenses() }
        })
        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(column)
        })
    }

    private fun showLicenses() {
        val text = assets.open("licenses.txt").bufferedReader().use { it.readText() }
        AlertDialog.Builder(this).setTitle("Lisanslar").setMessage(text).setPositiveButton("Kapat", null).show()
    }

    private fun save() {
        val old = store.load()
        val account = try {
            val address = Links.server(server.text.toString())
            val name = user.text.toString().trim()
            require(name.isNotEmpty()) { "Kullanıcı adını yazın." }
            // Kayıtlı şifre yalnızca kaydedildiği sunucuya ve hesaba gönderilir.
            val secret = password.text.toString().ifEmpty {
                old?.takeIf { it.server == address && it.user == name }?.password.orEmpty()
            }
            require(secret.isNotEmpty()) { "Şifreyi yazın." }
            val key = Links.readerKey(readerKey.text.toString()).ifEmpty {
                old?.takeIf { it.server == address }?.readerKey.orEmpty()
            }
            Account(address, name, secret, Links.sites(sites.text.toString()), key)
        } catch (e: IllegalArgumentException) {
            status.text = e.message
            return
        }
        busy(true)
        status.text = "Bağlanılıyor…"
        thread(name = "lncrawl-login") {
            val message = try {
                val session = object : TokenStore {
                    override var token: String? = null
                }
                LncrawlClient(account, session, HttpsTransport()).login()
                store.save(account, session.token)
                runOnUiThread {
                    password.setText("")
                    readerKey.setText("")
                    server.setText(account.server)
                    sites.setText(account.sites.joinToString("\n"))
                    clear.isEnabled = true
                }
                "Bağlandı ve kaydedildi. ECReader'a dönebilirsiniz."
            } catch (e: Exception) {
                (e.message ?: "Bağlanılamadı.") + "\nBilgiler kaydedilmedi."
            }
            runOnUiThread {
                status.text = message
                busy(false)
            }
        }
    }

    private fun clear() {
        store.clear()
        listOf(server, user, password, readerKey, sites).forEach { it.setText("") }
        clear.isEnabled = false
        status.text = "Bilgiler silindi."
    }

    private fun busy(on: Boolean) {
        save.isEnabled = !on
        save.text = if (on) "Bekleyin…" else "Kaydet ve bağlan"
    }

    private fun LinearLayout.field(label: String, type: Int, value: String?): EditText {
        val input = EditText(context).apply {
            id = View.generateViewId()
            inputType = type
            if (type and InputType.TYPE_TEXT_FLAG_MULTI_LINE == 0) {
                setSingleLine()
                // setSingleLine şifre gizlemeyi kaldırabildiği için tür yeniden verilir.
                inputType = type
            }
            setText(value.orEmpty())
        }
        add(TextView(context).apply {
            text = label
            labelFor = input.id
            setPadding(0, dp(16), 0, 0)
        })
        add(input)
        return input
    }

    private fun LinearLayout.add(view: View) =
        addView(view, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
