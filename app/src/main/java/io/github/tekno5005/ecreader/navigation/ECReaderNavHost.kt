/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.navigation

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.tekno5005.ecreader.AppContainer
import io.github.tekno5005.ecreader.library.LibraryScreen
import io.github.tekno5005.ecreader.reader.ReaderScreen
import io.github.tekno5005.ecreader.vocabulary.VocabularyScreen
import io.github.tekno5005.ecreader.plugins.NovelScreen
import io.github.tekno5005.ecreader.plugins.PluginChapterScreen
import io.github.tekno5005.ecreader.plugins.PluginRepository
import io.github.tekno5005.ecreader.plugins.PluginsScreen
import io.github.tekno5005.ecreader.plugins.SourceScreen
import io.github.tekno5005.ecreader.sync.SyncScreen
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first

object Routes {
    const val LIBRARY = "library"
    const val READER = "reader/{bookId}"
    const val VOCABULARY = "vocabulary"
    const val PLUGINS = "plugins"
    const val SYNC = "sync"
    const val SOURCE = "source/{pkg}"
    const val NOVEL = "source/{pkg}/novel/{url}"
    const val CHAPTER = "source/{pkg}/novel/{url}/{index}"
    fun source(pkg: String) = "source/$pkg"
    fun novel(pkg: String, url: String) = "source/$pkg/novel/${Uri.encode(url)}"
    fun chapter(pkg: String, url: String, index: Int) = "source/$pkg/novel/${Uri.encode(url)}/$index"
    fun reader(bookId: Long) = "reader/$bookId"
}

@Composable
fun ECReaderNavHost(container: AppContainer, noticeBook: MutableStateFlow<String?>) {
    val nav = rememberNavController()
    // Açılışta son kitap: Activity her oluşturulduğunda bir kez; geri tuşu kütüphaneye döner.
    // Bildirimle açıldıysa onun yerine bildirimin kitabı gösterilir.
    val fromNotice = remember { noticeBook.value != null }
    LaunchedEffect(Unit) {
        if (fromNotice || !container.settings.autoOpenLast.first()) return@LaunchedEffect
        val last = container.library.lastOpenedBookId() ?: return@LaunchedEffect
        if (nav.currentDestination?.route == Routes.LIBRARY) nav.navigate(Routes.reader(last))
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
    NavHost(navController = nav, startDestination = Routes.LIBRARY) {
        composable(Routes.LIBRARY) {
            LibraryScreen(
                container = container,
                onOpenBook = { id -> nav.navigate(Routes.reader(id)) },
                onOpenVocabulary = { nav.navigate(Routes.VOCABULARY) },
                onOpenPlugins = { nav.navigate(Routes.PLUGINS) },
                onOpenSync = { nav.navigate(Routes.SYNC) },
                onOpenNovels = { nav.navigate(Routes.source(PluginRepository.LNCRAWL)) },
            )
        }
        composable(
            Routes.READER,
            arguments = listOf(navArgument("bookId") { type = NavType.LongType }),
        ) { entry ->
            ReaderScreen(
                bookId = entry.arguments?.getLong("bookId") ?: -1L,
                container = container,
                onBack = { nav.popBackStack() },
            )
        }
        composable(Routes.VOCABULARY) {
            VocabularyScreen(words = container.words, onBack = { nav.popBackStack() })
        }
        composable(Routes.SYNC) {
            SyncScreen(sync = container.sync, settings = container.settings, onBack = { nav.popBackStack() })
        }
        composable(Routes.PLUGINS) {
            PluginsScreen(
                repo = container.plugins,
                offline = container.offline,
                onOpenNovel = { pkg, url -> nav.navigate(Routes.novel(pkg, url)) },
                onOpen = { pkg -> nav.navigate(Routes.source(pkg)) },
                onBack = { nav.popBackStack() },
            )
        }
        composable(Routes.SOURCE, arguments = listOf(navArgument("pkg") { type = NavType.StringType })) { e ->
            val pkg = e.arguments?.getString("pkg").orEmpty()
            SourceScreen(
                repo = container.plugins,
                offline = container.offline,
                pkg = pkg,
                onOpenNovel = { url -> nav.navigate(Routes.novel(pkg, url)) },
                onBack = { nav.popBackStack() },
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
                onOpenChapter = { i -> nav.navigate(Routes.chapter(pkg, url, i)) },
                onBack = { nav.popBackStack() },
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
            PluginChapterScreen(
                repo = container.plugins,
                settings = container.settings,
                words = container.words,
                readAloud = container.readAloud,
                pkg = pkg,
                novelUrl = url,
                index = e.arguments?.getInt("index") ?: 0,
                // Önceki/sonraki bölüm: geri tuşu bölüm listesine dönsün diye yığına eklenmez.
                onNavigate = { i ->
                    nav.navigate(Routes.chapter(pkg, url, i)) { popUpTo(Routes.NOVEL) }
                },
                onBack = { nav.popBackStack() },
            )
        }
    }
}
