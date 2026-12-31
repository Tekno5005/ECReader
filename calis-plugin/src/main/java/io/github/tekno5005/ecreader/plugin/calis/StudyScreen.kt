/*
 * ECReader - açık kaynak e-kitap okuyucu
 * Copyright (C) 2026 ECReader katkıcıları
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package io.github.tekno5005.ecreader.plugin.calis

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TURKISH = Locale.forLanguageTag("tr")

/** Çok geniş ekranda (tablet, açık katlanır telefon) satırlar uzamasın. */
private val MAX_WIDTH = 640.dp

private const val MAX_SENSES = 8

private val BUTTON_HEIGHT = 56.dp
private val BUTTON_SHAPE = RoundedCornerShape(12.dp)

/**
 * Cevabın adı ve renkleri. Renkler temadan bağımsızdır: yazı kendi zemininin üstünde durduğundan açık, koyu ve kurulu
 * temaların hepsinde aynı okunur.
 */
private enum class GradeLook(val grade: Grade, val label: String, val fill: Color, val text: Color) {
    FORGOT(Grade.FORGOT, "Unuttum", Color(0xFFC62828), Color.White),
    HARD(Grade.HARD, "Zorlandım", Color(0xFFF9A825), Color(0xFF1C1C1C)),
    KNEW(Grade.KNEW, "Bildim", Color(0xFF2E7D32), Color.White),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun Screen(
    title: String,
    onBack: () -> Unit,
    maxWidth: Dp = MAX_WIDTH,
    actions: @Composable () -> Unit = {},
    content: @Composable BoxScope.() -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground,
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Geri") }
                },
                actions = { actions() },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = maxWidth).fillMaxSize(), content = content)
        }
    }
}

@Composable
internal fun StudyScreen(vm: StudyViewModel, onOpenSettings: () -> Unit, onBack: () -> Unit) {
    val wide = isWide()
    Screen(
        title = "Çalış",
        onBack = onBack,
        maxWidth = if (wide && vm.state is StudyState.Asking) Dp.Unspecified else MAX_WIDTH,
        actions = {
            when (val state = vm.state) {
                is StudyState.Asking -> TodaysAnswers(state.answers.values)
                is StudyState.Done -> TodaysAnswers(state.plan.answers.values)
                StudyState.Loading, is StudyState.Failed -> Unit
            }
            IconButton(onClick = onOpenSettings) { Icon(Icons.Filled.Settings, contentDescription = "Ayarlar") }
        },
    ) {
        when (val state = vm.state) {
            StudyState.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
            is StudyState.Failed -> Message(state.message) {
                Button(onClick = vm::load, shape = MaterialTheme.shapes.small) { Text("Yeniden dene") }
            }
            is StudyState.Asking -> key(state.card.word.key) { Question(state, wide, vm::reveal, vm::answer) }
            is StudyState.Done -> Finished(state.plan)
        }
    }
}

/**
 * Geniş ekranda cevap düğmeleri sağ kenarda alt alta, ince uzun ekranda yazının hemen altında yan yanadır.
 * Cihaza değil pencereye bakılır: katlama, döndürme ve bölünmüş ekran yerleşimi değiştirir.
 */
@Composable
private fun isWide(): Boolean {
    val size = LocalWindowInfo.current.containerSize
    val width = with(LocalDensity.current) { size.width.toDp() }
    return width >= 600.dp && size.height <= size.width * 1.4f
}

@Composable
private fun Question(state: StudyState.Asking, wide: Boolean, onReveal: () -> Unit, onAnswer: (Grade) -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            "Kalan: ${state.left.size}" + if (state.card.schedule == null) " · yeni kelime" else "",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (wide) {
            Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                CardText(state, Modifier.weight(1f).fillMaxHeight(), onReveal)
                Column(
                    Modifier.width(160.dp).fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically),
                ) {
                    // Alçak pencerede (yan duran telefon) düğmeler sığacak kadar kısalır.
                    Buttons(state, { Modifier.weight(1f, fill = false).fillMaxWidth().height(BUTTON_HEIGHT) }, onReveal, onAnswer)
                }
            }
        } else {
            Column(
                Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Uzun yazı kendi içinde kayar, düğmeler ekranda kalır.
                CardText(state, Modifier.weight(1f, fill = false).fillMaxWidth(), onReveal)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Buttons(state, { Modifier.weight(1f).heightIn(min = BUTTON_HEIGHT) }, onReveal, onAnswer)
                }
            }
        }
    }
}

/** Cümle ve açıldıysa anlam. Kapalıyken dokununca açılır. */
@Composable
private fun CardText(state: StudyState.Asking, modifier: Modifier, onReveal: () -> Unit) {
    val word = state.card.word
    val sentence = state.card.sentence(state.today)
    val place = remember(sentence) { wordIn(sentence.text, sentence.word) }
    Column(
        modifier
            .border(BorderStroke(1.dp, MaterialTheme.colorScheme.outline))
            .clickable(
                enabled = !state.revealed,
                onClickLabel = "Anlamı göster",
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onReveal,
            )
            .verticalScroll(rememberScrollState())
            .padding(20.dp),
        // Ortalanmaz: anlam açılınca cümle yerinde kalır, anlam altına eklenir.
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Cümle yoksa ya da kelime cümlede bulunamıyorsa neyin sorulduğu ayrıca yazılır.
        if (place == null) Text(sentence.word, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        if (sentence.text.isNotBlank()) Text(marked(sentence.text, place), style = MaterialTheme.typography.titleLarge)
        sentence.bookTitle?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (state.revealed) {
            HorizontalDivider()
            Text(word.headword, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            word.senses.take(MAX_SENSES).forEachIndexed { i, sense ->
                Text("${i + 1}. $sense", style = MaterialTheme.typography.bodyLarge)
            }
        }
    }
}

/** Kapalı kartta tek düğme, açıkta üç cevap; satırda da sütunda da kullanılır. */
@Composable
private fun Buttons(state: StudyState.Asking, modifier: () -> Modifier, onReveal: () -> Unit, onAnswer: (Grade) -> Unit) {
    if (!state.revealed) {
        Button(onClick = onReveal, shape = BUTTON_SHAPE, modifier = modifier()) { Text("Anlamı göster", maxLines = 1) }
        return
    }
    GradeLook.entries.forEach { look ->
        Button(
            onClick = { onAnswer(look.grade) },
            enabled = !state.saving,
            shape = BUTTON_SHAPE,
            // Kayıt bir an sürer; o sırada düğme grileşip yanıp sönmesin.
            colors = ButtonDefaults.buttonColors(look.fill, look.text, look.fill, look.text),
            contentPadding = PaddingValues(horizontal = 4.dp),
            modifier = modifier(),
        ) { Text(look.label, maxLines = 1) }
    }
}

/** Bugünkü cevapların sayısı; renkleri ve sırası cevap düğmelerininkiyle aynıdır. */
@Composable
private fun TodaysAnswers(answers: Collection<Grade>) {
    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        GradeLook.entries.forEach { look ->
            val count = answers.count { it == look.grade }
            Text(
                "$count",
                color = look.text,
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .clearAndSetSemantics { contentDescription = "Bugün ${look.label}: $count" }
                    .background(look.fill)
                    .widthIn(min = 28.dp)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }
    }
}

@Composable
private fun Finished(plan: StudyPlan) {
    if (plan.total == 0) {
        Message(
            "Sorulacak kelime yok.\n\nKitap okurken bilmediğiniz kelimeyi sözlüğe ekleyin; burada cümlesiyle sorulur." +
                untranslatedNote(plan),
        )
        return
    }
    val lines = listOfNotNull(
        "Bugünlük bitti.",
        "Öğrenilen: ${plan.learned} / ${plan.total} kelime",
        plan.waiting.takeIf { it > 0 }?.let { "Sırada bekleyen yeni kelime: $it" },
        plan.postponed.takeIf { it > 0 }?.let { "Günlük sınır dolduğu için sonraki günlere kalan tekrar: $it" },
        plan.nextDay?.let { "Sonraki tekrar: " + LocalDate.ofEpochDay(it).format(DateTimeFormatter.ofPattern("d MMMM", TURKISH)) },
    )
    Message(lines.joinToString("\n\n") + untranslatedNote(plan))
}

private fun untranslatedNote(plan: StudyPlan): String =
    if (plan.untranslated == 0) "" else "\n\nSözlükte Türkçe karşılığı olmayan ${plan.untranslated} kelime sorulmaz."

@Composable
private fun Message(text: String, action: @Composable () -> Unit = {}) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(32.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(text, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge)
        action()
    }
}

/** [word]'ün [text] içinde bütün kelime olarak ilk geçtiği yer; yoksa null. */
internal fun wordIn(text: String, word: String): IntRange? {
    if (word.isEmpty()) return null
    var at = text.indexOf(word, ignoreCase = true)
    while (at >= 0) {
        val end = at + word.length
        val whole = (at == 0 || !text[at - 1].isLetterOrDigit()) && (end == text.length || !text[end].isLetterOrDigit())
        if (whole) return at until end
        at = text.indexOf(word, at + 1, ignoreCase = true)
    }
    return null
}

private fun marked(text: String, place: IntRange?): AnnotatedString = buildAnnotatedString {
    if (place == null) {
        append(text)
        return@buildAnnotatedString
    }
    append(text.substring(0, place.first))
    withStyle(SpanStyle(fontWeight = FontWeight.Bold, textDecoration = TextDecoration.Underline)) { append(text.substring(place)) }
    append(text.substring(place.last + 1))
}
