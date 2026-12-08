package com.tempo.planner.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.util.UUID

/** Which part of a repeating entry a cancel or a change is for. */
enum class SeriesScope { THIS, FOLLOWING, ALL }

/** What is being done to one occurrence of a repeating entry, waiting for "just this one, or all?". */
enum class SeriesAction { DELETE, MOVE }

/**
 * A cancel or move of one occurrence of a repeating entry that needs the scope first.
 * [moved] is the occurrence as it should become (MOVE only: its new date and time).
 */
data class SeriesAsk(
    val action: SeriesAction,
    val entry: Entry,
    val date: LocalDate,
    val moved: Entry? = null,
) {
    /** "This and the following" is only offered when there are earlier occurrences to keep. */
    val offerFollowing: Boolean get() = !Series.isFirst(entry, date)
}

/**
 * Cancelling or changing one occurrence of a repeat: just this one, this and the following ones, or all of them.
 * Everything here is pure: it returns the [Change] to store and the [Change] that undoes it.
 */
object Series {
    private const val B0 = "(?<![\\p{L}\\p{N}])"
    private const val B1 = "(?![\\p{L}\\p{N}])"

    data class Result(val change: Change, val undo: Change, val updated: Entry?)

    /** [occ] is the series' first occurrence, so "this and the following" means all of them. */
    fun isFirst(e: Entry, occ: LocalDate): Boolean {
        val first = e.nextOccurrence(e.date) ?: return true
        return !occ.isAfter(first)
    }

    fun effective(e: Entry, occ: LocalDate, scope: SeriesScope): SeriesScope =
        if (scope == SeriesScope.FOLLOWING && isFirst(e, occ)) SeriesScope.ALL else scope

    /** The series up to the day before [occ]; later skipped and done days are dropped. */
    fun endBefore(e: Entry, occ: LocalDate): Entry {
        val end = occ.minusDays(1)
        return e.copy(
            until = if (e.until != null && e.until.isBefore(end)) e.until else end,
            skippedDates = e.skippedDates.filter { it.isBefore(occ) }.toSet(),
            completedDates = e.completedDates.filter { it.isBefore(occ) }.toSet(),
        )
    }

    fun delete(e: Entry, occ: LocalDate, scope: SeriesScope): Result {
        val undo = Change(upserts = listOf(e))
        return when (effective(e, occ, scope)) {
            SeriesScope.THIS -> e.copy(skippedDates = e.skippedDates + occ).let { Result(Change(upserts = listOf(it)), undo, it) }
            SeriesScope.FOLLOWING -> endBefore(e, occ).let { Result(Change(upserts = listOf(it)), undo, it) }
            SeriesScope.ALL -> Result(Change(deletes = listOf(e.id)), undo, null)
        }
    }

    /**
     * Change the occurrence of [e] on [occ] into [edited] (same id as [e]; its date is where that occurrence goes).
     * THIS: that day becomes a one-off copy. FOLLOWING: the series ends the day before and a new series starts
     * from [edited]. ALL: the whole series takes the change; a new day shifts every occurrence by the same days.
     */
    fun change(e: Entry, occ: LocalDate, scope: SeriesScope, edited: Entry, newId: () -> String = { UUID.randomUUID().toString() }): Result {
        val undo = Change(upserts = listOf(e))
        val days = ChronoUnit.DAYS.between(occ, edited.date)
        return when (effective(e, occ, scope)) {
            SeriesScope.THIS -> {
                val single = edited.copy(
                    id = newId(), recurrence = Recurrence.NONE, weekDays = emptySet(), monthlyWeek = null,
                    skippedDates = emptySet(), until = null, createdAt = System.currentTimeMillis(),
                    completedDates = if (e.isDoneOn(occ)) setOf(edited.date) else emptySet(),
                )
                Result(
                    Change(upserts = listOf(e.copy(skippedDates = e.skippedDates + occ), single)),
                    Change(upserts = listOf(e), deletes = listOf(single.id)),
                    single,
                )
            }
            SeriesScope.FOLLOWING -> {
                val next = edited.copy(
                    id = newId(), createdAt = System.currentTimeMillis(),
                    weekDays = shiftedWeekDays(e, edited, days),
                    skippedDates = e.skippedDates.filter { !it.isBefore(occ) }.map { it.plusDays(days) }.toSet(),
                    completedDates = e.completedDates.filter { !it.isBefore(occ) }.map { it.plusDays(days) }.toSet(),
                    until = e.until?.plusDays(days),
                )
                Result(
                    Change(upserts = listOf(endBefore(e, occ), next)),
                    Change(upserts = listOf(e), deletes = listOf(next.id)),
                    next,
                )
            }
            SeriesScope.ALL -> {
                val all = edited.copy(
                    id = e.id,
                    date = e.date.plusDays(days),
                    weekDays = shiftedWeekDays(e, edited, days),
                    skippedDates = e.skippedDates.map { it.plusDays(days) }.toSet(),
                    completedDates = e.completedDates.map { it.plusDays(days) }.toSet(),
                    until = e.until?.plusDays(days),
                )
                Result(Change(upserts = listOf(all)), undo, all)
            }
        }
    }

    /** Weekly days chosen by hand move with the date ("Mon, Wed" moved a day later is "Tue, Thu"). */
    private fun shiftedWeekDays(e: Entry, edited: Entry, days: Long): Set<DayOfWeek> =
        if (edited.recurrence == Recurrence.WEEKLY && edited.weekDays == e.weekDays && days % 7 != 0L)
            edited.weekDays.map { it.plus(days) }.toSet()
        else edited.weekDays

    // ---------------- voice ----------------
    private val FOLLOWING_RE = Regex(
        "${B0}(?:(?:and|&) (?:all )?(?:the )?(?:following|next|future|later|after)(?: ones?)?|(?:all )?(?:the )?following(?: ones)?|(?:all )?(?:the )?future ones|" +
            "from (?:now|today|tomorrow|then|here|this one|that day|this day) on(?:wards)?|going forward|onwards|everything after|all after|after this|" +
            "και τα (?:επομενα|υπολοιπα|μετεπειτα)|και μετα|απο (?:εδω|τωρα|αυτο|σημερα|αυριο) και (?:περα|μετα|στο εξησ)|στο εξησ|τα επομενα|απο δω και περα)$B1",
    )
    private val THIS_STRONG = Regex(
        "${B0}(?:just|only) (?:this|that|the one|for (?:today|tomorrow)|today|tomorrow|once)|(?:this|that) (?:one|time) only|just once|only once|" +
            "μονο (?:αυτο|αυτη|αυτον|το σημερινο|το αυριανο|σημερα|αυριο|για σημερα|για αυριο|μια φορα|αυτη τη φορα|το συγκεκριμενο)$B1",
    )
    private val ALL_RE = Regex(
        "${B0}(?:all|every|everything|whole|entire|series|for good|altogether|completely|all of them|" +
            "ολα|ολεσ|ολουσ|ολη|ολο|ολοκληρη|ολοκληρο|καθε|για παντα|εντελωσ|σειρα)$B1",
    )
    private val THIS_WEAK = Regex("${B0}(?:this(?: one)?|that(?: one)?|the one|one|once|αυτο|αυτη|αυτον|ενα|μια)$B1")

    /** The answer to "just this one, or all of them?", or null when it isn't one. */
    fun answer(text: String): SeriesScope? {
        val n = VoiceParser.normalize(text.trim()).trimEnd('?', '.', '!', ';')
        if (n.split(Regex("\\s+")).size > 8) return null
        return when {
            FOLLOWING_RE.containsMatchIn(n) -> SeriesScope.FOLLOWING
            THIS_STRONG.containsMatchIn(n) -> SeriesScope.THIS
            ALL_RE.containsMatchIn(n) -> SeriesScope.ALL
            THIS_WEAK.containsMatchIn(n) -> SeriesScope.THIS
            else -> null
        }
    }

    private val CMD_FOLLOWING = Regex(
        "(?:,\\s*)?${B0}(?:and (?:all )?the following(?: ones)?|and all after|from (?:now|today|tomorrow|then) on(?:wards)?|going forward|" +
            "και τα επομενα|απο (?:εδω|τωρα|σημερα|αυριο) και (?:περα|μετα|στο εξησ)|στο εξησ|απο δω και περα)$B1",
    )
    private val CMD_THIS = Regex(
        "(?:,\\s*)?${B0}(?:just|only) (?:this|that) (?:one|time|once)|(?:this|that) (?:one|time) only|just (?:this )?once|only once|" +
            "μονο (?:αυτη τη φορα|αυτη|αυτο|αυτον|αυτη την φορα|μια φορα)$B1|" +
            // "just tomorrow", "only on Monday", "tomorrow only", «μόνο για αύριο», «αύριο μόνο»: the day stays in the command.
            "${B0}(?:just|only)(?: for| on)? (?=(?:tomorrow|today|tonight|(?:on |this |next )?(?:monday|tuesday|wednesday|thursday|friday|saturday|sunday))$B1)|" +
            "(?<=(?:tomorrow|today|tonight|day)) only$B1|" +
            "${B0}μονο(?: για)? (?=(?:αυριο|σημερα|αποψε|(?:την |τη |το )?(?:δευτερα|τριτη|τεταρτη|πεμπτη|παρασκευη|σαββατο|κυριακη))$B1)|(?<=(?:αυριο|σημερα|αποψε)) μονο$B1",
    )
    private val CMD_ALL = Regex(
        "(?:,\\s*)?${B0}(?:all of them|all (?:the )?(?:repeats|occurrences)|every one of them|the whole series|the entire series|for good|altogether|" +
            "ολεσ τισ επαναληψεισ|ολη τη σειρα|ολοκληρη τη σειρα|για παντα|εντελωσ)$B1",
    )

    /**
     * A scope said inside the command itself ("cancel the gym, just this once", «ακύρωσε το γυμναστήριο για πάντα»).
     * Returns the scope and the command with those words taken out.
     */
    fun inCommand(text: String): Pair<SeriesScope, String>? {
        val n = VoiceParser.normalize(text) // same length as text
        for ((re, scope) in listOf(CMD_FOLLOWING to SeriesScope.FOLLOWING, CMD_THIS to SeriesScope.THIS, CMD_ALL to SeriesScope.ALL)) {
            val m = re.find(n) ?: continue
            val rest = (text.substring(0, m.range.first) + " " + text.substring(m.range.last + 1)).replace(Regex("\\s+"), " ").trim().trimEnd(',')
            return scope to rest
        }
        return null
    }

    /** "Cancel just this one, this and the following ones, or all of them?" */
    fun question(ask: SeriesAsk, greek: Boolean): String {
        val t = ask.entry.title
        val following = ask.offerFollowing
        return when (ask.action) {
            SeriesAction.DELETE -> if (greek) {
                "«$t»: επαναλαμβάνεται. Να ακυρώσω μόνο αυτό" + (if (following) ", αυτό και τα επόμενα," else "") + " ή όλα;"
            } else {
                "$t repeats. Cancel just this one" + (if (following) ", this and the following ones," else "") + " or all of them?"
            }
            SeriesAction.MOVE -> if (greek) {
                "«$t»: επαναλαμβάνεται. Να μεταφέρω μόνο αυτό" + (if (following) ", αυτό και τα επόμενα," else "") + " ή όλα;"
            } else {
                "$t repeats. Move just this one" + (if (following) ", this and the following ones," else "") + " or all of them?"
            }
        }
    }

    /** Button labels, in the order THIS, FOLLOWING (when offered), ALL. */
    fun options(ask: SeriesAsk, greek: Boolean): List<Pair<SeriesScope, String>> = listOfNotNull(
        SeriesScope.THIS to (if (greek) "Μόνο αυτό" else "Just this one"),
        if (ask.offerFollowing) SeriesScope.FOLLOWING to (if (greek) "Αυτό και τα επόμενα" else "This and following") else null,
        SeriesScope.ALL to (if (greek) "Όλα" else "All of them"),
    )
}
