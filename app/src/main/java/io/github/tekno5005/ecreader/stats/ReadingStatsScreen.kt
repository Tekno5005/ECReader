/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.tekno5005.ecreader.R
import io.github.tekno5005.ecreader.data.AppDatabase
import io.github.tekno5005.ecreader.language.AppLanguage
import io.github.tekno5005.ecreader.language.plural
import io.github.tekno5005.ecreader.language.string
import io.github.tekno5005.ecreader.ui.components.AppScaffold
import io.github.tekno5005.ecreader.ui.components.BackButton
import io.github.tekno5005.ecreader.ui.components.FittingText
import io.github.tekno5005.ecreader.ui.components.cardBorder
import java.time.format.FormatStyle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

private const val CHART_DAYS = 7
private const val GRID_DAYS = 90
private val WideScreen = 600.dp
private val CardGap = 12.dp
private val CellGap = 3.dp

/** Etkinlik tablosunda rengin koyulaştığı dakikalar. */
private val LevelMinutes = listOf(1L, 15L, 30L, 60L)

private fun observeStats(database: AppDatabase): Flow<ReadingStats> =
    combine(database.readingDaysDao().observeDays(), database.bookMarksDao().observeFinishedCount()) { days, finished ->
        ReadingStats(days.associate { LocalDate.ofEpochDay(it.day) to it.millis }, LocalDate.now(), finished)
    }

private fun formatMinutes(minutes: Long): String = listOfNotNull(
    string(R.string.duration_hours, minutes / 60).takeIf { minutes >= 60 },
    string(R.string.duration_minutes, minutes % 60).takeIf { minutes < 60 || minutes % 60 > 0 },
).joinToString(" ")

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReadingStatsScreen(database: AppDatabase, onBack: () -> Unit) {
    // Ekran her öne geldiğinde yeniden toplanır; gün değiştiyse "bugün" de yenilenir.
    val stats by remember(database) { observeStats(database) }.collectAsStateWithLifecycle(initialValue = null)
    AppScaffold(
        topBar = {
            TopAppBar(title = { FittingText(string(R.string.stats)) }, navigationIcon = { BackButton(onBack) })
        },
    ) { padding ->
        val loaded = stats ?: return@AppScaffold
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            val wide = maxWidth >= WideScreen
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Column(Modifier.widthIn(max = 960.dp), verticalArrangement = Arrangement.spacedBy(CardGap)) {
                    Numbers(loaded, wide)
                    if (loaded.firstDay == null) NoRecordYet() else Charts(loaded, wide)
                    Text(
                        string(R.string.stats_hint, ReadingTimer.IDLE_MS / 60_000),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun StatsCard(modifier: Modifier, content: @Composable ColumnScope.() -> Unit) {
    Card(
        border = cardBorder(),
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
    ) {
        Column(Modifier.padding(16.dp), content = content)
    }
}

@Composable
private fun NoRecordYet() {
    StatsCard(Modifier.fillMaxWidth()) {
        Text(
            string(R.string.stats_no_record),
        )
    }
}

@Composable
private fun Numbers(stats: ReadingStats, wide: Boolean) {
    val since = stats.firstDay?.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(AppLanguage.locale))
    val cards: List<@Composable RowScope.() -> Unit> = listOf(
        { NumberCard("${stats.finishedBooks}", string(R.string.stats_books), string(R.string.stats_books_detail)) },
        { NumberCard(since?.let { formatMinutes(stats.totalMinutes) }, string(R.string.stats_total), since?.let { string(R.string.stats_since, it) }) },
        { NumberCard(since?.let { formatMinutes(stats.averageMinutes) }, string(R.string.stats_average), since?.let { string(R.string.stats_average_detail) }) },
        { NumberCard(since?.let { plural(R.plurals.days, stats.streak, stats.streak) }, string(R.string.stats_streak), since?.let { string(R.string.stats_streak_detail) }) },
    )
    for (row in cards.chunked(if (wide) 4 else 2)) {
        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(CardGap)) { row.forEach { it() } }
    }
}

/** @param value null = kayıt yok */
@Composable
private fun RowScope.NumberCard(value: String?, label: String, detail: String?) {
    StatsCard(Modifier.weight(1f).fillMaxHeight()) {
        Text(value ?: "–", style = MaterialTheme.typography.headlineSmall)
        Text(label, style = MaterialTheme.typography.bodyMedium)
        detail?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

@Composable
private fun Charts(stats: ReadingStats, wide: Boolean) {
    if (wide) {
        Row(Modifier.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(CardGap)) {
            WeekChart(stats, Modifier.weight(1f).fillMaxHeight().heightIn(min = 240.dp))
            ActivityGrid(stats, Modifier.weight(1f).fillMaxHeight())
        }
    } else {
        WeekChart(stats, Modifier.fillMaxWidth().height(260.dp))
        ActivityGrid(stats, Modifier.fillMaxWidth())
    }
}

@Composable
private fun ChartTitle(title: String, detail: String) {
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** Son yedi günün dakikaları; en uzun gün bütün yüksekliği kaplar. */
@Composable
private fun WeekChart(stats: ReadingStats, modifier: Modifier) {
    val days = List(CHART_DAYS) { stats.today.minusDays((CHART_DAYS - 1 - it).toLong()) }
    val longest = days.maxOf { stats.minutes(it) ?: 0 }.coerceAtLeast(1)
    StatsCard(modifier) {
        ChartTitle(plural(R.plurals.last_days, CHART_DAYS, CHART_DAYS), string(R.string.minutes_unit))
        Row(Modifier.weight(1f)) {
            for (day in days) DayBar(day, stats.minutes(day), longest, today = day == stats.today)
        }
    }
}

/** @param minutes null = o gün kayıt yoktu */
@Composable
private fun RowScope.DayBar(day: LocalDate, minutes: Long?, longest: Long, today: Boolean) {
    val spoken = day.dayOfWeek.getDisplayName(TextStyle.FULL, AppLanguage.locale) + ", " +
        (minutes?.let { plural(R.plurals.minutes_spoken, it.toInt(), it) } ?: string(R.string.no_record))
    val height = (minutes ?: 0).toFloat() / longest
    Column(
        Modifier.weight(1f).clearAndSetSemantics { contentDescription = spoken },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (height < 1f) Spacer(Modifier.weight(1f - height))
        FittingText(minutes?.toString().orEmpty(), style = MaterialTheme.typography.labelLarge)
        if (height > 0f) {
            Box(
                Modifier.weight(height).padding(horizontal = 6.dp).widthIn(max = 48.dp).fillMaxWidth()
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        FittingText(
            if (today) string(R.string.today) else day.dayOfWeek.shortName(),
            style = MaterialTheme.typography.labelMedium,
            color = if (today) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp),
        )
    }
}

/** Son 90 gün: her sütun bir hafta, renk koyulaştıkça okuma uzar. */
@Composable
private fun ActivityGrid(stats: ReadingStats, modifier: Modifier) {
    val first = stats.today.minusDays(GRID_DAYS - 1L)
    val firstMonday = first.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
    val mondays = List((ChronoUnit.DAYS.between(firstMonday, stats.today) / 7).toInt() + 1) { firstMonday.plusWeeks(it.toLong()) }
    val readDays = (0L until GRID_DAYS).count { (stats.minutes(stats.today.minusDays(it)) ?: 0) > 0 }
    StatsCard(modifier) {
        ChartTitle(plural(R.plurals.last_days, GRID_DAYS, GRID_DAYS), plural(R.plurals.days_read, readDays, readDays))
        Column(
            Modifier.clearAndSetSemantics { contentDescription = plural(R.plurals.stats_grid_spoken, readDays, GRID_DAYS, readDays) },
            verticalArrangement = Arrangement.spacedBy(CellGap),
        ) {
            GridRow("") {
                // Ayın adı, birinci gününün bulunduğu haftanın üstündedir.
                for (monday in mondays) {
                    val month = monday.plusDays(6).takeIf { it.dayOfMonth <= 7 && it <= stats.today.plusDays(6) }
                    MonthName(month?.month?.getDisplayName(TextStyle.SHORT, AppLanguage.locale).orEmpty())
                }
            }
            for (weekday in DayOfWeek.entries) {
                GridRow(weekday.shortName().takeIf { weekday.value % 2 == 1 }.orEmpty()) {
                    for (monday in mondays) {
                        val day = monday.plusDays(weekday.value - 1L)
                        val cell = Modifier.weight(1f).aspectRatio(1f)
                        if (day in first..stats.today) DayCell(stats.minutes(day), cell) else Spacer(cell)
                    }
                }
            }
        }
        Legend(stats, first)
    }
}

@Composable
private fun GridRow(label: String, cells: @Composable RowScope.() -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(CellGap), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            // Üç harf, telefonun yazı boyutu büyütülse de sığar.
            modifier = Modifier.width(with(LocalDensity.current) { MaterialTheme.typography.labelSmall.fontSize.toDp() } * 3),
        )
        cells()
    }
}

/** Ad hücreden geniş olabilir; sağındaki boş hücrelere taşar. */
@Composable
private fun RowScope.MonthName(name: String) {
    Text(
        name,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        maxLines = 1,
        modifier = Modifier.weight(1f).wrapContentWidth(Alignment.Start, unbounded = true),
    )
}

/** @param minutes null = o gün kayıt yoktu: kare yerine nokta */
@Composable
private fun DayCell(minutes: Long?, modifier: Modifier) {
    val level = LevelMinutes.count { (minutes ?: 0) >= it }
    Box(modifier, contentAlignment = Alignment.Center) {
        when {
            minutes == null -> Box(Modifier.size(3.dp).background(MaterialTheme.colorScheme.outlineVariant))
            level == 0 -> Box(Modifier.fillMaxSize().border(1.dp, MaterialTheme.colorScheme.outlineVariant))
            else -> Box(
                Modifier.fillMaxSize()
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = level.toFloat() / LevelMinutes.size)),
            )
        }
    }
}

@Composable
private fun Legend(stats: ReadingStats, first: LocalDate) {
    FlowRow(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        if (stats.minutes(first) == null) LegendItem(null, string(R.string.no_record))
        LegendItem(0, "0")
        LevelMinutes.forEachIndexed { i, minutes ->
            LegendItem(minutes, LevelMinutes.getOrNull(i + 1)?.let { "$minutes–${it - 1}" } ?: string(R.string.minutes_and_more, minutes))
        }
    }
}

@Composable
private fun LegendItem(minutes: Long?, text: String) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
        DayCell(minutes, Modifier.size(12.dp))
        Text(text, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private fun DayOfWeek.shortName(): String = getDisplayName(TextStyle.SHORT, AppLanguage.locale)
