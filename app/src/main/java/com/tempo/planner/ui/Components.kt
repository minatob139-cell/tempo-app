@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.tempo.planner.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import java.util.Locale

// ---------------- formatting ----------------
val HHMM: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
private val DAY = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

fun dayLabel(d: LocalDate, today: LocalDate): String = when (d) {
    today -> "Today"
    today.plusDays(1) -> "Tomorrow"
    today.minusDays(1) -> "Yesterday"
    else -> d.format(DAY)
}

fun relative(now: LocalDateTime, at: LocalDateTime): String {
    val m = Duration.between(now, at).toMinutes()
    return when {
        m < -1 -> "started"
        m <= 1 -> "now"
        m < 60 -> "in $m min"
        m < 12 * 60 -> "in ${m / 60} h" + if (m % 60 != 0L) " ${m % 60} min" else ""
        at.toLocalDate() == now.toLocalDate().plusDays(1) -> "tomorrow"
        else -> at.toLocalDate().format(DAY)
    }
}

fun reminderLabel(min: Int?, timed: Boolean): String = when {
    min == null -> "No reminder"
    !timed -> "Reminder 09:00"
    min == 0 -> "At start"
    min % 1440 == 0 -> "${min / 1440} day before"
    min % 60 == 0 -> "${min / 60} h before"
    else -> "$min min before"
}

fun recurrenceLabel(e: Entry): String? = when (e.recurrence) {
    Recurrence.NONE -> null
    Recurrence.DAILY -> "Daily"
    Recurrence.WEEKLY -> "Weekly · " + e.effectiveWeekDays.sorted().joinToString(" ") {
        it.getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH)
    }
}

// ---------------- mic ----------------
@Composable
fun MicButton(size: Dp, listening: Boolean, level: Float, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "pulse")
    val pulse by transition.animateFloat(0f, 1f, infiniteRepeatable(tween(1400), RepeatMode.Restart), label = "p")
    val lvl by animateFloatAsState(level, label = "lvl")
    val primary = MaterialTheme.colorScheme.primary
    Box(modifier.size(size * 1.45f), contentAlignment = Alignment.Center) {
        if (listening) {
            Box(Modifier.size(size * (1f + 0.45f * pulse)).alpha(1f - pulse).background(primary.copy(alpha = 0.35f), CircleShape))
            Box(Modifier.size(size * (1f + 0.35f * lvl)).background(primary.copy(alpha = 0.25f), CircleShape))
        }
        Surface(
            onClick = onClick,
            shape = CircleShape,
            color = Color.Transparent,
            shadowElevation = 10.dp,
            modifier = Modifier.size(size).semantics { contentDescription = if (listening) "Stop listening" else "Tap to speak" },
        ) {
            Box(
                Modifier.fillMaxSize().background(Brush.linearGradient(listOf(Color(0xFF6366F1), Color(0xFF8B5CF6)))),
                contentAlignment = Alignment.Center,
            ) {
                Icon(painterResource(R.drawable.ic_mic), null, tint = Color.White, modifier = Modifier.size(size * 0.42f))
            }
        }
    }
}

// ---------------- language toggle ----------------
@Composable
fun LangToggle(lang: String, onChange: (String) -> Unit, compact: Boolean = false) {
    val h = if (compact) 40.dp else 36.dp
    Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(Modifier.padding(3.dp)) {
            listOf("en" to "EN", "el" to "ΕΛ").forEach { (code, label) ->
                val sel = lang == code
                Box(
                    Modifier.height(h - 6.dp).width(if (compact) 48.dp else 44.dp)
                        .clip(RoundedCornerShape(50))
                        .background(if (sel) MaterialTheme.colorScheme.primary else Color.Transparent)
                        .clickable { onChange(code) }
                        .semantics { contentDescription = if (code == "el") "Dictate in Greek" else "Dictate in English" },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label, style = MaterialTheme.typography.labelLarge,
                        color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

// ---------------- next-up card ----------------
@Composable
fun NextUpCard(next: Pair<Entry, LocalDateTime>?, now: LocalDateTime, compact: Boolean, onClick: (Entry) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(if (compact) 22.dp else 24.dp)
    Box(
        modifier.fillMaxWidth().clip(shape)
            .background(Brush.linearGradient(listOf(Color(0xFF4F46E5), Color(0xFF7C3AED), Color(0xFF9333EA))))
            .clickable(enabled = next != null) { next?.let { onClick(it.first) } }
            .padding(if (compact) 14.dp else 20.dp),
    ) {
        if (next == null) {
            Column {
                Text("NEXT UP", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.75f))
                Spacer(Modifier.height(4.dp))
                Text("Nothing scheduled", style = MaterialTheme.typography.titleLarge, color = Color.White)
                Text("Tap the mic to add something", style = MaterialTheme.typography.bodyMedium, color = Color.White.copy(alpha = 0.8f))
            }
        } else {
            val (e, at) = next
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("NEXT UP", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.75f))
                    Spacer(Modifier.weight(1f))
                    Surface(shape = RoundedCornerShape(50), color = Color.White.copy(alpha = 0.2f)) {
                        Text(
                            relative(now, at), color = Color.White, style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    e.title, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall,
                )
                Spacer(Modifier.height(4.dp))
                val day = if (at.toLocalDate() == now.toLocalDate()) "" else dayLabel(at.toLocalDate(), now.toLocalDate()) + " · "
                Text(day + at.format(HHMM), color = Color.White.copy(alpha = 0.9f), style = MaterialTheme.typography.titleMedium)
                e.location?.let {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 2.dp)) {
                        Icon(Icons.Filled.LocationOn, null, tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text(it, color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

// ---------------- day strip ----------------
@Composable
fun DayStrip(selected: LocalDate, today: LocalDate, hasEntries: (LocalDate) -> Boolean, onSelect: (LocalDate) -> Unit) {
    val days = (0L until 21L).map { today.plusDays(it) }
    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(days) { d ->
            val sel = d == selected
            Column(
                Modifier.width(52.dp).clip(RoundedCornerShape(16.dp))
                    .background(if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer)
                    .clickable { onSelect(d) }
                    .padding(vertical = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                val fg = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                Text(
                    d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, Locale.ENGLISH),
                    style = MaterialTheme.typography.labelMedium, color = fg.copy(alpha = 0.75f),
                )
                Text("${d.dayOfMonth}", style = MaterialTheme.typography.titleLarge, color = fg)
                Box(
                    Modifier.size(5.dp).clip(CircleShape).background(
                        when {
                            !hasEntries(d) -> Color.Transparent
                            sel -> MaterialTheme.colorScheme.onPrimary
                            else -> MaterialTheme.colorScheme.primary
                        },
                    ),
                )
            }
        }
    }
}

@Composable
fun SectionHeader(title: String, count: Int? = null, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        if (count != null && count > 0) {
            Spacer(Modifier.width(8.dp))
            Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Text("$count", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
            }
        }
    }
}

@Composable
fun EmptyHint(text: String) {
    Text(
        text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
    )
}

// ---------------- rows ----------------
@Composable
fun TimelineRow(e: Entry, date: LocalDate, now: LocalDateTime, compact: Boolean, onClick: () -> Unit) {
    val start = LocalDateTime.of(date, e.time)
    val past = start.isBefore(now.minusMinutes(30))
    val done = e.isDoneOn(date)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = if (compact) 10.dp else 16.dp, vertical = 4.dp)
            .alpha(if (past || done) 0.55f else 1f),
        verticalAlignment = Alignment.Top,
    ) {
        Column(Modifier.width(if (compact) 50.dp else 56.dp).padding(top = 14.dp)) {
            Text(e.time!!.format(HHMM), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
        }
        Surface(
            onClick = onClick,
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            tonalElevation = 1.dp,
            modifier = Modifier.weight(1f),
        ) {
            Row(Modifier.height(androidx.compose.foundation.layout.IntrinsicSize.Min)) {
                Box(Modifier.width(5.dp).fillMaxHeight().background(categoryColor(e.category)))
                Column(Modifier.padding(horizontal = 14.dp, vertical = if (compact) 12.dp else 14.dp).weight(1f)) {
                    Text(
                        e.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        textDecoration = if (done) TextDecoration.LineThrough else null,
                    )
                    e.location?.let {
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 4.dp)) {
                            Icon(Icons.Filled.LocationOn, null, Modifier.size(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(4.dp))
                            Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    if (!compact) e.notes?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(top = 2.dp))
                    }
                    MetaLine(e)
                }
            }
        }
    }
}

@Composable
private fun MetaLine(e: Entry) {
    val rec = recurrenceLabel(e)
    if (rec == null && e.reminderMinutesBefore == null) return
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(top = 6.dp)) {
        if (e.reminderMinutesBefore != null) {
            Icon(Icons.Filled.Notifications, null, Modifier.size(13.dp), tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(3.dp))
            Text(reminderLabel(e.reminderMinutesBefore, e.isTimed), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.width(10.dp))
        }
        if (rec != null) {
            Icon(Icons.Filled.Refresh, null, Modifier.size(13.dp), tint = MaterialTheme.colorScheme.secondary)
            Spacer(Modifier.width(3.dp))
            Text(rec, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        tonalElevation = 1.dp,
        modifier = Modifier.fillMaxWidth().padding(horizontal = if (compact) 10.dp else 16.dp, vertical = 4.dp),
    ) {
        Column(Modifier.padding(start = 4.dp, end = 12.dp, top = 4.dp, bottom = 4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = done, onCheckedChange = onToggle, modifier = Modifier.size(48.dp))
                Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
                    Text(
                        e.title, style = MaterialTheme.typography.titleMedium, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        textDecoration = if (done) TextDecoration.LineThrough else null,
                        color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    )
                    val sub = listOfNotNull(subtitle, e.location, recurrenceLabel(e)).joinToString(" · ")
                    if (sub.isNotEmpty()) Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Box(Modifier.size(8.dp).clip(CircleShape).background(categoryColor(e.category)))
            }
            trailing?.invoke()
        }
    }
}
