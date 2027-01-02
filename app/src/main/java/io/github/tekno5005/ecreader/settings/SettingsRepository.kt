/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.settings

import android.content.Context
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.tekno5005.ecreader.data.BookEntity
import io.github.tekno5005.ecreader.data.BookFormat
import io.github.tekno5005.ecreader.data.HighlightColor
import io.github.tekno5005.ecreader.language.AppLanguage
import io.github.tekno5005.ecreader.themes.InstalledTheme
import io.github.tekno5005.ecreader.themes.ThemeStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject
import java.io.File
import java.util.UUID

private val Context.dataStore by preferencesDataStore(
    name = "settings",
    // Dosya bozulduysa uygulama hiç açılamaz; ayarlar varsayılana döner.
    corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
)

class SettingsRepository(private val context: Context) {

    val themeMode: Flow<ThemeMode> = enumPref(KEY_THEME, ThemeMode.SYSTEM)
    val accent: Flow<AccentColor> = enumPref(KEY_ACCENT, AccentColor.GRAY)

    /** Kullanıcının kurduğu temalar. */
    val themes = ThemeStore(context)

    /** Seçili kurulu tema; null = uygulamanın kendi görünümü. Menüleri değiştirir, kitap sayfalarını değil: onlar [pageColors] ve [themeMode] ile çizilir. */
    val installedTheme: Flow<InstalledTheme?> = combine(read { it[KEY_INSTALLED_THEME] }, themes.all) { id, all ->
        all.firstOrNull { it.id == id && it.theme != null }
    }.distinctUntilChanged()

    /** Her dosya türünün sayfa rengi. Seçilmemişse temaya uyar; çizgi romanın resimleri ise ters çevrilmesin diye kendi renginde kalır. */
    val pageColors: Flow<Map<BookFormat, PageColor>> = read { prefs ->
        BookFormat.entries.associateWith {
            enumOr(prefs[pageColorKey(it)], if (it == BookFormat.CBZ) PageColor.ORIGINAL else PageColor.THEME)
        }
    }

    val librarySort: Flow<LibrarySort> = enumPref(KEY_SORT, LibrarySort.TITLE)
    /** Kütüphanenin üstündeki "Okumaya devam et" satırı. */
    val showContinueReading: Flow<Boolean> = pref(KEY_CONTINUE, true)
    val libraryViewMode: Flow<LibraryViewMode> = enumPref(KEY_VIEW, LibraryViewMode.LIST)

    /** Kullanıcının telefondan eklediği yazı tipleri. */
    val userFonts = UserFonts(context)

    /** Yeniden akan metnin görünümü. Seçili yazı tipi kaldırıldıysa ya da yedekten dönen ayarda dosyası yoksa varsayılanı geçerlidir. */
    val readingStyle: Flow<ReadingStyle> = combine(read(::styleOf), userFonts.all) { style, fonts ->
        if (style.font is UserFont && style.font !in fonts) style.copy(font = BuiltInFont.LITERATA) else style
    }.distinctUntilChanged()

    /** Menülerin yazısı. Seçili yazı tipi kaldırıldıysa ya da yedekten dönen ayarda dosyası yoksa varsayılanı geçerlidir. */
    val menuText: Flow<MenuText> = combine(read { it[KEY_MENU_FONT] to it[KEY_MENU_SIZE] }, userFonts.all) { (font, size), added ->
        MenuText((MenuText.FONTS + added).firstOrNull { it.id == font } ?: ThemeOwnFont, size ?: 1.0)
    }.distinctUntilChanged()

    val epubPageTurn: Flow<PageTurn> = enumPref(KEY_EPUB_TURN, PageTurn.HORIZONTAL)
    val pdfPageTurn: Flow<PageTurn> = enumPref(KEY_PDF_TURN, PageTurn.VERTICAL)
    val twoPagesLandscape: Flow<Boolean> = pref(KEY_TWO_PAGES, true)
    val volumeKeys: Flow<Boolean> = pref(KEY_VOLUME_KEYS, true)
    val autoOpenLast: Flow<Boolean> = pref(KEY_AUTO_OPEN, false)
    val orientation: Flow<ScreenOrientation> = enumPref(KEY_ORIENTATION, ScreenOrientation.SYSTEM)

    val appearance: Flow<Appearance> = combine(themeMode, accent, installedTheme, menuText, orientation) { mode, accent, theme, text, orientation ->
        Appearance(mode, accent, theme?.theme, text, orientation)
    }

    /** Okurken ekran kendiliğinden kapanmaz. */
    val keepScreenOn: Flow<Boolean> = pref(KEY_KEEP_SCREEN_ON, false)
    val tapZones: Flow<TapZones> = read { TapZones.parse(it[KEY_TAP_ZONES]) }
    val readingScreen: Flow<ReadingScreen> = read {
        ReadingScreen(
            statusBar = it[KEY_STATUS_BAR] ?: false,
            navigationBar = it[KEY_NAVIGATION_BAR] ?: false,
            header = it[KEY_HEADER] ?: false,
            footer = it[KEY_FOOTER] ?: false,
        )
    }
    val textMenu: Flow<TextMenu> = read { TextMenu.parse(it[KEY_TEXT_MENU]) }

    /** Metin seçilir seçilmez yapılacak iş; null = menü açılır. */
    val textAction: Flow<TextAction?> = read { prefs -> TextAction.entries.firstOrNull { it.name == prefs[KEY_TEXT_ACTION] } }

    /** [textAction] vurgulamaksa rengi. */
    val quickHighlight: Flow<HighlightColor> = enumPref(KEY_QUICK_HIGHLIGHT, HighlightColor.YELLOW)
    val speechSpeed: Flow<Double> = pref(KEY_SPEECH_SPEED, 1.0)

    /** [language] için seçilen ses (bkz. speech/Voices.kt); null = telefonun metin okuma ayarındaki. */
    fun speechVoice(language: String): Flow<String?> = read { it[speechVoiceKey(language)] }

    /** [speechVoice] ile aynı motorun, konuşmalar için seçilen sesi; null = anlatıcınınki. */
    fun speechDialogueVoice(language: String): Flow<String?> = read { it[speechDialogueVoiceKey(language)] }

    /** Ses motorunun sunucusunda üretilen sesler kullanılabilsin mi; okunan metin o sunucuya gider. */
    val networkVoices: Flow<Boolean> = pref(KEY_NETWORK_VOICES, false)

    /** Kelimelerin arandığı sözlük (bkz. dictionary/Dictionaries.kt); null = uygulamayla gelen. */
    val dictionary: Flow<String?> = read { it[KEY_DICTIONARY] }

    /** Seçilen metnin açıldığı uygulamanın bileşen adı; null = seçilmedi. */
    val translationApp: Flow<String?> = read { it[KEY_TRANSLATION_APP] }

    /** Kitap indirme ve otomatik yeni bölüm denetimi mobil ağda çalışmaz. */
    val downloadWifiOnly: Flow<Boolean> = pref(KEY_WIFI_ONLY, true)

    /** Kullanıcının etkinleştirdiği eklentiler: "paket:imzaSHA256". */
    val trustedPlugins: Flow<Set<String>> = pref(KEY_PLUGINS, emptySet())

    /** Eşitleme klasörü (SAF ağaç URI'si); null = eşitleme kapalı. */
    val syncFolder: Flow<String?> = read { it[KEY_SYNC_FOLDER] }

    /** Doğrudan eşitleme kitap dosyalarını da taşısın mı. */
    val syncBooks: Flow<Boolean> = pref(KEY_SYNC_BOOKS, true)
    val lastSyncAt: Flow<Long> = pref(KEY_LAST_SYNC, 0L)

    val externalPdf: Flow<ExternalPdf> = enumPref(KEY_EXTERNAL_PDF, ExternalPdf.NEVER)

    /** [ExternalPdf.LARGE] için sınır, MB. */
    val externalPdfLimit: Flow<Double> = pref(KEY_EXTERNAL_PDF_LIMIT, 300.0)

    /** Bu kitap başka uygulamada mı açılacak? */
    suspend fun opensElsewhere(book: BookEntity): Boolean = book.format == BookFormat.PDF && when (externalPdf.first()) {
        ExternalPdf.NEVER -> false
        ExternalPdf.LARGE -> book.sizeBytes > externalPdfLimit.first() * 1024 * 1024
        ExternalPdf.ALWAYS -> true
    }

    suspend fun setThemeMode(mode: ThemeMode) = put(KEY_THEME, mode.name)
    suspend fun setInstalledTheme(id: String) = put(KEY_INSTALLED_THEME, id)

    /** Kurulu temadan uygulamanın kendi görünümüne döner. */
    suspend fun setBuiltInLook(mode: ThemeMode) {
        context.dataStore.edit {
            it[KEY_THEME] = mode.name
            it.remove(KEY_INSTALLED_THEME)
        }
    }

    suspend fun setPageColor(format: BookFormat, color: PageColor) = put(pageColorKey(format), color.name)
    suspend fun setAccent(accent: AccentColor) = put(KEY_ACCENT, accent.name)
    suspend fun setMenuFont(font: ReadingFont) = put(KEY_MENU_FONT, font.id)
    suspend fun setMenuTextSize(size: Double) = put(KEY_MENU_SIZE, size)
    suspend fun setLibrarySort(sort: LibrarySort) = put(KEY_SORT, sort.name)
    suspend fun setLibraryViewMode(mode: LibraryViewMode) = put(KEY_VIEW, mode.name)
    suspend fun setShowContinueReading(on: Boolean) = put(KEY_CONTINUE, on)
    suspend fun setEpubPageTurn(turn: PageTurn) = put(KEY_EPUB_TURN, turn.name)
    suspend fun setPdfPageTurn(turn: PageTurn) = put(KEY_PDF_TURN, turn.name)
    suspend fun setTwoPagesLandscape(on: Boolean) = put(KEY_TWO_PAGES, on)
    suspend fun setVolumeKeys(on: Boolean) = put(KEY_VOLUME_KEYS, on)
    suspend fun setAutoOpenLast(on: Boolean) = put(KEY_AUTO_OPEN, on)
    suspend fun setOrientation(orientation: ScreenOrientation) = put(KEY_ORIENTATION, orientation.name)
    suspend fun setKeepScreenOn(on: Boolean) = put(KEY_KEEP_SCREEN_ON, on)
    suspend fun setStatusBar(on: Boolean) = put(KEY_STATUS_BAR, on)
    suspend fun setNavigationBar(on: Boolean) = put(KEY_NAVIGATION_BAR, on)
    suspend fun setHeader(on: Boolean) = put(KEY_HEADER, on)
    suspend fun setFooter(on: Boolean) = put(KEY_FOOTER, on)
    suspend fun setTapZones(zones: TapZones) = put(KEY_TAP_ZONES, zones.toString())
    suspend fun setTextMenu(menu: TextMenu) = put(KEY_TEXT_MENU, menu.toString())
    suspend fun setTextAction(action: TextAction?) {
        if (action == null) context.dataStore.edit { it.remove(KEY_TEXT_ACTION) } else put(KEY_TEXT_ACTION, action.name)
    }

    suspend fun setQuickHighlight(color: HighlightColor) = put(KEY_QUICK_HIGHLIGHT, color.name)
    suspend fun setDictionary(id: String) = put(KEY_DICTIONARY, id)
    suspend fun setTranslationApp(component: String?) {
        if (component == null) context.dataStore.edit { it.remove(KEY_TRANSLATION_APP) } else put(KEY_TRANSLATION_APP, component)
    }

    suspend fun setExternalPdf(external: ExternalPdf) = put(KEY_EXTERNAL_PDF, external.name)
    suspend fun setExternalPdfLimit(megabytes: Double) = put(KEY_EXTERNAL_PDF_LIMIT, megabytes)
    suspend fun setSpeechSpeed(speed: Double) = put(KEY_SPEECH_SPEED, speed.coerceIn(0.5, 3.0))
    suspend fun setSpeechVoices(language: String, voice: String?, dialogueVoice: String?) {
        context.dataStore.edit {
            if (voice == null) it.remove(speechVoiceKey(language)) else it[speechVoiceKey(language)] = voice
            if (dialogueVoice == null) it.remove(speechDialogueVoiceKey(language)) else it[speechDialogueVoiceKey(language)] = dialogueVoice
        }
    }

    suspend fun setNetworkVoices(on: Boolean) = put(KEY_NETWORK_VOICES, on)
    suspend fun setDownloadWifiOnly(on: Boolean) = put(KEY_WIFI_ONLY, on)
    suspend fun setLastSyncAt(at: Long) = put(KEY_LAST_SYNC, at)

    suspend fun updateReadingStyle(change: (ReadingStyle) -> ReadingStyle) {
        context.dataStore.edit { it[KEY_STYLE] = change(styleOf(it)).toJson().toString() }
    }

    suspend fun setPluginTrusted(key: String, trusted: Boolean) {
        context.dataStore.edit { prefs ->
            val current = prefs[KEY_PLUGINS].orEmpty()
            prefs[KEY_PLUGINS] = if (trusted) current + key else current - key
        }
    }

    suspend fun setSyncFolder(uri: String?) {
        if (uri == null) context.dataStore.edit { it.remove(KEY_SYNC_FOLDER) } else put(KEY_SYNC_FOLDER, uri)
    }

    suspend fun setSyncBooks(on: Boolean) = put(KEY_SYNC_BOOKS, on)

    /**
     * Bu cihazın kalıcı eşitleme kimliği; ilk istekte üretilir. Yedeğe ve telefon aktarımına girmeyen klasörde
     * durur: ayarlarla birlikte taşınsaydı iki telefon aynı kimliği kullanır, birbirinin dosyasını atlardı.
     */
    suspend fun deviceId(): String = withContext(Dispatchers.IO) {
        val file = deviceIdFile
        file.takeIf { it.exists() }?.readText()?.ifEmpty { null }?.let { return@withContext it }
        // Önceki sürüm ayarlarda tutuyordu; o kimlik bir kez devralınır.
        val id = context.dataStore.data.first()[KEY_DEVICE_ID] ?: UUID.randomUUID().toString().take(8)
        file.writeText(id)
        context.dataStore.edit { it.remove(KEY_DEVICE_ID) }
        id
    }

    private val deviceIdFile get() = File(context.noBackupFilesDir, "device_id")

    /** Bu kurulumun kimliğini aldığı an. Uygulama silinip yeniden kurulunca ya da verisi temizlenince kimlik de yenilenir. */
    suspend fun deviceIdCreatedAt(): Long = withContext(Dispatchers.IO) {
        deviceId()
        deviceIdFile.lastModified()
    }

    // --- Klasör yedeği ---

    /** Klasör yedeğine yazılan ayarlar; hiç değiştirilmemiş olan yazılmaz. */
    suspend fun backup(): JSONObject {
        val prefs = context.dataStore.data.first()
        val backup = JSONObject()
        SAVED.forEach { it.write(prefs, backup) }
        return backup.put(LANGUAGE, AppLanguage.selected)
    }

    /**
     * [backup]'ın yazdığı ayarları hep birlikte bu cihazdakilerin yerine koyar. Kurulu olmayan tema ve yazı tipi, aynısı
     * yeniden eklenene kadar varsayılan görünür ([installedTheme], [readingStyle], [menuText]). Ana iş parçacığında çağrılır.
     */
    suspend fun restore(backup: JSONObject) {
        context.dataStore.edit { prefs -> SAVED.forEach { it.restore(backup, prefs) } }
        AppLanguage.select(AppLanguage.all.firstOrNull { it == backup.opt(LANGUAGE) })
    }

    /** Kayıt yoksa önceki sürümün ayrı tuttuğu yazı tipi ve boyut tercihleri kullanılır. */
    private fun styleOf(prefs: Preferences): ReadingStyle {
        val saved = try {
            prefs[KEY_STYLE]?.let { ReadingStyle.fromJson(JSONObject(it)) }
        } catch (e: JSONException) {
            null
        }
        return saved ?: ReadingStyle(font = enumOr(prefs[KEY_FONT], BuiltInFont.LITERATA), fontSize = prefs[KEY_FONT_SIZE] ?: 1.0)
    }

    private fun <T> read(value: (Preferences) -> T): Flow<T> = context.dataStore.data.map { value(it) }.distinctUntilChanged()

    private fun <T> pref(key: Preferences.Key<T>, default: T): Flow<T> = read { it[key] ?: default }

    private inline fun <reified E : Enum<E>> enumPref(key: Preferences.Key<String>, default: E): Flow<E> =
        read { enumOr(it[key], default) }

    private suspend fun <T> put(key: Preferences.Key<T>, value: T) {
        context.dataStore.edit { it[key] = value }
    }

    companion object {
        private val KEY_THEME = stringPreferencesKey("theme_mode")
        private val KEY_INSTALLED_THEME = stringPreferencesKey("installed_theme")
        private fun pageColorKey(format: BookFormat) = stringPreferencesKey("page_color_${format.extension}")
        private val KEY_ACCENT = stringPreferencesKey("accent_color")
        private val KEY_MENU_FONT = stringPreferencesKey("menu_font")
        private val KEY_MENU_SIZE = doublePreferencesKey("menu_text_size")
        private val KEY_SORT = stringPreferencesKey("library_sort")
        private val KEY_VIEW = stringPreferencesKey("library_view")
        private val KEY_CONTINUE = booleanPreferencesKey("show_continue_reading")
        private val KEY_FONT = stringPreferencesKey("reading_font")
        private val KEY_PLUGINS = stringSetPreferencesKey("trusted_plugins")
        private val KEY_SYNC_FOLDER = stringPreferencesKey("sync_folder")
        private val KEY_SYNC_BOOKS = booleanPreferencesKey("sync_books")
        private val KEY_LAST_SYNC = longPreferencesKey("last_sync_at")
        // Eski sürümden; yalnızca aktarım için okunur.
        private val KEY_DEVICE_ID = stringPreferencesKey("device_id")
        private val KEY_FONT_SIZE = doublePreferencesKey("epub_font_size")
        private val KEY_STYLE = stringPreferencesKey("reading_style")
        private val KEY_EPUB_TURN = stringPreferencesKey("epub_page_turn")
        private val KEY_PDF_TURN = stringPreferencesKey("pdf_page_turn")
        private val KEY_TWO_PAGES = booleanPreferencesKey("two_pages_landscape")
        private val KEY_VOLUME_KEYS = booleanPreferencesKey("volume_keys")
        private val KEY_SPEECH_SPEED = doublePreferencesKey("speech_speed")
        private fun speechVoiceKey(language: String) = stringPreferencesKey("speech_voice_$language")
        private fun speechDialogueVoiceKey(language: String) = stringPreferencesKey("speech_dialogue_voice_$language")
        private val KEY_NETWORK_VOICES = booleanPreferencesKey("speech_network_voices")
        private val KEY_WIFI_ONLY = booleanPreferencesKey("download_wifi_only")
        private val KEY_AUTO_OPEN = booleanPreferencesKey("auto_open_last")
        private val KEY_ORIENTATION = stringPreferencesKey("screen_orientation")
        private val KEY_KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        private val KEY_STATUS_BAR = booleanPreferencesKey("reading_status_bar")
        private val KEY_NAVIGATION_BAR = booleanPreferencesKey("reading_navigation_bar")
        private val KEY_HEADER = booleanPreferencesKey("reading_header")
        private val KEY_FOOTER = booleanPreferencesKey("reading_footer")
        private val KEY_TAP_ZONES = stringPreferencesKey("tap_zones")
        private val KEY_TEXT_MENU = stringPreferencesKey("text_menu")
        private val KEY_TEXT_ACTION = stringPreferencesKey("text_action")
        private val KEY_QUICK_HIGHLIGHT = stringPreferencesKey("quick_highlight")
        private val KEY_DICTIONARY = stringPreferencesKey("dictionary")
        private val KEY_TRANSLATION_APP = stringPreferencesKey("translation_app")
        private val KEY_EXTERNAL_PDF = stringPreferencesKey("external_pdf")
        private val KEY_EXTERNAL_PDF_LIMIT = doublePreferencesKey("external_pdf_limit")

        /** Yedekte arayüz dili; kendisi [AppLanguage] içinde saklanır. */
        private const val LANGUAGE = "language"

        /** Yazı tipi, tema ve sözlük yalnızca adıyla yedeklenir. */
        private const val MAX_NAME = 100

        /**
         * Yedeğe giren ayarlar; yeni ayar buraya da eklenir. Yalnızca bu cihazda geçerli olanlar ve izinler girmez: eşitleme
         * klasörü, son eşitleme, etkinleştirilen eklentiler, okuma sesleri, internet
         * seslerinin izni ve çeviri uygulaması.
         */
        private val SAVED = listOf(
            savedChoice<ThemeMode>(KEY_THEME),
            savedText(KEY_INSTALLED_THEME) { id -> id.takeIf { it.length <= MAX_NAME } },
            savedChoice<AccentColor>(KEY_ACCENT),
            savedText(KEY_MENU_FONT) { id -> id.takeIf { it.length <= MAX_NAME } },
            savedNumber(KEY_MENU_SIZE, MenuText.MIN_SIZE..MenuText.MAX_SIZE),
            savedChoice<LibrarySort>(KEY_SORT),
            savedChoice<LibraryViewMode>(KEY_VIEW),
            savedSwitch(KEY_CONTINUE),
            savedText(KEY_STYLE) { ReadingStyle.fromJson(JSONObject(it)).toJson().toString() },
            savedChoice<BuiltInFont>(KEY_FONT),
            savedNumber(KEY_FONT_SIZE, ReadingStyle.MIN_SIZE..ReadingStyle.MAX_SIZE),
            savedChoice<PageTurn>(KEY_EPUB_TURN),
            savedChoice<PageTurn>(KEY_PDF_TURN),
            savedSwitch(KEY_TWO_PAGES),
            savedSwitch(KEY_VOLUME_KEYS),
            savedNumber(KEY_SPEECH_SPEED, 0.5..3.0),
            savedSwitch(KEY_WIFI_ONLY),
            savedSwitch(KEY_SYNC_BOOKS),
            savedSwitch(KEY_AUTO_OPEN),
            savedChoice<ScreenOrientation>(KEY_ORIENTATION),
            savedSwitch(KEY_KEEP_SCREEN_ON),
            savedSwitch(KEY_STATUS_BAR),
            savedSwitch(KEY_NAVIGATION_BAR),
            savedSwitch(KEY_HEADER),
            savedSwitch(KEY_FOOTER),
            savedText(KEY_TAP_ZONES) { TapZones.parse(it).toString() },
            savedText(KEY_TEXT_MENU) { TextMenu.parse(it).toString() },
            savedChoice<TextAction>(KEY_TEXT_ACTION),
            savedChoice<HighlightColor>(KEY_QUICK_HIGHLIGHT),
            savedText(KEY_DICTIONARY) { id -> id.takeIf { it.length <= MAX_NAME } },
            savedChoice<ExternalPdf>(KEY_EXTERNAL_PDF),
            savedNumber(KEY_EXTERNAL_PDF_LIMIT, 1.0..9000.0),
        ) + BookFormat.entries.map { savedChoice<PageColor>(pageColorKey(it)) }
    }
}
