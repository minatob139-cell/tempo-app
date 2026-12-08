@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.tempo.planner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DisplayMode
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.tempo.planner.core.Category
import com.tempo.planner.core.ClarOption
import com.tempo.planner.core.Commitments
import com.tempo.planner.core.Draft
import com.tempo.planner.core.Entry
import com.tempo.planner.core.Recurrence
import com.tempo.planner.core.FLEX_REMINDER_TIME
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private val FULL_DATE get() = DateTimeFormatter.ofPattern("EEEE d MMMM", uiLocale())

@Composable
fun EntryForm(
    state: FormState,
    compact: Boolean,
    today: LocalDate,
    onUpdate: ((Draft) -> Draft) -> Unit,
    onAnswer: (Int, ClarOption) -> Unit,
    onParseText: (String) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    onDelete: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val d = state.draft
    var showDate by remember { mutableStateOf(false) }
    var showTime by remember { mutableStateOf(false) }
    var showTaskTime by remember { mutableStateOf(false) }
    var more by remember { mutableStateOf(!compact) }
    val hPad = if (compact) 12.dp else 20.dp
    val haptic = LocalHapticFeedback.current

    Column(modifier.fillMaxWidth().imePadding()) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = hPad),
            verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp),
        ) {
            // ----- header -----
            Text(
                when {
                    d.promise && state.existing != null -> tr("Edit promise", "Επεξεργασία υπόσχεσης")
                    d.promise && state.parse == null -> tr("New promise", "Νέα υπόσχεση")
                    state.existing != null -> tr("Edit", "Επεξεργασία")
                    state.heading != null -> state.heading
                    state.parse != null -> tr("Here's what I understood", "Να τι κατάλαβα")
                    else -> tr("New entry", "Νέα καταχώριση")
                },
                style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(top = if (compact) 8.dp else 0.dp),
            )
            state.parse?.let {
                Text("“${it.transcript}”", style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic, color = Tempo.Muted)
            }

            // ----- clarifications -----
            state.parse?.clarifications?.forEachIndexed { i, c ->
                Surface(shape = RoundedCornerShape(18.dp), color = Tempo.CardHigh) {
                    Column(Modifier.fillMaxWidth().padding(14.dp)) {
                        Text(c.question, style = MaterialTheme.typography.titleSmall, color = Color.White)
                        Text(if (state.answered[i] == null) tr("Tap, or just say it", "Πατήστε ή απλώς πείτε το") else "✓ " + state.answered[i], style = MaterialTheme.typography.labelMedium, color = Tempo.Cyan)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            c.options.forEach { o ->
                                PillChip(o.label, state.answered[i] == o.label, compact) { onAnswer(i, o) }
                            }
                        }
                    }
                }
            }

            // ----- repeat: which ones change is asked on Save / Delete -----
            if (state.isRecurringEdit) {
                Surface(shape = RoundedCornerShape(14.dp), color = Tempo.CardHigh) {
                    Text(
                        tr("Repeats. On Save or Delete you choose: just this one, this and following, or all.", "Επαναλαμβάνεται. Στην Αποθήκευση ή τη Διαγραφή επιλέγετε: μόνο αυτό, αυτό και τα επόμενα, ή όλα."),
                        style = MaterialTheme.typography.labelMedium, color = Tempo.Muted,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }

            if (d.promise) {
                PromiseFields(state, compact, today, onUpdate, onOpenDate = { showDate = true }, onOtherTime = { showTaskTime = true }, onDelete = onDelete)
            } else {
                // ----- title -----
                OutlinedTextField(
                    value = d.title,
                    onValueChange = { t -> onUpdate { it.copy(title = t) } },
                    label = { Text(tr("What", "Τι")) },
                    maxLines = 3,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (state.parse == null && state.existing == null && d.title.isNotBlank()) {
                    TextButton(onClick = { onParseText(d.title) }) { Text(tr("✨ Understand this sentence (date, time, repeat…)", "✨ Κατανόηση της πρότασης (ημερομηνία, ώρα, επανάληψη…)")) }
                }

                // ----- timed vs task -----
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = d.time != null,
                        onClick = { onUpdate { if (it.time != null) it else it.copy(time = nextHalfHour(), reminders = if (it.reminders.isEmpty()) listOf(15) else it.reminders) } },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                    ) { Text(tr("At a time", "Σε συγκεκριμένη ώρα")) }
                    SegmentedButton(
                        selected = d.time == null,
                        onClick = { onUpdate { it.copy(time = null) } },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                    ) { Text(tr("Anytime task", "Εργασία χωρίς ώρα")) }
                }

                // ----- date -----
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalIconButton(onClick = { onUpdate { it.copy(date = it.date.minusDays(1)) } }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.KeyboardArrowLeft, tr("Previous day", "Προηγούμενη μέρα"))
                    }
                    Surface(
                        onClick = { showDate = true }, shape = RoundedCornerShape(16.dp), color = Tempo.CardHigh,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    ) {
                        Column(Modifier.padding(vertical = 10.dp, horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(dayLabel(d.date, today), style = MaterialTheme.typography.titleMedium)
                            Text(d.date.format(FULL_DATE), style = MaterialTheme.typography.labelMedium, color = Tempo.Muted)
                        }
                    }
                    FilledTonalIconButton(onClick = { onUpdate { it.copy(date = it.date.plusDays(1)) } }, modifier = Modifier.size(48.dp)) {
                        Icon(Icons.Filled.KeyboardArrowRight, tr("Next day", "Επόμενη μέρα"))
                    }
                }

                // ----- time -----
                if (d.time != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        FilledTonalButton(onClick = { onUpdate { it.copy(time = it.time?.minusMinutes(15)) } }, modifier = Modifier.height(48.dp)) { Text("−15") }
                        Box(
                            Modifier.weight(1f).padding(horizontal = 8.dp).clip(RoundedCornerShape(16.dp)).background(Tempo.brandSoft)
                                .clickable { showTime = true }.padding(vertical = 6.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(d.time.format(HHMM), style = MaterialTheme.typography.headlineMedium, color = Color.White, textAlign = TextAlign.Center)
                        }
                        FilledTonalButton(onClick = { onUpdate { it.copy(time = it.time?.plusMinutes(15)) } }, modifier = Modifier.height(48.dp)) { Text("+15") }
                    }
                }

                // ----- reminders -----
                Label(if (d.time != null) tr("Remind me (pick any)", "Υπενθύμιση (επιλέξτε όσες θέλετε)") else tr("Remind me", "Υπενθύμιση"))
                if (d.time != null) {
                    val options = listOf(0, 5, 10, 15, 30, 60, 120, 1440)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        PillChip(tr("Off", "Όχι"), d.reminders.isEmpty(), compact) { onUpdate { it.copy(reminders = emptyList()) } }
                        options.forEach { m ->
                            val on = m in d.reminders
                            PillChip(offsetLabel(m), on, compact) {
                                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onUpdate { it.copy(reminders = if (on) it.reminders - m else (it.reminders + m)) }
                            }
                        }
                    }
                } else {
                    val t = d.taskReminderTime
                    val presets = listOf(LocalTime.of(8, 0), LocalTime.of(9, 0), LocalTime.of(12, 0), LocalTime.of(17, 0), LocalTime.of(20, 0))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        PillChip(tr("Off", "Όχι"), t == null, compact) { onUpdate { it.copy(taskReminderTime = null) } }
                        presets.forEach { p -> PillChip(p.format(HHMM), t == p, compact) { onUpdate { it.copy(taskReminderTime = p) } } }
                        PillChip(if (t != null && t !in presets) t.format(HHMM) else tr("Other…", "Άλλη…"), t != null && t !in presets, compact) { showTaskTime = true }
                    }
                }

                if (compact) {
                    TextButton(onClick = { more = !more }) { Text(if (more) tr("Fewer details", "Λιγότερες λεπτομέρειες") else tr("More: repeat, place, notes", "Περισσότερα: επανάληψη, τόπος, σημειώσεις")) }
                }
                if (more) {
                    Label(tr("Repeat", "Επανάληψη"))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(Recurrence.NONE to tr("Once", "Μία φορά"), Recurrence.DAILY to tr("Daily", "Καθημερινά"), Recurrence.WEEKLY to tr("Weekly", "Εβδομαδιαία"), Recurrence.MONTHLY to tr("Monthly", "Μηνιαία"), Recurrence.YEARLY to tr("Yearly", "Ετήσια")).forEach { (r, l) ->
                            PillChip(l, d.recurrence == r, compact) {
                                onUpdate { it.copy(recurrence = r, weekDays = if (r == Recurrence.WEEKLY && it.weekDays.isEmpty()) setOf(it.date.dayOfWeek) else it.weekDays) }
                            }
                        }
                    }
                    if (d.recurrence == Recurrence.WEEKLY) WeekdayPicker(d.weekDays.ifEmpty { setOf(d.date.dayOfWeek) }) { s -> onUpdate { it.copy(weekDays = s) } }
                    if (d.recurrence == Recurrence.MONTHLY) {
                        val wk = Entry.weekOfMonth(d.date)
                        val isLast = d.date.plusDays(7).month != d.date.month
                        val dow = d.date.dayOfWeek.getDisplayName(TextStyle.FULL, uiLocale())
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            PillChip(tr("On day ${d.date.dayOfMonth}", "Στις ${d.date.dayOfMonth}"), d.monthlyWeek == null, compact) { onUpdate { it.copy(monthlyWeek = null) } }
                            if (wk <= 4) PillChip("${ordinal(wk)} $dow", d.monthlyWeek == wk, compact) { onUpdate { it.copy(monthlyWeek = wk) } }
                            if (isLast) PillChip(tr("Last $dow", "Τελευταία $dow"), d.monthlyWeek == -1, compact) { onUpdate { it.copy(monthlyWeek = -1) } }
                        }
                    }

                    if (d.recurrence == Recurrence.YEARLY || d.advanceDays > 0) {
                        Label(tr("Early reminder", "Πρώιμη υπενθύμιση"))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(0 to tr("Off", "Όχι"), 1 to tr("1 day before", "1 μέρα πριν"), 3 to tr("3 days before", "3 μέρες πριν"), 7 to tr("1 week before", "1 εβδομάδα πριν")).forEach { (n, l) ->
                                PillChip(l, d.advanceDays == n, compact) {
                                    onUpdate { it.copy(advanceDays = n, taskReminderTime = if (n > 0 && it.time == null) it.taskReminderTime ?: FLEX_REMINDER_TIME else it.taskReminderTime) }
                                }
                            }
                        }
                    }

                    Label(tr("Type", "Είδος"))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PillChip(tr("Work", "Δουλειά"), d.category == Category.WORK, compact) { onUpdate { it.copy(category = Category.WORK) } }
                        PillChip(tr("Personal", "Προσωπικό"), d.category == Category.PERSONAL, compact) { onUpdate { it.copy(category = Category.PERSONAL) } }
                    }

                    OutlinedTextField(
                        value = d.location.orEmpty(), onValueChange = { v -> onUpdate { it.copy(location = v) } },
                        label = { Text(tr("Location (optional)", "Τοποθεσία (προαιρετικά)")) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = d.notes.orEmpty(), onValueChange = { v -> onUpdate { it.copy(notes = v) } },
                        label = { Text(tr("Notes (optional)", "Σημειώσεις (προαιρετικά)")) }, maxLines = 5, modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                    )
                    if (onDelete != null) {
                        TextButton(onClick = onDelete, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                            Text(tr("Delete", "Διαγραφή"))
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }

        // ----- actions -----
        Column(Modifier.padding(horizontal = hPad, vertical = if (compact) 8.dp else 12.dp).navigationBarsPadding()) {
            if (state.pendingQuestions > 0) {
                Text(tr("Answer the question above to continue", "Απαντήστε στην ερώτηση παραπάνω για να συνεχίσετε"), style = MaterialTheme.typography.labelMedium, color = Tempo.Amber, modifier = Modifier.padding(bottom = 6.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(if (compact) 56.dp else 52.dp)) { Text(tr("Cancel", "Άκυρο")) }
                Button(
                    onClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); onSave() },
                    enabled = state.canSave,
                    modifier = Modifier.weight(1f).height(if (compact) 56.dp else 52.dp),
                ) { Text(if (state.existing != null) tr("Save changes", "Αποθήκευση αλλαγών") else if (d.promise) tr("Save promise", "Αποθήκευση υπόσχεσης") else tr("Save", "Αποθήκευση")) }
            }
        }
    }

    if (showDate) {
        val st = rememberDatePickerState(
            initialSelectedDateMillis = d.date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
            initialDisplayMode = if (compact) DisplayMode.Input else DisplayMode.Picker,
        )
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    st.selectedDateMillis?.let { m ->
                        val picked = Instant.ofEpochMilli(m).atZone(ZoneOffset.UTC).toLocalDate()
                        onUpdate { it.copy(date = picked) }
                    }
                    showDate = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text(tr("Cancel", "Άκυρο")) } },
        ) { DatePicker(state = st, showModeToggle = true) }
    }

    if (showTime || showTaskTime) {
        val t = (if (showTime) d.time else d.taskReminderTime) ?: LocalTime.of(9, 0)
        val st = rememberTimePickerState(initialHour = t.hour, initialMinute = t.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { showTime = false; showTaskTime = false },
            confirmButton = {
                TextButton(onClick = {
                    val picked = LocalTime.of(st.hour, st.minute)
                    if (showTime) onUpdate { it.copy(time = picked) } else onUpdate { it.copy(taskReminderTime = picked) }
                    showTime = false; showTaskTime = false
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showTime = false; showTaskTime = false }) { Text(tr("Cancel", "Άκυρο")) } },
            text = { if (compact) TimeInput(state = st) else TimePicker(state = st) },
        )
    }
}

/** The promise form: what, to whom, by when, and when to be nudged (the day before and on the day). */
@Composable
private fun PromiseFields(
    state: FormState,
    compact: Boolean,
    today: LocalDate,
    onUpdate: ((Draft) -> Draft) -> Unit,
    onOpenDate: () -> Unit,
    onOtherTime: () -> Unit,
    onDelete: (() -> Unit)?,
) {
    val d = state.draft
    OutlinedTextField(
        value = d.title,
        onValueChange = { t -> onUpdate { it.copy(title = t) } },
        label = { Text(tr("What did you promise?", "Τι υποσχεθήκατε;")) },
        placeholder = { Text(tr("Send the numbers", "Να στείλω τα νούμερα"), color = Tempo.Muted) },
        maxLines = 3,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = Modifier.fillMaxWidth(),
    )
    OutlinedTextField(
        value = d.promisedTo.orEmpty(),
        onValueChange = { v ->
            // A spoken promise already has "for Maria" in its title: take it off before the person changes.
            onUpdate { if (state.parse != null) it.copy(title = Commitments.whatOf(it.title, it.promisedTo), promisedTo = v) else it.copy(promisedTo = v) }
        },
        label = { Text(tr("To whom (optional)", "Σε ποιον (προαιρετικά)")) },
        placeholder = { Text(tr("Maria", "Μαρία"), color = Tempo.Muted) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
        modifier = Modifier.fillMaxWidth(),
    )

    Label(tr("Due by", "Προθεσμία"))
    val quick = remember(today) { Commitments.deadlineQuestion(today).options }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        PillChip(tr("Today", "Σήμερα"), d.date == today, compact) { onUpdate { it.copy(date = today) } }
        quick.forEach { o -> PillChip(o.label.substringBefore(" ("), d.date == o.date, compact) { onUpdate { it.copy(date = o.date!!) } } }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        FilledTonalIconButton(onClick = { onUpdate { it.copy(date = it.date.minusDays(1)) } }, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Filled.KeyboardArrowLeft, tr("Previous day", "Προηγούμενη μέρα"))
        }
        Surface(onClick = onOpenDate, shape = RoundedCornerShape(16.dp), color = Tempo.CardHigh, modifier = Modifier.weight(1f).padding(horizontal = 8.dp)) {
            Column(Modifier.padding(vertical = 10.dp, horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(dayLabel(d.date, today), style = MaterialTheme.typography.titleMedium)
                Text(d.date.format(FULL_DATE), style = MaterialTheme.typography.labelMedium, color = Tempo.Muted)
            }
        }
        FilledTonalIconButton(onClick = { onUpdate { it.copy(date = it.date.plusDays(1)) } }, modifier = Modifier.size(48.dp)) {
            Icon(Icons.Filled.KeyboardArrowRight, tr("Next day", "Επόμενη μέρα"))
        }
    }

    Label(tr("Remind me at", "Υπενθύμιση στις"))
    val t = d.taskReminderTime
    val presets = listOf(LocalTime.of(8, 0), LocalTime.of(9, 0), LocalTime.of(12, 0), LocalTime.of(17, 0))
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        PillChip(tr("Off", "Όχι"), t == null, compact) { onUpdate { it.copy(taskReminderTime = null) } }
        presets.forEach { p -> PillChip(p.format(HHMM), t == p, compact) { onUpdate { it.copy(taskReminderTime = p) } } }
        PillChip(if (t != null && t !in presets) t.format(HHMM) else tr("Other…", "Άλλη…"), t != null && t !in presets, compact) { onOtherTime() }
    }
    if (t != null) {
        Text(
            if (d.date.minusDays(1).isBefore(today)) tr("On the day, at ${t.format(HHMM)}.", "Την ίδια μέρα, στις ${t.format(HHMM)}.") else tr("The day before, and on the day, at ${t.format(HHMM)}.", "Την προηγούμενη μέρα και την ίδια μέρα, στις ${t.format(HHMM)}."),
            style = MaterialTheme.typography.bodySmall, color = Tempo.Muted,
        )
    }
    if (onDelete != null) {
        TextButton(onClick = onDelete, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) { Text(tr("Delete", "Διαγραφή")) }
    }
}

private fun nextHalfHour(): LocalTime {
    val base = LocalTime.now().withSecond(0).withNano(0)
    return if (base.minute < 30) base.withMinute(30) else base.withMinute(0).plusHours(1)
}

@Composable
private fun Label(text: String) {
    Text(text.caps(), style = MaterialTheme.typography.labelSmall, color = Tempo.Muted)
}

@Composable
fun PillChip(label: String, selected: Boolean, compact: Boolean, onClick: () -> Unit) {
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = { Text(label, modifier = Modifier.padding(vertical = if (compact) 8.dp else 3.dp)) },
        shape = RoundedCornerShape(50),
        colors = FilterChipDefaults.filterChipColors(
            containerColor = Tempo.Card,
            labelColor = Tempo.Paper,
            selectedContainerColor = Tempo.Orange,
            selectedLabelColor = Tempo.OnAccent,
        ),
    )
}

@Composable
private fun WeekdayPicker(selected: Set<DayOfWeek>, onChange: (Set<DayOfWeek>) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        DayOfWeek.values().forEach { dow ->
            val on = dow in selected
            Box(
                Modifier.size(38.dp).clip(CircleShape)
                    .background(if (on) Tempo.brand else androidx.compose.ui.graphics.Brush.linearGradient(listOf(Tempo.CardHigh, Tempo.CardHigh)))
                    .clickable {
                        val next = if (on) selected - dow else selected + dow
                        if (next.isNotEmpty()) onChange(next)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(dow.getDisplayName(TextStyle.NARROW, uiLocale()), style = MaterialTheme.typography.labelLarge, color = if (on) Tempo.OnAccent else Tempo.Muted)
            }
        }
    }
}
