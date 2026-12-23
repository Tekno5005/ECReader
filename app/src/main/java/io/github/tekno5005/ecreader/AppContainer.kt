/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader

import android.content.Context
import android.content.Intent
import android.net.Uri
import io.github.tekno5005.ecreader.convert.ConvertedBooks
import io.github.tekno5005.ecreader.data.AnnotationRepository
import io.github.tekno5005.ecreader.data.AppDatabase
import io.github.tekno5005.ecreader.data.LibraryRepository
import io.github.tekno5005.ecreader.dictionary.OfflineDictionary
import io.github.tekno5005.ecreader.offline.OfflineBooks
import io.github.tekno5005.ecreader.offline.OfflineNetwork
import io.github.tekno5005.ecreader.plugins.PluginRepository
import io.github.tekno5005.ecreader.reader.epub.ReadiumServices
import io.github.tekno5005.ecreader.scanner.BookMetadataExtractor
import io.github.tekno5005.ecreader.scanner.CoverGenerator
import io.github.tekno5005.ecreader.scanner.FolderScanner
import io.github.tekno5005.ecreader.settings.SettingsRepository
import io.github.tekno5005.ecreader.speech.ReadAloud
import io.github.tekno5005.ecreader.sync.SyncManager
import io.github.tekno5005.ecreader.vocabulary.WordService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first

/**
 * Elle yazılmış basit bağımlılık kabı. Uygulama ömrü boyunca tek örnek.
 */
class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext

    /** Ekranlardan bağımsız arka plan işleri (kapak üretimi vb.). */
    val appScope = CoroutineScope(SupervisorJob())

    val settings: SettingsRepository by lazy { SettingsRepository(appContext) }

    val database: AppDatabase by lazy { AppDatabase.create(appContext) }

    val readium: ReadiumServices by lazy { ReadiumServices(appContext) }

    val converted: ConvertedBooks by lazy { ConvertedBooks(appContext) }

    val library: LibraryRepository by lazy {
        LibraryRepository(
            context = appContext,
            db = database,
            scanner = FolderScanner(appContext.contentResolver),
            covers = CoverGenerator(appContext),
            metadata = BookMetadataExtractor(appContext, readium, converted),
            appScope = appScope,
            releaseFolder = ::releaseFolder,
        )
    }

    val words: WordService by lazy {
        WordService(OfflineDictionary(appContext), database.vocabularyDao())
    }

    val annotations: AnnotationRepository by lazy { AnnotationRepository(library, database.annotationDao()) }

    val plugins: PluginRepository by lazy { PluginRepository(appContext, settings) { offline } }

    val offline: OfflineBooks by lazy { OfflineBooks(appContext, library, OfflineNetwork(appContext, settings), appScope) { plugins } }

    val readAloud: ReadAloud by lazy { ReadAloud(appContext, settings) }

    val sync: SyncManager by lazy { SyncManager(appContext, database, settings, appScope, ::releaseFolder) }

    /** Klasörün kalıcı iznini bırakır. Kütüphane, eşitleme ve indirilen kitaplar aynı klasörü paylaşabilir: kullanan varsa izin kalır. */
    private suspend fun releaseFolder(treeUri: String) {
        offline.load()
        val used = database.libraryDao().folderByUri(treeUri) != null ||
            settings.syncFolder.first() == treeUri ||
            offline.books.value.values.any { it.book.folder == treeUri }
        if (used) return
        try {
            appContext.contentResolver.releasePersistableUriPermission(
                Uri.parse(treeUri),
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
            )
        } catch (e: SecurityException) {
            // İzin zaten yok.
        }
    }
}
