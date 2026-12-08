@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.tempo.planner.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tempo.planner.R
import com.tempo.planner.core.Entry
import com.tempo.planner.core.Recurrence
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

// =====================================================================
// Formatting
// =====================================================================
val HHMM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val DAY get() = DateTimeFormatter.ofPattern("EEE d MMM", uiLocale())

fun dayLabel(d: LocalDate, today: LocalDate): String = when (d) {
    today -> tr("Today", "Σήμερα")
    today.plusDays(1) -> tr("Tomorrow", "Αύριο")
    today.minusDays(1) -> tr("Yesterday", "Χθες")
    else -> d.format(DAY)
}

fun relative(now: LocalDateTime, at: LocalDateTime): String {
    val m = Duration.between(now, at).toMinutes()
    return when {
        m < -1 -> tr("now", "τώρα")
        m <= 1 -> tr("now", "τώρα")
        m < 60 -> tr("in $m min", "σε $m λεπτά")
        m < 12 * 60 -> tr("in ${m / 60} h", "σε ${m / 60} ώ") + if (m % 60 != 0L) tr(" ${m % 60} min", " ${m % 60} λεπτά") else ""
        at.toLocalDate() == now.toLocalDate().plusDays(1) -> tr("tomorrow", "αύριο")
        else -> at.toLocalDate().format(DAY)
    }
}

fun offsetLabel(min: Int): String = when {
    min == 0 -> tr("At start", "Στην έναρξη")
    min % 10080 == 0 -> tr("${min / 10080} wk", "${min / 10080} εβδ")
    min % 1440 == 0 -> tr("${min / 1440} day", "${min / 1440} ημ")
    min % 60 == 0 -> tr("${min / 60} h", "${min / 60} ώ")
    else -> tr("$min min", "$min λεπ")
}

fun reminderSummary(e: Entry): String? = when {
    e.time != null && e.reminders.isNotEmpty() -> e.reminders.sortedDescending().joinToString(" · ") { offsetLabel(it) }
    e.time == null && e.taskReminderTime != null -> e.taskReminderTime.format(HHMM)
    else -> null
}

fun ordinal(n: Int) = if (UiLang.greek) (if (n == -1) "τελευταία" else "${n}η")
else when (n) { 1 -> "1st"; 2 -> "2nd"; 3 -> "3rd"; -1 -> "last"; else -> "${n}th" }

fun recurrenceLabel(e: Entry): String? = when (e.recurrence) {
    Recurrence.NONE -> null
    Recurrence.DAILY -> tr("Daily", "Καθημερινά")
    Recurrence.WEEKLY -> tr("Weekly · ", "Εβδομαδιαία · ") + e.effectiveWeekDays.sorted().joinToString(" ") { it.getDisplayName(TextStyle.SHORT, uiLocale()) }
    Recurrence.MONTHLY -> tr("Monthly · ", "Μηνιαία · ") + (e.monthlyWeek?.let { ordinal(it) + " " + e.date.dayOfWeek.getDisplayName(TextStyle.SHORT, uiLocale()) }
        ?: tr("day ${e.date.dayOfMonth}", "στις ${e.date.dayOfMonth}"))
    Recurrence.YEARLY -> tr("Yearly · ", "Ετήσια · ") + e.date.format(java.time.format.DateTimeFormatter.ofPattern("d MMM", uiLocale())) +
        (if (e.advanceDays > 0) tr(" · ${e.advanceDays} d before", " · ${e.advanceDays} ημ. πριν") else "")
}

// =====================================================================
// Assistant orb (replaces the plain mic)
// =====================================================================
enum class OrbState { IDLE, LISTENING, THINKING, SPEAKING }

@Composable
fun AssistantOrb(size: Dp, state: OrbState, level: Float, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val inf = rememberInfiniteTransition(label = "orb")
    val rot by inf.animateFloat(
        0f, 360f,
        infiniteRepeatable(tween(if (state == OrbState.THINKING) 1100 else 7000, easing = LinearEasing)), label = "rot",
    )
    val breathe by inf.animateFloat(
        0.94f, 1.05f,
        infiniteRepeatable(tween(if (state == OrbState.SPEAKING) 380 else 2400, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "breathe",
    )
    val lvl by animateFloatAsState(if (state == OrbState.LISTENING) level else 0f, label = "lvl")
    val scale = if (state == OrbState.LISTENING) 1f + 0.08f * lvl else 1f
    Box(
        modifier.size(size * 1.6f)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .semantics { contentDescription = if (state == OrbState.LISTENING) tr("Stop listening", "Διακοπή ακρόασης") else tr("Talk to Vektor", "Μιλήστε στο Vektor") },
        contentAlignment = Alignment.Center,
    ) {
        // A solid orange button. A thin ring shows it's alive: it grows with your voice while
        // listening, spins as a short arc while thinking and pulses while speaking. No glow.
        Canvas(Modifier.fillMaxSize()) {
            val r = size.toPx() / 2f
            val c = center
            val ringR = r * (if (state == OrbState.LISTENING) 1.12f + 0.25f * lvl else 1.14f)
            val ringW = r * 0.05f
            when (state) {
                OrbState.IDLE -> drawCircle(Tempo.Line, radius = ringR, center = c, style = Stroke(width = ringW))
                OrbState.THINKING -> {
                    drawCircle(Tempo.Line, radius = ringR, center = c, style = Stroke(width = ringW))
                    drawArc(
                        Tempo.Orange, startAngle = rot - 90f, sweepAngle = 70f, useCenter = false,
                        topLeft = Offset(c.x - ringR, c.y - ringR), size = Size(ringR * 2, ringR * 2), style = Stroke(width = ringW * 1.4f),
                    )
                }
                else -> drawCircle(Tempo.Orange.copy(alpha = if (state == OrbState.SPEAKING) 0.35f + 0.4f * (breathe - 0.94f) / 0.11f else 0.6f), radius = ringR, center = c, style = Stroke(width = ringW))
            }
            drawCircle(Tempo.Orange, radius = r * scale, center = c)
        }
        Icon(painterResource(R.drawable.ic_mic), null, tint = Tempo.OnAccent, modifier = Modifier.size(size * 0.36f))
    }
}

// =====================================================================
// Small pieces
// =====================================================================
@Composable
fun LangToggle(lang: String, onChange: (String) -> Unit, compact: Boolean = false) {
    val h = if (compact) 40.dp else 36.dp
    Surface(shape = RoundedCornerShape(50), color = Tempo.Card, border = BorderStroke(1.dp, Tempo.Line)) {
        Row(Modifier.padding(3.dp)) {
            listOf("en" to "EN", "el" to "ΕΛ").forEach { (code, label) ->
                val sel = lang == code
                Box(
                    Modifier.height(h - 6.dp).width(if (compact) 48.dp else 44.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (sel) Tempo.brand else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)))
                        .clickable { onChange(code) }
                        .semantics { contentDescription = if (code == "el") tr("Speak Greek", "Ομιλία στα ελληνικά") else tr("Speak English", "Ομιλία στα αγγλικά") },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(label, style = MaterialTheme.typography.labelLarge, color = if (sel) Tempo.OnAccent else Tempo.Muted)
                }
            }
        }
    }
}

@Composable
fun PremiumCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    if (onClick != null) {
        Surface(onClick = onClick, shape = shape, color = Tempo.Card, border = BorderStroke(1.dp, Tempo.Line), modifier = modifier) { content() }
    } else {
        Surface(shape = shape, color = Tempo.Card, border = BorderStroke(1.dp, Tempo.Line), modifier = modifier) { content() }
    }
}

@Composable
fun SectionHeader(title: String, count: Int? = null, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 22.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title.caps(), style = MaterialTheme.typography.labelSmall, color = Tempo.Muted)
        if (count != null && count > 0) {
            Spacer(Modifier.width(8.dp))
            Box(Modifier.clip(RoundedCornerShape(50)).background(Tempo.CardHigh).padding(horizontal = 8.dp, vertical = 1.dp)) {
                Text("$count", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

@Composable
fun EmptyHint(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = Tempo.Muted, modifier = modifier.padding(horizontal = 20.dp, vertical = 6.dp))
}

// =====================================================================
// Next up
// =====================================================================
@Composable
fun NextUpCard(next: Pair<Entry, LocalDateTime>?, now: LocalDateTime, compact: Boolean, onClick: (Entry, LocalDate) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(if (compact) 22.dp else 26.dp)
    Box(
        modifier.fillMaxWidth()
            .clip(shape)
            .background(Tempo.brandSoft)
            .border(1.dp, Tempo.edge, shape)
            .clickable(enabled = next != null) { next?.let { onClick(it.first, it.second.toLocalDate()) } }
            .padding(if (compact) 14.dp else 16.dp),
    ) {
        if (next == null) {
            Column {
                Text("NEXT UP", style = MaterialTheme.typography.labelSmall, color = Tempo.Cyan)
                Spacer(Modifier.height(6.dp))
                Text(tr("You're all clear", "Δεν έχετε τίποτα"), style = MaterialTheme.typography.titleLarge, color = Color.White)
                Text(tr("Tap the orb and tell me what's coming up", "Πατήστε τη σφαίρα και πείτε μου τι έρχεται"), style = MaterialTheme.typography.bodyMedium, color = Tempo.Muted)
            }
        } else {
            val (e, at) = next
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("NEXT UP", style = MaterialTheme.typography.labelSmall, color = Tempo.Cyan)
                    Spacer(Modifier.weight(1f))
                    Box(Modifier.clip(RoundedCornerShape(50)).background(Tempo.brand).padding(horizontal = 10.dp, vertical = 4.dp)) {
                        Text(relative(now, at), color = Tempo.OnAccent, style = MaterialTheme.typography.labelLarge)
                    }
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    e.title, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                )
                Spacer(Modifier.height(4.dp))
                val day = if (at.toLocalDate() == now.toLocalDate()) "" else dayLabel(at.toLocalDate(), now.toLocalDate()) + " · "
                Text(day + at.format(HHMM), color = Tempo.Paper, style = MaterialTheme.typography.titleMedium)
                e.location?.let {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                        Icon(Icons.Filled.LocationOn, null, tint = Tempo.Muted, modifier = Modifier.size(15.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(it, color = Tempo.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

// =====================================================================
// Day strip
// =====================================================================
@Composable
fun DayStrip(selected: LocalDate, today: LocalDate, hasEntries: (LocalDate) -> Boolean, onSelect: (LocalDate) -> Unit) {
    val days = (0L until 28L).map { today.plusDays(it) }
    val haptic = LocalHapticFeedback.current
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(days) { d ->
            val sel = d == selected
            Column(
                Modifier.widthIn(min = 50.dp).clip(RoundedCornerShape(18.dp))
                    .background(if (sel) Tempo.brand else Brush.linearGradient(listOf(Tempo.Card, Tempo.Card)))
                    .border(1.dp, if (d == today && !sel) Tempo.Violet.copy(alpha = 0.6f) else Color.Transparent, RoundedCornerShape(18.dp))
                    .clickable { haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove); onSelect(d) }
                    .padding(vertical = 10.dp, horizontal = 6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    d.dayOfWeek.getDisplayName(TextStyle.SHORT, uiLocale()).caps(),
                    style = MaterialTheme.typography.labelSmall, color = if (sel) Tempo.OnAccent else Tempo.Muted,
                    maxLines = 1, softWrap = false,
                )
                Text("${d.dayOfMonth}", style = MaterialTheme.typography.titleLarge, color = if (sel) Tempo.OnAccent else Color.White)
                Box(
                    Modifier.size(5.dp).clip(CircleShape).background(
                        when {
                            !hasEntries(d) -> Color.Transparent
                            sel -> Tempo.OnAccent
                            else -> Tempo.Cyan
                        },
                    ),
                )
            }
        }
    }
}

// =====================================================================
// Rows
// =====================================================================
@Composable
fun TimelineRow(e: Entry, date: LocalDate, now: LocalDateTime, compact: Boolean, isLast: Boolean, onClick: () -> Unit) {
    val start = LocalDateTime.of(date, e.time)
    val past = start.isBefore(now.minusMinutes(45))
    val live = !start.isAfter(now) && start.isAfter(now.minusMinutes(60)) && date == now.toLocalDate()
    val done = e.isDoneOn(date)
    val accent = categoryColor(e.category)
    Row(
        Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(horizontal = if (compact) 8.dp else 16.dp)
            .alpha(if (past || done) 0.5f else 1f),
    ) {
        Column(Modifier.widthIn(min = if (compact) 46.dp else 52.dp).padding(top = if (compact) 16.dp else 13.dp)) {
            Text(e.time!!.format(HHMM), maxLines = 1, softWrap = false, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = if (live) Tempo.Cyan else Color.White)
        }
        Box(Modifier.width(22.dp).fillMaxHeight()) {
            Box(Modifier.width(2.dp).fillMaxHeight(if (isLast) 0.3f else 1f).align(Alignment.TopCenter).background(Tempo.Line))
            Box(
                Modifier.padding(top = if (compact) 18.dp else 15.dp).size(if (live) 14.dp else 10.dp).align(Alignment.TopCenter)
                    .then(if (live) Modifier.drawBehind { drawCircle(Tempo.Cyan.copy(alpha = 0.35f), radius = size.minDimension) } else Modifier)
                    .clip(CircleShape).background(if (live) Tempo.Cyan else accent),
            )
        }
        PremiumCard(onClick = onClick, modifier = Modifier.weight(1f).padding(vertical = 4.dp)) {
            Column(Modifier.padding(horizontal = 14.dp, vertical = if (compact) 11.dp else 10.dp)) {
                if (live) Text("NOW", style = MaterialTheme.typography.labelSmall, color = Tempo.Cyan)
                Text(
                    e.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    textDecoration = if (done) TextDecoration.LineThrough else null, color = Color.White,
                )
                e.location?.let {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 3.dp)) {
                        Icon(Icons.Filled.LocationOn, null, Modifier.size(14.dp), tint = Tempo.Muted)
                        Spacer(Modifier.width(4.dp))
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = Tempo.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                if (!compact) e.notes?.let {
                    Text(it, style = MaterialTheme.typography.bodyMedium, color = Tempo.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                }
                MetaLine(e)
            }
        }
    }
}

@Composable
private fun MetaLine(e: Entry) {
    val rec = recurrenceLabel(e)
    val rem = reminderSummary(e)
    if (rec == null && rem == null) return
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
        if (rem != null) {
            Icon(Icons.Filled.Notifications, null, Modifier.size(13.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(3.dp))
            Text(rem, style = MaterialTheme.typography.labelMedium, color = Tempo.Muted)
            Spacer(Modifier.width(10.dp))
        }
        if (rec != null) {
            Icon(Icons.Filled.Refresh, null, Modifier.size(13.dp), tint = Tempo.Cyan)
            Spacer(Modifier.width(3.dp))
            Text(rec, style = MaterialTheme.typography.labelMedium, color = Tempo.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun RoundCheck(checked: Boolean, onToggle: (Boolean) -> Unit) {
    val haptic = LocalHapticFeedback.current
    Box(
        Modifier.size(48.dp).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress); onToggle(!checked)
        }.semantics { contentDescription = if (checked) tr("Mark not done", "Σήμανση ως μη ολοκληρωμένο") else tr("Mark done", "Σήμανση ως ολοκληρωμένο") },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier.size(26.dp).clip(CircleShape)
                .background(if (checked) Tempo.brand else Brush.linearGradient(listOf(Color.Transparent, Color.Transparent)))
                .border(2.dp, if (checked) Color.Transparent else Tempo.Muted.copy(alpha = 0.6f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedVisibility(visible = checked, enter = scaleIn(), exit = scaleOut()) {
                Icon(Icons.Filled.Check, null, tint = Tempo.OnAccent, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
fun TaskRow(
    e: Entry,
    date: LocalDate,
    compact: Boolean,
    onToggle: (Boolean) -> Unit,
    onClick: () -> Unit,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    val done = e.isDoneOn(date)
    PremiumCard(onClick = onClick, modifier = Modifier.fillMaxWidth().padding(horizontal = if (compact) 8.dp else 16.dp, vertical = 4.dp).alpha(if (done) 0.6f else 1f)) {
        Column(Modifier.padding(start = 2.dp, end = 14.dp, top = 2.dp, bottom = 2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                RoundCheck(done, onToggle)
                Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                    Text(
                        e.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        textDecoration = if (done) TextDecoration.LineThrough else null,
                        color = if (done) Tempo.Muted else Color.White,
                    )
                    val sub = listOfNotNull(subtitle, e.location, recurrenceLabel(e), reminderSummary(e)?.let { "⏰ $it" }).joinToString(" · ")
                    if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodyMedium, color = Tempo.Muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.size(8.dp).clip(CircleShape).background(categoryColor(e.category)))
            }
            trailing?.invoke()
        }
    }
}

/** Compact one-line row for week view / month list / cover. */
@Composable
fun MiniRow(e: Entry, date: LocalDate, onClick: () -> Unit) {
    val done = e.isDoneOn(date)
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(7.dp).clip(CircleShape).background(categoryColor(e.category)))
        Spacer(Modifier.width(10.dp))
        Text(e.time?.format(HHMM) ?: tr("Task", "Εργασία"), style = MaterialTheme.typography.labelLarge, color = if (e.time != null) Color.White else Tempo.Muted, maxLines = 1, softWrap = false, modifier = Modifier.widthIn(min = 48.dp).padding(end = 6.dp))
        Text(
            e.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
            textDecoration = if (done) TextDecoration.LineThrough else null, color = if (done) Tempo.Muted else Color.White,
            modifier = Modifier.weight(1f),
        )
    }
}

/**
 * Small "Show 12 more ⌄" / "Show less ⌃" control for folded lists.
 * [up] points the arrow up (used for "Show N earlier" above a list and for "Show less").
 */
@Composable
fun ShowMoreRow(label: String, up: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val haptics = LocalHapticFeedback.current
    Row(
        modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .clickable { haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove); onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier.clip(RoundedCornerShape(50)).background(Tempo.CardHigh)
                .border(1.dp, Tempo.Line, RoundedCornerShape(50)).padding(start = 14.dp, end = 8.dp, top = 5.dp, bottom = 5.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(label, style = MaterialTheme.typography.labelLarge, color = Tempo.Cyan)
                Spacer(Modifier.width(2.dp))
                Icon(if (up) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null, Modifier.size(18.dp), tint = Tempo.Cyan)
            }
        }
    }
}

/** "Show N earlier" above a folded list. Shows nothing when nothing is hidden above. */
@Composable
fun <T> FoldTop(fold: com.tempo.planner.core.Fold<T>, onExpand: () -> Unit) {
    if (fold.hiddenBefore > 0) ShowMoreRow(tr("Show ${fold.hiddenBefore} earlier", "Εμφάνιση ${fold.hiddenBefore} προηγούμενων"), up = true, onClick = onExpand)
}

/** "Show N more" below a folded list, or "Show less" once it is open. */
@Composable
fun <T> FoldBottom(fold: com.tempo.planner.core.Fold<T>, expanded: Boolean, canFold: Boolean, onToggle: () -> Unit) {
    when {
        fold.hiddenAfter > 0 -> ShowMoreRow(tr("Show ${fold.hiddenAfter} more", "Εμφάνιση ${fold.hiddenAfter} ακόμα"), up = false, onClick = onToggle)
        expanded && canFold -> ShowMoreRow(tr("Show less", "Λιγότερα"), up = true, onClick = onToggle)
    }
}

/**
 * A long explanation folded behind one short line ("ⓘ Privacy: what is sent"), so Settings pages stay
 * short. Tap to open or close. Privacy notes keep their full text; only the space they take changes.
 */
@Composable
fun MoreInfo(label: String, text: String, modifier: Modifier = Modifier, startOpen: Boolean = false) {
    var open by remember { mutableStateOf(startOpen) }
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 40.dp).clip(RoundedCornerShape(10.dp)).clickable(onClickLabel = if (open) tr("Hide", "Απόκρυψη") else tr("Show", "Εμφάνιση")) { open = !open },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Filled.Info, null, tint = Tempo.Muted, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, style = MaterialTheme.typography.bodySmall, color = Tempo.Muted, modifier = Modifier.weight(1f))
            Icon(if (open) Icons.Filled.KeyboardArrowUp else Icons.Filled.KeyboardArrowDown, null, tint = Tempo.Muted, modifier = Modifier.size(18.dp))
        }
        AnimatedVisibility(open) {
            Text(text, style = MaterialTheme.typography.bodySmall, color = Tempo.Muted, modifier = Modifier.padding(start = 24.dp, bottom = 4.dp))
        }
    }
}
