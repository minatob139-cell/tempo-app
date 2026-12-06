package com.tempo.planner.core

import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

// =====================================================================
// Birthdays, name days, anniversaries
// =====================================================================
object PersonalDates {
    const val DEFAULT_LEAD_DAYS = 3

    /** Words (accent-free, lower case) that make an entry a yearly personal date. */
    private val WORDS = listOf(
        "birthday", "bday", "b-day", "anniversary", "name day", "nameday",
        "γενεθλια", "γιορτη", "ονομαστικη εορτη", "επετειο",
    )

    fun isPersonalDate(normalized: String): Boolean = WORDS.any { normalized.contains(it) }

    fun isPersonalDate(e: Entry): Boolean =
        e.recurrence == Recurrence.YEARLY && isPersonalDate(VoiceParser.normalize(e.title))

    /** Yearly personal dates in the next [days] days (today included), soonest first. */
    fun upcoming(entries: List<Entry>, today: LocalDate, days: Int = 30): List<Pair<Entry, LocalDate>> =
        entries.filter { it.recurrence == Recurrence.YEARLY }
            .mapNotNull { e -> e.nextOccurrence(today)?.takeIf { !it.isAfter(today.plusDays(days.toLong() - 1)) }?.let { e to it } }
            .sortedBy { it.second }

    /** "In 3 days · Sat 12 Dec" / «Σε 3 μέρες · Σάβ 12 Δεκ» for an early reminder. */
    fun earlyText(date: LocalDate, today: LocalDate, greek: Boolean = false): String {
        val n = Duration.between(today.atStartOfDay(), date.atStartOfDay()).toDays()
        val fmt = DateTimeFormatter.ofPattern("EEE d MMM", if (greek) Locale.forLanguageTag("el-GR") else Locale.ENGLISH)
        val rel = when {
            n <= 0L -> if (greek) "Σήμερα" else "Today"
            n == 1L -> if (greek) "Αύριο" else "Tomorrow"
            else -> if (greek) "Σε $n μέρες" else "In $n days"
        }
        return if (n <= 0L) rel else "$rel · ${date.format(fmt)}"
    }
}

// =====================================================================
// End-of-day wrap: "What's still open?"
// =====================================================================
object Wrap {
    val DEFAULT_TIME: LocalTime = LocalTime.of(19, 0)

    /** One unfinished item and the day it was due. */
    data class Item(val entry: Entry, val date: LocalDate)

    /**
     * Tasks (no time) due today or carried over from earlier days and not done yet.
     * Repeating tasks are left out: they come back on their own.
     */
    fun openItems(entries: List<Entry>, today: LocalDate): List<Item> =
        entries.filter { !it.isTimed && it.recurrence == Recurrence.NONE && !it.date.isAfter(today) && !it.isDoneOn(it.date) }
            .sortedWith(compareBy({ it.date }, { it.createdAt }))
            .map { Item(it, it.date) }

    /** Items a bulk "move all to tomorrow" may move: promises keep their deadline. */
    fun movable(items: List<Item>): List<Item> = items.filter { !it.entry.promise }

    /** Move every open item except promises to tomorrow, with its undo. */
    fun moveAllToTomorrow(items: List<Item>, today: LocalDate): Pair<Change, Change> {
        val tomorrow = today.plusDays(1)
        val take = movable(items)
        val moved = take.map { it.entry.copy(date = tomorrow) }
        return Change(upserts = moved) to Change(upserts = take.map { it.entry })
    }

    /**
     * "Move all to tomorrow" pressed on a notification: moves only the items that notification listed
     * ([ids]), and only those still open and still due by [today]. Items added later, done meanwhile,
     * already moved, or promises are left alone.
     */
    fun moveListed(entries: List<Entry>, ids: Collection<String>, today: LocalDate): Pair<Change, Change> {
        val open = openItems(entries, today).filter { it.entry.id in ids.toSet() }
        return moveAllToTomorrow(open, today)
    }

    /**
     * Undo of a notification move: puts each entry back on its earlier date, unless it was changed
     * again since (no longer on [movedTo], or done there).
     */
    fun undoMove(entries: List<Entry>, before: Map<String, LocalDate>, movedTo: LocalDate): Change =
        Change(upserts = entries.filter { e ->
            val back = before[e.id]
            back != null && e.date == movedTo && !e.isTimed && e.recurrence == Recurrence.NONE && !e.isDoneOn(movedTo)
        }.map { it.copy(date = before.getValue(it.id)) })

    /**
     * The notification's "Move all to tomorrow" is about the day it was posted ([postedOn]). Tapped on a
     * later day (or with no date), it has expired: "tomorrow" would mean a different day.
     */
    fun isMoveExpired(postedOn: LocalDate?, today: LocalDate): Boolean = postedOn == null || postedOn != today

    /** How long until the next midnight in [zone]: the wrap notification is withdrawn then. */
    fun millisUntilMidnight(now: java.time.Instant, zone: java.time.ZoneId): Long {
        val midnight = now.atZone(zone).toLocalDate().plusDays(1).atStartOfDay(zone).toInstant()
        return java.time.Duration.between(now, midnight).toMillis().coerceAtLeast(1L)
    }

    fun title(greek: Boolean) = if (greek) "Τι έμεινε ανοιχτό;" else "What's still open?"

    /** Notification line: "3 open · Call the bank, Send the deck…". */
    fun summary(items: List<Item>, greek: Boolean): String {
        val names = items.take(3).joinToString(", ") { it.entry.title } + if (items.size > 3) "…" else ""
        return (if (greek) "${items.size} ανοιχτά · " else "${items.size} open · ") + names
    }

    /** Spoken: "You have 2 things still open: A and B. Shall I move them to tomorrow?" */
    fun speech(items: List<Item>, greek: Boolean): String {
        if (items.isEmpty()) return if (greek) "Όλα έγιναν για σήμερα. Μπράβο." else "Everything's done for today. Well done."
        val names = items.take(5).map { it.entry.title }
        val list = if (names.size == 1) names[0] else names.dropLast(1).joinToString(", ") + (if (greek) " και " else " and ") + names.last()
        val more = if (items.size > 5) (if (greek) " και ${items.size - 5} ακόμα" else " and ${items.size - 5} more") else ""
        val movable = movable(items).size
        val promises = items.size - movable
        return if (greek) {
            val n = if (items.size == 1) "Ένα πράγμα έμεινε ανοιχτό" else "${items.size} πράγματα έμειναν ανοιχτά"
            val keep = if (promises == 0) "" else if (promises == 1) " Η υπόσχεση κρατά την προθεσμία της." else " Οι υποσχέσεις κρατούν την προθεσμία τους."
            val ask = when {
                movable == 0 -> ""
                promises == 0 -> " Να τα μεταφέρω για αύριο;"
                movable == 1 -> " Να μεταφέρω την εργασία για αύριο;"
                else -> " Να μεταφέρω τις $movable εργασίες για αύριο;"
            }
            "$n: $list$more.$keep$ask"
        } else {
            val n = if (items.size == 1) "One thing is still open" else "${items.size} things are still open"
            val keep = if (promises == 0) "" else if (promises == 1) " The promise keeps its deadline." else " Promises keep their deadlines."
            val ask = when {
                movable == 0 -> ""
                promises == 0 -> " Shall I move ${if (items.size == 1) "it" else "them"} to tomorrow?"
                movable == 1 -> " Shall I move the task to tomorrow?"
                else -> " Shall I move the $movable tasks to tomorrow?"
            }
            "$n: $list$more.$keep$ask"
        }
    }

    fun movedSpeech(n: Int, greek: Boolean): String =
        if (greek) (if (n == 1) "Το μετέφερα για αύριο." else "Μετέφερα $n για αύριο.")
        else (if (n == 1) "Moved it to tomorrow." else "Moved $n items to tomorrow.")
}

// =====================================================================
// Quiet mode: silent during appointments and at night
// =====================================================================
data class QuietSettings(
    val duringAppointments: Boolean = false,
    val atNight: Boolean = false,
    val nightStart: LocalTime = LocalTime.of(22, 0),
    val nightEnd: LocalTime = LocalTime.of(7, 0),
    /** Appointments have no end time; count each as this long. */
    val appointmentMinutes: Int = 60,
)

object Quiet {
    enum class Reason { NIGHT, APPOINTMENT }

    fun isNight(t: LocalTime, start: LocalTime, end: LocalTime): Boolean = when {
        start == end -> false
        start < end -> !t.isBefore(start) && t.isBefore(end)
        else -> !t.isBefore(start) || t.isBefore(end) // crosses midnight, e.g. 22:00–07:00
    }

    /**
     * Why Vektor should stay silent at [now], or null to ring normally.
     * [exceptId]: the entry being announced; its own start never silences itself.
     */
    fun reason(now: LocalDateTime, entries: List<Entry>, s: QuietSettings, exceptId: String? = null): Reason? {
        if (s.atNight && isNight(now.toLocalTime(), s.nightStart, s.nightEnd)) return Reason.NIGHT
        if (s.duringAppointments && inAppointment(now, entries, s.appointmentMinutes, exceptId) != null) return Reason.APPOINTMENT
        return null
    }

    /** The appointment going on at [now] (started, and less than [minutes] ago), if any. */
    fun inAppointment(now: LocalDateTime, entries: List<Entry>, minutes: Int, exceptId: String? = null): Entry? {
        for (d in listOf(now.toLocalDate().minusDays(1), now.toLocalDate())) {
            entries.firstOrNull { e ->
                e.id != exceptId && e.time != null && e.occursOn(d) && !e.isDoneOn(d) &&
                    LocalDateTime.of(d, e.time).let { start -> !now.isBefore(start) && now.isBefore(start.plusMinutes(minutes.toLong())) }
            }?.let { return it }
        }
        return null
    }
}

// =====================================================================
// Cover screen "next move": countdown text
// =====================================================================
object Countdown {
    /** Big text and the small word under it, e.g. ("42:07", "min"), ("2 h 05", "to go"), ("Now", "started"). */
    data class Parts(val big: String, val small: String)

    fun parts(now: LocalDateTime, at: LocalDateTime, greek: Boolean = false, zone: java.time.ZoneId = java.time.ZoneId.systemDefault()): Parts {
        // Real elapsed time: wall-clock times are turned into instants, so a clock change in between counts correctly.
        val secs = Duration.between(now.atZone(zone).toInstant(), at.atZone(zone).toInstant()).seconds
        return when {
            secs <= 0 -> Parts(if (greek) "Τώρα" else "Now", if (greek) "ξεκίνησε" else "started")
            secs < 3600 -> Parts("%d:%02d".format(secs / 60, secs % 60), if (greek) "λεπτά" else "min")
            secs < 86400 -> {
                val m = (secs + 59) / 60 // round up so it never shows less time than is left
                Parts("${m / 60} h %02d".format(m % 60), if (greek) "ακόμα" else "to go")
            }
            else -> {
                val days = Duration.between(now.toLocalDate().atStartOfDay(), at.toLocalDate().atStartOfDay()).toDays()
                Parts(if (greek) "$days μέρες" else (if (days == 1L) "1 day" else "$days days"), if (greek) "ακόμα" else "to go")
            }
        }
    }

    /** How often the cover screen should refresh: every second in the last hour, else every 20 s. */
    fun tickMillis(now: LocalDateTime, at: LocalDateTime?): Long =
        if (at != null && Duration.between(now, at).seconds in 0..3600) 1000L else 20_000L
}
