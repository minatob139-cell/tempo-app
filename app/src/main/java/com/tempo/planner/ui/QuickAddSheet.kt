@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.tempo.planner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.tempo.planner.core.QuickAdd
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val HM = DateTimeFormatter.ofPattern("HH:mm")
private val SHORT_DAY get() = DateTimeFormatter.ofPattern("EEE d", uiLocale())

/**
 * Quick add: type it like you'd say it, check what Vektor understood, fix it with a tap, save.
 * tr("More options", "Περισσότερες επιλογές") opens the full form with everything filled in.
 */
@Composable
fun QuickAddContent(
    initial: String,
    selectedDate: LocalDate,
    now: LocalDateTime,
    defaultReminder: Int,
    taskReminderTime: LocalTime,
    onSave: (QuickAdd.Result) -> Unit,
    onMore: (QuickAdd.Result?) -> Unit,
    autoFocus: Boolean = true,
) {
    var field by remember { mutableStateOf(TextFieldValue(initial, TextRange(initial.length))) }
    var picks by remember { mutableStateOf(QuickAdd.Picks()) }
    val text = field.text
    val r = remember(text, picks, selectedDate, now.toLocalDate()) {
        QuickAdd.read(text, picks, selectedDate, now, defaultReminder, taskReminderTime)
    }
    val today = now.toLocalDate()
    val focus = remember { FocusRequester() }
    if (autoFocus) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }

    Column(
        Modifier.fillMaxWidth().imePadding().navigationBarsPadding().verticalScroll(rememberScrollState())
            .padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(tr("Quick add", "Γρήγορη προσθήκη"), style = MaterialTheme.typography.headlineSmall, color = Tempo.Paper)
        OutlinedTextField(
            value = field,
            onValueChange = { field = it },
            label = { Text(tr("Type it like you'd say it", "Γράψτε το όπως θα το λέγατε")) },
            placeholder = { Text(tr("Lunch with Eleni tomorrow 13:30", "Μεσημεριανό με την Ελένη αύριο 13:30"), color = Tempo.Muted) },
            maxLines = 3,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().focusRequester(focus),
        )
        if (text.isNotBlank()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(tr("Understood:", "Κατάλαβα:"), style = MaterialTheme.typography.labelLarge, color = Tempo.Muted, modifier = Modifier.padding(vertical = 3.dp))
                listOfNotNull(
                    r.draft.title.takeIf { it.isNotBlank() },
                    dayLabel(r.draft.date, today) + if (r.draft.date.isAfter(today.plusDays(1))) "" else " · " + r.draft.date.format(SHORT_DAY),
                    r.draft.time?.format(HM) ?: tr("Anytime", "Χωρίς ώρα"),
                    r.draft.recurrence.takeIf { it != com.tempo.planner.core.Recurrence.NONE }?.name?.lowercase()?.replaceFirstChar { it.titlecase() },
                    tr("Promise", "Υπόσχεση").takeIf { r.draft.promise },
                ).forEach { Tag(it) }
            }
        }

        Label(tr("When", "Πότε"))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            QuickAdd.dayChips(today).forEach { d ->
                PillChip(dayLabel(d, today).let { if (d.isAfter(today.plusDays(1))) d.format(SHORT_DAY) else it }, r.draft.date == d, false) {
                    picks = picks.copy(date = d)
                }
            }
            PillChip(tr("Other day…", "Άλλη μέρα…"), r.draft.date !in QuickAdd.dayChips(today), false) { onMore(r) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val t = r.draft.time
            if (t != null && t !in QuickAdd.TIME_PRESETS) PillChip(t.format(HM), true, false) {}
            QuickAdd.TIME_PRESETS.forEach { p -> PillChip(p.format(HM), t == p, false) { picks = picks.copy(time = p, anytime = false) } }
            PillChip(tr("Anytime", "Χωρίς ώρα"), t == null, false) { picks = picks.copy(time = null, anytime = true) }
        }
        if (r.draft.time != null) {
            Label(tr("Remind me", "Υπενθύμιση"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillChip(tr("Off", "Όχι"), r.draft.reminders.isEmpty(), false) { picks = picks.copy(reminders = emptyList()) }
                QuickAdd.REMINDER_PRESETS.forEach { m ->
                    val label = when { m >= 1440 -> tr("${m / 1440} day", "${m / 1440} μέρα"); m >= 60 -> tr("${m / 60} h", "${m / 60} ώ"); else -> tr("$m min", "$m λεπτά") }
                    PillChip(label, r.draft.reminders == listOf(m), false) { picks = picks.copy(reminders = listOf(m)) }
                }
            }
        }
        if (r.needsForm && text.isNotBlank() && r.draft.title.isNotBlank()) {
            Text(tr("One more question in the next step.", "Μία ερώτηση ακόμα στο επόμενο βήμα."), style = MaterialTheme.typography.labelMedium, color = Tempo.Orange)
        }
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OutlinedButton(onClick = { onMore(r) }, modifier = Modifier.weight(1f).height(50.dp)) { Text(tr("More options", "Περισσότερες επιλογές")) }
            Button(onClick = { onSave(r) }, enabled = text.isNotBlank() && r.draft.title.isNotBlank(), modifier = Modifier.weight(1f).height(50.dp)) {
                Text(if (r.needsForm) tr("Continue", "Συνέχεια") else tr("Save", "Αποθήκευση"))
            }
        }
    }
}

@Composable
private fun Label(t: String) {
    Text(t.caps(), style = MaterialTheme.typography.labelSmall, color = Tempo.Muted, modifier = Modifier.padding(top = 2.dp))
}

@Composable
private fun Tag(t: String) {
    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(Tempo.CardHigh).padding(horizontal = 9.dp, vertical = 3.dp)) {
        Text(t, style = MaterialTheme.typography.labelLarge, color = Tempo.Paper, maxLines = 1)
    }
}
