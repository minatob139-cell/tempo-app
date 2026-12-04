package com.tempo.planner.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Geometry for the 24-hour day dial: midnight at the top, noon at the bottom, clockwise.
 * Entries have no end time, so each arc lasts [DEFAULT_MINUTES] or until the next entry starts,
 * whichever is sooner, but never less than [MIN_MINUTES] so it stays visible.
 */
object Dial {
    const val DEFAULT_MINUTES = 60
    const val MIN_MINUTES = 15

    enum class State { DONE, NEXT, LATER }

    data class Arc(val entryId: String, val startMinute: Int, val endMinute: Int, val state: State) {
        val startAngle: Float get() = angle(startMinute)
        val sweep: Float get() = (endMinute - startMinute) * 360f / MINUTES_PER_DAY
    }

    private const val MINUTES_PER_DAY = 24 * 60

    /** Degrees clockwise from 12 o'clock for a minute of the day. */
    fun angle(minuteOfDay: Int): Float = minuteOfDay * 360f / MINUTES_PER_DAY

    fun angle(t: LocalTime): Float = angle(t.hour * 60 + t.minute)

    /**
     * Arcs for the timed entries of [day]. On today, past and completed entries are DONE and the
     * first one still ahead (or under way, started within 60 minutes) is NEXT. On other days,
     * completed entries are DONE and the rest LATER.
     */
    fun arcs(timed: List<Entry>, day: LocalDate, now: LocalDateTime): List<Arc> {
        val sorted = timed.filter { it.time != null }.sortedBy { it.time }
        val isToday = day == now.toLocalDate()
        val nowMin = now.hour * 60 + now.minute
        var nextGiven = false
        return sorted.mapIndexed { i, e ->
            val start = e.time!!.hour * 60 + e.time.minute
            val following = sorted.getOrNull(i + 1)?.time?.let { it.hour * 60 + it.minute }
            var end = start + DEFAULT_MINUTES
            if (following != null && following > start) end = minOf(end, following)
            end = maxOf(end, start + MIN_MINUTES).coerceAtMost(MINUTES_PER_DAY)
            val state = when {
                e.isDoneOn(day) -> State.DONE
                day.isBefore(now.toLocalDate()) -> State.DONE
                !isToday -> State.LATER
                end <= nowMin -> State.DONE
                !nextGiven -> { nextGiven = true; State.NEXT }
                else -> State.LATER
            }
            Arc(e.id, start, end, state)
        }
    }
}
