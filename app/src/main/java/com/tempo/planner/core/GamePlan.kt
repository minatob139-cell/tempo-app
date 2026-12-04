package com.tempo.planner.core

import java.time.LocalDateTime
import java.time.LocalTime

/** A free stretch of the day. [end] == the planner's day end means "free after [start]". */
data class FreeBlock(val start: LocalTime, val end: LocalTime) {
    val minutes: Long get() = java.time.Duration.between(start, end).toMinutes()
}

/** The spoken morning game plan, plus the rows shown with it. */
data class GamePlan(
    val speech: String,
    val lines: List<AnswerLine>,
    /** The meeting that matters most today (rule-based guess), if any. */
    val bigOne: Entry?,
    val free: List<FreeBlock>,
)

/**
 * Builds a short spoken plan for the day, in English or Greek, with simple rules only:
 * how many meetings, which one is the big one, where the free hours are, tasks and promises due.
 *
 * Entries have no end time, so each appointment is assumed to last [ASSUMED_MINUTES]
 * (or until the next one starts, if that is sooner).
 */
object GamePlanner {
    const val ASSUMED_MINUTES = 60L
    /** A gap shorter than this is not worth mentioning. */
    const val MIN_FREE_MINUTES = 60L
    val DAY_START: LocalTime = LocalTime.of(8, 0)
    val DAY_END: LocalTime = LocalTime.of(19, 0)

    /** Words that make a meeting "the big one" (normalised: lower case, no accents, final sigma = σ). */
    private val BIG_WORDS = listOf(
        "board", "review", "present", "pitch", "interview", "negotiat", "client", "customer", "investor",
        "ceo", "cfo", "coo", "budget", "quarterly", "qbr", "contract", "deal", "audit", "strategy", "offsite",
        "workshop", "demo", "launch", "kickoff", "kick-off", "steering", "forecast", "results", "tender", "bank",
        "συμβουλι", "παρουσιασ", "πελατ", "διαπραγματευσ", "συνεντευξ", "επενδυτ", "προυπολογισ", "συμβολαι",
        "συμφωνι", "ελεγχ", "στρατηγικ", "διοικησ", "αποτελεσματ", "διαγωνισμ", "τραπεζ",
    )

    fun bigScore(e: Entry): Int {
        val n = VoiceParser.normalize(e.title + " " + (e.notes ?: ""))
        val hits = BIG_WORDS.count { n.contains(it) }
        if (hits == 0) return 0
        return hits * 3 + (if (e.location != null) 1 else 0) + (if (e.category == Category.WORK) 1 else 0)
    }

    fun build(
        entries: List<Entry>,
        now: LocalDateTime,
        greek: Boolean,
        dayStart: LocalTime = DAY_START,
        dayEnd: LocalTime = DAY_END,
    ): GamePlan {
        val today = now.toLocalDate()
        val tomorrow = today.plusDays(1)
        val agenda = Schedule.agenda(entries, today, today)
        // Appointments that have not finished yet.
        val timed = agenda.timed.filter {
            !it.isDoneOn(today) && LocalDateTime.of(today, it.time).plusMinutes(ASSUMED_MINUTES).isAfter(now)
        }
        val open = agenda.tasks.filter { !it.isDoneOn(today) }
        val tasks = open.filter { !it.promise }
        val promisesToday = open.filter { it.promise }
        val overduePromises = agenda.carriedOver.filter { it.promise }
        val leftOver = agenda.carriedOver.filter { !it.promise }
        val promisesTomorrow = entries.filter { it.promise && !it.isTimed && it.occursOn(tomorrow) && !it.isDoneOn(tomorrow) }

        val big = timed.filter { bigScore(it) > 0 }
            .maxWithOrNull(compareBy<Entry> { bigScore(it) }.thenByDescending { it.time })
        val free = freeBlocks(timed.map { it.time!! }, now, dayStart, dayEnd)

        val lines = timed.map { AnswerLine(today, it.time, it.title, it.id) } +
            (promisesToday + tasks).map { AnswerLine(today, null, it.title, it.id) } +
            (overduePromises + leftOver).map { AnswerLine(it.date, null, it.title, it.id) } +
            promisesTomorrow.map { AnswerLine(tomorrow, null, it.title, it.id) }

        val s = mutableListOf<String>()
        val rest = now.hour >= 12
        val t = { x: LocalTime -> VoiceParser.fmtTime(x) }

        // ---- meetings ----
        val allWork = timed.all { it.category == Category.WORK }
        if (timed.isEmpty()) {
            if (open.isEmpty() && agenda.carriedOver.isEmpty() && promisesTomorrow.isEmpty()) {
                return GamePlan(
                    if (greek) (if (rest) "Δεν έχετε τίποτα άλλο για σήμερα." else "Δεν έχετε τίποτα προγραμματισμένο σήμερα. Απολαύστε τη μέρα.")
                    else (if (rest) "You have nothing else today." else "Nothing scheduled today. Enjoy it."),
                    emptyList(), null, free,
                )
            }
            s += if (greek) (if (rest) "Δεν έχετε άλλα ραντεβού σήμερα." else "Δεν έχετε ραντεβού σήμερα, η μέρα είναι δική σας.")
            else (if (rest) "No more meetings today." else "No meetings today, so the day is yours.")
        } else if (timed.size == 1) {
            val e = timed.first()
            s += if (greek) "${if (rest) "Για το υπόλοιπο της ημέρας" else "Σήμερα"} έχετε ένα ραντεβού: ${e.title} στις ${t(e.time!!)}."
            else "${if (rest) "For the rest of today" else "Today"} you have one ${if (allWork) "meeting" else "appointment"}: ${e.title} at ${t(e.time!!)}."
        } else {
            val first = timed.first().time!!
            val last = timed.last().time!!
            s += if (greek) "${if (rest) "Για το υπόλοιπο της ημέρας" else "Σήμερα"} έχετε ${timed.size} ραντεβού, από τις ${t(first)} έως τις ${t(last)}."
            else "${if (rest) "For the rest of today" else "Today"} you have ${timed.size} ${if (allWork) "meetings" else "appointments"}, from ${t(first)} to ${t(last)}."
            s += if (big != null) {
                if (greek) "Το σημαντικότερο: ${big.title} στις ${t(big.time!!)}." else "The big one is ${big.title} at ${t(big.time!!)}."
            } else {
                val e = timed.first()
                if (greek) "Πρώτο: ${e.title} στις ${t(e.time!!)}." else "First up: ${e.title} at ${t(e.time!!)}."
            }
        }

        // ---- free time (only worth saying when there are meetings) ----
        if (timed.isNotEmpty()) {
            if (free.isEmpty()) {
                s += if (greek) "Δεν έχετε ελεύθερη ώρα ανάμεσα στα ραντεβού." else "There's no free hour between meetings."
            } else {
                val parts = free.map { b ->
                    when {
                        b.end == dayEnd -> if (greek) "μετά τις ${t(b.start)}" else "after ${t(b.start)}"
                        else -> if (greek) "από τις ${t(b.start)} έως τις ${t(b.end)}" else "from ${t(b.start)} to ${t(b.end)}"
                    }
                }
                s += if (greek) "Είστε ελεύθερος ${parts.joinToString(" και ")}." else "You're free ${parts.joinToString(" and ")}."
            }
        }

        // ---- promises and tasks ----
        if (overduePromises.isNotEmpty()) {
            s += (if (greek) "Εκπρόθεσμη υπόσχεση: " else if (overduePromises.size == 1) "Overdue promise: " else "Overdue promises: ") +
                names(overduePromises, greek) + "."
        }
        if (promisesToday.isNotEmpty()) {
            s += (if (greek) "Υπόσχεση για σήμερα: " else if (promisesToday.size == 1) "Promise due today: " else "Promises due today: ") +
                names(promisesToday, greek) + "."
        }
        if (tasks.isNotEmpty()) {
            s += if (greek) "${count(tasks.size, "εργασία", "εργασίες", true)}: ${names(tasks, true)}."
            else "${count(tasks.size, "task", "tasks", false)}: ${names(tasks, false)}."
        }
        if (leftOver.isNotEmpty()) {
            s += if (greek) "${count(leftOver.size, "εργασία έμεινε", "εργασίες έμειναν", true)} από προηγούμενες μέρες."
            else "${count(leftOver.size, "task", "tasks", false)} left over from earlier days."
        }
        if (promisesTomorrow.isNotEmpty()) {
            s += (if (greek) "Για αύριο έχετε υποσχεθεί: " else "Due tomorrow: ") + names(promisesTomorrow, greek) + "."
        }
        return GamePlan(s.joinToString(" "), lines, big, free)
    }

    private fun count(n: Int, one: String, many: String, greek: Boolean): String =
        if (n == 1) (if (greek) "Μία $one" else "One $one") else "$n $many"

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

    /**
     * Gaps of at least [MIN_FREE_MINUTES] between [dayStart] (or now, if later) and [dayEnd],
     * assuming each appointment lasts [ASSUMED_MINUTES]. At most [max] gaps, longest first, then in time order.
     */
    fun freeBlocks(
        starts: List<LocalTime>,
        now: LocalDateTime,
        dayStart: LocalTime = DAY_START,
        dayEnd: LocalTime = DAY_END,
        max: Int = 2,
    ): List<FreeBlock> {
        val nowT = now.toLocalTime()
        // Round "now" up to the next quarter hour.
        val nowQ = if (nowT.isAfter(LocalTime.of(23, 44))) LocalTime.MAX else
            nowT.withSecond(0).withNano(0).let { t -> if (t.minute % 15 == 0) t else t.plusMinutes((15 - t.minute % 15).toLong()) }
        var cursor = if (nowQ.isAfter(dayStart)) nowQ else dayStart
        if (!cursor.isBefore(dayEnd)) return emptyList()
        val gaps = mutableListOf<FreeBlock>()
        for (st in starts.sorted()) {
            val endBusy = if (st.isAfter(LocalTime.of(22, 59))) LocalTime.MAX else st.plusMinutes(ASSUMED_MINUTES)
            if (st.isAfter(cursor)) {
                val gapEnd = if (st.isBefore(dayEnd)) st else dayEnd
                if (java.time.Duration.between(cursor, gapEnd).toMinutes() >= MIN_FREE_MINUTES) gaps += FreeBlock(cursor, gapEnd)
            }
            if (endBusy.isAfter(cursor)) cursor = endBusy
            if (!cursor.isBefore(dayEnd)) break
        }
        if (cursor.isBefore(dayEnd) && java.time.Duration.between(cursor, dayEnd).toMinutes() >= MIN_FREE_MINUTES) gaps += FreeBlock(cursor, dayEnd)
        return gaps.sortedByDescending { it.minutes }.take(max).sortedBy { it.start }
    }

    /** Open promises, oldest deadline first (overdue ones included). */
    fun openPromises(entries: List<Entry>): List<Entry> =
        entries.filter { it.promise && !it.isDoneOn(it.date) }.sortedWith(compareBy({ it.date }, { it.createdAt }))
}
