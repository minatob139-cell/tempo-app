package com.tempo.planner.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.tempo.planner.core.DayLine
import com.tempo.planner.core.Dial
import com.tempo.planner.core.Entry
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

private val NOW_TIME = DateTimeFormatter.ofPattern("HH:mm")

/**
 * Ceramic Night's day strip: the day as one straight bar (06:00 to midnight, earlier if needed),
 * appointments as blocks, done ones dim, the next one orange, later ones off-white, and an orange
 * line at the current time. It replaced the big 24-hour dial so more of the schedule fits.
 */
@Composable
fun DayTimeline(timed: List<Entry>, day: LocalDate, now: LocalDateTime, modifier: Modifier = Modifier) {
    val line = remember(timed, day, now) { DayLine.line(timed, day, now) }
    val done = Color(0xFF4A4741)
    val past = Color.White.copy(alpha = 0.04f)
    Column(
        modifier.fillMaxWidth().semantics {
            contentDescription = tr("Day strip: ${line.blocks.size} appointments", "Λωρίδα ημέρας: ${line.blocks.size} ραντεβού") +
                if (line.nowMinute != null) tr(", now ", ", τώρα ") + now.format(NOW_TIME) else ""
        },
    ) {
        Canvas(Modifier.fillMaxWidth().height(34.dp)) {
            val w = size.width
            val top = 8.dp.toPx()
            val barH = 20.dp.toPx()
            val r = CornerRadius(7.dp.toPx())
            drawRoundRect(Tempo.CardHigh, Offset(0f, top), Size(w, barH), r)
            line.nowMinute?.let { m ->
                drawRoundRect(past, Offset(0f, top), Size(w * line.fraction(m), barH), r)
            }
            val gap = 1.5.dp.toPx()
            line.blocks.forEach { b ->
                val x = w * line.fraction(b.startMinute)
                val bw = (w * line.fraction(b.endMinute) - x - gap).coerceAtLeast(4.dp.toPx())
                val c = when (b.state) { Dial.State.DONE -> done; Dial.State.NEXT -> Tempo.Orange; Dial.State.LATER -> Tempo.Paper }
                drawRoundRect(c, Offset(x, top), Size(bw, barH), CornerRadius(4.dp.toPx()))
            }
            line.nowMinute?.let { m ->
                val x = (w * line.fraction(m)).coerceIn(1.dp.toPx(), w - 1.dp.toPx())
                drawLine(Tempo.Orange, Offset(x, 2.dp.toPx()), Offset(x, top + barH + 4.dp.toPx()), strokeWidth = 2.dp.toPx())
                drawCircle(Tempo.Orange, radius = 4.dp.toPx(), center = Offset(x, 3.dp.toPx()))
            }
        }
        // Hour labels grow at most 30 % with the phone's font size, so they never collide.
        val d = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale.coerceAtMost(1.3f))) {
            BoxWithConstraints(Modifier.fillMaxWidth().height(18.dp)) {
                val labelW = 24.dp
                line.labels.forEach { h ->
                    val x = maxWidth * line.fraction(h * 60)
                    Text(
                        "%02d".format(h), style = MaterialTheme.typography.labelSmall, color = Tempo.Muted, maxLines = 1,
                        textAlign = TextAlign.Start, modifier = Modifier.offset(x = x).padding(end = 2.dp),
                    )
                }
                Text(
                    "24", style = MaterialTheme.typography.labelSmall, color = Tempo.Muted, maxLines = 1, textAlign = TextAlign.End,
                    modifier = Modifier.offset(x = maxWidth - labelW).width(labelW),
                )
            }
        }
    }
}


/** The Week view's small strip: same colours as the day strip, no labels. */
@Composable
fun MiniStrip(line: DayLine.Line, modifier: Modifier = Modifier, glow: Boolean = false) {
    val done = Color(0xFF4A4741)
    val clock = if (glow) LocalTileClock.current else null
    Canvas(modifier.fillMaxWidth().height(12.dp)) {
        val w = size.width
        val h = size.height
        val top = 1.dp.toPx()
        val barH = h - 2 * top
        drawRoundRect(Tempo.CardHigh, Offset(0f, top), Size(w, barH), CornerRadius(4.dp.toPx()))
        line.blocks.forEach { b ->
            val x = w * line.fraction(b.startMinute)
            val bw = (w * line.fraction(b.endMinute) - x - 1.dp.toPx()).coerceAtLeast(3.dp.toPx())
            val c = when (b.state) { Dial.State.DONE -> done; Dial.State.NEXT -> Tempo.Orange; Dial.State.LATER -> Tempo.Paper }
            drawRoundRect(c, Offset(x, top), Size(bw, barH), CornerRadius(3.dp.toPx()))
        }
        line.nowMinute?.let { m ->
            val x = (w * line.fraction(m)).coerceIn(1.dp.toPx(), w - 1.dp.toPx())
            // Soft glow under "now" on the Deck's Today tile, while tiles are animated.
            if (clock != null) nowGlow(x, clock.value)
            drawLine(Tempo.Orange, Offset(x, 0f), Offset(x, h), strokeWidth = 2.dp.toPx())
        }
    }
}
