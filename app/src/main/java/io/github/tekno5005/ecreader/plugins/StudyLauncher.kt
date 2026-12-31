/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugins

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import io.github.tekno5005.ecreader.plugin.api.StudyColors

/** Çalışma eklentisini ECReader'ın o anki renkleriyle açar. */
@Composable
fun studyLauncher(repo: PluginRepository): (InstalledPlugin) -> Unit {
    val context = LocalContext.current
    val c = MaterialTheme.colorScheme
    val colors = StudyColors(
        accent = c.primary.toArgb(),
        onAccent = c.onPrimary.toArgb(),
        background = c.background.toArgb(),
        surface = c.surface.toArgb(),
        text = c.onSurface.toArgb(),
        mutedText = c.onSurfaceVariant.toArgb(),
        border = c.outline.toArgb(),
        error = c.error.toArgb(),
    )
    return { plugin -> context.startActivity(repo.studyIntent(plugin, colors)) }
}
