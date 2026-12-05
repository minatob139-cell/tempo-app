package com.tempo.planner.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * The Day view's day strip: a straight timeline (06:00 to midnight by default) with each
 * appointment as a block and a line at the current time. It replaced the big 24-hour dial to give
 * the schedule more room. Blocks reuse [Dial.arcs] for their length and done / next / later state.
 */
object DayLine {
    const val DEFAULT_START_HOUR = 6
    const val END_HOUR = 24

    data class Block(val entryId: String, val startMinute: Int, val endMinute: Int, val state: Dial.State)

    data class Line(
        /** First hour shown: 06, or earlier when something starts before 6. */
        val startHour: Int,
        val blocks: List<Block>,
        /** Minute of the day for the "now" line, only on today. */
        val nowMinute: Int?,
    ) {
        val startMinute get() = startHour * 60
        val spanMinutes get() = END_HOUR * 60 - startMinute

        /** 0..1 position of a minute of the day along the strip. */
        fun fraction(minute: Int): Float = ((minute - startMinute).toFloat() / spanMinutes).coerceIn(0f, 1f)

        /** Hour labels every 3 hours from the start (06, 09, 12 ... 21), always on a multiple of 3. */
        val labels: List<Int> get() = (startHour until END_HOUR).filter { it % 3 == 0 }
    }

    fun line(timed: List<Entry>, day: LocalDate, now: LocalDateTime): Line {
        val arcs = Dial.arcs(timed, day, now)
        val earliest = arcs.minOfOrNull { it.startMinute / 60 } ?: DEFAULT_START_HOUR
        // Start on a multiple of 3 so the labels stay even.
        val start = (minOf(DEFAULT_START_HOUR, earliest) / 3) * 3
        val nowMinute = if (day == now.toLocalDate()) now.hour * 60 + now.minute else null
        return Line(start, arcs.map { Block(it.entryId, it.startMinute, it.endMinute, it.state) }, nowMinute)
    }

    private val HHMM = DateTimeFormatter.ofPattern("HH:mm")

    /**
     * One line under the strip, e.g. "4 of 6 left · last at 18:30". Empty when the day has no
     * appointments (the empty-schedule hint says enough then).
     */
    fun summary(timed: List<Entry>, day: LocalDate, now: LocalDateTime): String {
        val arcs = Dial.arcs(timed, day, now)
        if (arcs.isEmpty()) return ""
        val last = timed.mapNotNull { it.time }.maxOrNull() ?: return ""
        val lastText = "last at " + last.format(HHMM)
        val n = arcs.size
        val noun = if (n == 1) "appointment" else "appointments"
        if (day != now.toLocalDate()) {
            val first = timed.mapNotNull { it.time }.min()
            return if (n == 1) "1 appointment at ${first.format(HHMM)}" else "$n $noun · first at ${first.format(HHMM)} · $lastText"
        }
        val left = arcs.count { it.state != Dial.State.DONE }
        return when {
            left == 0 -> "All $n done for today"
            left == n -> "$n $noun · $lastText"
            else -> "$left of $n left · $lastText"
        }
    }

    /**
     * Promises for the Day view's "Promises due" block on today: open ones that are overdue, due
     * today or due tomorrow, earliest deadline first.
     */
    fun promisesDue(entries: List<Entry>, today: LocalDate): List<Entry> =
        GamePlanner.openPromises(entries).filter { !it.date.isAfter(today.plusDays(1)) }

    /**
     * One line for a day in the Week view: "Free", "17:30 Dentist", "6 appointments · 08:30–19:00",
     * with open tasks after it ("· 2 tasks"), or a lone task's title ("Task: Γενέθλια Μαρίας").
     */
    fun weekSummary(timed: List<Entry>, openTasks: List<Entry>): String {
        val times = timed.mapNotNull { it.time }.sorted()
        val t = openTasks.size
        val main = when (timed.size) {
            0 -> null
            1 -> "${times.first().format(HHMM)} ${timed.first().title}"
            else -> "${timed.size} appointments · ${times.first().format(HHMM)}–${times.last().format(HHMM)}"
        }
        return when {
            main == null && t == 0 -> "Free"
            main == null && t == 1 -> "Task: ${openTasks.first().title}"
            main == null -> "$t tasks"
            t == 0 -> main
            else -> main + " · " + if (t == 1) "1 task" else "$t tasks"
        }
    }
}
