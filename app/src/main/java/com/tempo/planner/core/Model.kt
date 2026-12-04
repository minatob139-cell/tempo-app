package com.tempo.planner.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.UUID

enum class Recurrence { NONE, DAILY, WEEKLY }
enum class Category { WORK, PERSONAL }

/** Time of day used for reminders on flexible (untimed) tasks. */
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
    /** null = no reminder. For timed entries: minutes before start. For tasks: any value = remind at 09:00. */
    val reminderMinutesBefore: Int? = null,
    val recurrence: Recurrence = Recurrence.NONE,
    /** For WEEKLY; empty means "same weekday as [date]". */
    val weekDays: Set<DayOfWeek> = emptySet(),
    val category: Category = Category.WORK,
    /** Occurrence dates that were marked complete. */
    val completedDates: Set<LocalDate> = emptySet(),
    val createdAt: Long = System.currentTimeMillis(),
) {
    val isTimed: Boolean get() = time != null

    val effectiveWeekDays: Set<DayOfWeek>
        get() = if (weekDays.isEmpty()) setOf(date.dayOfWeek) else weekDays

    fun occursOn(d: LocalDate): Boolean = when (recurrence) {
        Recurrence.NONE -> d == date
        Recurrence.DAILY -> !d.isBefore(date)
        Recurrence.WEEKLY -> !d.isBefore(date) && d.dayOfWeek in effectiveWeekDays
    }

    fun isDoneOn(d: LocalDate): Boolean = d in completedDates

    fun reminderTimeOn(d: LocalDate): LocalDateTime? {
        val off = reminderMinutesBefore ?: return null
        return if (time != null) LocalDateTime.of(d, time).minusMinutes(off.toLong())
        else LocalDateTime.of(d, FLEX_REMINDER_TIME)
    }

    /** Next reminder strictly after [after]: (occurrence date, trigger time). */
    fun nextReminder(after: LocalDateTime): Pair<LocalDate, LocalDateTime>? {
        if (reminderMinutesBefore == null) return null
        var d = if (date.isAfter(after.toLocalDate())) date else after.toLocalDate()
        repeat(800) {
            if (recurrence == Recurrence.NONE && d.isAfter(date)) return null
            if (occursOn(d) && !isDoneOn(d)) {
                val t = reminderTimeOn(d)!!
                if (t.isAfter(after)) return d to t
            }
            d = d.plusDays(1)
        }
        return null
    }

    /** First occurrence on or after [from], or null. */
    fun nextOccurrence(from: LocalDate): LocalDate? {
        var d = if (date.isAfter(from)) date else from
        repeat(400) {
            if (recurrence == Recurrence.NONE && d.isAfter(date)) return null
            if (occursOn(d)) return d
            d = d.plusDays(1)
        }
        return null
    }
}

data class Agenda(
    val timed: List<Entry>,
    val tasks: List<Entry>,
    /** Non-recurring tasks from earlier days that were never completed (only on today). */
    val carriedOver: List<Entry>,
)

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

    /** Next timed occurrence that has not ended yet (start >= now - 5 min), within 30 days. */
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
}
