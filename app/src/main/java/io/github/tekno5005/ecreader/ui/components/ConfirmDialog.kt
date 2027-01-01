/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.ui.components

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.language.string

/** Onay ya da kısa form penceresi; [onConfirm] pencereyi kendisi kapatır. */
@Composable
fun ConfirmDialog(
    title: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    dismiss: String = string(R.string.cancel),
    enabled: Boolean = true,
    /** Geri alınamayan işlem: onay düğmesi kırmızıdır. */
    danger: Boolean = false,
    content: @Composable () -> Unit,
) {
    AlertDialog(
        modifier = Modifier.dialogBorder(),
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = content,
        confirmButton = {
            TextButton(enabled = enabled, onClick = onConfirm) {
                Text(confirm, color = if (danger) MaterialTheme.colorScheme.error else Color.Unspecified)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(dismiss) } },
    )
}
