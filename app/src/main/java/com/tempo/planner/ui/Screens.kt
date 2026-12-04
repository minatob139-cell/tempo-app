@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.tempo.planner.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import com.tempo.planner.core.Entry
import com.tempo.planner.core.Schedule
import com.tempo.planner.speech.Dictation
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val LONG_DATE = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)
private val SHORT_DATE = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

private fun greeting(hour: Int) = when (hour) {
    in 5..11 -> "Good morning"
    in 12..17 -> "Good afternoon"
    else -> "Good evening"
}

private fun langName(l: String) = if (l == "el") "Ελληνικά" else "English"

// =====================================================================
// Main (unfolded) screen
// =====================================================================
@Composable
fun HomeFull(
    vm: MainViewModel,
    entries: List<Entry>,
    snackbar: SnackbarHostState,
    onMic: () -> Unit,
) {
    val today = vm.now.toLocalDate()
    val day = vm.selectedDate
    val agenda = remember(entries, day, today) { Schedule.agenda(entries, day, today) }
    val next = remember(entries, vm.now) { Schedule.nextAppointment(entries, vm.now) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerLow, tonalElevation = 3.dp, shadowElevation = 12.dp) {
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    FilledTonalButton(onClick = vm::newManual, modifier = Modifier.height(48.dp)) {
                        Icon(Icons.Filled.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Quick add")
                    }
                    Spacer(Modifier.weight(1f))
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        MicButton(size = 68.dp, listening = false, level = 0f, onClick = onMic)
                        Text("Tap to speak", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Spacer(Modifier.weight(1f))
                    LangToggle(vm.language, vm::changeLanguage)
                }
            }
        },
    ) { pad ->
        LazyColumn(contentPadding = pad, modifier = Modifier.fillMaxSize()) {
            item {
                Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 12.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(greeting(vm.now.hour), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text(today.format(LONG_DATE), style = MaterialTheme.typography.headlineMedium)
                    }
                    IconButton(onClick = { vm.screen = Screen.SETTINGS }) { Icon(Icons.Filled.Settings, "Settings") }
                }
            }
            item { DayStrip(day, today, { d -> Schedule.hasEntries(entries, d) }, { vm.selectedDate = it }) }
            item {
                if (day == today) {
                    NextUpCard(next, vm.now, compact = false, onClick = vm::edit, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp))
                } else {
                    Text(
                        day.format(LONG_DATE), style = MaterialTheme.typography.titleLarge,
                        modifier = Modifier.padding(start = 20.dp, top = 20.dp),
                    )
                }
            }
            item { SectionHeader("Schedule", agenda.timed.size) }
            if (agenda.timed.isEmpty()) item { EmptyHint("No appointments. Say “Meeting with the sales team at 11”.") }
            items(agenda.timed, key = { "t" + it.id }) { e -> TimelineRow(e, day, vm.now, compact = false) { vm.edit(e) } }

            if (agenda.carriedOver.isNotEmpty()) {
                item { SectionHeader("Carried over", agenda.carriedOver.size) }
                items(agenda.carriedOver, key = { "c" + it.id }) { e ->
                    TaskRow(
                        e, e.date, compact = false,
                        onToggle = { vm.setDone(e, e.date, it) }, onClick = { vm.edit(e) },
                        subtitle = "from " + dayLabel(e.date, today),
                        trailing = { RescheduleChips(e, today, vm) },
                    )
                }
            }
            item { SectionHeader("Tasks", agenda.tasks.count { !it.isDoneOn(day) }) }
            if (agenda.tasks.isEmpty()) item { EmptyHint("No tasks. Say “Add a task to follow up with the partner on Friday”.") }
            items(agenda.tasks, key = { "k" + it.id }) { e ->
                TaskRow(e, day, compact = false, onToggle = { vm.setDone(e, day, it) }, onClick = { vm.edit(e) })
            }
            item { Spacer(Modifier.height(24.dp)) }
        }
    }
}

@Composable
private fun RescheduleChips(e: Entry, today: LocalDate, vm: MainViewModel) {
    Row(Modifier.padding(start = 48.dp, bottom = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        AssistChip(onClick = { vm.moveTo(e, today) }, label = { Text("Today") })
        AssistChip(onClick = { vm.moveTo(e, today.plusDays(1)) }, label = { Text("Tomorrow") })
        AssistChip(onClick = { vm.edit(e) }, label = { Text("Pick…") })
    }
}

// =====================================================================
// Cover (folded) screen — compact, big touch targets
// =====================================================================
@Composable
fun HomeCover(vm: MainViewModel, entries: List<Entry>, onMic: () -> Unit) {
    val today = vm.now.toLocalDate()
    val next = remember(entries, vm.now) { Schedule.nextAppointment(entries, vm.now) }
    val agenda = remember(entries, today) { Schedule.agenda(entries, today, today) }
    val openToday = agenda.timed.count { !it.isDoneOn(today) && it.time!!.isAfter(vm.now.toLocalTime()) } +
        agenda.tasks.count { !it.isDoneOn(today) } + agenda.carriedOver.size

    BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
        val micSize = (maxHeight * 0.22f).coerceIn(60.dp, 96.dp)
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(today.format(SHORT_DATE), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                LangToggle(vm.language, vm::changeLanguage, compact = true)
                IconButton(onClick = { vm.screen = Screen.SETTINGS }, modifier = Modifier.size(44.dp)) { Icon(Icons.Filled.Settings, "Settings") }
            }
            Spacer(Modifier.height(4.dp))
            NextUpCard(next, vm.now, compact = true, onClick = vm::edit)
            Spacer(Modifier.weight(1f))
            MicButton(size = micSize, listening = false, level = 0f, onClick = onMic)
            Text("Tap to speak · ${langName(vm.language)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalButton(onClick = vm::newManual, modifier = Modifier.weight(1f).height(52.dp)) {
                    Icon(Icons.Filled.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Type")
                }
                FilledTonalButton(onClick = { vm.screen = Screen.TODAY_LIST }, modifier = Modifier.weight(1f).height(52.dp)) {
                    Icon(Icons.Filled.List, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp)); Text("Today · $openToday")
                }
            }
        }
    }
}

@Composable
fun CoverToday(vm: MainViewModel, entries: List<Entry>) {
    val today = vm.now.toLocalDate()
    val agenda = remember(entries, today) { Schedule.agenda(entries, today, today) }
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
            IconButton(onClick = { vm.screen = Screen.HOME }, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.ArrowBack, "Back") }
            Text("Today", style = MaterialTheme.typography.titleLarge)
        }
        LazyColumn(Modifier.fillMaxSize()) {
            if (agenda.timed.isEmpty() && agenda.tasks.isEmpty() && agenda.carriedOver.isEmpty()) {
                item { EmptyHint("Nothing for today.") }
            }
            items(agenda.timed, key = { "t" + it.id }) { e -> TimelineRow(e, today, vm.now, compact = true) { vm.edit(e) } }
            items(agenda.carriedOver, key = { "c" + it.id }) { e ->
                TaskRow(e, e.date, compact = true, onToggle = { vm.setDone(e, e.date, it) }, onClick = { vm.edit(e) }, subtitle = "from " + dayLabel(e.date, today))
            }
            items(agenda.tasks, key = { "k" + it.id }) { e ->
                TaskRow(e, today, compact = true, onToggle = { vm.setDone(e, today, it) }, onClick = { vm.edit(e) })
            }
            item { Spacer(Modifier.height(12.dp)) }
        }
    }
}

// =====================================================================
// Listening overlay (both screens)
// =====================================================================
@Composable
fun ListeningOverlay(
    state: Dictation.State,
    language: String,
    compact: Boolean,
    onFinish: () -> Unit,
    onCancel: () -> Unit,
    onRetry: () -> Unit,
    onType: () -> Unit,
    onSystemDialog: () -> Unit,
) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background.copy(alpha = 0.97f)) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().padding(if (compact) 12.dp else 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            when (state) {
                is Dictation.State.Listening -> {
                    Text("Listening · ${langName(language)}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(if (compact) 6.dp else 12.dp))
                    val hint = if (language == "el") "«Θύμισέ μου αύριο στις 9 να καλέσω τον πελάτη»"
                    else "“Call with Visa next Tuesday at 3 pm, remind me 30 minutes before”"
                    Text(
                        state.partial.ifBlank { hint },
                        style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
                        fontStyle = if (state.partial.isBlank()) FontStyle.Italic else FontStyle.Normal,
                        color = if (state.partial.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        textAlign = TextAlign.Center,
                        maxLines = if (compact) 3 else 6,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(if (compact) 8.dp else 24.dp))
                    MicButton(size = if (compact) 72.dp else 104.dp, listening = true, level = state.level, onClick = onFinish)
                    Spacer(Modifier.height(if (compact) 6.dp else 16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = onCancel, modifier = Modifier.height(52.dp)) { Text("Cancel") }
                        Button(onClick = onFinish, modifier = Modifier.height(52.dp)) { Text("Done") }
                    }
                }
                is Dictation.State.Processing -> {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(12.dp))
                    Text("Understanding…", style = MaterialTheme.typography.titleMedium)
                }
                is Dictation.State.Failed -> {
                    Icon(Icons.Filled.Warning, null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(36.dp))
                    Spacer(Modifier.height(8.dp))
                    Text(state.message, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(16.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        OutlinedButton(onClick = onType, modifier = Modifier.height(52.dp)) { Text("Type instead") }
                        Button(onClick = onRetry, modifier = Modifier.height(52.dp)) { Text("Try again") }
                    }
                    if (state.canUseSystemDialog) {
                        TextButton(onClick = onSystemDialog) { Text("Use system voice input") }
                    }
                    TextButton(onClick = onCancel) { Text("Close") }
                }
                Dictation.State.Idle -> {}
            }
        }
    }
}

// =====================================================================
// Settings
// =====================================================================
data class SetupStatus(
    val notifications: Boolean,
    val exactAlarms: Boolean,
    val battery: Boolean,
    val microphone: Boolean,
    val speech: Boolean,
)

@Composable
fun SettingsScreen(
    vm: MainViewModel,
    compact: Boolean,
    status: SetupStatus,
    onFixNotifications: () -> Unit,
    onFixExact: () -> Unit,
    onFixBattery: () -> Unit,
    onFixMic: () -> Unit,
) {
    val pad = if (compact) 12.dp else 20.dp
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
            IconButton(onClick = { vm.screen = Screen.HOME }, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.ArrowBack, "Back") }
            Text("Settings", style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = pad), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Card("Reminder readiness") {
                StatusRow("Notifications allowed", status.notifications, "Allow", onFixNotifications)
                StatusRow("Exact alarm timing", status.exactAlarms, "Allow", onFixExact)
                StatusRow("Battery: unrestricted", status.battery, "Fix", onFixBattery)
                StatusRow("Microphone", status.microphone, "Allow", onFixMic)
                StatusRow("Speech service", status.speech, null, null)
                if (!status.speech) {
                    Text(
                        "No speech service found. Install or update the Google app and enable Google voice typing. Quick add still works.",
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Card("Test a real reminder") {
                Text(
                    "Schedules a real notification through the same alarm system. Tap, then fold and lock the phone.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.testReminder(10) }, modifier = Modifier.weight(1f).height(52.dp)) { Text("In 10 s") }
                    Button(onClick = { vm.testReminder(60) }, modifier = Modifier.weight(1f).height(52.dp)) { Text("In 1 min") }
                }
            }
            Card("Dictation language") {
                ChoiceChips(listOf("en" to "English", "el" to "Ελληνικά"), vm.language, vm::changeLanguage)
                Text(
                    "Greek and English commands are both understood; this picks the speech recognizer.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Card("Default reminder for appointments") {
                ChoiceChips(listOf(0 to "At start", 5 to "5 min", 10 to "10 min", 15 to "15 min", 30 to "30 min", 60 to "1 h"), vm.defaultReminder, vm::changeDefaultReminder)
            }
            Card("Layout") {
                ChoiceChips(listOf("auto" to "Automatic", "compact" to "Cover style", "full" to "Full"), vm.layoutMode, vm::changeLayout)
                Text(
                    "Automatic uses the compact cover layout on small screens (folded) and the full layout when unfolded.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Card("Use Tempo on the cover screen") {
                listOf(
                    "1. Galaxy Store → install Good Lock → open it → Life up → install MultiStar.",
                    "2. MultiStar → “I ♡ Galaxy Foldable” → Launcher Widget → turn on and add Tempo to the apps list.",
                    "3. Settings → Cover screen → Widgets → MultiStar → Launcher (turn it on).",
                    "4. While folded, swipe to the Launcher widget and tap Tempo. Without MultiStar, One UI may only allow a few approved apps (Settings → Advanced features → Labs → Apps allowed on cover screen).",
                    "5. For reminders on the locked cover: Settings → Notifications → Lock screen notifications → show content, and Settings → Cover screen → Notifications → on.",
                    "6. If Tempo opens as a small pop-up window on the cover (reported on One UI 8), the layout still adapts; check MultiStar's options for full-screen / aspect-ratio settings.",
                ).forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
            Text(
                "Your schedule is stored only on this phone. Speech audio is processed by the phone's speech service.",
                style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 24.dp),
            )
        }
    }
}

@Composable
private fun Card(title: String, content: @Composable () -> Unit) {
    Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surfaceContainer, tonalElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            content()
        }
    }
}

@Composable
private fun StatusRow(label: String, ok: Boolean, fix: String?, onFix: (() -> Unit)?) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(48.dp)) {
        Icon(
            if (ok) Icons.Filled.CheckCircle else Icons.Filled.Warning, null,
            tint = if (ok) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (!ok && fix != null && onFix != null) TextButton(onClick = onFix) { Text(fix) }
    }
}

@Composable
private fun <T> ChoiceChips(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (v, l) ->
            FilterChip(selected = v == selected, onClick = { onSelect(v) }, label = { Text(l, modifier = Modifier.padding(vertical = 6.dp)) })
        }
    }
}
