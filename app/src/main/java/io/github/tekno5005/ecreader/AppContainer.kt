/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader

import android.content.Context
import android.net.Uri
import io.github.tekno5005.ecreader.convert.ConvertedBooks
import io.github.tekno5005.ecreader.data.AnnotationRepository
import io.github.tekno5005.ecreader.data.AppDatabase
import io.github.tekno5005.ecreader.data.ChosenCovers
import io.github.tekno5005.ecreader.data.LibraryRepository
import io.github.tekno5005.ecreader.data.READ_WRITE
import io.github.tekno5005.ecreader.dictionary.Dictionaries
import io.github.tekno5005.ecreader.incoming.IncomingFiles
import io.github.tekno5005.ecreader.language.AppLanguage
import io.github.tekno5005.ecreader.offline.OfflineBooks
import io.github.tekno5005.ecreader.offline.OfflineNetwork
import io.github.tekno5005.ecreader.online.OnlineBooks
import io.github.tekno5005.ecreader.plugins.PluginRepository
import io.github.tekno5005.ecreader.reader.epub.ReadiumServices
import io.github.tekno5005.ecreader.scanner.BookMetadataExtractor
import io.github.tekno5005.ecreader.scanner.FolderScanner
import io.github.tekno5005.ecreader.settings.Appearance
import io.github.tekno5005.ecreader.settings.SettingsRepository
import io.github.tekno5005.ecreader.speech.ReadAloud
import io.github.tekno5005.ecreader.speech.Voices
import io.github.tekno5005.ecreader.stats.ReadingTimer
import io.github.tekno5005.ecreader.sync.BookTransfer
import io.github.tekno5005.ecreader.sync.DirectSync
import io.github.tekno5005.ecreader.sync.PairedDevices
import io.github.tekno5005.ecreader.sync.SyncData
import io.github.tekno5005.ecreader.sync.SyncManager
import io.github.tekno5005.ecreader.translate.Translation
import io.github.tekno5005.ecreader.updates.Updates
import io.github.tekno5005.ecreader.vocabulary.WordService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn

/**
 * Elle yazılmış basit bağımlılık kabı. Uygulama ömrü boyunca tek örnek ([of]).
 */
class AppContainer private constructor(val appContext: Context) {
    init {
        AppLanguage.start(appContext)
    }

    /** Ekranlardan bağımsız arka plan işleri (kapak üretimi vb.). */
    val appScope = CoroutineScope(SupervisorJob())

    val settings: SettingsRepository by lazy { SettingsRepository(appContext) }

    /** Null = ayarlar henüz okunmadı. İlk istekte arka planda okunmaya başlar; kurulu temalar da orada çözülür, ana iş parçacığı beklemez. */
    val appearance: StateFlow<Appearance?> by lazy {
        flow { emitAll(settings.appearance) }.stateIn(appScope, SharingStarted.Eagerly, null)
    }

    val database: AppDatabase by lazy { AppDatabase.create(appContext) }

    val readium: ReadiumServices by lazy { ReadiumServices(appContext, settings.userFonts) }

    val converted: ConvertedBooks by lazy { ConvertedBooks(appContext) }

    val library: LibraryRepository by lazy {
        LibraryRepository(
            context = appContext,
            db = database,
            scanner = FolderScanner(appContext.contentResolver),
            metadata = BookMetadataExtractor(appContext, { readium }, converted),
            chosenCovers = ChosenCovers(appContext),
            appScope = appScope,
            releaseFolder = ::releaseFolder,
        )
    }

    /** İnternetten kapak ve kitap bilgisi. */
    val onlineBooks: OnlineBooks by lazy { OnlineBooks(appContext) }

    /** Uygulamanın ve eklentilerinin yeni sürümü. */
    val updates: Updates by lazy { Updates(appContext) }

    val incoming: IncomingFiles by lazy { IncomingFiles(appContext, library) }

    val words: WordService by lazy {
        WordService(Dictionaries(appContext, settings), database.vocabularyDao())
    }

    val translation: Translation by lazy { Translation(appContext, settings) }

    val annotations: AnnotationRepository by lazy { AnnotationRepository(library, database.annotationDao()) }

    val plugins: PluginRepository by lazy { PluginRepository(appContext, settings) { offline } }

    val offline: OfflineBooks by lazy { OfflineBooks(appContext, library, OfflineNetwork(appContext, settings), appScope) { plugins } }

    val readAloud: ReadAloud by lazy { ReadAloud(appContext, settings, Voices(appContext, settings)) }

    val readingTimer: ReadingTimer by lazy { ReadingTimer(database.readingDaysDao(), appScope) }

    private val syncData: SyncData by lazy { SyncData(database, library, offline) }

    val foreground: Foreground by lazy { Foreground(this) }

    /** Kütüphanenin penceresinde açık kitap; kendi penceresi olanlar için bkz. [BookActivity.isOpen]. */
    var libraryWindowBook: Long? = null

    val sync: SyncManager by lazy { SyncManager(appContext, syncData, settings, appScope, ::releaseFolder) }

    val directSync: DirectSync by lazy { DirectSync(appContext, syncData, BookTransfer(appContext, library, offline, settings), settings, PairedDevices(appContext), appScope) }

    /** Klasörün kalıcı iznini bırakır. Kütüphane, eşitleme ve indirilen kitaplar aynı klasörü paylaşabilir: kullanan varsa izin kalır. */
    private suspend fun releaseFolder(treeUri: String) {
        offline.load()
        val used = database.libraryDao().folderByUri(treeUri) != null ||
            settings.syncFolder.first() == treeUri ||
            offline.books.value.values.any { it.book.folder == treeUri }
        if (used) return
        try {
            appContext.contentResolver.releasePersistableUriPermission(Uri.parse(treeUri), READ_WRITE)
        } catch (e: SecurityException) {
            // İzin zaten yok.
        }
    }

    companion object {
        private var instance: AppContainer? = null

        /**
         * Uygulamanın kabı; ilk istekte kurulur. Application alt sınıfında durmaz: Android uygulamayı yedeklerken süreci
         * düz Application ile başlatır ve o sırada açılan ekran da bu süreçte çalışır.
         */
        @Synchronized
        fun of(context: Context): AppContainer =
            instance ?: AppContainer(context.applicationContext).also { instance = it }
    }
}
