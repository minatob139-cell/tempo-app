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
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.dp
import com.tempo.planner.core.DayLine
import com.tempo.planner.core.Entry
import com.tempo.planner.core.GamePlanner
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

private val LONG_DATE get() = DateTimeFormatter.ofPattern("EEEE, d MMMM", uiLocale())
private val SHORT_DATE get() = DateTimeFormatter.ofPattern("EEE d MMM", uiLocale())

private fun greeting(hour: Int) = when (hour) {
    in 5..11 -> tr("Good morning", "Καλημέρα")
    in 12..17 -> tr("Good afternoon", "Καλό απόγευμα")
    else -> tr("Good evening", "Καλησπέρα")
}

private fun langName(l: String) = if (l == "el") "Ελληνικά" else "English"

/** Soft violet glow in the top corner of a screen. */
internal fun Modifier.ambientGlow(): Modifier = drawBehind {
    drawCircle(
        Brush.radialGradient(listOf(Tempo.Glow, Color.Transparent), center = Offset(size.width, 0f), radius = size.width),
        radius = size.width, center = Offset(size.width, 0f),
    )
    drawCircle(
        Brush.radialGradient(listOf(Tempo.Glow, Color.Transparent), center = Offset(0f, size.height * 0.45f), radius = size.width * 0.8f),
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
                Modifier.fillMaxWidth().background(Brush.verticalGradient(0f to Color.Transparent, 0.14f to Tempo.Ink, 1f to Tempo.Ink))
                    .navigationBarsPadding().padding(horizontal = 16.dp, vertical = 4.dp),
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    FilledTonalButton(onClick = { vm.openQuickAdd() }, modifier = Modifier.height(46.dp)) {
                        Icon(Icons.Filled.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(tr("Add", "Προσθήκη"))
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
            Row(Modifier.fillMaxWidth().padding(start = if (vm.screen == Screen.CALENDAR) 4.dp else 20.dp, end = 8.dp, top = 10.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                if (vm.screen == Screen.CALENDAR) {
                    IconButton(onClick = { vm.back() }) { Icon(Icons.Filled.ArrowBack, tr("Back to home", "Πίσω στην αρχική"), tint = Tempo.Paper) }
                }
                Column(Modifier.weight(1f)) {
                    Text(greeting(vm.now.hour), style = MaterialTheme.typography.labelLarge, color = Tempo.Cyan)
                    Text(today.format(LONG_DATE), style = MaterialTheme.typography.headlineMedium, color = Color.White)
                }
                IconButton(onClick = { vm.openLists() }) { Icon(Icons.Filled.List, tr("Lists and notes", "Λίστες και σημειώσεις"), tint = Tempo.Muted) }
                IconButton(onClick = { vm.openSettings() }) { Icon(Icons.Filled.Settings, tr("Settings", "Ρυθμίσεις"), tint = Tempo.Muted) }
            }
            // Promises sits beside Day / Week / Month (with how many are open), so the greeting
            // and date above keep the full width. With very large text it moves to its own line
            // so the three view names stay readable.
            val openPromises = remember(entries) { GamePlanner.openPromises(entries).size }
            val bigText = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.4f
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                SingleChoiceSegmentedButtonRow(Modifier.weight(1f)) {
                    ViewMode.values().forEachIndexed { i, v ->
                        SegmentedButton(
                            selected = vm.view == v, onClick = { vm.changeView(v) }, shape = SegmentedButtonDefaults.itemShape(i, 3),
                            icon = {},
                        ) {
                            Text(v.name.lowercase().replaceFirstChar { it.titlecase() }, maxLines = 1, softWrap = false)
                        }
                    }
                }
                if (!bigText) {
                    Spacer(Modifier.width(8.dp))
                    PromisesButton(openPromises) { vm.screen = Screen.PROMISES }
                }
            }
            if (bigText) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp), horizontalArrangement = Arrangement.End) {
                    PromisesButton(openPromises) { vm.screen = Screen.PROMISES }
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
        if (!compact) {
            DayTimeline(agenda.timed, day, vm.now, Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp))
            val summary = remember(agenda.timed, day, vm.now) { DayLine.summary(agenda.timed, day, vm.now) }
            if (summary.isNotEmpty()) {
                Text(summary, style = MaterialTheme.typography.bodyMedium, color = Tempo.Muted, modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 2.dp))
            }
        }
        if (day == today) {
            NextUpCard(next, vm.now, compact = false, onClick = { e, d -> vm.edit(e, d) }, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp))
        } else {
            Text(day.format(LONG_DATE), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = 20.dp, top = 20.dp))
        }
        // On today, promises due by tomorrow get their own block, so they leave the lists below.
        val promisesDue = remember(entries, day, today) { if (day == today) DayLine.promisesDue(entries, today) else emptyList() }
        val dueIds = remember(promisesDue) { promisesDue.map { it.id }.toSet() }
        val emptyDay = !compact && agenda.timed.isEmpty() && agenda.tasks.isEmpty() && agenda.carriedOver.isEmpty() && promisesDue.isEmpty()
        if (emptyDay) {
            EmptyDayCard(isToday = day == today, greek = vm.language == "el", modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp)) { vm.openQuickAdd(it) }
        } else {
        SectionHeader(tr("Schedule", "Πρόγραμμα"), agenda.timed.size)
        if (agenda.timed.isEmpty()) EmptyHint(tr("No appointments. Try “Meeting with the sales team at 11”.", "Κανένα ραντεβού. Δοκιμάστε «Συνάντηση με την ομάδα πωλήσεων στις 11»."))
        var timedOpen by rememberSaveable(day) { mutableStateOf(false) }
        val timed = Folding.fold(agenda.timed, Folding.LIST, timedOpen, Folding.focusIndex(agenda.timed, day, vm.now))
        FoldTop(timed) { timedOpen = true }
        timed.visible.forEachIndexed { i, e ->
            SwipeActions(
                onDone = { vm.setDone(e, day, true) }, onDelete = { vm.swipeDelete(e, day) },
                onMove = if (e.isRecurring) null else ({ vm.moveToNextDay(e, day) }), onSwiped = vm::swipeUsed,
            ) {
                TimelineRow(e, day, vm.now, compact, isLast = i == timed.visible.lastIndex && timed.hiddenAfter == 0) { vm.edit(e, day) }
            }
        }
        FoldBottom(timed, timedOpen, canFold = agenda.timed.size > Folding.LIST + 1) { timedOpen = !timedOpen }
        if (promisesDue.isNotEmpty()) {
            SectionHeader(tr("Promises due", "Υποσχέσεις που λήγουν"), promisesDue.size)
            promisesDue.forEach { e ->
                val due = when {
                    e.date.isBefore(today) -> tr("Overdue since ", "Εκπρόθεσμη από ") + dayLabel(e.date, today)
                    else -> tr("Due ", "Προθεσμία: ") + dayLabel(e.date, today) + (e.promisedTo?.let { tr(" · to $it", " · σε: $it") } ?: "")
                }
                SwipeActions(
                    onDone = { vm.setDone(e, e.date, true) }, onDelete = { vm.swipeDelete(e, e.date) },
                    onMove = if (e.isRecurring) null else ({ vm.moveToNextDay(e, maxOf(e.date, today)) }), onSwiped = vm::swipeUsed,
                ) {
                    TaskRow(e, e.date, compact, onToggle = { vm.setDone(e, e.date, it) }, onClick = { vm.edit(e, e.date) }, subtitle = due)
                }
            }
        }
        val carriedList = agenda.carriedOver.filter { it.id !in dueIds }
        if (carriedList.isNotEmpty()) {
            SectionHeader(tr("Carried over", "Από προηγούμενες μέρες"), carriedList.size)
            var carriedOpen by rememberSaveable(day) { mutableStateOf(false) }
            val carried = Folding.fold(carriedList, Folding.WEEK_CARD, carriedOpen)
            carried.visible.forEach { e ->
                SwipeActions(onDone = { vm.setDone(e, e.date, true) }, onDelete = { vm.swipeDelete(e, e.date) }, onSwiped = vm::swipeUsed) {
                    TaskRow(
                        e, e.date, compact, onToggle = { vm.setDone(e, e.date, it) }, onClick = { vm.edit(e, e.date) },
                        subtitle = tr("from ", "από ") + dayLabel(e.date, today),
                        trailing = {
                            Row(Modifier.padding(start = 46.dp, bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AssistChip(onClick = { vm.moveTo(e, today) }, label = { Text(tr("Today", "Σήμερα")) })
                                AssistChip(onClick = { vm.moveTo(e, today.plusDays(1)) }, label = { Text(tr("Tomorrow", "Αύριο")) })
                            }
                        },
                    )
                }
            }
            FoldBottom(carried, carriedOpen, canFold = carriedList.size > Folding.WEEK_CARD + 1) { carriedOpen = !carriedOpen }
        }
        val taskList = agenda.tasks.filter { it.id !in dueIds }
        SectionHeader(tr("Tasks", "Εργασίες"), taskList.count { !it.isDoneOn(day) })
        if (taskList.isEmpty()) EmptyHint(tr("No tasks. Try “Add a task to follow up with the partner on Friday”.", "Καμία εργασία. Δοκιμάστε «Πρόσθεσε εργασία να επικοινωνήσω με τον συνεργάτη την Παρασκευή»."))
        var tasksOpen by rememberSaveable(day) { mutableStateOf(false) }
        // Open tasks are listed first, so the window starts at the top.
        val tasks = Folding.fold(taskList, Folding.LIST, tasksOpen)
        tasks.visible.forEach { e ->
            SwipeActions(
                onDone = if (e.isDoneOn(day)) null else ({ vm.setDone(e, day, true) }), onDelete = { vm.swipeDelete(e, day) },
                onMove = if (e.isRecurring || e.isDoneOn(day)) null else ({ vm.moveToNextDay(e, day) }), onSwiped = vm::swipeUsed,
            ) {
                TaskRow(e, day, compact, onToggle = { vm.setDone(e, day, it) }, onClick = { vm.edit(e, day) })
            }
        }
        FoldBottom(tasks, tasksOpen, canFold = taskList.size > Folding.LIST + 1) { tasksOpen = !tasksOpen }
        }
        val headline = vm.headline
        if (!compact && day == today && headline != null) {
            HeadlineCard(headline, Modifier.padding(start = 16.dp, end = 16.dp, top = 18.dp))
        }
        if (!compact && !emptyDay && vm.showSwipeHint) EmptyHint(tr("Swipe right to complete · swipe left for Tomorrow and Delete", "Σύρετε δεξιά για ολοκλήρωση · αριστερά για Αύριο και Διαγραφή"), Modifier.padding(top = 12.dp))
    }
}

@Composable
fun WeekView(vm: MainViewModel, entries: List<Entry>, today: LocalDate) {
    var start by remember { mutableStateOf(vm.selectedDate.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))) }
    val end = start.plusDays(6)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { start = start.minusWeeks(1) }) { Icon(Icons.Filled.KeyboardArrowLeft, tr("Previous week", "Προηγούμενη εβδομάδα")) }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${start.dayOfMonth} ${start.month.getDisplayName(TextStyle.SHORT, uiLocale())} – ${end.dayOfMonth} ${end.month.getDisplayName(TextStyle.SHORT, uiLocale())}", style = MaterialTheme.typography.titleMedium)
                val thisWeek = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                Text(
                    when (start) { thisWeek -> tr("This week", "Αυτή την εβδομάδα"); thisWeek.plusWeeks(1) -> tr("Next week", "Επόμενη εβδομάδα"); thisWeek.minusWeeks(1) -> tr("Last week", "Προηγούμενη εβδομάδα"); else -> tr("Week ", "Εβδομάδα ") + start.get(java.time.temporal.IsoFields.WEEK_OF_WEEK_BASED_YEAR) },
                    style = MaterialTheme.typography.labelMedium, color = Tempo.Muted,
                )
            }
            IconButton(onClick = { start = start.plusWeeks(1) }) { Icon(Icons.Filled.KeyboardArrowRight, tr("Next week", "Επόμενη εβδομάδα")) }
        }
        // One row per day: a one-line summary over a mini day strip, all strips on the same hours.
        val days = remember(entries, start, today, vm.now) {
            (0L..6L).map { i ->
                val d = start.plusDays(i)
                val a = Schedule.agenda(entries, d, today)
                Triple(d, a, DayLine.line(a.timed, d, vm.now))
            }
        }
        val firstHour = days.minOf { it.third.startHour }
        days.forEach { (d, a, line) ->
            val openTasks = a.tasks.filter { !it.isDoneOn(d) }
            val summary = DayLine.weekSummary(a.timed, openTasks)
            val isToday = d == today
            val shape = RoundedCornerShape(18.dp)
            Surface(
                onClick = { vm.selectedDate = d; vm.changeView(ViewMode.DAY) },
                shape = shape, color = Tempo.Card,
                border = BorderStroke(1.dp, if (isToday) Tempo.Orange else Tempo.Line),
                modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
            ) {
                Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.widthIn(min = 40.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            d.dayOfWeek.getDisplayName(TextStyle.SHORT, uiLocale()).caps(), style = MaterialTheme.typography.labelSmall,
                            color = if (isToday) Tempo.Orange else Tempo.Muted, maxLines = 1, softWrap = false,
                        )
                        Text("${d.dayOfMonth}", style = MaterialTheme.typography.titleLarge, color = if (isToday) Tempo.Orange else Color.White, maxLines = 1)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            summary, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
                            color = if (a.timed.isEmpty() && openTasks.isEmpty()) Tempo.Muted else Tempo.Paper,
                        )
                        if (a.timed.isNotEmpty() || isToday) MiniStrip(line.copy(startHour = firstHour), Modifier.padding(top = 6.dp))
                    }
                }
            }
        }
        Text(
            tr("Tap a day to open it.", "Πατήστε μια μέρα για να την ανοίξετε."), style = MaterialTheme.typography.labelMedium, color = Tempo.Muted,
            modifier = Modifier.padding(start = 4.dp, top = 8.dp),
        )
    }
}

@Composable
fun MonthView(vm: MainViewModel, entries: List<Entry>, today: LocalDate) {
    var month by remember { mutableStateOf(YearMonth.from(vm.selectedDate)) }
    val sel = vm.selectedDate
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { month = month.minusMonths(1) }) { Icon(Icons.Filled.KeyboardArrowLeft, tr("Previous month", "Προηγούμενος μήνας")) }
            Text(
                month.month.getDisplayName(TextStyle.FULL_STANDALONE, uiLocale()).replaceFirstChar { it.titlecase() } + " " + month.year,
                style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center, modifier = Modifier.weight(1f),
            )
            IconButton(onClick = { month = month.plusMonths(1) }) { Icon(Icons.Filled.KeyboardArrowRight, tr("Next month", "Επόμενος μήνας")) }
        }
        Row(Modifier.fillMaxWidth()) {
            DayOfWeek.values().forEach {
                Text(it.getDisplayName(TextStyle.NARROW, uiLocale()), style = MaterialTheme.typography.labelSmall, color = Tempo.Muted, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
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
                                        Text("${d.dayOfMonth}", style = MaterialTheme.typography.titleSmall, color = if (isSel) Tempo.OnAccent else if (d.isBefore(today)) Tempo.Muted else Color.White)
                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), modifier = Modifier.height(6.dp).padding(top = 2.dp)) {
                                            dots.forEach { cat -> Box(Modifier.size(4.dp).clip(CircleShape).background(if (isSel) Tempo.OnAccent else categoryColor(cat))) }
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
            EmptyHint(tr("Nothing planned.", "Τίποτα στο πρόγραμμα."), Modifier.padding(start = 0.dp))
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

    // The cover screen is small (about 360 × 374 dp, less the status bar), so the buttons and the
    // mic sit in one fixed row at the bottom and only the Next up card can shrink or scroll.
    // This keeps every control on screen at any font size or display zoom.
    BoxWithConstraints(Modifier.fillMaxSize().ambientGlow().safeDrawingPadding()) {
        val orbSize = (maxHeight * 0.2f).coerceIn(56.dp, 72.dp)
        Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    today.format(SHORT_DATE), style = MaterialTheme.typography.titleMedium, color = Tempo.Paper,
                    maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                LangToggle(vm.language, vm::changeLanguage, compact = true)
                IconButton(onClick = { vm.openSettings() }, modifier = Modifier.size(44.dp)) { Icon(Icons.Filled.Settings, tr("Settings", "Ρυθμίσεις"), tint = Tempo.Muted) }
            }
            Spacer(Modifier.height(4.dp))
            Column(
                Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.Center,
            ) {
                NextMoveCard(next, vm.now, onClick = { e, d -> vm.edit(e, d) })
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                FilledTonalButton(
                    onClick = vm::newManual, contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                ) {
                    Icon(Icons.Filled.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp))
                    Text(tr("Type", "Πληκτρολόγηση"), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                AssistantOrb(size = orbSize, state = orbState, level = 0f, onClick = onOrb)
                FilledTonalButton(
                    onClick = { vm.screen = Screen.TODAY_LIST }, contentPadding = PaddingValues(horizontal = 10.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 52.dp),
                ) {
                    Icon(Icons.Filled.List, null, Modifier.size(18.dp)); Spacer(Modifier.width(4.dp))
                    // With large phone fonts "Today · 9" no longer fits next to the mic: show just the count.
                    val big = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.15f
                    Text(
                        if (big) "$openToday" else tr("Today · ", "Σήμερα · ") + openToday, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { contentDescription = tr("Today, $openToday open", "Σήμερα, $openToday ανοιχτά") },
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

@Composable
fun CoverToday(vm: MainViewModel, entries: List<Entry>) {
    val today = vm.now.toLocalDate()
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
            IconButton(onClick = { vm.screen = Screen.HOME }, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.ArrowBack, tr("Back", "Πίσω")) }
            Text(tr("Today", "Σήμερα"), style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            val agenda = Schedule.agenda(entries, today, today)
            if (agenda.isEmpty) EmptyHint(tr("Nothing for today.", "Τίποτα για σήμερα."))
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
    onCall: (com.tempo.planner.core.Contact) -> Unit = {},
    onSend: (PendingMessage) -> Unit = {},
    onCancelMessage: () -> Unit = {},
    onOpenLists: () -> Unit = {},
    onScope: (com.tempo.planner.core.SeriesAsk, com.tempo.planner.core.SeriesScope) -> Unit = { _, _ -> },
    /** Big screen (Fold inner screen, tablet): the conversation stays a readable width, centred. */
    wide: Boolean = isWideScreen(compact),
) {
    Surface(Modifier.fillMaxSize(), color = Tempo.Ink.copy(alpha = 0.97f)) {
        Column(
            Modifier.fillMaxSize().ambientGlow().safeDrawingPadding().padding(if (compact) 12.dp else 24.dp)
                .then(if (wide) Modifier.wrapContentWidth().widthIn(max = com.tempo.planner.core.WideLayout.READABLE_DP.dp) else Modifier),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text("VEKTOR", style = MaterialTheme.typography.labelSmall, color = Tempo.Cyan, modifier = Modifier.weight(1f))
                TextButton(onClick = onClose) { Text(tr("Close", "Κλείσιμο")) }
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
                            Text(a.title.caps(), style = MaterialTheme.typography.labelSmall, color = Tempo.Muted, modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp))
                            a.lines.forEach { l ->
                                Row(
                                    Modifier.fillMaxWidth().clickable { onOpenEntry(l.entryId, l.date) }.padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        (if (a.lines.any { it.date != l.date }) l.date.format(DateTimeFormatter.ofPattern("EEE ", uiLocale())) else "") + (l.time?.format(HHMM) ?: tr("Task", "Εργασία")),
                                        style = MaterialTheme.typography.labelLarge, color = if (l.time != null) Tempo.Cyan else Tempo.Muted, maxLines = 1, softWrap = false,
                                        modifier = Modifier.widthIn(min = if (compact) 70.dp else 84.dp).padding(end = 6.dp),
                                    )
                                    Text(l.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
                // "Which Maria?": tap one to call.
                convo?.contacts?.takeIf { it.isNotEmpty() }?.let { people ->
                    PremiumCard(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(vertical = 6.dp)) {
                            people.forEach { c ->
                                Row(
                                    Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable { onCall(c) }.padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Icon(Icons.Filled.Call, contentDescription = null, tint = Tempo.Cyan, modifier = Modifier.padding(end = 12.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(c.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        c.bestNumber?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = Tempo.Muted, maxLines = 1) }
                                    }
                                }
                            }
                        }
                    }
                }
                // "Just this one, or all of them?": tap an answer (or say it).
                convo?.let { cv -> cv.scope?.let { ask -> cv.scopeGreek to ask } }?.let { (scopeGreek, ask) ->
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        com.tempo.planner.core.Series.options(ask, scopeGreek).forEachIndexed { i, (scope, label) ->
                            ScopeButton(label, primary = i == 0, danger = false) { onScope(ask, scope) }
                        }
                    }
                }
                // A list or notes read out: tap to open the Lists screen.
                convo?.takeIf { it.items.isNotEmpty() && dictation !is Dictation.State.Listening }?.let { c ->
                    PremiumCard(onClick = onOpenLists, modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text((c.itemsTitle ?: tr("List", "Λίστα")).caps(), style = MaterialTheme.typography.labelSmall, color = Tempo.Muted)
                            c.items.take(15).forEach { Text("•  $it", style = MaterialTheme.typography.bodyLarge, maxLines = 3, overflow = TextOverflow.Ellipsis) }
                            if (c.items.size > 15) Text("+${c.items.size - 15} " + tr("more", "ακόμα"), style = MaterialTheme.typography.labelMedium, color = Tempo.Muted)
                        }
                    }
                }
                // A message waiting for your yes: who, the text, Send / Cancel.
                convo?.message?.let { m ->
                    PremiumCard(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            val via = "SMS"
                            Text(
                                tr("TO ", "ΠΡΟΣ ") + m.contact.name.caps() + " · " + via,
                                style = MaterialTheme.typography.labelSmall, color = Tempo.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis,
                            )
                            Text(m.body, style = MaterialTheme.typography.bodyLarge)
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(onClick = { onSend(m) }, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Text(
                                        tr("Send", "Αποστολή"),
                                        maxLines = 1,
                                    )
                                }
                                OutlinedButton(onClick = onCancelMessage, modifier = Modifier.heightIn(min = 48.dp)) {
                                    Text(tr("Cancel", "Άκυρο"), maxLines = 1)
                                }
                            }
                        }
                    }
                }
                if (convo != null && dictation !is Dictation.State.Listening) NewsCard(convo.news, convo.newsLoading, UiLang.greek)
            }
            val status = when (orbState) {
                OrbState.LISTENING -> tr("Listening · ", "Ακούω · ") + langName(language)
                OrbState.THINKING -> tr("Thinking…", "Σκέφτομαι…")
                OrbState.SPEAKING -> tr("Speaking", "Μιλάω")
                OrbState.IDLE -> tr("Tap to talk", "Πατήστε για να μιλήσετε")
            }
            val orbLevel = (dictation as? Dictation.State.Listening)?.level ?: 0f
            if (compact) {
                // Cover screen: orb and status side by side, to leave more room for the answer.
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 6.dp)) {
                    AssistantOrb(size = 56.dp, state = orbState, level = orbLevel, onClick = onOrb)
                    Text(status, style = MaterialTheme.typography.labelMedium, color = Tempo.Muted)
                }
            } else {
                AssistantOrb(size = 88.dp, state = orbState, level = orbLevel, onClick = onOrb)
                Text(status, style = MaterialTheme.typography.labelMedium, color = Tempo.Muted)
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (dictation is Dictation.State.Failed) {
                    OutlinedButton(onClick = onType, modifier = Modifier.heightIn(min = 50.dp)) { Text(tr("Type instead", "Πληκτρολόγηση")) }
                    if (dictation.canUseSystemDialog) OutlinedButton(onClick = onSystemDialog, modifier = Modifier.heightIn(min = 50.dp)) { Text(tr("System voice", "Φωνή συστήματος")) }
                } else if (onUndo != null) {
                    OutlinedButton(onClick = onUndo, modifier = Modifier.height(50.dp)) { Text(tr("Undo", "Αναίρεση")) }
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
                .background(if (mine) Brush.linearGradient(listOf(Tempo.CardHigh, Tempo.CardHigh)) else Brush.linearGradient(listOf(Tempo.CardHigh, Tempo.Card)))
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
                    OrbState.LISTENING -> partial.ifBlank { tr("Listening… just say your answer", "Ακούω… πείτε απλώς την απάντησή σας") }
                    OrbState.SPEAKING -> tr("Speaking…", "Μιλάω…")
                    else -> tr("Thinking…", "Σκέφτομαι…")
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
