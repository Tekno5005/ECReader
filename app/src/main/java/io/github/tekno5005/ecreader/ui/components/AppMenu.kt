/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp

/** Uygulamanın kendi menüsü: köşeli, gölgesiz, ince çerçeveli. Renkler yalnızca seçili temadan gelir. */
@Composable
fun AppMenu(expanded: Boolean, onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    DropdownMenu(
        expanded = expanded,
        onDismissRequest = onDismiss,
        shape = RectangleShape,
        containerColor = MaterialTheme.colorScheme.surface,
        tonalElevation = 0.dp,
        shadowElevation = 0.dp,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        content = content,
    )
}

/** Tek seçimli menü; seçilince kapanır. */
@Composable
fun <T> ChoiceMenu(
    expanded: Boolean,
    onDismiss: () -> Unit,
    items: List<T>,
    selected: T,
    text: (T) -> String,
    icon: ImageVector? = null,
    iconTint: (T) -> Color? = { null },
    fontFamily: (T) -> FontFamily? = { null },
    onSelect: (T) -> Unit,
) {
    AppMenu(expanded, onDismiss) {
        items.forEach { item ->
            AppMenuItem(
                text = text(item),
                icon = icon,
                iconTint = iconTint(item),
                selected = item == selected,
                fontFamily = fontFamily(item),
                onClick = {
                    onDismiss()
                    onSelect(item)
                },
            )
        }
    }
}

/** @param selected seçim menülerinde seçili olup olmadığı; komut menülerinde null. */
@Composable
fun AppMenuItem(
    text: String,
    onClick: () -> Unit,
    icon: ImageVector? = null,
    iconTint: Color? = null,
    selected: Boolean? = null,
    fontFamily: FontFamily? = null,
) {
    val action = if (selected == null) {
        Modifier.clickable(role = Role.Button, onClick = onClick)
    } else {
        Modifier.selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
    }
    val color = if (selected == true) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
    Row(
        Modifier.fillMaxWidth().widthIn(min = 180.dp).heightIn(min = 48.dp).then(action).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, tint = iconTint ?: color, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(14.dp))
        }
        Text(text, color = color, fontFamily = fontFamily, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (selected != null) {
            Spacer(Modifier.width(14.dp))
            if (selected) {
                Icon(Icons.Filled.Check, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
            } else {
                Spacer(Modifier.size(20.dp))
            }
        }
    }
}
