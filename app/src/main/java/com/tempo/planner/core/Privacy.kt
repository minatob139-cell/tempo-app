package com.tempo.planner.core

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Wording shown when "Hide details on lock screen" is on: the time, never the title, place or notes. */
object Privacy {
    private val hhmm = DateTimeFormatter.ofPattern("HH:mm")
    private val day = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)

    /** Lock-screen version of a reminder, e.g. "Appointment at 15:00". */
    fun reminderText(time: LocalTime?, date: LocalDate, today: LocalDate, startingNow: Boolean): String = when {
        time == null -> "Task reminder"
        startingNow -> "Appointment starting now · ${time.format(hhmm)}"
        date == today -> "Appointment at ${time.format(hhmm)}"
        date == today.plusDays(1) -> "Appointment tomorrow at ${time.format(hhmm)}"
        else -> "Appointment on ${date.format(day)} at ${time.format(hhmm)}"
    }

    /** Lock-screen version of the morning briefing: counts only. */
    fun briefingText(appointments: Int, tasks: Int): String =
        if (appointments == 0 && tasks == 0) "Nothing scheduled today"
        else listOfNotNull(
            if (appointments > 0) "$appointments appointment" + (if (appointments > 1) "s" else "") else null,
            if (tasks > 0) "$tasks task" + (if (tasks > 1) "s" else "") else null,
        ).joinToString(" · ") + " today"

    /** Title shown on the widget instead of the appointment's name. */
    const val WIDGET_TITLE = "Next appointment"
}

/** When the fingerprint/face lock asks again. */
object AppLockPolicy {
    /** Short trips out of Tempo (the save picker, a quick app switch) don't lock it again. */
    const val GRACE_MS = 60_000L

    /**
     * Should Tempo ask for the fingerprint when it comes back to the screen?
     * [leftAt] is when it last went to the background, or null on a fresh start.
     */
    fun shouldLock(enabled: Boolean, leftAt: Long?, now: Long): Boolean =
        enabled && (leftAt == null || now - leftAt >= GRACE_MS || now < leftAt)
}

/** The gentle "time for a backup" nudge. */
object BackupNudge {
    const val EVERY_DAYS = 30L
    const val REPEAT_DAYS = 7L

    /**
     * Due when there is something to protect, the last backup (or first use, if never) is over a month old,
     * and the user wasn't already reminded in the past week.
     */
    fun isDue(enabled: Boolean, hasEntries: Boolean, lastBackup: LocalDateTime?, firstUse: LocalDateTime, lastNudge: LocalDateTime?, now: LocalDateTime): Boolean {
        if (!enabled || !hasEntries) return false
        val since = lastBackup ?: firstUse
        if (Duration.between(since, now).toDays() < EVERY_DAYS) return false
        return lastNudge == null || Duration.between(lastNudge, now).toDays() >= REPEAT_DAYS
    }
}
