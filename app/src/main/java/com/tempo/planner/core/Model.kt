package com.tempo.planner.core

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.UUID

enum class Recurrence { NONE, DAILY, WEEKLY, MONTHLY, YEARLY }
enum class Category { WORK, PERSONAL }

/** Default time of day for task reminders when the user just says "remind me". */
val FLEX_REMINDER_TIME: LocalTime = LocalTime.of(9, 0)

/**
 * One schedule entry. [time] == null means a flexible task (checklist item for that day).
 * [date] is the first (or only) occurrence. Times are local wall-clock times in the phone's zone.
 */
data class Entry(
    val id: String = UUID.randomUUID().toString(),
    val title: String,
    val date: LocalDate,
    val time: LocalTime? = null,
    val location: String? = null,
    val notes: String? = null,
    /** Timed entries: minutes before start (several allowed). Ignored for tasks. */
    val reminders: List<Int> = emptyList(),
    /** Tasks: time of day to remind on each occurrence date. Ignored for timed entries. */
    val taskReminderTime: LocalTime? = null,
    val recurrence: Recurrence = Recurrence.NONE,
    /** For WEEKLY; empty means "same weekday as [date]". */
    val weekDays: Set<DayOfWeek> = emptySet(),
    /** For MONTHLY: null = same day of month as [date]; 1..4 = nth weekday; -1 = last weekday of month. */
    val monthlyWeek: Int? = null,
    /** Occurrences removed from a series ("delete/edit this one only"). */
    val skippedDates: Set<LocalDate> = emptySet(),
    val category: Category = Category.WORK,
    /** Occurrence dates that were marked complete. */
    val completedDates: Set<LocalDate> = emptySet(),
    val createdAt: Long = System.currentTimeMillis(),
    /** A promise made to someone ("I promised Maria the numbers by Thursday"): a task due on [date]. */
    val promise: Boolean = false,
    /** Who the promise was made to, as spoken ("Maria", "my boss"); null if not said. */
    val promisedTo: String? = null,
    /** Extra early reminder this many days before each occurrence (birthdays: "3 days before"). 0 = none. */
    val advanceDays: Int = 0,
    /** Last date a repeating entry can happen ("this and the following" removed). Null = no end. */
    val until: LocalDate? = null,
) {
    val isTimed: Boolean get() = time != null
    val isRecurring: Boolean get() = recurrence != Recurrence.NONE
    val hasReminder: Boolean get() = advanceDays > 0 || (if (time != null) reminders.isNotEmpty() else taskReminderTime != null)

    val effectiveWeekDays: Set<DayOfWeek>
        get() = if (weekDays.isEmpty()) setOf(date.dayOfWeek) else weekDays

    fun occursOn(d: LocalDate): Boolean {
        if (d in skippedDates) return false
        if (until != null && d.isAfter(until)) return false
        return when (recurrence) {
            Recurrence.NONE -> d == date
            Recurrence.DAILY -> !d.isBefore(date)
            Recurrence.WEEKLY -> !d.isBefore(date) && d.dayOfWeek in effectiveWeekDays
            Recurrence.MONTHLY -> !d.isBefore(date) && matchesMonthly(d)
            Recurrence.YEARLY -> !d.isBefore(date) && d.month == date.month &&
                // 29 February falls on 28 February in other years
                d.dayOfMonth == minOf(date.dayOfMonth, d.lengthOfMonth())
        }
    }

    private fun matchesMonthly(d: LocalDate): Boolean {
        val w = monthlyWeek
        return when {
            w == null -> d.dayOfMonth == minOf(date.dayOfMonth, d.lengthOfMonth())
            d.dayOfWeek != date.dayOfWeek -> false
            w == -1 -> d.plusDays(7).month != d.month
            else -> weekOfMonth(d) == w
        }
    }

    fun isDoneOn(d: LocalDate): Boolean = d in completedDates

    private fun ended(d: LocalDate) = until != null && d.isAfter(until)

    /**
     * All reminder trigger times for the occurrence on [d], as wall-clock times in [zone].
     * Lead times are subtracted from the real start instant, so a clock change between the
     * reminder and the start (daylight saving) does not shift the alert.
     */
    fun triggersOn(d: LocalDate, zone: ZoneId = ZoneId.systemDefault()): List<LocalDateTime> =
        triggerInstantsOn(d, zone).map { LocalDateTime.ofInstant(it, zone) }

    /** All reminder trigger instants for the occurrence on [d] in [zone]. */
    fun triggerInstantsOn(d: LocalDate, zone: ZoneId): List<Instant> {
        fun at(day: LocalDate, t: LocalTime) = ZonedDateTime.of(day, t, zone).toInstant()
        val onDay = if (time != null) {
            val start = at(d, time)
            reminders.map { start.minusSeconds(it * 60L) }
        }
        // Promises nudge the day before the deadline and again on the day.
        else if (promise) listOfNotNull(taskReminderTime?.let { at(d.minusDays(1), it) }, taskReminderTime?.let { at(d, it) })
        else listOfNotNull(taskReminderTime?.let { at(d, it) })
        if (advanceDays <= 0) return onDay
        val early = at(d.minusDays(advanceDays.toLong()), time ?: taskReminderTime ?: FLEX_REMINDER_TIME)
        return (onDay + early).distinct()
    }

    /** Earliest reminder strictly after [after]: (occurrence date, trigger time as wall clock in [zone]). */
    fun nextReminder(after: LocalDateTime, zone: ZoneId = ZoneId.systemDefault()): Pair<LocalDate, LocalDateTime>? =
        nextReminderAt(after.atZone(zone).toInstant(), zone)?.let { (d, t) -> d to LocalDateTime.ofInstant(t, zone) }

    /** Earliest reminder strictly after the instant [after]: (occurrence date, trigger instant). */
    fun nextReminderAt(after: Instant, zone: ZoneId = ZoneId.systemDefault()): Pair<LocalDate, Instant>? {
        if (!hasReminder) return null
        val maxLeadDays = maxOf(if (time != null) (reminders.maxOrNull() ?: 0) / 1440L + 1 else if (promise) 1L else 0L, advanceDays.toLong() + 1)
        var d = after.atZone(zone).toLocalDate()
        if (date.isAfter(d)) d = date
        var best: Pair<LocalDate, Instant>? = null
        repeat(800) {
            if ((recurrence == Recurrence.NONE && d.isAfter(date)) || ended(d)) return best
            val b = best
            if (b != null && d.minusDays(maxLeadDays).atStartOfDay(zone).toInstant().isAfter(b.second)) return b
            if (occursOn(d) && !isDoneOn(d)) {
                triggerInstantsOn(d, zone).filter { it.isAfter(after) }.minOrNull()?.let { t ->
                    if (b == null || t.isBefore(b.second)) best = d to t
                }
            }
            d = d.plusDays(1)
        }
        return best
    }

    /** First occurrence on or after [from], or null. */
    fun nextOccurrence(from: LocalDate): LocalDate? {
        var d = if (date.isAfter(from)) date else from
        repeat(800) {
            if ((recurrence == Recurrence.NONE && d.isAfter(date)) || ended(d)) return null
            if (occursOn(d)) return d
            d = d.plusDays(1)
        }
        return null
    }

    companion object {
        fun weekOfMonth(d: LocalDate) = (d.dayOfMonth - 1) / 7 + 1
    }
}

data class Agenda(
    val timed: List<Entry>,
    val tasks: List<Entry>,
    /** Non-recurring tasks from earlier days that were never completed (only on today). */
    val carriedOver: List<Entry>,
) {
    val isEmpty: Boolean get() = timed.isEmpty() && tasks.isEmpty() && carriedOver.isEmpty()
}

object Schedule {
    fun agenda(entries: List<Entry>, day: LocalDate, today: LocalDate): Agenda {
        val onDay = entries.filter { it.occursOn(day) }
        val timed = onDay.filter { it.isTimed }.sortedWith(compareBy({ it.time }, { it.title.lowercase() }))
        val tasks = onDay.filter { !it.isTimed }
            .sortedWith(compareBy({ it.isDoneOn(day) }, { it.createdAt }))
        val carried = if (day == today) entries.filter {
            !it.isTimed && it.recurrence == Recurrence.NONE && it.date.isBefore(today) && !it.isDoneOn(it.date)
        }.sortedBy { it.date } else emptyList()
        return Agenda(timed, tasks, carried)
    }

    /** Next timed occurrence that has not ended yet (start >= now - 5 min), within 31 days. */
    fun nextAppointment(entries: List<Entry>, now: LocalDateTime): Pair<Entry, LocalDateTime>? {
        val timed = entries.filter { it.isTimed }
        var d = now.toLocalDate()
        repeat(31) {
            val best = timed.filter { it.occursOn(d) && !it.isDoneOn(d) }
                .map { it to LocalDateTime.of(d, it.time) }
                .filter { !it.second.isBefore(now.minusMinutes(5)) }
                .minByOrNull { it.second }
            if (best != null) return best
            d = d.plusDays(1)
        }
        return null
    }

    fun hasEntries(entries: List<Entry>, day: LocalDate) = entries.any { it.occursOn(day) }

    /** Up to [max] categories of the entries on [day] (for calendar dots). */
    fun dots(entries: List<Entry>, day: LocalDate, max: Int = 3): List<Category> =
        entries.filter { it.occursOn(day) }.sortedBy { it.time ?: java.time.LocalTime.MAX }.take(max).map { it.category }
}
