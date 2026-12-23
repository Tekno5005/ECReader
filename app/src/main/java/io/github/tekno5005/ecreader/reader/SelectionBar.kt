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
import android.view.MenuItem
import android.view.View
import android.widget.PopupMenu
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp

/**
 * Metin seçilince Android'in kayan menüsü yerine uygulamanın kendi çubuğu çıkar.
 * Android menüyü önce Activity'ye sorar (onWindowStartingActionMode); okuyucu açıkken
 * burada kendi [ActionMode]'umuz verilir ve [SelectionBar] çizer. Seçim tutamaçları değişmez.
 */
object SelectionMenu {
    private var hosts = 0

    var current by mutableStateOf<SelectionMode?>(null)
        private set

    /** @return çubuk gösterilecekse mod; okuyucu açık değilse null (Android'in menüsü çıkar). */
    fun start(activity: Activity, callback: ActionMode.Callback, type: Int): ActionMode? {
        if (hosts == 0 || type != ActionMode.TYPE_FLOATING) return null
        current?.finish()
        val mode = SelectionMode(activity, callback) { closed -> if (current === closed) current = null }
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
}

class SelectionMode(
    private val activity: Activity,
    private val callback: ActionMode.Callback,
    private val onClosed: (SelectionMode) -> Unit,
) : ActionMode() {
    private val anchor: View = activity.window.decorView
    // PopupMenu gösterilmez; yalnızca standart bir Menu nesnesi üretmek için.
    private val menu: Menu = PopupMenu(activity, anchor).menu
    private var finished = false

    var items by mutableStateOf<List<MenuItem>>(emptyList())
        private set

    /** Seçim ekranın alt yarısındaysa çubuk üstte durur, metni kapatmaz. */
    var atTop by mutableStateOf(false)
        private set

    fun create(): Boolean {
        if (!callback.onCreateActionMode(this, menu)) return false
        invalidate()
        invalidateContentRect()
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
        (callback as? Callback2)?.onGetContentRect(this, anchor, rect)
        atTop = !rect.isEmpty && rect.centerY() > anchor.height / 2
    }

    override fun finish() {
        if (finished) return
        finished = true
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
}

/** Seçim çubuğu; okuyucunun üstüne, tam ekran bir kutunun içinde çizilir. */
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
    Box(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp)) {
        Surface(
            shape = RectangleShape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.align(if (mode.atTop) Alignment.TopCenter else Alignment.BottomCenter),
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
