/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.incoming

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.withStarted
import io.github.tekno5005.ecreader.AppActivity
import io.github.tekno5005.ecreader.AppContainer
import io.github.tekno5005.ecreader.BookActivity
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.ui.components.dialogBorder
import io.github.tekno5005.ecreader.ui.theme.ECReaderTheme
import kotlinx.coroutines.launch

/**
 * "Birlikte aç" ve "Paylaş"ın girişi: dosyayı kütüphaneye alır, kitabın penceresini açar ve kapanır. Saydamdır; büyük dosya
 * kopyalanırken gönderen uygulamanın üstünde yalnızca bekleme halkası görünür. Geri tuşu kopyalamayı bırakır.
 */
class OpenFileActivity : ComponentActivity() {
    private val container: AppContainer by lazy { AppContainer.of(this) }
    private var error by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        // Dosya kopyalanırken hazırlanır; kitap açılırken beklenmesin.
        container.appScope.launch { container.readium }
        lifecycleScope.launch {
            try {
                val bookId = container.incoming.receive(intent)
                // Android arka plandaki uygulamaya pencere açtırmaz; bu arada başka uygulamaya geçildiyse dönüş beklenir.
                withStarted { show(bookId) }
            } catch (e: IncomingFileException) {
                error = e.message
            }
        }
        setContent {
            val appearance by container.appearance.collectAsStateWithLifecycle()
            appearance?.let {
                ECReaderTheme(it.themeMode, it.accent, it.theme, it.menuText, container.settings.userFonts, transparentWindow = true) {
                    Content()
                }
            }
        }
    }

    private fun show(bookId: Long) {
        val inLibraryWindow = container.library.isOpened(bookId) && !BookActivity.isOpen(this, bookId)
        startActivity(if (inLibraryWindow) Intent(this, AppActivity::class.java) else BookActivity.intent(this, bookId))
        finish()
    }

    @Composable
    private fun Content() {
        val message = error
        if (message == null) {
            Dialog(onDismissRequest = ::finish, DialogProperties(dismissOnClickOutside = false)) { CircularProgressIndicator() }
        } else {
            AlertDialog(
                modifier = Modifier.dialogBorder(),
                onDismissRequest = ::finish,
                title = { Text(string(R.string.file_not_opened)) },
                text = { Text(message) },
                confirmButton = { TextButton(onClick = ::finish) { Text(string(R.string.ok)) } },
            )
        }
    }
}
