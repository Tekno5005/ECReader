/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader

import android.app.Activity
import android.graphics.Rect
import android.os.SystemClock
import android.view.ActionMode
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.webkit.WebView
import android.widget.PopupMenu
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.core.view.descendants
import io.github.tekno5005.ecreader.ui.components.menuBorder

/**
 * Metin seçilince Android'in kayan menüsü yerine uygulamanın kendi çubuğu çıkar.
 * Android menüyü önce Activity'ye sorar (onWindowStartingActionMode); okuyucu açıkken
 * burada kendi [ActionMode]'umuz verilir ve [SelectionBar] çizer. Seçim tutamaçları değişmez.
 */
object SelectionMenu {
    private var hosts = 0

    var current by mutableStateOf<SelectionMode?>(null)
        private set

    /** @return çubuk gösterilecekse mod; okuyucuda kitap metni seçilmediyse null (Android'in menüsü çıkar). */
    fun start(activity: Activity, callback: ActionMode.Callback, type: Int): ActionMode? {
        if (hosts == 0 || type != ActionMode.TYPE_FLOATING) return null
        val page = visiblePage(activity) ?: return null
        current?.finish()
        val mode = SelectionMode(activity, page, callback) { closed -> if (current === closed) current = null }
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

class SelectionMode(
    private val activity: Activity,
    private val page: WebView,
    private val callback: ActionMode.Callback,
    private val onClosed: (SelectionMode) -> Unit,
) : ActionMode() {
    // PopupMenu gösterilmez; yalnızca standart bir Menu nesnesi üretmek için.
    private val menu: Menu = PopupMenu(activity, page).menu
    private var finished = false

    var items by mutableStateOf<List<MenuItem>>(emptyList())
        private set

    /** Seçilen metnin penceredeki yeri; altındaki tutamaçlar içinde değildir. */
    var selection by mutableStateOf(Rect())
        private set

    /** Seçimin yeri değişirken (kaydırma, tutamaç sürükleme) false. */
    var shown by mutableStateOf(false)
        private set

    private val show = Runnable { shown = true }
    private var showAt = 0L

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

    fun click(item: MenuItem) {
        if (!finished) callback.onActionItemClicked(this, item)
    }

    override fun invalidate() {
        callback.onPrepareActionMode(this, menu)
        items = (0 until menu.size()).map(menu::getItem).filter { it.isVisible && it.isEnabled }
    }

    override fun invalidateContentRect() {
        val rect = Rect()
        (callback as? Callback2)?.onGetContentRect(this, page, rect)
        val origin = IntArray(2).also(page::getLocationInWindow)
        rect.offset(origin[0], origin[1])
        if (rect == selection) return
        selection = rect
        showAfter(maxOf(SETTLE_MS, showAt - SystemClock.uptimeMillis()))
    }

    /** WebView, hareket sürdükçe süreyi yeniler; bitince kısa bir süre verir. */
    override fun hide(duration: Long) =
        showAfter(if (duration == DEFAULT_HIDE_DURATION.toLong()) ViewConfiguration.getDefaultActionModeHideDuration() else duration)

    private fun showAfter(ms: Long) {
        shown = false
        showAt = SystemClock.uptimeMillis() + ms
        page.removeCallbacks(show)
        page.postDelayed(show, ms)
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
        const val SETTLE_MS = 50L
    }
}

/** Seçim çubuğu; seçilen metnin yanında, okuyucunun üstüne çizilir. */
@Composable
fun SelectionBar(onBack: () -> Unit) {
    DisposableEffect(Unit) {
        SelectionMenu.attach()
        onDispose { SelectionMenu.detach() }
    }
    val mode = SelectionMenu.current ?: return
    BackHandler {
        mode.finish()
        onBack()
    }
    if (!mode.shown) return
    BesideSelection(mode.selection) {
        Surface(
            shape = MaterialTheme.shapes.extraSmall,
            color = MaterialTheme.colorScheme.surface,
            border = menuBorder(),
        ) {
            Row(
                Modifier.horizontalScroll(rememberScrollState()).height(IntrinsicSize.Min),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                mode.items.forEachIndexed { index, item ->
                    if (index > 0) VerticalDivider(Modifier.fillMaxHeight(), color = MaterialTheme.colorScheme.outline)
                    Box(
                        Modifier.height(48.dp).clickable(role = Role.Button) { mode.click(item) }.padding(horizontal = 12.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            item.title.toString(),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                        )
                    }
                }
            }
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
