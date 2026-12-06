package com.tempo.planner.core

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Android may hold an alarm back while the phone sleeps (Doze). Vektor keeps one alarm per entry and
 * sets the next one when the current one fires, so a late alarm used to skip every alert that fell due
 * while it was waiting (for example "15 min before" arriving late and swallowing "Starting now").
 * Now a late alarm first catches up: anything that fell due in between is still shown.
 */
object ReminderCatchUp {
    /** Alerts older than this are not shown any more: a reminder from yesterday only adds noise. */
    val MAX_AGE: Duration = Duration.ofHours(12)

    /** At most this many days caught up at once (a repeat that fell due several times in between). */
    const val MAX_DAYS = 3

    /**
     * The occurrence dates whose alerts fell due after [firedTrigger] (the alarm that just fired) and
     * up to [now], newest last. One per date: the notification for a date always shows the current
     * state ("starts in 5 min", "Starting now"), so one post per date is enough.
     */
    fun missedDates(e: Entry, firedTrigger: Instant, now: Instant, zone: ZoneId): List<LocalDate> {
        if (!now.isAfter(firedTrigger)) return emptyList()
        val oldest = now.minus(MAX_AGE)
        val dates = LinkedHashSet<LocalDate>()
        var after = firedTrigger
        repeat(200) {
            val (date, at) = e.nextReminderAt(after, zone) ?: return dates.toList().takeLast(MAX_DAYS)
            if (at.isAfter(now)) return dates.toList().takeLast(MAX_DAYS)
            if (!at.isBefore(oldest)) dates.add(date)
            after = at
        }
        return dates.toList().takeLast(MAX_DAYS)
    }
}
