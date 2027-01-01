/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader

import android.app.Activity
import android.graphics.Rect
import android.view.ActionMode
import android.view.Menu
import android.view.MenuInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.webkit.WebView
import android.widget.PopupMenu
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.core.view.descendants
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.data.HighlightColor
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.settings.SettingsRepository
import io.github.tekno5005.ecreader.settings.TextAction
import io.github.tekno5005.ecreader.ui.components.menuBorder
import kotlinx.coroutines.flow.combine

/**
 * Bir pencerede metin seçilince Android'in kayan menüsü yerine uygulamanın kendi çubuğu çıkar.
 * Android menüyü önce Activity'ye sorar (onWindowStartingActionMode); okuyucu açıkken
 * burada kendi [ActionMode]'umuz verilir ve [SelectionBar] çizer. Seçim tutamaçları değişmez.
 */
class SelectionMenu {
    private var hosts = 0

    var current by mutableStateOf<SelectionMode?>(null)
        private set

    /** Ekranda parmak var mı; seçim bitmeden iş yapılmasın diye. */
    var touching by mutableStateOf(false)
        private set

    /** Son dokunulan nokta, pencerede; dokunulan vurgunun çubuğu bunun yanında açılır. */
    var touched = Rect()
        private set

    fun touch(event: MotionEvent) {
        touching = event.actionMasked != MotionEvent.ACTION_UP && event.actionMasked != MotionEvent.ACTION_CANCEL
        val x = event.x.toInt()
        val y = event.y.toInt()
        touched = Rect(x, y, x + 1, y + 1)
        if (!touching) current?.released()
    }

    /** @return çubuk gösterilecekse mod; okuyucuda kitap metni seçilmediyse null (Android'in menüsü çıkar). */
    fun start(activity: Activity, callback: ActionMode.Callback, type: Int): ActionMode? {
        if (hosts == 0 || type != ActionMode.TYPE_FLOATING) return null
        val page = visiblePage(activity) ?: return null
        current?.finish()
        val mode = SelectionMode(activity, page, this, callback) { closed -> if (current === closed) current = null }
        mode.type = type
        if (!mode.create()) return null
        current = mode
        return mode
    }

    fun attach() {
        hosts++
    }

    fun detach() {
        hosts--
        if (hosts == 0) current?.finish()
    }

    /** Ekrandaki bölüm; Android seçimin hangi görünümde yapıldığını bildirmez. */
    private fun visiblePage(activity: Activity): WebView? =
        (activity.window.decorView as ViewGroup).descendants.filterIsInstance<WebView>().firstOrNull { it.getGlobalVisibleRect(Rect()) }
}

/** Ekranın penceresininki. */
val LocalSelectionMenu = staticCompositionLocalOf<SelectionMenu> { error("WindowActivity dışında") }

class SelectionMode(
    private val activity: Activity,
    private val page: WebView,
    private val owner: SelectionMenu,
    private val callback: ActionMode.Callback,
    private val onClosed: (SelectionMode) -> Unit,
) : ActionMode() {
    // PopupMenu gösterilmez; yalnızca standart bir Menu nesnesi üretmek için.
    private val menu: Menu = PopupMenu(activity, page).menu
    private var finished = false

    /** Seçilen metnin penceredeki yeri; altındaki tutamaçlar içinde değildir. */
    var selection by mutableStateOf(Rect())
        private set

    /** Seçimin yeri değişirken (kaydırma, tutamaç sürükleme) false. */
    var shown by mutableStateOf(false)
        private set

    private val show = Runnable { shown = true }

    /** Parmak sayfayı kaydırıyor ya da seçimi büyütüyor. */
    private var moving = false

    /** WebView seçimin yerini ilk anda eksik verir, düzeltince haber vermez; her çizimde yeniden sorulur. */
    private val follow = ViewTreeObserver.OnPreDrawListener {
        invalidateContentRect()
        true
    }

    fun create(): Boolean {
        if (!callback.onCreateActionMode(this, menu)) return false
        invalidate()
        invalidateContentRect()
        activity.window.decorView.viewTreeObserver.addOnPreDrawListener(follow)
        return true
    }

    override fun invalidate() {
        callback.onPrepareActionMode(this, menu)
    }

    override fun invalidateContentRect() {
        val rect = Rect()
        (callback as? Callback2)?.onGetContentRect(this, page, rect)
        val origin = IntArray(2).also(page::getLocationInWindow)
        rect.offset(origin[0], origin[1])
        if (rect == selection) return
        selection = rect
        settle()
    }

    /**
     * WebView hareket sürdükçe çağırır. Süreye bakılmaz: sayfalı kitapta, bölümün ilk sayfasından sonra,
     * WebView hareket bitince de çağırmayı bırakmaz. Hareketin bittiğini parmağın kalkması ([released]) gösterir.
     */
    override fun hide(duration: Long) {
        if (!owner.touching) return
        moving = true
        settle()
    }

    fun released() {
        if (!moving) return
        moving = false
        settle()
    }

    private fun settle() {
        shown = false
        page.removeCallbacks(show)
        if (!moving) page.postDelayed(show, SETTLE_MS)
    }

    override fun finish() {
        if (finished) return
        finished = true
        activity.window.decorView.viewTreeObserver.removeOnPreDrawListener(follow)
        page.removeCallbacks(show)
        onClosed(this)
        callback.onDestroyActionMode(this)
    }

    override fun getMenu(): Menu = menu
    override fun getMenuInflater(): MenuInflater = activity.menuInflater
    override fun getTitle(): CharSequence? = null
    override fun getSubtitle(): CharSequence? = null
    override fun getCustomView(): View? = null
    override fun setTitle(title: CharSequence?) = Unit
    override fun setTitle(resId: Int) = Unit
    override fun setSubtitle(subtitle: CharSequence?) = Unit
    override fun setSubtitle(resId: Int) = Unit
    override fun setCustomView(view: View?) = Unit

    private companion object {
        /** Seçimin yeri bu kadar süre aynı kalınca çubuk görünür. */
        const val SETTLE_MS = 200L
    }
}

/**
 * Menünün düğmelerini belirleyen seçim.
 *
 * @param highlights seçimin değdiği vurguların kimlikleri
 * @param savedWord seçilen kelime, sözlükteyse
 */
class SelectionInfo(val highlights: List<String>, val savedWord: String?)

/**
 * WebView'da metin seçilince çalışır: ayara göre menüyü seçilen metnin yanında açar ya da [onAction]'ı hemen çağırır.
 *
 * @param read seçimi okur
 * @param onDelete seçimin değdiği vurguları siler; seçim önceden kapanmıştır
 * @param onRemoveWord kelimeyi sözlükten çıkarır; seçim önceden kapanmıştır
 * @param onAction seçimi okuyup [SelectionMode.finish] ile kapatır; renk yalnızca vurgulamada kullanılır
 */
@Composable
fun SelectionBar(
    settings: SettingsRepository,
    onBack: () -> Unit,
    read: suspend () -> SelectionInfo,
    onDelete: (List<String>) -> Unit,
    onRemoveWord: (String) -> Unit,
    onAction: (TextAction, HighlightColor, SelectionMode) -> Unit,
) {
    val owner = LocalSelectionMenu.current
    DisposableEffect(owner) {
        owner.attach()
        onDispose { owner.detach() }
    }
    val mode = owner.current ?: return
    fun close() {
        mode.finish()
        onBack()
    }
    BackHandler(onBack = ::close)
    // Seçim değişirken çubuk gizlenir; yeniden çıkacağı zaman sorulur, yanıt gelince düğmeleri belli olarak çıkar.
    val info = produceState<SelectionInfo?>(null, mode, mode.shown) { value = if (mode.shown) read() else null }.value
    val touched = info?.highlights
    val savedWord = info?.savedWord
    SelectedText(
        settings, mode, mode.selection,
        ready = mode.shown && !owner.touching,
        visible = mode.shown && touched != null,
        onDelete = if (touched.isNullOrEmpty()) null else {
            {
                close()
                onDelete(touched)
            }
        },
        onRemoveWord = if (savedWord == null) null else {
            {
                close()
                onRemoveWord(savedWord)
            }
        },
    ) { action, color ->
        onAction(action, color, mode)
    }
}

/**
 * Seçilmiş metnin menüsü ya da ayardaki doğrudan işi.
 *
 * @param key seçim; değişince menü baştan başlar
 * @param ready seçim bitti, doğrudan iş yapılabilir
 * @param onDelete seçimin değdiği vurguları siler; hiçbirine değmiyorsa null
 * @param onRemoveWord seçilen kelimeyi sözlükten çıkarır; sözlükte değilse null. Yalnızca menüdedir:
 * doğrudan iş [TextAction.ADD_WORD] olsa da sorulmadan silmez.
 */
@Composable
internal fun SelectedText(
    settings: SettingsRepository,
    key: Any,
    at: Rect,
    ready: Boolean,
    visible: Boolean = ready,
    onDelete: (() -> Unit)?,
    onRemoveWord: (() -> Unit)?,
    onAction: (TextAction, HighlightColor) -> Unit,
) {
    val setup = remember(settings) { combine(settings.textAction, settings.quickHighlight, settings.textMenu, ::Triple) }
    val (direct, quick, menu) = setup.collectAsStateWithLifecycle(initialValue = null).value ?: return
    if (direct != null) {
        LaunchedEffect(key, ready) { if (ready) onAction(direct, quick) }
        return
    }
    if (!visible) return
    var coloring by remember(key) { mutableStateOf(false) }
    FloatingBar(at) {
        if (coloring) {
            HighlightColor.entries.forEach { color -> Swatch(color, selected = false) { onAction(TextAction.HIGHLIGHT, color) } }
        } else {
            // Başta: dar ekranda çubuğun sonu kaydırılmadan görünmez.
            if (onDelete != null) {
                BarButton(string(R.string.delete), onDelete)
                BarDivider()
            }
            menu.visible.forEachIndexed { index, action ->
                if (index > 0) BarDivider()
                if (action == TextAction.ADD_WORD && onRemoveWord != null) {
                    BarButton(string(R.string.remove_word), onRemoveWord)
                } else {
                    BarButton(action.label) { if (action == TextAction.HIGHLIGHT) coloring = true else onAction(action, quick) }
                }
            }
        }
    }
}

/** Kitaptaki vurguya dokununca açılan çubuk: rengini değiştirme ve silme. Başka yere dokununca kapanır. */
@Composable
fun HighlightBar(color: HighlightColor, onRecolor: (HighlightColor) -> Unit, onDelete: () -> Unit, onDismiss: () -> Unit) {
    // Parmağın değdiği satır çubuğun altında kalmasın.
    val line = with(LocalDensity.current) { 12.dp.roundToPx() }
    val touched = LocalSelectionMenu.current.touched
    val at = remember { Rect(touched).apply { inset(0, -line) } }
    BackHandler(onBack = onDismiss)
    Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { onDismiss() } })
    FloatingBar(at) {
        HighlightColor.entries.forEach { Swatch(it, selected = it == color) { onRecolor(it) } }
        BarDivider()
        BarButton(string(R.string.delete), onDelete)
    }
}

@Composable
private fun FloatingBar(at: Rect, content: @Composable RowScope.() -> Unit) = BesideSelection(at) {
    Surface(
        shape = MaterialTheme.shapes.extraSmall,
        color = MaterialTheme.colorScheme.surface,
        border = menuBorder(),
    ) {
        Row(
            Modifier.horizontalScroll(rememberScrollState()).height(IntrinsicSize.Min),
            verticalAlignment = Alignment.CenterVertically,
            content = content,
        )
    }
}

@Composable
private fun BarDivider() = VerticalDivider(Modifier.fillMaxHeight(), color = MaterialTheme.colorScheme.outline)

@Composable
private fun BarButton(label: String, onClick: () -> Unit) {
    Box(
        Modifier.height(48.dp).clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
        )
    }
}

/** Vurgu rengi düğmesi. */
@Composable
internal fun Swatch(color: HighlightColor, selected: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).selectable(selected, role = Role.RadioButton, onClick = onClick).semantics { contentDescription = color.label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(26.dp).background(Color(color.argb), MaterialTheme.shapes.extraSmall).border(menuBorder(), MaterialTheme.shapes.extraSmall),
            contentAlignment = Alignment.Center,
        ) {
            if (selected) Icon(Icons.Filled.Check, contentDescription = null, tint = Color.Black, modifier = Modifier.size(18.dp))
        }
    }
}

/** Android'in seçim tutamacının boyu. */
private val HandleHeight = 24.dp

/**
 * [content]'i seçimin hemen üstüne ortalar; üstte yer yoksa tutamaçların altına, seçim ekranı kaplıyorsa en üste koyar.
 * Android'in menüsü gibi, seçim ekranda değilken görünmez.
 */
@Composable
private fun BesideSelection(selection: Rect, content: @Composable () -> Unit) {
    Layout(content, Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 8.dp)) { measurables, constraints ->
        val bar = measurables.single().measure(constraints.copy(minWidth = 0, minHeight = 0))
        val gap = 8.dp.roundToPx()
        layout(constraints.maxWidth, constraints.maxHeight) {
            val origin = coordinates?.positionInWindow()?.round() ?: return@layout
            val area = Rect(0, 0, constraints.maxWidth, constraints.maxHeight)
            val target = Rect(selection).apply { offset(-origin.x, -origin.y) }
            if (!Rect.intersects(area, target)) return@layout
            val above = target.top - gap - bar.height
            val below = target.bottom + HandleHeight.roundToPx() + gap
            val y = when {
                above >= 0 -> above
                below + bar.height <= area.bottom -> below
                else -> 0
            }
            bar.place((target.centerX() - bar.width / 2).coerceIn(0, area.right - bar.width), y)
        }
    }
}
