package com.tempo.planner.core

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The "starts in …" countdown shown in a reminder, measured in real elapsed time. */
object ReminderCountdown {
    /**
     * Minutes from [now] until [time] on [date] in [zone]. Uses instants, so a daylight-saving change
     * between now and the start is counted correctly (02:40 to 04:10 on a spring-forward night is 30 min).
     */
    fun minutesUntil(date: LocalDate, time: LocalTime, now: Instant, zone: ZoneId): Long =
        Duration.between(now, ZonedDateTime.of(date, time, zone).toInstant()).toMinutes()

    /** "in 30 min", "in 2 h 5 min", or "on Mon 7 Dec" for a day or more ahead. */
    fun relative(mins: Long, date: LocalDate): String = when {
        mins < 60 -> "in $mins min"
        mins < 24 * 60 -> "in ${mins / 60} h ${mins % 60} min"
        else -> "on ${date.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH))}"
    }
}
