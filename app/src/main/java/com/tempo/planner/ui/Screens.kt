@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.tempo.planner.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import com.tempo.planner.core.Entry
import com.tempo.planner.core.Folding
import com.tempo.planner.core.Schedule
import com.tempo.planner.speech.Dictation
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

private val LONG_DATE = DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.ENGLISH)
private val SHORT_DATE = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

private fun greeting(hour: Int) = when (hour) {
    in 5..11 -> "Good morning"
    in 12..17 -> "Good afternoon"
    else -> "Good evening"
}

private fun langName(l: String) = if (l == "el") "Ελληνικά" else "English"

/** Soft violet glow in the top corner of a screen. */
private fun Modifier.ambientGlow(): Modifier = drawBehind {
    drawCircle(
        Brush.radialGradient(listOf(Tempo.Violet.copy(alpha = 0.18f), Color.Transparent), center = Offset(size.width, 0f), radius = size.width),
        radius = size.width, center = Offset(size.width, 0f),
    )
    drawCircle(
        Brush.radialGradient(listOf(Tempo.Indigo.copy(alpha = 0.10f), Color.Transparent), center = Offset(0f, size.height * 0.45f), radius = size.width * 0.8f),
        radius = size.width * 0.8f, center = Offset(0f, size.height * 0.45f),
    )
}

// =====================================================================
// Main (unfolded) screen
// =====================================================================
@Composable
fun HomeFull(vm: MainViewModel, entries: List<Entry>, snackbar: SnackbarHostState, orbState: OrbState, onOrb: () -> Unit) {
    val today = vm.now.toLocalDate()
    Scaffold(
        containerColor = Tempo.Ink,
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            Box(
                Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Tempo.Ink, Tempo.Ink)))
                    .navigationBarsPadding().padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalButton(onClick = vm::newManual, modifier = Modifier.height(46.dp)) {
                        Icon(Icons.Filled.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Add")
                    }
                    Spacer(Modifier.weight(1f))
                    LangToggle(vm.language, vm::changeLanguage)
                }
                AssistantOrb(size = 64.dp, state = orbState, level = 0f, onClick = onOrb, modifier = Modifier.align(Alignment.Center))
            }
        },
    ) { pad ->
        Column(
            Modifier.fillMaxSize().ambientGlow().verticalScroll(rememberScrollState()).padding(pad),
        ) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(greeting(vm.now.hour), style = MaterialTheme.typography.labelLarge, color = Tempo.Cyan)
                    Text(today.format(LONG_DATE), style = MaterialTheme.typography.headlineMedium, color = Color.White)
                }
                IconButton(onClick = { vm.screen = Screen.SETTINGS }) { Icon(Icons.Filled.Settings, "Settings", tint = Tempo.Muted) }
            }
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)) {
                ViewMode.values().forEachIndexed { i, v ->
                    SegmentedButton(selected = vm.view == v, onClick = { vm.changeView(v) }, shape = SegmentedButtonDefaults.itemShape(i, 3)) {
                        Text(v.name.lowercase().replaceFirstChar { it.titlecase() })
                    }
                }
            }
            AnimatedContent(
                targetState = vm.view,
                transitionSpec = { (fadeIn() + slideInVertically { it / 12 }) togetherWith fadeOut() },
                label = "view",
            ) { mode ->
                when (mode) {
                    ViewMode.DAY -> DayView(vm, entries, today, compact = false)
                    ViewMode.WEEK -> WeekView(vm, entries, today)
                    ViewMode.MONTH -> MonthView(vm, entries, today)
                }
            }
            // Room under the last row so it can scroll fully clear of the Add / mic / EN-EL bar.
            Spacer(Modifier.height(96.dp))
        }
    }
}

@Composable
fun DayView(vm: MainViewModel, entries: List<Entry>, today: LocalDate, compact: Boolean) {
    val day = vm.selectedDate
    val agenda = remember(entries, day, today) { Schedule.agenda(entries, day, today) }
    val next = remember(entries, vm.now) { Schedule.nextAppointment(entries, vm.now) }
    Column(Modifier.fillMaxWidth().animateContentSize()) {
        Spacer(Modifier.height(8.dp))
        DayStrip(day, today, { d -> Schedule.hasEntries(entries, d) }, { vm.selectedDate = it })
        if (day == today) {
            NextUpCard(next, vm.now, compact = false, onClick = { e, d -> vm.edit(e, d) }, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp))
        } else {
            Text(day.format(LONG_DATE), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 20.dp, top = 20.dp))
        }
        SectionHeader("Schedule", agenda.timed.size)
        if (agenda.timed.isEmpty()) EmptyHint("No appointments. Try “Meeting with the sales team at 11”.")
        var timedOpen by rememberSaveable(day) { mutableStateOf(false) }
        val timed = Folding.fold(agenda.timed, Folding.LIST, timedOpen, Folding.focusIndex(agenda.timed, day, vm.now))
        FoldTop(timed) { timedOpen = true }
        timed.visible.forEachIndexed { i, e ->
            SwipeActions(onDone = { vm.setDone(e, day, true) }, onDelete = { vm.swipeDelete(e, day) }) {
                TimelineRow(e, day, vm.now, compact, isLast = i == timed.visible.lastIndex && timed.hiddenAfter == 0) { vm.edit(e, day) }
            }
        }
        FoldBottom(timed, timedOpen, canFold = agenda.timed.size > Folding.LIST + 1) { timedOpen = !timedOpen }
        if (agenda.carriedOver.isNotEmpty()) {
            SectionHeader("Carried over", agenda.carriedOver.size)
            var carriedOpen by rememberSaveable(day) { mutableStateOf(false) }
            val carried = Folding.fold(agenda.carriedOver, Folding.WEEK_CARD, carriedOpen)
            carried.visible.forEach { e ->
                SwipeActions(onDone = { vm.setDone(e, e.date, true) }, onDelete = { vm.swipeDelete(e, e.date) }) {
                    TaskRow(
                        e, e.date, compact, onToggle = { vm.setDone(e, e.date, it) }, onClick = { vm.edit(e, e.date) },
                        subtitle = "from " + dayLabel(e.date, today),
                        trailing = {
                            Row(Modifier.padding(start = 46.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AssistChip(onClick = { vm.moveTo(e, today) }, label = { Text("Today") })
                                AssistChip(onClick = { vm.moveTo(e, today.plusDays(1)) }, label = { Text("Tomorrow") })
                            }
                        },
                    )
                }
            }
            FoldBottom(carried, carriedOpen, canFold = agenda.carriedOver.size > Folding.WEEK_CARD + 1) { carriedOpen = !carriedOpen }
        }
        SectionHeader("Tasks", agenda.tasks.count { !it.isDoneOn(day) })
        if (agenda.tasks.isEmpty()) EmptyHint("No tasks. Try “Add a task to follow up with the partner on Friday”.")
        var tasksOpen by rememberSaveable(day) { mutableStateOf(false) }
        // Open tasks are listed first, so the window starts at the top.
        val tasks = Folding.fold(agenda.tasks, Folding.LIST, tasksOpen)
        tasks.visible.forEach { e ->
            SwipeActions(onDone = if (e.isDoneOn(day)) null else ({ vm.setDone(e, day, true) }), onDelete = { vm.swipeDelete(e, day) }) {
                TaskRow(e, day, compact, onToggle = { vm.setDone(e, day, it) }, onClick = { vm.edit(e, day) })
            }
        }
        FoldBottom(tasks, tasksOpen, canFold = agenda.tasks.size > Folding.LIST + 1) { tasksOpen = !tasksOpen }
        if (!compact) EmptyHint("Swipe right to complete · left to delete", Modifier.padding(top = 12.dp))
    }
}

@Composable
fun WeekView(vm: MainViewModel, entries: List<Entry>, today: LocalDate) {
    var start by remember { mutableStateOf(vm.selectedDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))) }
    val end = start.plusDays(6)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { start = start.minusWeeks(1) }) { Icon(Icons.Filled.KeyboardArrowLeft, "Previous week") }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${start.dayOfMonth} ${start.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)} – ${end.dayOfMonth} ${end.month.getDisplayName(TextStyle.SHORT, Locale.ENGLISH)}", style = MaterialTheme.typography.titleMedium)
                val thisWeek = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                Text(
                    when (start) { thisWeek -> "This week"; thisWeek.plusWeeks(1) -> "Next week"; thisWeek.minusWeeks(1) -> "Last week"; else -> "Week ${start.get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR)}" },
                    style = MaterialTheme.typography.labelMedium, color = Tempo.Muted,
                )
            }
            IconButton(onClick = { start = start.plusWeeks(1) }) { Icon(Icons.Filled.KeyboardArrowRight, "Next week") }
        }
        (0L..6L).forEach { i ->
            val d = start.plusDays(i)
            val a = Schedule.agenda(entries, d, today)
            val items = a.timed + a.tasks
            var open by rememberSaveable(d) { mutableStateOf(false) }
            val fold = Folding.fold(items, Folding.WEEK_CARD, open, Folding.focusIndex(items, d, vm.now))
            PremiumCard(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Column(Modifier.padding(vertical = 6.dp).animateContentSize()) {
                    Row(
                        Modifier.fillMaxWidth().clickable { vm.selectedDate = d; vm.changeView(ViewMode.DAY) }.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(d.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.ENGLISH).uppercase(), style = MaterialTheme.typography.labelSmall, color = if (d == today) Tempo.Cyan else Tempo.Muted, modifier = Modifier.width(38.dp))
                        Text("${d.dayOfMonth}", style = MaterialTheme.typography.titleLarge, color = Color.White)
                        if (d == today) {
                            Spacer(Modifier.width(8.dp))
                            Box(Modifier.clip(RoundedCornerShape(50)).background(Tempo.brand).padding(horizontal = 8.dp, vertical = 2.dp)) {
                                Text("Today", style = MaterialTheme.typography.labelMedium, color = Color.White)
                            }
                        }
                        Spacer(Modifier.weight(1f))
                        Text(if (items.isEmpty()) "Free" else "${items.size}", style = MaterialTheme.typography.labelLarge, color = Tempo.Muted)
                    }
                    FoldTop(fold) { open = true }
                    fold.visible.forEach { e -> MiniRow(e, d) { vm.edit(e, d) } }
                    FoldBottom(fold, open, canFold = items.size > Folding.WEEK_CARD + 1) { open = !open }
                }
            }
        }
    }
}

@Composable
fun MonthView(vm: MainViewModel, entries: List<Entry>, today: LocalDate) {
    var month by remember { mutableStateOf(YearMonth.from(vm.selectedDate)) }
    val sel = vm.selectedDate
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { month = month.minusMonths(1) }) { Icon(Icons.Filled.KeyboardArrowLeft, "Previous month") }
            Text(
                month.month.getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + month.year,
                style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { month = month.plusMonths(1) }) { Icon(Icons.Filled.KeyboardArrowRight, "Next month") }
        }
        Row(Modifier.fillMaxWidth()) {
            DayOfWeek.values().forEach {
                Text(it.getDisplayName(TextStyle.NARROW, Locale.ENGLISH), style = MaterialTheme.typography.labelSmall, color = Tempo.Muted, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
            }
        }
        val first = month.atDay(1)
        val offset = first.dayOfWeek.value - 1
        val cells = offset + month.lengthOfMonth()
        val rows = (cells + 6) / 7
        PremiumCard(modifier = Modifier.fillMaxWidth().padding(top = 6.dp)) {
            Column(Modifier.padding(6.dp)) {
                for (r in 0 until rows) {
                    Row(Modifier.fillMaxWidth()) {
                        for (c in 0 until 7) {
                            val idx = r * 7 + c - offset
                            Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp), contentAlignment = Alignment.Center) {
                                if (idx in 0 until month.lengthOfMonth()) {
                                    val d = month.atDay(idx + 1)
                                    val isSel = d == sel
                                    val dots = Schedule.dots(entries, d)
                                    Column(
                                        Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp))
                                            .background(if (isSel) Tempo.brand else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)))
                                            .border(1.dp, if (d == today && !isSel) Tempo.Cyan.copy(alpha = 0.7f) else Color.Transparent, RoundedCornerShape(14.dp))
                                            .clickable { vm.selectedDate = d },
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center,
                                    ) {
                                        Text("${d.dayOfMonth}", style = MaterialTheme.typography.titleSmall, color = if (d.isBefore(today) && !isSel) Tempo.Muted else Color.White)
                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.height(6.dp).padding(top = 2.dp)) {
                                            dots.forEach { cat -> Box(Modifier.size(4.dp).clip(CircleShape).background(if (isSel) Color.White else categoryColor(cat))) }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
        val a = Schedule.agenda(entries, sel, today)
        val items = a.timed + a.tasks
        SectionHeader(dayLabel(sel, today), items.size, Modifier.padding(start = 0.dp))
        if (items.isEmpty()) {
            EmptyHint("Nothing planned.", Modifier.padding(start = 0.dp))
        } else {
            var open by rememberSaveable(sel) { mutableStateOf(false) }
            val fold = Folding.fold(items, Folding.LIST, open, Folding.focusIndex(items, sel, vm.now))
            PremiumCard(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(vertical = 4.dp).animateContentSize()) {
                    FoldTop(fold) { open = true }
                    fold.visible.forEach { e -> MiniRow(e, sel) { vm.edit(e, sel) } }
                    FoldBottom(fold, open, canFold = items.size > Folding.LIST + 1) { open = !open }
                }
            }
        }
    }
}

// =====================================================================
// Cover (folded) screen
// =====================================================================
@Composable
fun HomeCover(vm: MainViewModel, entries: List<Entry>, orbState: OrbState, onOrb: () -> Unit) {
    val today = vm.now.toLocalDate()
    val next = remember(entries, vm.now) { Schedule.nextAppointment(entries, vm.now) }
    val agenda = remember(entries, today) { Schedule.agenda(entries, today, today) }
    val openToday = agenda.timed.count { !it.isDoneOn(today) && it.time!!.isAfter(vm.now.toLocalTime()) } +
        agenda.tasks.count { !it.isDoneOn(today) } + agenda.carriedOver.size

    BoxWithConstraints(Modifier.fillMaxSize().ambientGlow().safeDrawingPadding()) {
        val orbSize = (maxHeight * 0.2f).coerceIn(56.dp, 88.dp)
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(today.format(SHORT_DATE), style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                LangToggle(vm.language, vm::changeLanguage, compact = true)
                IconButton(onClick = { vm.screen = Screen.SETTINGS }, modifier = Modifier.size(44.dp)) { Icon(Icons.Filled.Settings, "Settings", tint = Tempo.Muted) }
            }
            Spacer(Modifier.height(4.dp))
            NextUpCard(next, vm.now, compact = true, onClick = { e, d -> vm.edit(e, d) })
            Spacer(Modifier.weight(1f))
            AssistantOrb(size = orbSize, state = orbState, level = 0f, onClick = onOrb)
            Text("Tap to talk · ${langName(vm.language)}", style = MaterialTheme.typography.labelMedium, color = Tempo.Muted)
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
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
            IconButton(onClick = { vm.screen = Screen.HOME }, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.ArrowBack, "Back") }
            Text("Today", style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            val agenda = Schedule.agenda(entries, today, today)
            if (agenda.isEmpty) EmptyHint("Nothing for today.")
            var timedOpen by rememberSaveable(today) { mutableStateOf(false) }
            val timed = Folding.fold(agenda.timed, Folding.LIST, timedOpen, Folding.focusIndex(agenda.timed, today, vm.now))
            FoldTop(timed) { timedOpen = true }
            timed.visible.forEachIndexed { i, e ->
                SwipeActions(onDone = { vm.setDone(e, today, true) }, onDelete = { vm.swipeDelete(e, today) }) {
                    TimelineRow(e, today, vm.now, compact = true, isLast = i == timed.visible.lastIndex && timed.hiddenAfter == 0) { vm.edit(e, today) }
                }
            }
            FoldBottom(timed, timedOpen, canFold = agenda.timed.size > Folding.LIST + 1) { timedOpen = !timedOpen }
            val taskList = agenda.carriedOver + agenda.tasks
            var tasksOpen by rememberSaveable(today) { mutableStateOf(false) }
            val tasks = Folding.fold(taskList, Folding.LIST, tasksOpen)
            tasks.visible.forEach { e ->
                val d = if (e in agenda.carriedOver) e.date else today
                SwipeActions(onDone = { vm.setDone(e, d, true) }, onDelete = { vm.swipeDelete(e, d) }) {
                    TaskRow(e, d, compact = true, onToggle = { vm.setDone(e, d, it) }, onClick = { vm.edit(e, d) })
                }
            }
            FoldBottom(tasks, tasksOpen, canFold = taskList.size > Folding.LIST + 1) { tasksOpen = !tasksOpen }
            Spacer(Modifier.height(12.dp))
        }
    }
}

// =====================================================================
// Assistant conversation overlay
// =====================================================================
@Composable
fun AssistantOverlay(
    dictation: Dictation.State,
    orbState: OrbState,
    convo: Convo?,
    language: String,
    compact: Boolean,
    onOrb: () -> Unit,
    onClose: () -> Unit,
    onUndo: (() -> Unit)?,
    onType: () -> Unit,
    onSystemDialog: () -> Unit,
    onOpenEntry: (String, LocalDate) -> Unit,
) {
    Surface(Modifier.fillMaxSize(), color = Tempo.Ink.copy(alpha = 0.97f)) {
        Column(
            Modifier.fillMaxSize().ambientGlow().safeDrawingPadding().padding(if (compact) 12.dp else 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("TEMPO", style = MaterialTheme.typography.labelSmall, color = Tempo.Cyan, modifier = Modifier.weight(1f))
                TextButton(onClick = onClose) { Text("Close") }
            }
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                val heard = (dictation as? Dictation.State.Listening)?.partial?.takeIf { it.isNotBlank() } ?: convo?.heard?.takeIf { it.isNotBlank() }
                if (heard != null) Bubble(heard, mine = true, compact = compact)
                if (dictation is Dictation.State.Listening && heard == null) {
                    val hint = if (language == "el") "«Τι έχω αύριο;» · «Θύμισέ μου αύριο στις 9 να καλέσω τον πελάτη»"
                    else "“What's next?” · “Call with Visa tomorrow at 3 pm” · “Move my 3 pm to 5”"
                    Text(hint, style = MaterialTheme.typography.bodyMedium, fontStyle = FontStyle.Italic, color = Tempo.Muted, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 12.dp))
                }
                if (dictation is Dictation.State.Failed) {
                    Bubble(dictation.message, mine = false, compact = compact, warn = true)
                } else if (convo != null && convo.reply.isNotBlank() && dictation !is Dictation.State.Listening) {
                    Bubble(convo.reply, mine = false, compact = compact, warn = convo.failed)
                }
                convo?.answer?.takeIf { it.lines.isNotEmpty() && dictation !is Dictation.State.Listening }?.let { a ->
                    PremiumCard(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(vertical = 6.dp)) {
                            Text(a.title.uppercase(), style = MaterialTheme.typography.labelSmall, color = Tempo.Muted, modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp))
                            a.lines.forEach { l ->
                                Row(
                                    Modifier.fillMaxWidth().clickable { onOpenEntry(l.entryId, l.date) }.padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        (if (a.lines.any { it.date != l.date }) l.date.format(DateTimeFormatter.ofPattern("EEE ", Locale.ENGLISH)) else "") + (l.time?.format(HHMM) ?: "Task"),
                                        style = MaterialTheme.typography.labelLarge, color = if (l.time != null) Tempo.Cyan else Tempo.Muted, modifier = Modifier.width(if (compact) 70.dp else 84.dp),
                                    )
                                    Text(l.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
            val status = when (orbState) {
                OrbState.LISTENING -> "Listening · ${langName(language)}"
                OrbState.THINKING -> "Thinking…"
                OrbState.SPEAKING -> "Speaking"
                OrbState.IDLE -> "Tap to talk"
            }
            AssistantOrb(size = if (compact) 64.dp else 88.dp, state = orbState, level = (dictation as? Dictation.State.Listening)?.level ?: 0f, onClick = onOrb)
            Text(status, style = MaterialTheme.typography.labelMedium, color = Tempo.Muted)
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (dictation is Dictation.State.Failed) {
                    OutlinedButton(onClick = onType, modifier = Modifier.height(50.dp)) { Text("Type instead") }
                    if (dictation.canUseSystemDialog) OutlinedButton(onClick = onSystemDialog, modifier = Modifier.height(50.dp)) { Text("System voice") }
                } else if (onUndo != null) {
                    OutlinedButton(onClick = onUndo, modifier = Modifier.height(50.dp)) { Text("Undo") }
                    Button(onClick = onClose, modifier = Modifier.height(50.dp)) { Text("OK") }
                }
            }
        }
    }
}

@Composable
private fun Bubble(text: String, mine: Boolean, compact: Boolean, warn: Boolean = false) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start) {
        Box(
            Modifier.fillMaxWidth(0.88f).clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = if (mine) 20.dp else 6.dp, bottomEnd = if (mine) 6.dp else 20.dp))
                .background(if (mine) Brush.linearGradient(listOf(Color(0xFF2B2160), Color(0xFF1C1640))) else Brush.linearGradient(listOf(Tempo.CardHigh, Tempo.Card)))
                .border(1.dp, if (warn) Tempo.Amber.copy(alpha = 0.5f) else Tempo.Line, RoundedCornerShape(20.dp))
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Text(text, style = if (compact) MaterialTheme.typography.bodyLarge else MaterialTheme.typography.titleMedium, color = Color.White)
        }
    }
}

/** Small listening / speaking banner shown on top of the confirmation card. */
@Composable
fun VoiceBar(orbState: OrbState, partial: String, level: Float, onOrb: () -> Unit) {
    AnimatedVisibility(visible = orbState == OrbState.LISTENING || orbState == OrbState.SPEAKING || orbState == OrbState.THINKING) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp).clip(RoundedCornerShape(20.dp)).background(Tempo.brandSoft)
                .border(1.dp, Tempo.edge, RoundedCornerShape(20.dp)).padding(end = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AssistantOrb(size = 30.dp, state = orbState, level = level, onClick = onOrb)
            Text(
                when (orbState) {
                    OrbState.LISTENING -> partial.ifBlank { "Listening… just say your answer" }
                    OrbState.SPEAKING -> "Speaking…"
                    else -> "Thinking…"
                },
                style = MaterialTheme.typography.bodyMedium, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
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
    onTestVoice: () -> Unit,
) {
    val pad = if (compact) 12.dp else 20.dp
    var pickBriefing by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().ambientGlow().safeDrawingPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
            IconButton(onClick = { vm.screen = Screen.HOME }, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.ArrowBack, "Back") }
            Text("Settings", style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = pad), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Card("Assistant") {
                SwitchRow("Auto-save clear commands", "A spoken date and time with nothing unclear is saved at once, with Undo.", vm.autoSave, vm::changeAutoSave)
                SwitchRow("Talk back", "Tempo reads back what it understood, asks follow-up questions and answers you.", vm.readBack, vm::changeReadBack)
                Text("Voice language", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillChip("English", vm.language == "en", compact) { vm.changeLanguage("en") }
                    PillChip("Ελληνικά", vm.language == "el", compact) { vm.changeLanguage("el") }
                }
                TextButton(onClick = onTestVoice) { Text("Test the voice") }
                Text(
                    "Greek speech needs a Greek voice: Settings → General management → Text-to-speech → Preferred engine → Install voice data → Ελληνικά.",
                    style = MaterialTheme.typography.bodyMedium, color = Tempo.Muted,
                )
            }
            Card("Morning briefing") {
                SwitchRow(
                    "Daily briefing", "A notification with today's plan. Tap it and Tempo reads your day.",
                    vm.briefingEnabled,
                ) { vm.changeBriefing(it) }
                if (vm.briefingEnabled) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val presets = listOf(LocalTime.of(6, 30), LocalTime.of(7, 0), LocalTime.of(7, 30), LocalTime.of(8, 0), LocalTime.of(8, 30))
                        presets.forEach { t -> PillChip(t.format(HHMM), vm.briefingTime == t, compact) { vm.changeBriefing(true, t) } }
                        PillChip(if (vm.briefingTime !in presets) vm.briefingTime.format(HHMM) else "Other…", vm.briefingTime !in presets, compact) { pickBriefing = true }
                    }
                }
            }
            Card("Reminders") {
                SwitchRow(
                    "Notify when it starts", "A “Starting now” notification for every appointment, in addition to the reminders you choose.",
                    vm.notifyAtStart, vm::changeNotifyAtStart,
                )
                Text("Default reminder before appointments", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(-1 to "None", 0 to "At start", 5 to "5 min", 10 to "10 min", 15 to "15 min", 30 to "30 min", 60 to "1 h").forEach { (m, l) ->
                        PillChip(l, vm.defaultReminder == m, compact) { vm.changeDefaultReminder(m) }
                    }
                }
                Text("When a task says “remind me”", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(LocalTime.of(8, 0), LocalTime.of(9, 0), LocalTime.of(10, 0), LocalTime.of(12, 0)).forEach { t ->
                        PillChip(t.format(HHMM), vm.taskReminderTime == t, compact) { vm.changeTaskReminderTime(t) }
                    }
                }
            }
            Card("Reminder readiness") {
                StatusRow("Notifications allowed", status.notifications, "Allow", onFixNotifications)
                StatusRow("Exact alarm timing", status.exactAlarms, "Allow", onFixExact)
                StatusRow("Battery: unrestricted", status.battery, "Fix", onFixBattery)
                StatusRow("Microphone", status.microphone, "Allow", onFixMic)
                StatusRow("Speech recognition", status.speech, null, null)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.testReminder(10) }, modifier = Modifier.weight(1f).height(50.dp)) { Text("Test in 10 s") }
                    Button(onClick = { vm.testReminder(60) }, modifier = Modifier.weight(1f).height(50.dp)) { Text("Test in 1 min") }
                }
            }
            Card("Layout") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("auto" to "Automatic", "compact" to "Cover style", "full" to "Full").forEach { (m, l) ->
                        PillChip(l, vm.layoutMode == m, compact) { vm.changeLayout(m) }
                    }
                }
                Text("Automatic uses the compact layout when folded and the full one when unfolded.", style = MaterialTheme.typography.bodyMedium, color = Tempo.Muted)
            }
            Card("Cover screen & widget") {
                listOf(
                    "App on the cover: Good Lock → MultiStar → I ♡ Galaxy Foldable → Launcher Widget → add Tempo; then Settings → Cover screen → Widgets → MultiStar → Launcher.",
                    "Tempo widget (next appointment + mic): Settings → Cover screen → Widgets → look for Tempo. If it isn't listed there, add it on the home screen (long-press → Widgets → Tempo).",
                    "Reminders on the locked cover: Settings → Notifications → Lock screen notifications → show content.",
                ).forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
            }
            Text(
                "Your schedule is stored only on this phone. Speech is processed by the phone's speech services.",
                style = MaterialTheme.typography.labelMedium, color = Tempo.Muted, modifier = Modifier.padding(bottom = 24.dp),
            )
        }
    }
    if (pickBriefing) {
        val st = rememberTimePickerState(vm.briefingTime.hour, vm.briefingTime.minute, true)
        AlertDialog(
            onDismissRequest = { pickBriefing = false },
            confirmButton = { TextButton(onClick = { vm.changeBriefing(true, LocalTime.of(st.hour, st.minute)); pickBriefing = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { pickBriefing = false }) { Text("Cancel") } },
            text = { TimeInput(state = st) },
        )
    }
}

@Composable
private fun Card(title: String, content: @Composable () -> Unit) {
    PremiumCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title.uppercase(), style = MaterialTheme.typography.labelSmall, color = Tempo.Cyan)
            content()
        }
    }
}

@Composable
private fun SwitchRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 6.dp)) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(sub, style = MaterialTheme.typography.bodyMedium, color = Tempo.Muted)
        }
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF6D4AE0), checkedThumbColor = Color.White),
        )
    }
}

@Composable
private fun StatusRow(label: String, ok: Boolean, fix: String?, onFix: (() -> Unit)?) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().height(46.dp)) {
        Icon(
            if (ok) Icons.Filled.CheckCircle else Icons.Filled.Warning, null,
            tint = if (ok) Tempo.Green else Tempo.Amber, modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(10.dp))
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        if (!ok && fix != null && onFix != null) TextButton(onClick = onFix) { Text(fix) }
    }
}
