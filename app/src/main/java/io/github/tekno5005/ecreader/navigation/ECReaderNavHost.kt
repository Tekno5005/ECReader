/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import io.github.tekno5005.ecreader.AppContainer
import io.github.tekno5005.ecreader.library.LibraryScreen
import io.github.tekno5005.ecreader.reader.ReaderScreen

object Routes {
    const val LIBRARY = "library"
    const val READER = "reader/{bookId}"
    fun reader(bookId: Long) = "reader/$bookId"
}

@Composable
fun ECReaderNavHost(container: AppContainer) {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = Routes.LIBRARY) {
        composable(Routes.LIBRARY) {
            LibraryScreen(
                container = container,
                onOpenBook = { id -> nav.navigate(Routes.reader(id)) },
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
    }
}
