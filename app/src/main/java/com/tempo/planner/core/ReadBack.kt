package com.tempo.planner.core

import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Short sentences for voice read-back (English or Greek). */
object ReadBack {
    private val EL: Locale = Locale.forLanguageTag("el-GR")

    private fun day(d: LocalDate, today: LocalDate, greek: Boolean): String = when (d) {
        today -> if (greek) "σήμερα" else "today"
        today.plusDays(1) -> if (greek) "αύριο" else "tomorrow"
        today.plusDays(2) -> if (greek) "μεθαύριο" else "the day after tomorrow"
        else -> if (greek) d.format(DateTimeFormatter.ofPattern("EEEE d MMMM", EL))
        else d.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.ENGLISH))
    }

    private fun minutes(m: Int, greek: Boolean): String = when {
        m == 0 -> if (greek) "στην ώρα του" else "at the start"
        m % 10080 == 0 -> if (greek) "${m / 10080} εβδομάδα πριν" else "${m / 10080} week before"
        m % 1440 == 0 -> if (greek) (if (m == 1440) "μία μέρα πριν" else "${m / 1440} μέρες πριν") else (if (m == 1440) "a day before" else "${m / 1440} days before")
        m % 60 == 0 -> if (greek) (if (m == 60) "μία ώρα πριν" else "${m / 60} ώρες πριν") else (if (m == 60) "an hour before" else "${m / 60} hours before")
        else -> if (greek) "$m λεπτά πριν" else "$m minutes before"
    }

    private fun repeatText(d: Draft, greek: Boolean): String? = when (d.recurrence) {
        Recurrence.NONE -> null
        Recurrence.DAILY -> if (greek) "κάθε μέρα" else "every day"
        Recurrence.WEEKLY -> if (greek) "κάθε εβδομάδα" else "every week"
        Recurrence.MONTHLY -> if (greek) "κάθε μήνα" else "every month"
        Recurrence.YEARLY -> if (greek) "κάθε χρόνο" else "every year"
    }

    /** "Call with Visa, Tuesday 8 December at 15:00. Reminder 30 minutes before." */
    fun summary(d: Draft, today: LocalDate, greek: Boolean): String {
        if (d.promise && d.time == null) return promise(d, today, greek)
        val sb = StringBuilder(d.title.trim().trimEnd('.'))
        sb.append(", ").append(day(d.date, today, greek))
        d.time?.let { sb.append(if (greek) " στις " else " at ").append(VoiceParser.fmtTime(it)) }
        repeatText(d, greek)?.let { sb.append(", ").append(it) }
        sb.append(". ")
        if (d.time != null && d.reminders.isNotEmpty()) {
            sb.append(if (greek) "Υπενθύμιση " else "Reminder ")
            sb.append(d.reminders.sortedDescending().joinToString(if (greek) " και " else " and ") { minutes(it, greek) })
            sb.append(".")
        } else if (d.time == null && d.taskReminderTime != null) {
            sb.append(if (greek) "Υπενθύμιση στις " else "Reminder at ").append(VoiceParser.fmtTime(d.taskReminderTime)).append(".")
        }
        if (d.advanceDays > 0) {
            sb.append(" ").append(
                if (greek) (if (d.advanceDays == 1) "Και μία μέρα πριν." else "Και ${d.advanceDays} μέρες πριν.")
                else (if (d.advanceDays == 1) "And a day before." else "And ${d.advanceDays} days before."),
            )
        }
        return sb.toString().trim()
    }

    fun saved(d: Draft, today: LocalDate, greek: Boolean): String =
        (if (greek) "Αποθηκεύτηκε. " else "Saved. ") + summary(d, today, greek)

    /** "Promise: The numbers for Maria, due Thursday 10 December. I'll remind you the day before." */
    fun promise(d: Draft, today: LocalDate, greek: Boolean): String {
        val sb = StringBuilder(if (greek) "Υπόσχεση: " else "Promise: ")
        sb.append(d.title.trim().trimEnd('.')).append(", ").append(Commitments.due(d.date, today, greek)).append(". ")
        if (d.taskReminderTime != null) {
            val dayBefore = d.date.minusDays(1)
            sb.append(
                when {
                    dayBefore.isAfter(today) -> if (greek) "Θα σας το θυμίσω την προηγούμενη μέρα." else "I'll remind you the day before."
                    !d.date.isBefore(today) -> if (greek) "Θα σας το θυμίσω στις ${VoiceParser.fmtTime(d.taskReminderTime)}." else "I'll remind you at ${VoiceParser.fmtTime(d.taskReminderTime)}."
                    else -> ""
                },
            )
        }
        return sb.toString().trim()
    }

    fun question(c: Clarification, greek: Boolean): String = if (greek && c.questionGreek != null) c.questionGreek else when (c.kind) {
        Clarification.Kind.DATE -> if (c.anyDate) (if (greek) "Μέχρι πότε;" else c.question)
        else if (greek) "Ποια μέρα εννοείτε;" else c.question
        Clarification.Kind.TIME -> if (greek) "Πρωί ή απόγευμα;" else c.question
    }
}
