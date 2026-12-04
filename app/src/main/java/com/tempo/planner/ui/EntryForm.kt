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
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.tempo.planner.core.Category
import com.tempo.planner.core.ClarOption
import com.tempo.planner.core.Draft
import com.tempo.planner.core.Recurrence
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Locale

private val FULL_DATE = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH)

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
    var more by remember { mutableStateOf(!compact) }
    val hPad = if (compact) 12.dp else 20.dp

    Column(modifier.fillMaxWidth().imePadding()) {
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = hPad),
            verticalArrangement = Arrangement.spacedBy(if (compact) 10.dp else 14.dp),
        ) {
            // ----- header -----
            Text(
                when {
                    state.existing != null -> "Edit"
                    state.parse != null -> "Here's what I understood"
                    else -> "Quick add"
                },
                style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                modifier = Modifier.padding(top = if (compact) 8.dp else 0.dp),
            )
            state.parse?.let {
                Text(
                    "“${it.transcript}”", style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            // ----- clarifications -----
            state.parse?.clarifications?.forEachIndexed { i, c ->
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.tertiaryContainer) {
                    Column(Modifier.fillMaxWidth().padding(12.dp)) {
                        Text(c.question, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onTertiaryContainer)
                        Spacer(Modifier.height(6.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            c.options.forEach { o ->
                                FilterChip(
                                    selected = state.answered[i] == o.label,
                                    onClick = { onAnswer(i, o) },
                                    label = { Text(o.label, modifier = Modifier.padding(vertical = if (compact) 8.dp else 4.dp)) },
                                )
                            }
                        }
                    }
                }
            }

            // ----- title -----
            OutlinedTextField(
                value = d.title,
                onValueChange = { t -> onUpdate { it.copy(title = t) } },
                label = { Text("What") },
                maxLines = 3,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            if (state.parse == null && state.existing == null && d.title.isNotBlank()) {
                TextButton(onClick = { onParseText(d.title) }) {
                    Text("Read date & time from this text")
                }
            }

            // ----- timed vs task -----
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = d.time != null,
                    onClick = {
                        onUpdate {
                            if (it.time != null) it
                            else it.copy(time = nextHalfHour(), reminderMinutesBefore = if (it.reminderMinutesBefore == null) 15 else it.reminderMinutesBefore)
                        }
                    },
                    shape = SegmentedButtonDefaults.itemShape(0, 2),
                ) { Text("At a time") }
                SegmentedButton(
                    selected = d.time == null,
                    onClick = { onUpdate { it.copy(time = null, reminderMinutesBefore = null) } },
                    shape = SegmentedButtonDefaults.itemShape(1, 2),
                ) { Text("Anytime task") }
            }

            // ----- date -----
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(onClick = { onUpdate { it.copy(date = it.date.minusDays(1)) } }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.KeyboardArrowLeft, "Previous day")
                }
                Surface(
                    onClick = { showDate = true },
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                ) {
                    Column(Modifier.padding(vertical = 10.dp, horizontal = 12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(dayLabel(d.date, today), style = MaterialTheme.typography.titleMedium)
                        Text(d.date.format(FULL_DATE), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                FilledTonalIconButton(onClick = { onUpdate { it.copy(date = it.date.plusDays(1)) } }, modifier = Modifier.size(48.dp)) {
                    Icon(Icons.Filled.KeyboardArrowRight, "Next day")
                }
            }

            // ----- time -----
            if (d.time != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalButton(onClick = { onUpdate { it.copy(time = it.time?.minusMinutes(15)) } }, modifier = Modifier.height(48.dp)) { Text("−15") }
                    Surface(
                        onClick = { showTime = true },
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.primaryContainer,
                        modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
                    ) {
                        Text(
                            d.time.format(HHMM), style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(vertical = 6.dp).fillMaxWidth(),
                            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                        )
                    }
                    FilledTonalButton(onClick = { onUpdate { it.copy(time = it.time?.plusMinutes(15)) } }, modifier = Modifier.height(48.dp)) { Text("+15") }
                }
            }

            // ----- reminder -----
            Label("Reminder")
            val reminderOptions: List<Pair<Int?, String>> =
                if (d.time != null) listOf(null to "Off", 0 to "At start", 5 to "5 min", 10 to "10 min", 15 to "15 min", 30 to "30 min", 60 to "1 h", 1440 to "1 day")
                else listOf(null to "Off", 0 to "09:00 that day")
            ChipRow(reminderOptions, d.reminderMinutesBefore, compact) { v -> onUpdate { it.copy(reminderMinutesBefore = v) } }

            if (compact) {
                TextButton(onClick = { more = !more }) { Text(if (more) "Fewer details" else "More: repeat, place, notes") }
            }
            if (more) {
                Label("Repeat")
                ChipRow(
                    listOf(Recurrence.NONE to "Once", Recurrence.DAILY to "Daily", Recurrence.WEEKLY to "Weekly"),
                    d.recurrence, compact,
                ) { r -> onUpdate { it.copy(recurrence = r, weekDays = if (r == Recurrence.WEEKLY && it.weekDays.isEmpty()) setOf(it.date.dayOfWeek) else it.weekDays) } }
                if (d.recurrence == Recurrence.WEEKLY) WeekdayPicker(d.weekDays) { s -> onUpdate { it.copy(weekDays = s) } }

                Label("Type")
                ChipRow(listOf(Category.WORK to "Work", Category.PERSONAL to "Personal"), d.category, compact) { c -> onUpdate { it.copy(category = c) } }

                OutlinedTextField(
                    value = d.location.orEmpty(), onValueChange = { v -> onUpdate { it.copy(location = v) } },
                    label = { Text("Location (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = d.notes.orEmpty(), onValueChange = { v -> onUpdate { it.copy(notes = v) } },
                    label = { Text("Notes (optional)") }, maxLines = 5, modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                )
                if (onDelete != null) {
                    TextButton(onClick = onDelete, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                        Text("Delete entry")
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
        }

        // ----- actions -----
        Column(Modifier.padding(horizontal = hPad, vertical = if (compact) 8.dp else 12.dp).navigationBarsPadding()) {
            if (state.pendingQuestions > 0) {
                Text(
                    "Choose an option above to continue", style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.tertiary, modifier = Modifier.padding(bottom = 6.dp),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(onClick = onCancel, modifier = Modifier.weight(1f).height(if (compact) 56.dp else 52.dp)) { Text("Cancel") }
                Button(onClick = onSave, enabled = state.canSave, modifier = Modifier.weight(1f).height(if (compact) 56.dp else 52.dp)) {
                    Text(if (state.existing != null) "Save changes" else "Save")
                }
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
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("Cancel") } },
        ) { DatePicker(state = st, showModeToggle = true) }
    }

    if (showTime) {
        val t = d.time ?: LocalTime.of(9, 0)
        val st = rememberTimePickerState(initialHour = t.hour, initialMinute = t.minute, is24Hour = true)
        AlertDialog(
            onDismissRequest = { showTime = false },
            confirmButton = {
                TextButton(onClick = { onUpdate { it.copy(time = LocalTime.of(st.hour, st.minute)) }; showTime = false }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { showTime = false }) { Text("Cancel") } },
            text = { if (compact) TimeInput(state = st) else TimePicker(state = st) },
        )
    }
}

private fun nextHalfHour(): LocalTime {
    val n = LocalTime.now()
    val base = n.withSecond(0).withNano(0)
    return if (base.minute < 30) base.withMinute(30) else base.withMinute(0).plusHours(1)
}

@Composable
private fun Label(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun <T> ChipRow(options: List<Pair<T, String>>, selected: T, compact: Boolean, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (v, label) ->
            FilterChip(
                selected = v == selected,
                onClick = { onSelect(v) },
                label = { Text(label, modifier = Modifier.padding(vertical = if (compact) 8.dp else 2.dp)) },
            )
        }
    }
}

@Composable
private fun WeekdayPicker(selected: Set<DayOfWeek>, onChange: (Set<DayOfWeek>) -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        DayOfWeek.values().forEach { dow ->
            val on = dow in selected
            Box(
                Modifier.size(38.dp).clip(CircleShape)
                    .background(if (on) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.surfaceContainerHigh)
                    .clickable {
                        val next = if (on) selected - dow else selected + dow
                        if (next.isNotEmpty()) onChange(next)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    dow.getDisplayName(java.time.format.TextStyle.NARROW, Locale.ENGLISH),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (on) MaterialTheme.colorScheme.onSecondary else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
