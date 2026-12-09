@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.tempo.planner.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.ui.draw.rotate
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.lerp
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.coerceIn
import androidx.compose.ui.unit.sp
import com.tempo.planner.core.Commitments
import com.tempo.planner.R
import com.tempo.planner.core.DayLine
import com.tempo.planner.core.Deck
import com.tempo.planner.core.TileMotion
import com.tempo.planner.core.WideLayout
import com.tempo.planner.core.WeatherFreshness
import com.tempo.planner.core.DeckTile
import com.tempo.planner.core.Entry
import com.tempo.planner.core.GamePlanner
import com.tempo.planner.core.ListItem
import com.tempo.planner.core.Lists
import com.tempo.planner.core.PersonalDates
import com.tempo.planner.core.Schedule
import kotlinx.coroutines.delay
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val HotBg = Color(0xFF22170F)
private val HotLine = Color(0xFF4A2A18)
private val CheckLine = Color(0xFF4A4741)
private val DECK_DATE get() = DateTimeFormatter.ofPattern("EEEE d MMMM", uiLocale())
private val COVER_DATE get() = DateTimeFormatter.ofPattern("EEE d MMM", uiLocale())

/** Everything the tiles show, worked out once per change. */
private class DeckData(
    val now: LocalDateTime,
    val next: Pair<Entry, LocalDateTime>?,
    val timed: List<Entry>,
    val left: Int,
    val total: Int,
    /** The line under the count: "6 appointments · 4 tasks · last at 19:00". */
    val todayLine: String,
    val shopping: List<ListItem>,
    val notes: List<ListItem>,
    val promises: List<Entry>,
    val birthday: Pair<Entry, LocalDate>?,
)

@Composable
private fun rememberDeckData(vm: MainViewModel, entries: List<Entry>): DeckData {
    val lists by vm.lists.collectAsState()
    val now = vm.now
    val greek = UiLang.greek
    return remember(entries, lists, now, greek) {
        val today = now.toLocalDate()
        val a = Schedule.agenda(entries, today, today)
        val apptsLeft = a.timed.filter { !it.isDoneOn(today) && it.time!!.isAfter(now.toLocalTime()) }
        val tasksOpen = a.tasks.count { !it.isDoneOn(today) } + a.carriedOver.size
        val left = apptsLeft.size + tasksOpen
        DeckData(
            now = now,
            next = Schedule.nextAppointment(entries, now),
            timed = a.timed,
            left = left,
            total = a.timed.size + a.tasks.size + a.carriedOver.size,
            todayLine = Deck.todayLine(apptsLeft.size, tasksOpen, a.timed.mapNotNull { it.time }.maxOrNull(), greek),
            shopping = Lists.inList(lists, Lists.SHOPPING),
            notes = Lists.inList(lists, Lists.NOTES).sortedByDescending { it.createdAt },
            promises = GamePlanner.openPromises(entries).sortedBy { it.date },
            birthday = PersonalDates.upcoming(entries, today, 30).firstOrNull(),
        )
    }
}

// =====================================================================
// Main (unfolded) screen
// =====================================================================
@Composable
fun DeckHome(vm: MainViewModel, entries: List<Entry>, orbState: OrbState, onOrb: () -> Unit) {
    val data = rememberDeckData(vm, entries)
    ProvideTileClock(vm.animatedTiles) { DeckHomeBody(vm, data, orbState, onOrb) }
}

@Composable
private fun DeckHomeBody(vm: MainViewModel, data: DeckData, orbState: OrbState, onOrb: () -> Unit) {
    // Big screen (Fold inner screen, tablet): the tiles in two columns, the dock centred.
    // On the Flip6 this is always false and the Deck is laid out exactly as before.
    val wide = isWideScreen()
    val maxDeck = if (wide) Modifier.wrapContentWidth().widthIn(max = WideLayout.DECK_MAX_DP.dp) else Modifier
    val maxDock = if (wide) Modifier.wrapContentWidth().widthIn(max = WideLayout.DOCK_MAX_DP.dp) else Modifier
    Box(Modifier.fillMaxSize().background(Tempo.Ink)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).statusBarsPadding().then(maxDeck)) {
            Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 6.dp, top = 10.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        data.now.format(HHMM), color = Color.White, fontFamily = FontFamily.Monospace, fontSize = 30.sp, lineHeight = 34.sp,
                        maxLines = 1,
                    )
                    TileLabel(data.now.format(DECK_DATE).caps())
                }
                LangToggle(vm.language, vm::changeLanguage)
                IconButton(onClick = { vm.openCalendar() }) { Icon(Icons.Filled.DateRange, tr("Calendar: day, week, month", "Ημερολόγιο: ημέρα, εβδομάδα, μήνας"), tint = Tempo.Muted) }
                IconButton(onClick = { vm.openSettings() }) { Icon(Icons.Filled.Settings, tr("Settings", "Ρυθμίσεις"), tint = Tempo.Muted) }
            }
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                // Tiles with nothing to show are left out rather than shown as empty boxes.
                val empty = Deck.emptyTiles(
                    vm.hideEmptyTiles, timersRunning = Deck.active(vm.timers, System.currentTimeMillis()).size,
                    shopping = data.shopping.size, notes = data.notes.size, openPromises = data.promises.size, birthdaySoon = data.birthday != null,
                )
                val shown = vm.deckLayout.visible.filter { it !in empty }
                val tileRow: @Composable (List<DeckTile>) -> Unit = { row ->
                    if (row.size == 2) {
                        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            row.forEach { t -> DeckTileView(t, vm, data, compact = false, Modifier.weight(1f).fillMaxHeight()) }
                        }
                    } else {
                        DeckTileView(row[0], vm, data, compact = false, Modifier.fillMaxWidth())
                    }
                }
                if (wide) {
                    // Next up and Today on the left, the glance tiles on the right (core/WideLayout).
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        WideLayout.deckColumns(shown).forEach { rows ->
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) { rows.forEach { tileRow(it) } }
                        }
                    }
                } else {
                    Deck.rows(shown).forEach { tileRow(it) }
                }
                vm.headline?.let { h -> HeadlineCard(h) }
                if (vm.deckLayout.visible.isEmpty()) {
                    Text(
                        tr("All tiles are hidden. Settings → Home screen to show them again.", "Όλα τα πλακίδια είναι κρυφά. Ρυθμίσεις → Αρχική οθόνη για να εμφανιστούν ξανά."), color = Tempo.Muted,
                        style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(8.dp),
                    )
                }
            }
            // Room so the last tile scrolls clear of the dock.
            Spacer(Modifier.height(120.dp))
        }
        // Dock: add by hand, type anything, or talk.
        Row(
            // A soft fade behind the dock, so tiles scrolling under it don't show between the buttons.
            Modifier.align(Alignment.BottomCenter).fillMaxWidth()
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.35f to Tempo.Ink.copy(alpha = 0.92f), 1f to Tempo.Ink))
                .navigationBarsPadding().then(maxDock).padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                Modifier.size(64.dp).clip(CircleShape).background(Tempo.Card).border(1.dp, Tempo.Line, CircleShape)
                    .clickable(onClickLabel = tr("Add", "Προσθήκη")) { vm.openAddMenu() }
                    .semantics { contentDescription = tr("Add: appointment, task, promise, birthday, shopping or note", "Προσθήκη: ραντεβού, εργασία, υπόσχεση, γενέθλια, ψώνια ή σημείωση") },
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Add, null, tint = Tempo.Paper, modifier = Modifier.size(28.dp)) }
            Row(
                Modifier.weight(1f).heightIn(min = 72.dp).clip(RoundedCornerShape(36.dp)).background(Tempo.Card)
                    .border(1.dp, Tempo.Line, RoundedCornerShape(36.dp)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.weight(1f).heightIn(min = 72.dp).clickable { vm.openQuickAdd() }.padding(start = 22.dp, end = 8.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    Text(tr("Ask or tell Vektor…", "Ρωτήστε ή πείτε στο Vektor…"), color = Tempo.Muted, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                AssistantOrb(size = 60.dp, state = orbState, level = 0f, onClick = onOrb, modifier = Modifier.padding(end = 6.dp))
            }
        }
    }
}

// =====================================================================
// Cover (folded) screen: three tiles and the mic
// =====================================================================
@Composable
fun DeckCover(vm: MainViewModel, entries: List<Entry>, orbState: OrbState, onOrb: () -> Unit) {
    val data = rememberDeckData(vm, entries)
    ProvideTileClock(vm.animatedTiles) { DeckCoverBody(vm, data, orbState, onOrb) }
}

@Composable
private fun DeckCoverBody(vm: MainViewModel, data: DeckData, orbState: OrbState, onOrb: () -> Unit) {
    val tiles = Deck.coverTiles(vm.deckLayout, empty = if (data.birthday == null) setOf(DeckTile.BIRTHDAY) else emptySet())
    BoxWithConstraints(Modifier.fillMaxSize().background(Tempo.Ink).safeDrawingPadding()) {
        val orb = (maxHeight * 0.2f).coerceIn(48.dp, 64.dp)
        Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    data.now.format(HHMM) + "  ·  " + data.now.format(COVER_DATE), color = Tempo.Paper, fontFamily = FontFamily.Monospace,
                    style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(start = 6.dp),
                )
                IconButton(onClick = vm::openAddMenu, modifier = Modifier.size(44.dp)) { Icon(Icons.Filled.Add, tr("Add", "Προσθήκη"), tint = Tempo.Muted) }
                IconButton(onClick = { vm.screen = Screen.TODAY_LIST }, modifier = Modifier.size(44.dp)) { Icon(Icons.Filled.List, tr("Today's list", "Η λίστα της ημέρας"), tint = Tempo.Muted) }
                IconButton(onClick = { vm.openSettings() }, modifier = Modifier.size(44.dp)) { Icon(Icons.Filled.Settings, tr("Settings", "Ρυθμίσεις"), tint = Tempo.Muted) }
            }
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DeckTileView(tiles[0], vm, data, compact = true, Modifier.weight(1f).fillMaxHeight())
                DeckTileView(tiles[1], vm, data, compact = true, Modifier.weight(1f).fillMaxHeight())
            }
            Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                DeckTileView(tiles[2], vm, data, compact = true, Modifier.weight(1f).fillMaxHeight())
                Box(
                    Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(22.dp)).background(Tempo.Card)
                        .border(1.dp, Tempo.Line, RoundedCornerShape(22.dp)).clickable(onClick = onOrb)
                        .semantics { contentDescription = tr("Talk to Vektor", "Μιλήστε στο Vektor") },
                    contentAlignment = Alignment.Center,
                ) {
                    AssistantOrb(size = orb, state = orbState, level = 0f, onClick = onOrb)
                }
            }
            Spacer(Modifier.height(2.dp))
        }
    }
}

// =====================================================================
// Tiles
// =====================================================================
@Composable
private fun DeckTileView(t: DeckTile, vm: MainViewModel, d: DeckData, compact: Boolean, modifier: Modifier) {
    val today = d.now.toLocalDate()
    when (t) {
        DeckTile.NEXT -> {
            val next = d.next
            // Countdown line along the bottom in the last hour before it starts.
            val left = next?.let { TileMotion.nextLeft(Duration.between(d.now, it.second).toMinutes()) }
            Tile(
                modifier, hot = true, onClick = next?.let { { vm.edit(it.first, it.second.toLocalDate()) } },
                // Further off: a soft light sweeps across now and then.
                scene = left?.let { l -> fun DrawScope.(t: Float) { nextLine(l, t) } } ?: fun DrawScope.(t: Float) { nextSheen(t) },
            ) {
                if (next == null) {
                    TileLabel(tr("NEXT UP", "ΕΠΟΜΕΝΟ"), Tempo.Orange)
                    TileBig(tr("All clear", "Όλα έτοιμα"))
                    if (!compact) TileSmall(tr("Tap the mic and tell me what's coming up", "Πατήστε το μικρόφωνο και πείτε μου τι έρχεται"))
                    return@Tile
                }
                val (e, at) = next
                val toGo = Duration.between(d.now, at).toMinutes()
                if (TileMotion.nextPulse(toGo)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BreathingDot(modifier = Modifier.padding(end = 6.dp))
                        TileLabel(tr("NEXT · ", "ΕΠΟΜΕΝΟ · ") + relative(d.now, at).caps(), Tempo.Orange)
                    }
                } else {
                    TileLabel(tr("NEXT · ", "ΕΠΟΜΕΝΟ · ") + relative(d.now, at).caps(), Tempo.Orange)
                }
                Text(
                    e.title, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
                )
                val day = if (at.toLocalDate() == today) "" else dayLabel(at.toLocalDate(), today) + " · "
                TileSmall(day + at.format(HHMM) + (e.location?.let { " · $it" } ?: ""))
                if (!compact) {
                    val soon = Duration.between(d.now, at).toMinutes() <= 180
                    // Call only when the name in the title matches someone in the phone's contacts.
                    val named = Deck.personOf(e.title)
                    val person by produceState<String?>(null, named) { value = named?.takeIf { vm.hasContact(it) } }
                    if (soon || e.location != null || person != null) {
                        FlowRow(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (soon) TileButton(tr("Running late", "Αργώ"), primary = true) { vm.runningLate(e) }
                            if (e.location != null) TileButton(tr("Directions", "Οδηγίες")) { vm.directions(e) }
                            if (person != null) TileButton(tr("Call", "Κλήση")) { vm.callAbout(e) }
                        }
                    }
                }
            }
        }
        DeckTile.WEATHER -> {
            val f = vm.forecast?.on(today)
            val nowWeather = vm.forecast?.now(d.now)
            val sky = if (f != null && vm.weatherInBriefing) TileMotion.weatherScene(f, d.now.hour, nowWeather) else null
            Tile(modifier, onClick = vm::weatherToday, scene = sky?.let { k -> fun DrawScope.(t: Float) { weatherScene(k, t, compact) } }) {
                // The refresh button sits right after the label, clear of the sky drawn in the top-right corner.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TileLabel(tr("WEATHER", "ΚΑΙΡΟΣ"))
                    if (vm.weatherInBriefing) { Spacer(Modifier.width(6.dp)); WeatherRefreshButton(vm.forecastLoading, vm::refreshWeatherNow) }
                }
                when {
                    !vm.weatherInBriefing -> { TileBig(tr("Off", "Ανενεργό")); TileSmall(tr("Tap to turn on", "Πατήστε για ενεργοποίηση")) }
                    f == null -> TileSmall(tr("Tap to hear today's weather", "Πατήστε για τον σημερινό καιρό"), maxLines = 3)
                    else -> {
                        val (big, small) = Deck.weatherTile(f, d.now.hour, UiLang.greek, nowWeather)
                        TileBig(big); TileSmall(small)
                        // Only when downloading again has failed for a while (offline): say how old it is.
                        vm.forecast?.let { WeatherFreshness.ageLabel(it.fetchedAt, d.now, UiLang.greek) }?.let { TileSmall(it) }
                    }
                }
            }
        }
        DeckTile.TIMER -> TimerTile(vm, compact, modifier)
        DeckTile.TODAY -> {
            Tile(modifier, onClick = { vm.openCalendar(today) }) {
                TileLabel(tr("TODAY", "ΣΗΜΕΡΑ"))
                TileBig(Deck.leftText(d.left, d.total, UiLang.greek))
                if (d.todayLine.isNotEmpty()) TileSmall(d.todayLine)
                if (d.timed.isNotEmpty()) MiniStrip(DayLine.line(d.timed, today, d.now), Modifier.padding(top = 6.dp), glow = true)
            }
        }
        DeckTile.SHOPPING -> {
            Tile(modifier, onClick = { vm.openLists(Lists.SHOPPING) }, scene = fun DrawScope.(t: Float) { basket(t) }) {
                TileLabel(tr("SHOPPING", "ΑΓΟΡΕΣ") + if (d.shopping.isNotEmpty()) " · ${d.shopping.size}" else "")
                if (d.shopping.isEmpty()) {
                    TileSmall(if (compact) tr("Empty", "Άδεια") else tr("Empty. Say “add milk to the shopping list”.", "Άδεια. Πείτε «πρόσθεσε γάλα στη λίστα αγορών»."), maxLines = 3)
                } else {
                    val show = if (compact) 2 else 3
                    d.shopping.take(show).forEach { item -> TickRow(item.text) { vm.removeListItem(item) } }
                    if (d.shopping.size > show) TileSmall("+${d.shopping.size - show} " + tr("more", "ακόμα"))
                }
            }
        }
        DeckTile.PROMISES -> {
            val anyOpen = d.promises.isNotEmpty()
            Tile(modifier, onClick = { vm.screen = Screen.PROMISES }, scene = fun DrawScope.(t: Float) { promiseRing(t, anyOpen) }) {
                TileLabel(tr("PROMISES", "ΥΠΟΣΧΕΣΕΙΣ") + if (d.promises.isNotEmpty()) " · ${d.promises.size}" else "")
                if (d.promises.isEmpty()) TileSmall(tr("None open", "Καμία ανοιχτή"))
                d.promises.take(if (compact) 1 else 2).forEach { p ->
                    Row(verticalAlignment = Alignment.Top) {
                        // Due today (or overdue): a slowly breathing dot.
                        if (!p.date.isAfter(today)) BreathingDot(modifier = Modifier.padding(top = 8.dp, end = 6.dp))
                        Text(p.title, color = Color.White, style = MaterialTheme.typography.bodyLarge, maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis)
                    }
                    TileSmall(Commitments.due(p.date, today, UiLang.greek))
                }
            }
        }
        DeckTile.BIRTHDAY -> {
            val b = d.birthday
            val party = b?.let { TileMotion.birthday(Duration.between(today.atStartOfDay(), it.second.atStartOfDay()).toDays()) }
            Tile(
                modifier, onClick = b?.let { { vm.edit(it.first, it.second) } },
                scene = when (party) {
                    TileMotion.BirthdayMotion.GIFT -> fun DrawScope.(t: Float) { gift(t) }
                    TileMotion.BirthdayMotion.CAKE -> fun DrawScope.(t: Float) { cake(t) }
                    TileMotion.BirthdayMotion.PARTY -> fun DrawScope.(t: Float) { confetti(t); cake(t) }
                    null -> null
                },
            ) {
                TileLabel(tr("BIRTHDAY", "ΓΕΝΕΘΛΙΑ"))
                if (b == null) {
                    TileSmall(tr("None in the next 30 days", "Κανένα τις επόμενες 30 μέρες"), maxLines = 2)
                } else {
                    Text(
                        b.first.title, color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        // Keep the name clear of the cake in the corner (the gift sits in the label row).
                        modifier = Modifier.padding(end = if (party == TileMotion.BirthdayMotion.GIFT || party == null) 0.dp else 44.dp),
                    )
                    TileSmall(PersonalDates.earlyText(b.second, today, UiLang.greek))
                }
            }
        }
        DeckTile.NOTES -> {
            Tile(modifier, onClick = { vm.openLists(Lists.NOTES) }) {
                TileLabel(tr("NOTES", "ΣΗΜΕΙΩΣΕΙΣ") + if (d.notes.isNotEmpty()) " · ${d.notes.size}" else "")
                if (d.notes.isEmpty()) {
                    TileSmall(tr("No notes yet. Say “note: …”", "Καμία σημείωση ακόμα. Πείτε «σημείωση: …»"), maxLines = 3)
                } else {
                    // The newest note types itself in once; the one before it sits under it, dimmer.
                    TypedText(d.notes[0].text, Tempo.Paper, MaterialTheme.typography.bodyMedium, maxLines = if (compact || d.notes.size == 1) 3 else 2)
                    if (!compact && d.notes.size > 1) TileSmall(d.notes[1].text, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun TimerTile(vm: MainViewModel, compact: Boolean, modifier: Modifier) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    // Ticks every second while a timer runs, then stops.
    LaunchedEffect(vm.timers) {
        nowMs = System.currentTimeMillis()
        while (Deck.active(vm.timers, nowMs).isNotEmpty()) {
            delay(1000L - nowMs % 1000L)
            nowMs = System.currentTimeMillis()
        }
    }
    val active = Deck.active(vm.timers, nowMs)
    val first = active.firstOrNull()
    val ring = first?.let { TileMotion.timerLeft(it, nowMs) }
    Tile(
        modifier, onClick = if (first != null) vm::showTimers else null,
        // Running: a ring that drains. Waiting: a small stopwatch ticking round.
        scene = ring?.let { r -> fun DrawScope.(t: Float) { timerRing(r, nowMs, compact) } } ?: fun DrawScope.(t: Float) { stopwatch(t) },
    ) {
        TileLabel(tr("TIMER", "ΧΡΟΝΟΜΕΤΡΟ"), if (first != null) Tempo.Orange else Tempo.Muted)
        if (first != null) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Text(
                    Deck.countdown(first.endsAt, nowMs), color = Tempo.Orange, fontFamily = FontFamily.Monospace,
                    fontSize = 24.sp, lineHeight = 28.sp, maxLines = 1, modifier = Modifier.weight(1f),
                )
                // Stopped in the Clock app? Vektor can't see that, so the countdown can be cleared here.
                IconButton(onClick = { vm.clearTimer(first) }, modifier = Modifier.size(40.dp)) {
                    Icon(Icons.Filled.Close, contentDescription = tr("Clear timer", "Διαγραφή χρονομέτρου"), tint = Tempo.Muted)
                }
            }
            val name = first.label ?: (if (first.seconds >= 60) tr("${first.seconds / 60} min timer", "Χρονόμετρο ${first.seconds / 60} λεπτών") else tr("Timer", "Χρονόμετρο"))
            TileSmall(name + if (active.size > 1) " · +${active.size - 1}" else "")
        } else {
            TileSmall(if (compact) tr("Start:", "Έναρξη:") else tr("Start one:", "Ξεκινήστε ένα:"))
            // Three equal buttons on one row, so none drops out of sight on a narrow tile.
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth().padding(top = 4.dp)) {
                listOf(5, 10, 15).forEach { m ->
                    TileButton("$m", small = true, description = tr("$m minute timer", "Χρονόμετρο $m λεπτών"), modifier = Modifier.weight(1f)) { vm.startTimer(m) }
                }
            }
        }
    }
}

/**
 * Small refresh button in the weather tile's label row: downloads the weather now. It turns while
 * downloading. The touch area is 40 dp (the icon itself stays small so the label keeps its room).
 */
@Composable
private fun WeatherRefreshButton(loading: Boolean, onClick: () -> Unit) {
    val turn = if (loading) {
        val spin = rememberInfiniteTransition(label = "weatherRefresh")
        spin.animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "turn").value
    } else 0f
    // Takes only a label's height in the row; the 40 dp touch area overflows it (the row keeps its height).
    Box(Modifier.size(width = 18.dp, height = 14.dp), contentAlignment = Alignment.Center) {
        IconButton(onClick = onClick, enabled = !loading, modifier = Modifier.requiredSize(40.dp)) {
            Icon(
                Icons.Filled.Refresh, contentDescription = tr("Update weather now", "Ενημέρωση καιρού τώρα"),
                tint = if (loading) Tempo.Orange else Tempo.Muted, modifier = Modifier.size(16.dp).rotate(turn),
            )
        }
    }
}

// ---------- building blocks ----------
@Composable
private fun Tile(
    modifier: Modifier, hot: Boolean = false, onClick: (() -> Unit)?,
    /** Drawn behind the text; gets the tile clock in seconds (0 when still). */
    scene: (DrawScope.(Float) -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val shape = RoundedCornerShape(22.dp)
    val clock = LocalTileClock.current
    val body: @Composable () -> Unit = {
        Column(
            Modifier.then(if (scene != null) Modifier.drawBehind { scene(clock?.value ?: 0f) } else Modifier)
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp), content = content,
        )
    }
    val bg = if (hot) HotBg else Tempo.Card
    val line = BorderStroke(1.dp, if (hot) HotLine else Tempo.Line)
    if (onClick != null) Surface(onClick = onClick, shape = shape, color = bg, border = line, modifier = modifier) { body() }
    else Surface(shape = shape, color = bg, border = line, modifier = modifier) { body() }
}

@Composable
private fun TileLabel(text: String, color: Color = Tempo.Muted) =
    Text(text, color = color, fontFamily = FontFamily.Monospace, fontSize = 11.sp, letterSpacing = 0.8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
private fun TileBig(text: String, color: Color = Color.White) =
    Text(text, color = color, fontSize = 22.sp, lineHeight = 26.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)

@Composable
private fun TileSmall(text: String, maxLines: Int = 1) =
    Text(text, color = Tempo.Muted, style = MaterialTheme.typography.bodyMedium, maxLines = maxLines, overflow = TextOverflow.Ellipsis)

@Composable
private fun TileButton(
    text: String, primary: Boolean = false, small: Boolean = false, description: String? = null,
    modifier: Modifier = Modifier, onClick: () -> Unit,
) {
    Surface(
        onClick = onClick, shape = RoundedCornerShape(50),
        color = if (primary) Tempo.Orange else Color.Transparent,
        border = if (primary) null else BorderStroke(1.dp, HotLine),
        modifier = modifier.heightIn(min = if (small) 40.dp else 44.dp)
            .then(if (description != null) Modifier.semantics { contentDescription = description } else Modifier),
    ) {
        Box(
            Modifier.padding(horizontal = if (small) 4.dp else 14.dp).heightIn(min = if (small) 40.dp else 44.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text, color = if (primary) Tempo.OnAccent else Tempo.Paper, maxLines = 1,
                style = MaterialTheme.typography.labelLarge, fontWeight = if (primary) FontWeight.Bold else FontWeight.Medium,
            )
        }
    }
}

/** A list item with a box: tap the box to tick it off (with Undo). */
@Composable
private fun TickRow(text: String, onTick: () -> Unit) {
    // With motion on: the tick draws in and the item is crossed out, then it goes. Without: it goes at once.
    val animate = LocalTileClock.current != null
    var ticked by remember(text) { mutableStateOf(false) }
    LaunchedEffect(ticked) { if (ticked) { delay(650); onTick() } }
    val p by animateFloatAsState(if (ticked) 1f else 0f, tween(300), label = "tick")
    Row(
        Modifier.fillMaxWidth().heightIn(min = 32.dp)
            .clickable(enabled = !ticked) { if (animate) ticked = true else onTick() }
            .semantics { contentDescription = tr("Tick off ", "Ολοκλήρωση: ") + text },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(18.dp).clip(RoundedCornerShape(5.dp)).background(Tempo.Orange.copy(alpha = p))
                .border(1.5.dp, if (p > 0f) Tempo.Orange else CheckLine, RoundedCornerShape(5.dp))
                .drawBehind {
                    if (p <= 0f) return@drawBehind
                    val a = Offset(size.width * 0.25f, size.height * 0.52f)
                    val b = Offset(size.width * 0.43f, size.height * 0.70f)
                    val c = Offset(size.width * 0.76f, size.height * 0.32f)
                    val sw = 2.dp.toPx()
                    val first = (p * 2).coerceAtMost(1f)
                    drawLine(Tempo.OnAccent, a, a + (b - a) * first, sw, StrokeCap.Round)
                    if (p > 0.5f) drawLine(Tempo.OnAccent, b, b + (c - b) * ((p - 0.5f) * 2), sw, StrokeCap.Round)
                },
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text, color = lerp(Tempo.Paper, Tempo.Muted, p), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis,
            modifier = Modifier.drawWithContent {
                drawContent()
                if (p > 0f) drawLine(Tempo.Muted, Offset(0f, size.height * 0.55f), Offset(size.width * p, size.height * 0.55f), 1.5.dp.toPx())
            },
        )
    }
}

// =====================================================================
// Settings → Home screen
// =====================================================================
@Composable
fun DeckSettings(vm: MainViewModel) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(tr("HOME SCREEN", "ΑΡΧΙΚΗ ΟΘΟΝΗ"), style = MaterialTheme.typography.labelSmall, color = Tempo.Orange, modifier = Modifier.padding(start = 4.dp))
        PremiumCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { vm.changeDeckHome(!vm.deckHome) }.padding(vertical = 6.dp),
                ) {
                    Column(Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(tr("Live tiles (Deck)", "Ζωντανά πλακίδια (Deck)"), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            tr("Open on a grid of tiles: next up, weather, timer, today, lists, promises, birthdays, notes. Off = open on Day / Week / Month.", "Άνοιγμα σε πλέγμα πλακιδίων: επόμενο, καιρός, χρονόμετρο, σήμερα, λίστες, υποσχέσεις, γενέθλια, σημειώσεις. Ανενεργό = άνοιγμα σε Ημέρα / Εβδομάδα / Μήνα."),
                            style = MaterialTheme.typography.bodyMedium, color = Tempo.Muted,
                        )
                    }
                    Switch(
                        checked = vm.deckHome, onCheckedChange = vm::changeDeckHome,
                        colors = SwitchDefaults.colors(checkedTrackColor = Tempo.Orange, checkedThumbColor = Tempo.OnAccent),
                    )
                }
                if (vm.deckHome) {
                    HorizontalDivider(color = Tempo.Line, modifier = Modifier.padding(vertical = 4.dp))
                    DeckSwitch(
                        tr("Hide empty tiles", "Απόκρυψη άδειων πλακιδίων"),
                        tr("No timer running, nothing to buy, no notes or promises: those tiles step aside until there is something to show.", "Χωρίς χρονόμετρο, ψώνια, σημειώσεις ή υποσχέσεις: αυτά τα πλακίδια κρύβονται μέχρι να έχουν κάτι να δείξουν."),
                        vm.hideEmptyTiles, vm::changeHideEmptyTiles,
                    )
                    HorizontalDivider(color = Tempo.Line, modifier = Modifier.padding(vertical = 4.dp))
                    DeckSwitch(
                        tr("Animated tiles", "Κινούμενα πλακίδια"),
                        tr("A quiet motion on each tile, only while Vektor is on screen.", "Μια ήρεμη κίνηση σε κάθε πλακίδιο, μόνο όσο το Vektor είναι στην οθόνη."),
                        vm.animatedTiles, vm::changeAnimatedTiles,
                    )
                    HorizontalDivider(color = Tempo.Line, modifier = Modifier.padding(vertical = 4.dp))
                    Text(tr("Tiles: tick to show, arrows to reorder. The first three that fit go on the cover screen.", "Πλακίδια: τσεκάρετε για εμφάνιση, βέλη για σειρά. Τα τρία πρώτα που χωράνε μπαίνουν στην εξωτερική οθόνη."), style = MaterialTheme.typography.bodySmall, color = Tempo.Muted)
                    val layout = vm.deckLayout
                    layout.order.forEachIndexed { i, t ->
                        val on = t !in layout.hidden
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                            Row(
                                Modifier.weight(1f).heightIn(min = 48.dp).clickable { vm.changeDeckLayout(layout.toggle(t)) }
                                    .semantics { contentDescription = t.title(UiLang.greek) + if (on) tr(", shown", ", εμφανίζεται") else tr(", hidden", ", κρυφό") },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                CheckBox(on)
                                Spacer(Modifier.width(12.dp))
                                Text(t.title(UiLang.greek), style = MaterialTheme.typography.bodyLarge, color = if (on) Tempo.Paper else Tempo.Muted)
                            }
                            IconButton(onClick = { vm.changeDeckLayout(layout.move(t, -1)) }, enabled = i > 0) {
                                Icon(Icons.Filled.KeyboardArrowUp, tr("Move ${t.title} up", "${t.titleEl}: πάνω"), tint = if (i > 0) Tempo.Muted else Tempo.Line)
                            }
                            IconButton(onClick = { vm.changeDeckLayout(layout.move(t, 1)) }, enabled = i < layout.order.lastIndex) {
                                Icon(Icons.Filled.KeyboardArrowDown, tr("Move ${t.title} down", "${t.titleEl}: κάτω"), tint = if (i < layout.order.lastIndex) Tempo.Muted else Tempo.Line)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeckSwitch(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 6.dp),
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(sub, style = MaterialTheme.typography.bodyMedium, color = Tempo.Muted)
        }
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = Tempo.Orange, checkedThumbColor = Tempo.OnAccent),
        )
    }
}

@Composable
private fun CheckBox(on: Boolean, size: Dp = 22.dp) {
    Box(
        Modifier.size(size).clip(RoundedCornerShape(7.dp))
            .background(if (on) Tempo.Orange else Color.Transparent)
            .border(1.5.dp, if (on) Tempo.Orange else CheckLine, RoundedCornerShape(7.dp)),
        contentAlignment = Alignment.Center,
    ) {
        if (on) Text("✓", color = Tempo.OnAccent, fontSize = 14.sp, fontWeight = FontWeight.Bold)
    }
}
