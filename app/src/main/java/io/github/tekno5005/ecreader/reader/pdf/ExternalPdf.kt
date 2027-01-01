/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.reader.pdf

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.data.BookEntity
import io.github.tekno5005.ecreader.incoming.OpenFileActivity
import io.github.tekno5005.ecreader.language.string

/**
 * PDF'yi telefondaki başka bir uygulamada açar; ona yalnızca bu dosya için okuma izni verilir. Android varsayılan PDF
 * uygulamasını kullanır, yoksa sorar. Varsayılan ECReader'ın kendisiyse diğerleri arasından her seferinde sorulur.
 *
 * @return açılamadıysa nedeni
 */
fun openInOtherViewer(context: Context, book: BookEntity): String? {
    val view = Intent(Intent.ACTION_VIEW)
        .setDataAndType(Uri.parse(book.documentUri), book.format.mimeType)
        .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
    val packages = context.packageManager
    val others = packages.queryIntentActivities(view, PackageManager.MATCH_DEFAULT_ONLY)
        .map { it.activityInfo.packageName }.filter { it != context.packageName }
    if (others.isEmpty()) return NO_VIEWER
    val default = packages.resolveActivity(view, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName
    val target = if (default != context.packageName) view else {
        Intent.createChooser(view, book.title)
            .putExtra(Intent.EXTRA_EXCLUDE_COMPONENTS, arrayOf(ComponentName(context, OpenFileActivity::class.java)))
    }
    return try {
        context.startActivity(target)
        null
    } catch (e: ActivityNotFoundException) {
        NO_VIEWER
    } catch (e: SecurityException) {
        string(R.string.external_pdf_no_permission)
    }
}

private val NO_VIEWER get() = string(R.string.external_pdf_no_app)
