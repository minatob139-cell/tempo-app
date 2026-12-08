package com.tempo.planner.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

// =====================================================================
// "+" on the home screen: choose what to add, then fill it in by hand
// =====================================================================

/** The choices of the Add sheet, in the order shown. */
enum class AddKind(val label: String, val labelEl: String, val sub: String, val subEl: String) {
    APPOINTMENT("Appointment", "Ραντεβού", "Day, time, place", "Μέρα, ώρα, μέρος"),
    TASK("Task / reminder", "Εργασία / υπενθύμιση", "With or without a time", "Με ή χωρίς ώρα"),
    PROMISE("Promise", "Υπόσχεση", "What, to whom, by when", "Τι, σε ποιον, έως πότε"),
    BIRTHDAY("Birthday / date", "Γενέθλια / ημερομηνία", "Every year", "Κάθε χρόνο"),
    SHOPPING("Shopping item", "Για ψώνια", "Adds to your list", "Στη λίστα αγορών"),
    NOTE("Note", "Σημείωση", "Just text", "Μόνο κείμενο"),
    ;

    fun label(greek: Boolean) = if (greek) labelEl else label
    fun sub(greek: Boolean) = if (greek) subEl else sub

    /** Shopping and notes go to their list; the rest open the entry form. */
    val isList: Boolean get() = this == SHOPPING || this == NOTE

    /** The form's heading for a new one of these. */
    fun heading(greek: Boolean): String? = when (this) {
        APPOINTMENT -> if (greek) "Νέο ραντεβού" else "New appointment"
        TASK -> if (greek) "Νέα εργασία" else "New task"
        BIRTHDAY -> if (greek) "Νέα ετήσια ημερομηνία" else "New birthday or date"
        PROMISE, SHOPPING, NOTE -> null
    }
}

object AddMenu {
    /**
     * The empty form for [kind], or null for the list kinds.
     * [day] is the day on screen; [now] decides the suggested time of a new appointment.
     */
    fun draft(
        kind: AddKind,
        day: LocalDate,
        now: LocalDateTime,
        defaultReminder: Int,
        taskReminderTime: LocalTime,
        personalLeadDays: Int,
    ): Draft? = when (kind) {
        AddKind.APPOINTMENT -> Draft(
            date = day, time = suggestedTime(day, now),
            reminders = if (defaultReminder >= 0) listOf(defaultReminder) else emptyList(),
        )
        AddKind.TASK -> Draft(date = day, time = null, taskReminderTime = taskReminderTime)
        AddKind.PROMISE -> Commitments.newDraft(now.toLocalDate(), taskReminderTime)
        AddKind.BIRTHDAY -> Draft(
            date = day, time = null, recurrence = Recurrence.YEARLY, category = Category.PERSONAL,
            advanceDays = personalLeadDays.coerceAtLeast(0), taskReminderTime = taskReminderTime,
        )
        AddKind.SHOPPING, AddKind.NOTE -> null
    }

    /** The next full hour today at least 30 minutes away, or 09:00 on another day. Never spills into tomorrow. */
    fun suggestedTime(day: LocalDate, now: LocalDateTime): LocalTime {
        if (day != now.toLocalDate()) return LocalTime.of(9, 0)
        val soon = now.plusMinutes(30).withSecond(0).withNano(0)
        val t = if (soon.minute == 0) soon else soon.plusHours(1).withMinute(0)
        return if (t.toLocalDate() == day) t.toLocalTime() else LocalTime.of(23, 30).coerceAtLeast(now.toLocalTime().withSecond(0).withNano(0))
    }

    /** The list a list kind adds to. */
    fun list(kind: AddKind): String? = when (kind) {
        AddKind.SHOPPING -> Lists.SHOPPING
        AddKind.NOTE -> Lists.NOTES
        else -> null
    }
}
