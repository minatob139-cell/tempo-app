package com.tempo.planner.core

import java.text.Normalizer
import java.time.LocalDateTime
import java.util.Locale

// =====================================================================
// Evening recap: "How was my day?"
// =====================================================================

/** The spoken recap of today, the rows shown with it, and whether to offer moving open tasks to tomorrow. */
data class Recap(val speech: String, val lines: List<AnswerLine>, val offerMove: Boolean)

/**
 * A short spoken look back at today and ahead to tomorrow, in English or Greek:
 * appointments you had, what got done, what is still open (from the end-of-day [Wrap]),
 * open promises, and tomorrow's first appointment and promises due.
 * Built only from entries on the phone; nothing leaves it.
 */
object DayRecap {
    /**
     * "How was my day?", «Πώς πήγε η μέρα μου;», "Recap my day", «Απολογισμός της ημέρας».
     * Whole request only, so "Recap meeting tomorrow at 10" still creates an appointment.
     */
    private val ASK = Regex(
        "^(?:(?:hey|ok|okay|so) )?(?:(?:vektor|tempo) )?(?:" +
            "how (?:was|did) (?:my day|today|the day)(?: go)?(?: today)?" +
            "|how did i do today" +
            "|what (?:did i (?:do|get done)|have i done) today" +
            "|τι (?:εκανα|εχω κανει) σημερα" +
            "|(?:(?:give|read|tell) me )?(?:a |my |the |today'?s )?(?:day|daily|evening|end of (?:the )?day) (?:recap|review|wrap ?up)" +
            "|recap(?: my day| the day| today)?" +
            "|wrap up (?:my day|the day|today)" +
            "|πωσ (?:πηγε|ηταν|κυλησε) (?:η μερα μου|η μερα|σημερα)(?: σημερα)?" +
            "|(?:κανε μου )?(?:ανακεφαλαιωση|απολογισμο|απολογισμοσ|συνοψη)(?: τησ ημερασ| τησ μερασ| για σημερα)?" +
            ")(?: please)?[.!?;]*$",
    )

    fun isRequest(text: String): Boolean = ASK.matches(normalize(text))

    fun title(greek: Boolean) = if (greek) "Η μέρα σας" else "Your day"

    fun build(entries: List<Entry>, now: LocalDateTime, greek: Boolean): Recap {
        val today = now.toLocalDate()
        val tomorrow = today.plusDays(1)
        val t = { x: java.time.LocalTime -> VoiceParser.fmtTime(x) }
        val agenda = Schedule.agenda(entries, today, today)

        val done = (agenda.timed + agenda.tasks).filter { it.isDoneOn(today) }
        // Appointments whose time has come (done or not): the ones you "had".
        val had = agenda.timed.filter { !LocalDateTime.of(today, it.time).isAfter(now) }
        val ahead = agenda.timed.filter { !it.isDoneOn(today) && LocalDateTime.of(today, it.time).isAfter(now) }
        val open = Wrap.openItems(entries, today)
        val openPromises = open.filter { it.entry.promise }
        val openTasks = open.filter { !it.entry.promise }

        val next = Schedule.agenda(entries, tomorrow, today)
        val tomorrowTimed = next.timed.filter { !it.isDoneOn(tomorrow) }
        val tomorrowPromises = next.tasks.filter { it.promise && !it.isDoneOn(tomorrow) }
        val tomorrowTasks = next.tasks.filter { !it.promise && !it.isDoneOn(tomorrow) }

        val s = mutableListOf<String>()
        // ---- looking back ----
        if (had.isEmpty() && done.isEmpty() && open.isEmpty()) {
            s += if (greek) "Ήσυχη μέρα: δεν είχατε τίποτα προγραμματισμένο." else "A quiet day: nothing was scheduled."
        } else {
            if (had.size == 1) s += if (greek) "Είχατε ένα ραντεβού: ${had[0].title}." else "You had one appointment: ${had[0].title}."
            else if (had.size > 1) s += if (greek) "Είχατε ${had.size} ραντεβού." else "You had ${had.size} appointments."
            if (done.isNotEmpty()) {
                s += if (greek) (if (done.size == 1) "Ολοκληρώσατε ένα: ${names(done, true)}." else "Ολοκληρώσατε ${done.size}: ${names(done, true)}.")
                else (if (done.size == 1) "You got one thing done: ${names(done, false)}." else "You got ${done.size} things done: ${names(done, false)}.")
            }
            if (openTasks.isEmpty() && openPromises.isEmpty()) {
                s += if (greek) "Δεν έμεινε τίποτα ανοιχτό." else "Nothing is left open."
            } else {
                if (openTasks.isNotEmpty()) {
                    val n = openTasks.map { it.entry }
                    s += if (greek) (if (n.size == 1) "Δεν έγινε ακόμα: ${names(n, true)}." else "Δεν έγιναν ακόμα: ${names(n, true)}.")
                    else "Not done yet: ${names(n, false)}."
                }
                if (openPromises.isNotEmpty()) {
                    val n = openPromises.map { it.entry }
                    s += if (greek) (if (n.size == 1) "Ανοιχτή υπόσχεση: ${names(n, true)}." else "Ανοιχτές υποσχέσεις: ${names(n, true)}.")
                    else (if (n.size == 1) "Open promise: ${names(n, false)}." else "Open promises: ${names(n, false)}.")
                }
            }
        }
        if (ahead.isNotEmpty()) {
            val e = ahead.first()
            val more = ahead.size - 1
            s += if (greek) "Έχετε ακόμα σήμερα: ${e.title} στις ${t(e.time!!)}" + (if (more > 0) " και $more ακόμα." else ".")
            else "Still ahead today: ${e.title} at ${t(e.time!!)}" + (if (more > 0) " and $more more." else ".")
        }

        // ---- tomorrow ----
        s += when {
            tomorrowTimed.isEmpty() -> if (greek) "Αύριο δεν έχετε ραντεβού." else "Tomorrow you have no appointments."
            tomorrowTimed.size == 1 -> tomorrowTimed[0].let {
                if (greek) "Αύριο έχετε ένα ραντεβού: ${it.title} στις ${t(it.time!!)}." else "Tomorrow you have one appointment: ${it.title} at ${t(it.time!!)}."
            }
            else -> tomorrowTimed[0].let {
                if (greek) "Αύριο έχετε ${tomorrowTimed.size} ραντεβού. Πρώτο: ${it.title} στις ${t(it.time!!)}."
                else "Tomorrow you have ${tomorrowTimed.size} appointments. First up: ${it.title} at ${t(it.time!!)}."
            }
        }
        if (tomorrowPromises.isNotEmpty()) {
            s += if (greek) "Υπόσχεση για αύριο: ${names(tomorrowPromises, true)}."
            else (if (tomorrowPromises.size == 1) "Promise due tomorrow: " else "Promises due tomorrow: ") + names(tomorrowPromises, false) + "."
        }
        if (tomorrowTasks.isNotEmpty()) {
            s += if (greek) (if (tomorrowTasks.size == 1) "Και μία εργασία." else "Και ${tomorrowTasks.size} εργασίες.")
            else (if (tomorrowTasks.size == 1) "Plus one task." else "Plus ${tomorrowTasks.size} tasks.")
        }

        // ---- offer to carry over (same as the end-of-day wrap; promises keep their deadline) ----
        val offerMove = openTasks.isNotEmpty()
        if (offerMove) {
            if (openPromises.isNotEmpty()) s += if (greek) "Οι υποσχέσεις κρατούν την προθεσμία τους." else "Promises keep their deadlines."
            s += if (greek) (if (openTasks.size == 1) "Να τη μεταφέρω για αύριο;" else "Να τις μεταφέρω για αύριο;")
            else (if (openTasks.size == 1) "Shall I move it to tomorrow?" else "Shall I move them to tomorrow?")
        }

        val lines = open.map { AnswerLine(it.date, null, it.entry.title, it.entry.id) } +
            ahead.map { AnswerLine(today, it.time, it.title, it.id) } +
            tomorrowTimed.map { AnswerLine(tomorrow, it.time, it.title, it.id) } +
            tomorrowPromises.map { AnswerLine(tomorrow, null, it.title, it.id) }
        return Recap(s.joinToString(" "), lines, offerMove)
    }

    private fun names(list: List<Entry>, greek: Boolean, max: Int = 3): String {
        val shown = list.take(max).map { it.title.trim().trimEnd('.') }
        val more = list.size - shown.size
        val and = if (greek) " και " else " and "
        return when {
            more > 0 -> shown.joinToString(", ") + (if (greek) " και $more ακόμα" else " and $more more")
            shown.size <= 1 -> shown.joinToString("")
            else -> shown.dropLast(1).joinToString(", ") + and + shown.last()
        }
    }

    private fun normalize(t: String): String =
        Normalizer.normalize(t.lowercase(Locale.ROOT).trim(), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace('ς', 'σ')
            .replace('’', '\'')
            .replace(Regex("[,:]"), "")
            .replace(Regex("\\s+"), " ")
}
