/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.navigation

import android.net.Uri
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.tekno5005.ecreader.AppContainer
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.appicon.AppIconScreen
import io.github.tekno5005.ecreader.incoming.IncomingFileException
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.library.LeftoverNotesScreen
import io.github.tekno5005.ecreader.library.LibraryScreen
import io.github.tekno5005.ecreader.library.LibraryViewModel
import io.github.tekno5005.ecreader.library.SettingsScreen
import io.github.tekno5005.ecreader.licenses.LicensesScreen
import io.github.tekno5005.ecreader.reader.ReaderScreen
import io.github.tekno5005.ecreader.reader.pdf.openInOtherViewer
import io.github.tekno5005.ecreader.themes.ThemesScreen
import io.github.tekno5005.ecreader.ui.components.dialogBorder
import io.github.tekno5005.ecreader.dictionary.DictionaryScreen
import io.github.tekno5005.ecreader.vocabulary.VocabularyScreen
import io.github.tekno5005.ecreader.plugins.ChapterScreen
import io.github.tekno5005.ecreader.plugins.NovelScreen
import io.github.tekno5005.ecreader.plugins.PluginRepository
import io.github.tekno5005.ecreader.plugins.PluginsScreen
import io.github.tekno5005.ecreader.plugins.SourceScreen
import io.github.tekno5005.ecreader.stats.ReadingStatsScreen
import io.github.tekno5005.ecreader.sync.Pairing
import io.github.tekno5005.ecreader.sync.PairingScreen
import io.github.tekno5005.ecreader.sync.SyncScreen
import io.github.tekno5005.ecreader.updates.UpdateScreen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

object Routes {
    const val LIBRARY = "library"
    const val READER = "reader/{bookId}"
    const val SETTINGS = "settings"
    const val VOCABULARY = "vocabulary"
    const val DICTIONARY = "dictionary"
    const val STATS = "stats"
    const val LEFTOVERS = "leftovers"
    const val PLUGINS = "plugins"
    const val UPDATE = "update"
    const val SYNC = "sync"
    const val PAIR = "pair"
    const val THEMES = "themes"
    const val APP_ICON = "appIcon"
    const val LICENSES = "licenses"
    const val SOURCE = "source/{pkg}"
    const val NOVEL = "source/{pkg}/novel/{url}"
    const val CHAPTER = "source/{pkg}/novel/{url}/{index}"
    fun source(pkg: String) = "source/$pkg"
    fun novel(pkg: String, url: String) = "source/$pkg/novel/${Uri.encode(url)}"
    fun chapter(pkg: String, url: String, index: Int) = "source/$pkg/novel/${Uri.encode(url)}/$index"
    fun reader(bookId: Long) = "reader/$bookId"
}

/** Ekran değişirken geçişin süresi; Navigation'ın kendi süresi 700 ms. */
private const val SCREEN_FADE_MS = 200

/** Başka uygulamaya verilemeyen kitap. */
private class HandOffError(val bookId: Long, val message: String)

@Composable
fun ECReaderNavHost(container: AppContainer, noticeBook: MutableStateFlow<String?>, incomingFile: MutableStateFlow<Uri?>) {
    val nav = rememberNavController()
    // Kapanan ekran, geçiş bitene kadar dokunulabilir durur. Hızlı ikinci dokunuş aynı ekranı bir daha açmasın;
    // geri düğmesinde de alttaki ekranı kapatmasın (kütüphane de kapanınca boş ekran kalırdı).
    fun open(route: String) = nav.navigate(route) { launchSingleTop = true }
    fun close(route: String) {
        nav.popBackStack(route, inclusive = true)
    }
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var handOffError by remember { mutableStateOf<HandOffError?>(null) }
    fun openBook(id: Long) {
        scope.launch {
            val book = container.library.book(id)
            if (book != null && container.settings.opensElsewhere(book)) {
                handOffError = openInOtherViewer(context, book)?.let { HandOffError(id, it) }
            } else {
                open(Routes.reader(id))
            }
        }
    }
    // Açılışta son kitap: Activity her oluşturulduğunda bir kez; geri tuşu kütüphaneye döner.
    // Bildirimle veya başka uygulamadan bir dosyayla açıldıysa onun yerine o kitap gösterilir.
    val bookGiven = remember { noticeBook.value != null || incomingFile.value != null }
    LaunchedEffect(Unit) {
        if (bookGiven || !container.settings.autoOpenLast.first()) return@LaunchedEffect
        val last = container.library.lastOpenedBookId()?.let { container.library.book(it) } ?: return@LaunchedEffect
        // Başka uygulamada açılan PDF için kütüphanede kalınır; yoksa ECReader her açılışta oraya atlar.
        if (container.settings.opensElsewhere(last)) return@LaunchedEffect
        if (nav.currentDestination?.route == Routes.LIBRARY) open(Routes.reader(last.id))
    }
    LaunchedEffect(Unit) {
        noticeBook.filterNotNull().collect { id ->
            container.offline.load()
            // Kitap bu arada silindiyse kütüphanede kalınır.
            container.offline.books.value[id]?.book?.let { book ->
                nav.navigate(Routes.novel(book.pkg, book.url)) { popUpTo(Routes.LIBRARY) }
            }
            noticeBook.compareAndSet(id, null)
        }
    }
    var incomingError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        // Yeni dosya gelince veya bekleme penceresi kapatılınca süren kopyalama bırakılır.
        incomingFile.collectLatest { file ->
            if (file == null) return@collectLatest
            incomingError = null
            try {
                val id = container.incoming.receive(file)
                val shown = nav.currentBackStackEntry
                // Kitap zaten ekrandaysa olduğu gibi kalır.
                if (shown?.destination?.route != Routes.READER || shown.arguments?.getLong("bookId") != id) {
                    nav.navigate(Routes.reader(id)) { popUpTo(Routes.LIBRARY) }
                }
            } catch (e: IncomingFileException) {
                incomingError = e.message
            }
            incomingFile.compareAndSet(file, null)
        }
    }
    NavHost(
        navController = nav,
        startDestination = Routes.LIBRARY,
        enterTransition = { fadeIn(tween(SCREEN_FADE_MS)) },
        exitTransition = { fadeOut(tween(SCREEN_FADE_MS)) },
    ) {
        composable(Routes.LIBRARY) {
            LibraryScreen(
                container = container,
                onOpenBook = ::openBook,
                onOpenSettings = { open(Routes.SETTINGS) },
                onOpenNovels = { open(Routes.source(PluginRepository.LNCRAWL)) },
                onOpenManga = { open(Routes.source(PluginRepository.MANGA)) },
            )
        }
        composable(
            Routes.READER,
            arguments = listOf(navArgument("bookId") { type = NavType.LongType }),
        ) { entry ->
            ReaderScreen(
                bookId = entry.arguments?.getLong("bookId") ?: -1L,
                container = container,
                onBack = { close(Routes.READER) },
            )
        }
        composable(Routes.SETTINGS) { entry ->
            // Klasör ve raf işleri kütüphanenindir; ayarlar kapanınca yarım kalmaz, sonucu kütüphanede görünür.
            val library = remember(entry) { nav.getBackStackEntry(Routes.LIBRARY) }
            SettingsScreen(
                vm = viewModel(library, factory = LibraryViewModel.factory(container)),
                settings = container.settings,
                onOpenVocabulary = { open(Routes.VOCABULARY) },
                onOpenDictionary = { open(Routes.DICTIONARY) },
                onOpenStats = { open(Routes.STATS) },
                onOpenLeftovers = { open(Routes.LEFTOVERS) },
                onOpenPlugins = { open(Routes.PLUGINS) },
                onOpenUpdate = { open(Routes.UPDATE) },
                onOpenSync = { open(Routes.SYNC) },
                onOpenThemes = { open(Routes.THEMES) },
                onOpenAppIcon = { open(Routes.APP_ICON) },
                onOpenLicenses = { open(Routes.LICENSES) },
                onBack = { close(Routes.SETTINGS) },
            )
        }
        composable(Routes.VOCABULARY) {
            VocabularyScreen(words = container.words, plugins = container.plugins, onBack = { close(Routes.VOCABULARY) })
        }
        composable(Routes.DICTIONARY) {
            DictionaryScreen(container.words.dictionaries, container.translation, onBack = { close(Routes.DICTIONARY) })
        }
        composable(Routes.STATS) {
            ReadingStatsScreen(database = container.database, onBack = { close(Routes.STATS) })
        }
        composable(Routes.LEFTOVERS) {
            LeftoverNotesScreen(annotations = container.annotations, onBack = { close(Routes.LEFTOVERS) })
        }
        composable(Routes.SYNC) {
            SyncScreen(
                sync = container.sync,
                direct = container.directSync,
                settings = container.settings,
                onPair = { open(Routes.PAIR) },
                onBack = { close(Routes.SYNC) },
            )
        }
        composable(Routes.PAIR) {
            PairingScreen(pairing = remember { Pairing(container.directSync) }, onBack = { close(Routes.PAIR) })
        }
        composable(Routes.THEMES) {
            ThemesScreen(settings = container.settings, onBack = { close(Routes.THEMES) })
        }
        composable(Routes.APP_ICON) {
            AppIconScreen(onBack = { close(Routes.APP_ICON) })
        }
        composable(Routes.LICENSES) {
            LicensesScreen(onBack = { close(Routes.LICENSES) })
        }
        composable(Routes.UPDATE) {
            UpdateScreen(updates = container.updates, onBack = { close(Routes.UPDATE) })
        }
        composable(Routes.PLUGINS) {
            PluginsScreen(
                repo = container.plugins,
                offline = container.offline,
                updates = container.updates,
                onOpenNovel = { pkg, url -> open(Routes.novel(pkg, url)) },
                onOpen = { pkg -> open(Routes.source(pkg)) },
                onBack = { close(Routes.PLUGINS) },
            )
        }
        composable(Routes.SOURCE, arguments = listOf(navArgument("pkg") { type = NavType.StringType })) { e ->
            val pkg = e.arguments?.getString("pkg").orEmpty()
            SourceScreen(
                repo = container.plugins,
                offline = container.offline,
                pkg = pkg,
                onOpenNovel = { url -> open(Routes.novel(pkg, url)) },
                onBack = { close(Routes.SOURCE) },
            )
        }
        composable(
            Routes.NOVEL,
            arguments = listOf(
                navArgument("pkg") { type = NavType.StringType },
                navArgument("url") { type = NavType.StringType },
            ),
        ) { e ->
            val pkg = e.arguments?.getString("pkg").orEmpty()
            val url = e.arguments?.getString("url").orEmpty()
            NovelScreen(
                repo = container.plugins,
                offline = container.offline,
                pkg = pkg,
                url = url,
                onOpenChapter = { i -> open(Routes.chapter(pkg, url, i)) },
                onBack = { close(Routes.NOVEL) },
            )
        }
        composable(
            Routes.CHAPTER,
            arguments = listOf(
                navArgument("pkg") { type = NavType.StringType },
                navArgument("url") { type = NavType.StringType },
                navArgument("index") { type = NavType.IntType },
            ),
        ) { e ->
            val pkg = e.arguments?.getString("pkg").orEmpty()
            val url = e.arguments?.getString("url").orEmpty()
            ChapterScreen(
                container = container,
                pkg = pkg,
                novelUrl = url,
                index = e.arguments?.getInt("index") ?: 0,
                // Önceki/sonraki bölüm: geri tuşu bölüm listesine dönsün diye yığına eklenmez.
                onNavigate = { i ->
                    nav.navigate(Routes.chapter(pkg, url, i)) { popUpTo(Routes.NOVEL) }
                },
                onBack = { close(Routes.CHAPTER) },
            )
        }
    }

    val receiving by incomingFile.collectAsStateWithLifecycle()
    if (receiving != null) {
        Dialog(onDismissRequest = { incomingFile.value = null }, DialogProperties(dismissOnClickOutside = false)) {
            CircularProgressIndicator()
        }
    }
    handOffError?.let { error ->
        AlertDialog(
            modifier = Modifier.dialogBorder(),
            onDismissRequest = { handOffError = null },
            title = { Text(string(R.string.other_app_failed)) },
            text = { Text(error.message) },
            confirmButton = {
                TextButton(
                    onClick = {
                        handOffError = null
                        open(Routes.reader(error.bookId))
                    },
                ) { Text(string(R.string.open_in_ecreader)) }
            },
            dismissButton = { TextButton(onClick = { handOffError = null }) { Text(string(R.string.close)) } },
        )
    }
    incomingError?.let { message ->
        AlertDialog(
            modifier = Modifier.dialogBorder(),
            onDismissRequest = { incomingError = null },
            title = { Text(string(R.string.file_not_opened)) },
            text = { Text(message) },
            confirmButton = { TextButton(onClick = { incomingError = null }) { Text(string(R.string.ok)) } },
        )
    }
}
