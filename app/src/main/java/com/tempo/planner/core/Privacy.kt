package com.tempo.planner.core

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Wording shown when "Hide details on lock screen" is on: the time, never the title, place or notes. */
object Privacy {
    /**
     * What happens to your voice. The schedule stays on the phone, but turning speech into text is done
     * by the phone's speech service (usually Google's), which may send the audio to its provider.
     */
    fun speechNote(greek: Boolean): String = if (greek)
        "Το πρόγραμμά σας αποθηκεύεται μόνο σε αυτό το τηλέφωνο. Η μετατροπή της φωνής σε κείμενο γίνεται από την υπηρεσία ομιλίας του τηλεφώνου " +
            "(συνήθως της Google), η οποία μπορεί να στέλνει τον ήχο στον πάροχό της. Με εγκατεστημένα πακέτα ομιλίας εκτός σύνδεσης, " +
            "συνήθως μένει στο τηλέφωνο. Αν δεν θέλετε να ακούγεται τίποτα εκτός τηλεφώνου, πληκτρολογήστε αντί να μιλάτε."
    else
        "Your schedule is stored only on this phone. Turning your voice into text is done by the phone's speech service " +
            "(usually Google's), which may send the audio to its provider. With offline speech packs installed it usually stays on the phone. " +
            "If you'd rather no audio leaves the phone, type instead of talking."

    private val hhmm = DateTimeFormatter.ofPattern("HH:mm")
    private fun day(greek: Boolean) = DateTimeFormatter.ofPattern("EEE d MMM", AppLanguage.locale(greek))

    /** Lock-screen version of a reminder, e.g. "Appointment at 15:00". */
    fun reminderText(time: LocalTime?, date: LocalDate, today: LocalDate, startingNow: Boolean, greek: Boolean = false): String = when {
        time == null -> if (greek) "Υπενθύμιση εργασίας" else "Task reminder"
        startingNow -> (if (greek) "Ραντεβού ξεκινά τώρα · " else "Appointment starting now · ") + time.format(hhmm)
        date == today -> (if (greek) "Ραντεβού στις " else "Appointment at ") + time.format(hhmm)
        date == today.plusDays(1) -> (if (greek) "Ραντεβού αύριο στις " else "Appointment tomorrow at ") + time.format(hhmm)
        else -> if (greek) "Ραντεβού ${date.format(day(true))} στις ${time.format(hhmm)}"
        else "Appointment on ${date.format(day(false))} at ${time.format(hhmm)}"
    }

    /** Lock-screen version of the morning briefing: counts only. */
    fun briefingText(appointments: Int, tasks: Int, greek: Boolean = false): String =
        if (appointments == 0 && tasks == 0) (if (greek) "Τίποτα προγραμματισμένο σήμερα" else "Nothing scheduled today")
        else if (greek) listOfNotNull(
            if (appointments > 0) "$appointments ραντεβού" else null,
            if (tasks > 0) "$tasks " + (if (tasks > 1) "εργασίες" else "εργασία") else null,
        ).joinToString(" · ") + " σήμερα"
        else listOfNotNull(
            if (appointments > 0) "$appointments appointment" + (if (appointments > 1) "s" else "") else null,
            if (tasks > 0) "$tasks task" + (if (tasks > 1) "s" else "") else null,
        ).joinToString(" · ") + " today"

    /** Title shown on the widget instead of the appointment's name. */
    const val WIDGET_TITLE = "Next appointment"
    fun widgetTitle(greek: Boolean) = if (greek) "Επόμενο ραντεβού" else WIDGET_TITLE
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
