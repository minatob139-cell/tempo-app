package com.tempo.planner.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tempo.planner.core.Dial
import com.tempo.planner.core.Entry
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

private val DIAL_DATE = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
private val DIAL_TIME = DateTimeFormatter.ofPattern("HH:mm")

/**
 * Ceramic Night's 24-hour dial: the whole day as a ring, midnight at the top.
 * Done entries are dim, the next one is orange, later ones are off-white.
 * On today a hand points at the current time.
 */
@Composable
fun DayDial(timed: List<Entry>, day: LocalDate, now: LocalDateTime, modifier: Modifier = Modifier, size: Dp = 232.dp) {
    val arcs = remember(timed, day, now) { Dial.arcs(timed, day, now) }
    val isToday = day == now.toLocalDate()
    val done = Color(0xFF4A4741)
    val track = Color(0xFF262422)
    val face = Color(0xFF1C1B19)
    Box(
        modifier.size(size).semantics {
            contentDescription = "Day dial: ${arcs.size} appointments" + if (isToday) ", now ${now.format(DIAL_TIME)}" else ""
        },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val outer = this.size.minDimension / 2f
            val ringW = outer * 0.12f
            val ringR = outer * 0.80f
            drawCircle(face, radius = outer, center = c)
            drawCircle(Tempo.Line, radius = outer, center = c, style = Stroke(width = 1.dp.toPx()))
            drawCircle(track, radius = ringR, center = c, style = Stroke(width = ringW))
            // Hour ticks, longer every 6 hours.
            for (h in 0 until 24) {
                val a = Math.toRadians((h * 15.0) - 90.0)
                val r1 = outer * 0.97f
                val r2 = outer * (if (h % 6 == 0) 0.89f else 0.93f)
                drawLine(
                    if (h % 6 == 0) Tempo.Paper else Tempo.Muted.copy(alpha = 0.6f),
                    Offset(c.x + r1 * cos(a).toFloat(), c.y + r1 * sin(a).toFloat()),
                    Offset(c.x + r2 * cos(a).toFloat(), c.y + r2 * sin(a).toFloat()),
                    strokeWidth = if (h % 6 == 0) 2.dp.toPx() else 1.dp.toPx(),
                )
            }
            val box = Size(ringR * 2, ringR * 2)
            val tl = Offset(c.x - ringR, c.y - ringR)
            arcs.forEach { arc ->
                drawArc(
                    when (arc.state) { Dial.State.DONE -> done; Dial.State.NEXT -> Tempo.Orange; Dial.State.LATER -> Tempo.Paper },
                    startAngle = arc.startAngle - 90f, sweepAngle = arc.sweep, useCenter = false,
                    topLeft = tl, size = box, style = Stroke(width = ringW, cap = StrokeCap.Butt),
                )
            }
            if (isToday) {
                val a = Math.toRadians(Dial.angle(now.toLocalTime()).toDouble() - 90.0)
                // A short hand on the ring only, so it never crosses the date and time in the middle.
                val from = ringR * 0.62f
                val len = ringR + ringW / 2f
                drawLine(
                    Tempo.Paper,
                    Offset(c.x + from * cos(a).toFloat(), c.y + from * sin(a).toFloat()),
                    Offset(c.x + len * cos(a).toFloat(), c.y + len * sin(a).toFloat()),
                    strokeWidth = 2.5.dp.toPx(), cap = StrokeCap.Round,
                )
                drawCircle(Tempo.Orange, radius = 4.dp.toPx(), center = Offset(c.x + from * cos(a).toFloat(), c.y + from * sin(a).toFloat()))
            }
        }
        // The dial has a fixed size, so its labels grow at most 30 % with the phone's font size
        // (the same date and time are also shown in larger text elsewhere on the screen).
        val d = LocalDensity.current
        CompositionLocalProvider(LocalDensity provides Density(d.density, d.fontScale.coerceAtMost(1.3f))) {
            if (isToday) {
                Text(
                    day.format(DIAL_DATE).uppercase(), style = MaterialTheme.typography.labelSmall, color = Tempo.Muted,
                    maxLines = 1, modifier = Modifier.align(Alignment.Center).offset(y = -size * 0.09f),
                )
                Text(
                    now.format(DIAL_TIME), fontSize = 26.sp, style = MaterialTheme.typography.headlineSmall, color = Tempo.Paper,
                    maxLines = 1, modifier = Modifier.align(Alignment.Center).offset(y = size * 0.05f),
                )
            } else {
                Text(day.format(DIAL_DATE).uppercase(), style = MaterialTheme.typography.labelSmall, color = Tempo.Muted, maxLines = 1)
            }
        }
    }
}
