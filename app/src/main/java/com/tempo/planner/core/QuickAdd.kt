package com.tempo.planner.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * The Quick add sheet: type it like you'd say it ("Lunch with Eleni tomorrow 13:30"), Vektor reads
 * the date, time and repeat the same way as voice, and one-tap chips fix the day, time or reminder.
 * Pure logic so it can be tested; the sheet itself is ui/QuickAddSheet.kt.
 */
object QuickAdd {
    /** Time presets on the sheet. */
    val TIME_PRESETS: List<LocalTime> = listOf(LocalTime.of(9, 0), LocalTime.of(13, 0), LocalTime.of(16, 0), LocalTime.of(19, 0))

    /** Reminder presets in minutes before; 0 = at the start is not offered here, "Off" = empty. */
    val REMINDER_PRESETS: List<Int> = listOf(15, 60, 24 * 60)

    /** What the person tapped. Null means "use what was typed (or the default)". */
    data class Picks(
        val date: LocalDate? = null,
        /** A tapped time, or [anytime] for a task with no time. */
        val time: LocalTime? = null,
        val anytime: Boolean = false,
        /** Tapped reminder: empty list = Off. */
        val reminders: List<Int>? = null,
    )

    data class Result(
        val draft: Draft,
        val parse: ParseResult,
        /** True when the full form must open (a question to answer, a repeat it can't store, no title). */
        val needsForm: Boolean,
        /** The date / time came from the typed words (shown as "Understood"). */
        val typedDate: Boolean,
        val typedTime: Boolean,
    )

    /**
     * Reads [text] and applies [picks]. With no date typed or tapped, the entry goes on [selectedDate]
     * (the day open on screen), so adding from Thursday's view lands on Thursday.
     */
    fun read(
        text: String,
        picks: Picks,
        selectedDate: LocalDate,
        now: LocalDateTime,
        defaultReminder: Int,
        taskReminderTime: LocalTime,
    ): Result {
        val p = Commitments.parse(text, now, taskReminderTime)
            ?: VoiceParser.parse(text, now, defaultReminder, taskReminderTime, askIfUnsure = true)
        var d = p.draft
        val typedDate = !p.dateImplicit
        val typedTime = d.time != null
        if (!typedDate) d = d.copy(date = selectedDate)
        picks.date?.let { d = d.copy(date = it) }
        when {
            picks.anytime -> d = d.copy(time = null, reminders = emptyList())
            picks.time != null -> d = d.copy(time = picks.time, reminders = if (d.time == null && d.reminders.isEmpty()) listOf(defaultReminder) else d.reminders)
        }
        picks.reminders?.let { if (d.time != null) d = d.copy(reminders = it) }
        // A tapped time answers a time question (morning or evening?), a tapped day a day question;
        // anything still open goes to the full form, which asks it.
        val open = p.clarifications.any {
            when (it.kind) {
                Clarification.Kind.TIME -> picks.time == null && !picks.anytime
                Clarification.Kind.DATE -> picks.date == null
            }
        }
        val needsForm = open || p.unsupportedRepeat || d.title.isBlank() || text.isBlank()
        return Result(d, p, needsForm, typedDate, typedTime)
    }

    /** Day chips: Today, Tomorrow, then the next Friday (or Monday on a Friday / weekend). */
    fun dayChips(today: LocalDate): List<LocalDate> {
        val third = when (today.dayOfWeek) {
            DayOfWeek.THURSDAY, DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY -> next(today.plusDays(1), DayOfWeek.MONDAY)
            else -> next(today.plusDays(1), DayOfWeek.FRIDAY)
        }
        return listOf(today, today.plusDays(1), third)
    }

    private fun next(from: LocalDate, dow: DayOfWeek): LocalDate {
        var d = from.plusDays(1)
        while (d.dayOfWeek != dow) d = d.plusDays(1)
        return d
    }
}
