package com.tempo.planner.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** A set of storage changes, reversible with [undo]. */
data class Change(val upserts: List<Entry> = emptyList(), val deletes: List<String> = emptyList())

data class AnswerLine(val date: LocalDate, val time: LocalTime?, val title: String, val entryId: String)

sealed interface Reply {
    val speech: String

    /** Create a new entry (show / auto-save the parsed draft). */
    data class Create(val parse: ParseResult, override val speech: String) : Reply

    /** Answer to a question about the schedule. */
    data class Answer(
        val title: String,
        val lines: List<AnswerLine>,
        override val speech: String,
        /** The speech ends with "Shall I move them to tomorrow?": a yes moves today's open tasks (as the end-of-day wrap). */
        val offerMove: Boolean = false,
    ) : Reply

    /** A change to existing entries (cancel / move / done), with its undo. */
    data class Act(val label: String, val change: Change, val undo: Change, override val speech: String) : Reply

    /** Cancel / move one day of a repeat: asks "just this one, or all of them?" before changing anything. */
    data class AskScope(val ask: SeriesAsk, override val speech: String) : Reply

    /** Understood as a question or action but nothing matched. */
    data class NotFound(
        override val speech: String,
        /** Several entries fit equally well: nothing was changed, the user is asked to say which. */
        val ambiguous: Boolean = false,
    ) : Reply
}

/**
 * The "Jarvis" layer: decides whether an utterance creates something, asks about the schedule,
 * or changes an existing entry — in English or Greek.
 */
object Assistant {
    private val EL: Locale = Locale.forLanguageTag("el-GR")
    private const val B0 = "(?<![\\p{L}\\p{N}])"
    private const val B1 = "(?![\\p{L}\\p{N}])"

    fun isGreek(s: String) = s.any { it in 'Ͱ'..'Ͽ' || it in 'ἀ'..'῿' }

    // ---------------- intents ----------------
    private val NEXT = Regex(
        "^(?:hey |ok |okay |and |so )?(?:tell me |πεσ μου |πειτε μου )?(?:what'?s next|whats next|what is next|what'?s coming up|what'?s my next|what is my next|when'?s my next|when is my next|(?:my )?next (?:meeting|appointment|event)$|τι ακολουθει|ποιο ειναι το επομενο|ποτε ειναι το επομενο|το επομενο ραντεβου|επομενο ραντεβου|τι εχω μετα)",
    )
    private val WEEK_Q = Regex("${B0}(this week|next week|my week|the week|αυτη την εβδομαδα|την επομενη εβδομαδα|την εβδομαδα|τη βδομαδα|αυτη τη βδομαδα)$B1")
    private val QUERY = Regex(
        "^(?:hey |ok |okay |tempo,? )?(?:tell me |πεσ μου |πειτε μου )?(what'?s my week|how'?s my week|what does my week look like|what do i have|what have i got|what'?s on|what is on|what'?s my day|how does my day look|how'?s my day|what'?s (?:today|tomorrow)|what is my schedule|what'?s my schedule|my schedule|my agenda|show (?:me )?my|brief me|give me (?:a |my )?(?:briefing|summary|rundown)|read my (?:day|schedule|agenda)|do i have anything|anything (?:on|for)|am i free|am i busy|τι εχω|τι προγραμμα εχω|το προγραμμα μου|πεσ μου το προγραμμα|ενημερωσε με|ειμαι ελευθερ|εχω κατι|εχω τιποτα|πωσ ειναι η μερα μου)",
    )
    private val GAME_PLAN = Regex("^(?:hey |ok |okay |so )?(?:(?:what'?s|what is|give me|read me) (?:my |the |today'?s )?(?:game ?plan|plan for (?:today|the day))|(?:my |today'?s )?game ?plan|brief me|morning brief(?:ing)?|plan my day|πλανο|το πλανο τησ ημερασ|ποιο ειναι το πλανο|τι πλανο εχουμε|ενημερωσε με)")
    private val FREE = Regex("^(?:hey |ok |okay )?(am i free|am i busy|ειμαι ελευθερ|εχω κατι)")
    private val DELETE = Regex("^(?:please )?(?:cancel|delete|remove|scrap|skip|ακυρωσε|διεγραψε|διαγραψε|σβησε|αφαιρεσε|παραλειψε)$B1")
    private val DONE = Regex("^(?:please )?(?:mark|check off|tick off|i did|i(?:'ve| have|ve)? (?:done|finished|completed)|(?:i'?m |i am )?(?:done|finished) with|ολοκληρωσε|τσεκαρε|εκανα|τελειωσα|ολοκληρωσα)$B1|^εγινε(?= (?:το|τα|η|ο|οι) )|${B0}(?:is |as |it'?s )?(?:done|completed|finished|ολοκληρωθηκε|ολοκληρωμεν\\p{L}*|εγινε)$")
    private val MOVE = Regex("^(?:please )?(?:move|reschedule|push back|push|postpone|shift|bring forward|change|μετεφερε|μεταφερε|μετακινησε|αλλαξε|μεταθεσε|μετεθεσε|πανε|πηγαινε)$B1")
    // End-of-day wrap: "what's still open?", "move everything to tomorrow"
    private val OPEN_Q = Regex(
        "^(?:hey |ok |okay |so )?(?:what'?s (?:still )?(?:open|left|pending|unfinished)|what is (?:still )?(?:open|left|pending)|what (?:did i|have i) not (?:do|done|finish)|what haven'?t i (?:done|finished)|what didn'?t i (?:do|finish|get done)|anything (?:still )?(?:open|left)|what do i have left|τι (?:εμεινε|μενει|εκκρεμει|δεν εκανα|εχω ακομα ανοιχτο)|τι ειναι (?:ακομα )?ανοιχτο|τι εκκρεμοτητεσ)",
    )
    private val MOVE_ALL = Regex(
        "^(?:please |ok |okay |yes,? )?(?:move|push|shift|carry|put|roll|μετεφερε|μεταφερε|μετακινησε|περασε|πασ|βαλε)$B1.*${B0}(?:everything|all|the rest|what'?s left|whatever'?s left|what'?s open|remaining|τα υπολοιπα|ολα|οτι εμεινε|τα ανοιχτα|οσα εμειναν)$B1.*${B0}(?:tomorrow|αυριο)$B1" +
            "|^(?:everything|all of it|the rest|ολα|τα υπολοιπα) (?:to|για) (?:tomorrow|αυριο)$",
    )
    // "Whose birthday is coming up?", «Ποιος έχει γενέθλια;»
    private val BDAY_Q = Regex(
        "^(?:hey |ok |okay )?(?:any |upcoming |next |whose |who'?s |who has (?:a )?|when'?s the next |when is the next |what are the |are there any |do i have any )[^.]*(?:birthday|anniversar|name ?day)" +
            "|(?:birthdays?|anniversaries|name ?days) (?:coming up|this month|soon)" +
            "|ποιοσ (?:εχει γενεθλια|γιορταζει)|εχει κανεισ (?:γενεθλια|γιορτη)|(?:γενεθλια|γιορτεσ) (?:ερχονται|αυτο το μηνα|συντομα)|(?:ποια|ποτε ειναι τα) επομενα γενεθλια",
    )
    private val SHIFT_DIR = Regex("${B0}(?:later|back|earlier|forward|αργοτερα|πιο αργα|νωριτερα|πιο νωρισ)$B1")
    private val SHIFT_START = Regex(
        "${B0}(?:(?:by|back|forward) )?(?:an?|one|two|three|half an?|a quarter of an|\\d+|μια|μιαμιση|μιση|ενα|δυο|τρεισ|τρια) ?(?:hours?|hrs?|minutes?|mins?|ωρα|ωρεσ|λεπτα|λεπτο|τεταρτο)$B1" +
            "|${B0}(?:back|forward|later|earlier|αργοτερα|νωριτερα|πιο αργα|πιο νωρισ)$B1",
    )
    private val YES = Regex("^(?:yes|yeah|yep|yup|sure|ok|okay|correct|right|do it|save|save it|go ahead|confirm|please do|ναι|ενταξει|σωστα|σωστο|αποθηκευσε|καν το|οκ|βεβαια|φυσικα)$B1")
    private val NO = Regex("^(?:no|nope|nah|cancel|stop|don'?t|wait|not now|οχι|ακυρο|ακυρωσε|σταματα|μην)$B1")

    fun isYes(text: String) = YES.containsMatchIn(VoiceParser.normalize(text.trim()))
    fun isNo(text: String) = NO.containsMatchIn(VoiceParser.normalize(text.trim()))

    fun interpret(
        text: String,
        entries: List<Entry>,
        now: LocalDateTime,
        defaultReminder: Int = 15,
        taskReminderTime: LocalTime = FLEX_REMINDER_TIME,
        personalLeadDays: Int = PersonalDates.DEFAULT_LEAD_DAYS,
    ): Reply {
        val n = VoiceParser.normalize(text.trim()).trimEnd('?', '.', '!', ';')
        val greek = isGreek(text)
        // Promises: "What did I promise Maria?" / "I promised Maria the numbers by Thursday"
        if (Commitments.isQuery(n)) return Commitments.answer(text, entries, now, greek)
        Commitments.parse(text, now, taskReminderTime)?.let { p ->
            val speech = if (p.clarifications.isNotEmpty()) ReadBack.question(p.clarifications.first(), greek)
            else ReadBack.summary(p.draft, now.toLocalDate(), greek)
            return Reply.Create(p, speech)
        }
        // Evening recap: "How was my day?" / «Πώς πήγε η μέρα μου;»
        if (DayRecap.isRequest(text)) {
            val r = DayRecap.build(entries, now, greek)
            return Reply.Answer(DayRecap.title(greek), r.lines, r.speech, offerMove = r.offerMove)
        }
        if (GAME_PLAN.containsMatchIn(n)) {
            val plan = GamePlanner.build(entries, now, greek)
            return Reply.Answer(if (greek) "Το πλάνο της ημέρας" else "Today's game plan", plan.lines, plan.speech)
        }
        when {
            MOVE_ALL.containsMatchIn(n) -> return moveAll(entries, now, greek)
            OPEN_Q.containsMatchIn(n) -> return stillOpen(entries, now, greek)
            BDAY_Q.containsMatchIn(n) -> return birthdays(entries, now, greek)
            NEXT.containsMatchIn(n) -> return next(entries, now, greek)
            FREE.containsMatchIn(n) -> return free(text, entries, now, greek)
            QUERY.containsMatchIn(n) -> return if (WEEK_Q.containsMatchIn(n)) week(n, entries, now, greek) else day(text, entries, now, greek)
        }
        val action = when {
            DELETE.containsMatchIn(n) -> Action.DELETE
            MOVE.containsMatchIn(n) -> Action.MOVE
            DONE.containsMatchIn(n) -> Action.DONE
            else -> null
        }
        val p = VoiceParser.parse(text, now, defaultReminder, taskReminderTime, personalLeadDays, askIfUnsure = true)
        if (action != null) {
            // "Cancel the gym, just this once" / «… για πάντα»: the scope is said already, no need to ask.
            // "Skip the gym tomorrow" / «Παράλειψε …» means just that one.
            val said = if (action == Action.DONE) null else Series.inCommand(text)
                ?: if (Regex("^(?:please )?(?:skip|παραλειψε)$B1").containsMatchIn(n)) SeriesScope.THIS to text else null
            val r = act(action, said?.second ?: text, entries, now, greek, said?.first)
            // "Change the oil tomorrow at 10" is a new entry, not an edit: for loose verbs, fall back to creating it.
            val loose = Regex("^(?:please )?(?:change|push|shift|bring forward|remove|skip|αλλαξε|αφαιρεσε|πανε|πηγαινε)$B1").containsMatchIn(n)
            val looksNew = loose && (p.draft.time != null || !p.dateImplicit) && r is Reply.NotFound && !r.ambiguous
            if (!looksNew) return r
        }
        val speech = if (p.clarifications.isNotEmpty()) ReadBack.question(p.clarifications.first(), greek)
        else ReadBack.summary(p.draft, now.toLocalDate(), greek)
        if (p.unsupportedRepeat && p.clarifications.isEmpty()) {
            val note = if (greek) "Δεν μπορώ ακόμα να το επαναλαμβάνω έτσι (π.χ. κάθε δεύτερη εβδομάδα ή μέχρι μια ημερομηνία). Ελέγξτε το πριν το αποθηκεύσετε. "
            else "I can't repeat it that way yet, like every other week or until a date. Please check it before saving. "
            return Reply.Create(p, note + speech)
        }
        return Reply.Create(p, speech)
    }

    // ---------------- questions ----------------
    private fun when_(d: LocalDate, today: LocalDate, greek: Boolean): String = when (d) {
        today -> if (greek) "σήμερα" else "today"
        today.plusDays(1) -> if (greek) "αύριο" else "tomorrow"
        else -> d.format(DateTimeFormatter.ofPattern("EEEE d MMMM", if (greek) EL else Locale.ENGLISH))
    }

    private fun next(entries: List<Entry>, now: LocalDateTime, greek: Boolean): Reply {
        val n = Schedule.nextAppointment(entries, now)
            ?: return Reply.Answer(if (greek) "Επόμενο" else "Next up", emptyList(),
                if (greek) "Δεν έχετε κάτι άλλο προγραμματισμένο." else "You have nothing else scheduled.")
        val (e, at) = n
        val loc = e.location?.let { if (greek) ", στο $it" else ", at $it" } ?: ""
        val speech = (if (greek) "Επόμενο: ${e.title}, ${when_(at.toLocalDate(), now.toLocalDate(), true)} στις " else
            "Next up: ${e.title}, ${when_(at.toLocalDate(), now.toLocalDate(), false)} at ") + VoiceParser.fmtTime(at.toLocalTime()) + loc + "."
        return Reply.Answer(if (greek) "Επόμενο" else "Next up", listOf(AnswerLine(at.toLocalDate(), e.time, e.title, e.id)), speech)
    }

    private fun day(text: String, entries: List<Entry>, now: LocalDateTime, greek: Boolean): Reply {
        val p = VoiceParser.parse(text, now)
        val today = now.toLocalDate()
        val day = if (p.dateImplicit) today else p.draft.date
        val a = Schedule.agenda(entries, day, today)
        val timed = a.timed.filter { !it.isDoneOn(day) && (day != today || !LocalDateTime.of(day, it.time).isBefore(now.minusMinutes(5))) }
        val tasks = a.tasks.filter { !it.isDoneOn(day) } + a.carriedOver
        val lines = timed.map { AnswerLine(day, it.time, it.title, it.id) } + tasks.map { AnswerLine(day, null, it.title, it.id) }
        val w = when_(day, today, greek)
        val title = w.replaceFirstChar { it.titlecase() }
        if (lines.isEmpty()) {
            val s = if (day == today) (if (greek) "Δεν έχετε τίποτα άλλο για σήμερα." else "You have nothing else today.")
            else (if (greek) "${title} δεν έχετε τίποτα προγραμματισμένο." else "${title} you have nothing scheduled.")
            return Reply.Answer(title, emptyList(), s)
        }
        val sb = StringBuilder()
        val rest = if (day == today) (if (greek) "Για το υπόλοιπο της ημέρας" else "For the rest of today") else title
        sb.append(rest).append(if (greek) " έχετε " else ", you have ").append(count(timed.size, tasks.size, greek)).append(". ")
        timed.take(5).forEach { sb.append(VoiceParser.fmtTime(it.time!!)).append(", ").append(it.title).append(". ") }
        if (timed.size > 5) sb.append(if (greek) "Και ${timed.size - 5} ακόμα. " else "And ${timed.size - 5} more. ")
        if (tasks.isNotEmpty()) {
            sb.append(if (greek) "Εργασίες: " else "Tasks: ").append(tasks.take(4).joinToString(", ") { it.title }).append(".")
        }
        return Reply.Answer(title, lines, sb.toString().trim())
    }

    private fun count(t: Int, k: Int, greek: Boolean): String {
        val parts = mutableListOf<String>()
        if (t > 0) parts += if (greek) "$t ${if (t == 1) "ραντεβού" else "ραντεβού"}" else "$t ${if (t == 1) "appointment" else "appointments"}"
        if (k > 0) parts += if (greek) "$k ${if (k == 1) "εργασία" else "εργασίες"}" else "$k ${if (k == 1) "task" else "tasks"}"
        return parts.joinToString(if (greek) " και " else " and ")
    }

    private fun week(n: String, entries: List<Entry>, now: LocalDateTime, greek: Boolean): Reply {
        val today = now.toLocalDate()
        val nextWeek = n.contains("next week") || n.contains("επομενη εβδομαδα")
        val start = if (nextWeek) today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)) else today
        val end = if (nextWeek) start.plusDays(6) else today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY))
        val lines = mutableListOf<AnswerLine>()
        var d = start
        while (!d.isAfter(end)) {
            val day = d
            Schedule.agenda(entries, day, today).timed.filter { !it.isDoneOn(day) }
                .forEach { lines += AnswerLine(day, it.time, it.title, it.id) }
            d = d.plusDays(1)
        }
        val title = if (greek) (if (nextWeek) "Επόμενη εβδομάδα" else "Αυτή την εβδομάδα") else (if (nextWeek) "Next week" else "This week")
        if (lines.isEmpty()) return Reply.Answer(title, emptyList(), if (greek) "$title δεν έχετε ραντεβού." else "$title you have no appointments.")
        val fmt = DateTimeFormatter.ofPattern("EEEE", if (greek) EL else Locale.ENGLISH)
        val sb = StringBuilder(title).append(if (greek) " έχετε " else " you have ").append(count(lines.size, 0, greek)).append(". ")
        lines.take(6).forEach { sb.append(it.date.format(fmt)).append(" ").append(VoiceParser.fmtTime(it.time!!)).append(", ").append(it.title).append(". ") }
        if (lines.size > 6) sb.append(if (greek) "Και ${lines.size - 6} ακόμα." else "And ${lines.size - 6} more.")
        return Reply.Answer(title, lines, sb.toString().trim())
    }

    private fun free(text: String, entries: List<Entry>, now: LocalDateTime, greek: Boolean): Reply {
        val p = VoiceParser.parse(text, now)
        val day = p.draft.date
        val t = p.draft.time ?: return day(text, entries, now, greek)
        val clash = Schedule.agenda(entries, day, now.toLocalDate()).timed.filter {
            val diff = java.time.Duration.between(LocalDateTime.of(day, it.time), LocalDateTime.of(day, t)).toMinutes()
            diff in -59..59
        }
        val w = when_(day, now.toLocalDate(), greek)
        return if (clash.isEmpty()) Reply.Answer(if (greek) "Διαθέσιμος" else "Free", emptyList(),
            if (greek) "Είστε ελεύθερος $w στις ${VoiceParser.fmtTime(t)}." else "You're free $w at ${VoiceParser.fmtTime(t)}.")
        else Reply.Answer(if (greek) "Κατειλημμένος" else "Busy", clash.map { AnswerLine(day, it.time, it.title, it.id) },
            (if (greek) "Έχετε " else "You have ") + clash.joinToString(if (greek) " και " else " and ") {
                "${it.title}" + (if (greek) " στις " else " at ") + VoiceParser.fmtTime(it.time!!)
            } + ".")
    }

    // ---------------- end-of-day wrap & personal dates ----------------
    private fun stillOpen(entries: List<Entry>, now: LocalDateTime, greek: Boolean): Reply {
        val items = Wrap.openItems(entries, now.toLocalDate())
        val lines = items.map { AnswerLine(it.date, null, it.entry.title, it.entry.id) }
        return Reply.Answer(Wrap.title(greek), lines, Wrap.speech(items, greek))
    }

    private fun moveAll(entries: List<Entry>, now: LocalDateTime, greek: Boolean): Reply {
        val items = Wrap.openItems(entries, now.toLocalDate())
        if (items.isEmpty()) return Reply.NotFound(if (greek) "Δεν έμεινε τίποτα ανοιχτό για σήμερα." else "Nothing is left open today.")
        if (Wrap.movable(items).isEmpty()) return Reply.NotFound(
            if (greek) "Έμειναν μόνο υποσχέσεις. Κρατούν την προθεσμία τους· άλλαξέ τες μία μία αν χρειάζεται."
            else "Only promises are left open. They keep their deadlines; change them one by one if needed.")
        val (change, undo) = Wrap.moveAllToTomorrow(items, now.toLocalDate())
        return Reply.Act(if (greek) "Για αύριο" else "Moved to tomorrow", change, undo, Wrap.movedSpeech(change.upserts.size, greek))
    }

    private fun birthdays(entries: List<Entry>, now: LocalDateTime, greek: Boolean): Reply {
        val today = now.toLocalDate()
        val list = PersonalDates.upcoming(entries, today, 30)
        val title = if (greek) "Επόμενες 30 μέρες" else "Next 30 days"
        if (list.isEmpty()) return Reply.Answer(title, emptyList(),
            if (greek) "Δεν υπάρχουν γενέθλια ή επέτειοι τις επόμενες 30 μέρες." else "No birthdays or anniversaries in the next 30 days.")
        val sb = StringBuilder()
        list.take(5).forEach { (e, d) -> sb.append(e.title).append(", ").append(when_(d, today, greek)).append(". ") }
        if (list.size > 5) sb.append(if (greek) "Και ${list.size - 5} ακόμα." else "And ${list.size - 5} more.")
        return Reply.Answer(title, list.map { (e, d) -> AnswerLine(d, null, e.title, e.id) }, sb.toString().trim())
    }

    // ---------------- actions ----------------
    private enum class Action { DELETE, MOVE, DONE }

    private val STOP = setOf(
        "the", "my", "a", "an", "with", "to", "for", "on", "at", "of", "and", "as", "please", "it", "that", "this", "is",
        "done", "complete", "completed", "finished", "meeting", "appointment", "event", "task", "reminder",
        "το", "τη", "την", "τον", "του", "τησ", "με", "για", "στο", "στη", "στην", "στον", "και", "ωσ", "ενα", "μια",
        "ραντεβου", "υπενθυμιση", "εργασια", "μου", "σαν", "οτι",
    )

    private fun tokens(s: String): Set<String> =
        VoiceParser.normalize(s).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 1 && it !in STOP }.map { stem(it) }.toSet()

    /** Crude stemming so "call"/"calls" and Greek case endings match. */
    private fun stem(w: String): String = if (w.length > 5) w.take(5) else w

    private data class Hit(val entry: Entry, val date: LocalDate, val score: Int, val named: Boolean = true)

    /** The one entry meant, or several equally likely ones (then nothing is changed and the user is asked). */
    private sealed interface Target {
        data class One(val hit: Hit) : Target
        data class Several(val hits: List<Hit>) : Target
    }

    private fun findTarget(target: String, entries: List<Entry>, now: LocalDateTime): Target? {
        val today = now.toLocalDate()
        val p = VoiceParser.parse(target, now)
        val spokenDate = if (p.dateImplicit) null else p.draft.date
        val spokenTime = p.draft.time
        val words = tokens(p.draft.title)
        val hits = mutableListOf<Hit>()
        for (e in entries) {
            val occ: LocalDate? = when {
                spokenDate != null -> spokenDate.takeIf { e.occursOn(it) }
                !e.isTimed && e.recurrence == Recurrence.NONE && e.date.isBefore(today) && !e.isDoneOn(e.date) -> e.date
                else -> e.nextOccurrence(today)?.takeIf { !it.isAfter(today.plusDays(90)) }
            }
            if (occ == null) continue
            val wordScore = (tokens(e.title) intersect words).size * 3
            val timeMatch = spokenTime != null && e.time == spokenTime
            var score = wordScore
            if (timeMatch) score += 4
            if (spokenDate != null) score += 1
            // A date alone ("cancel my meeting tomorrow") only counts when it points at a single entry.
            if (score > 0) hits += Hit(e, occ, score, named = wordScore > 0 || timeMatch)
        }
        val named = hits.filter { it.named }
        if (named.isEmpty()) return when (hits.size) {
            0 -> null
            1 -> Target.One(hits.single())
            else -> Target.Several(hits.sortedWith(compareBy<Hit> { it.date }.thenBy { it.entry.time ?: LocalTime.MAX }).take(3))
        }
        val sorted = named.sortedWith(compareByDescending<Hit> { it.score }.thenBy { it.date }.thenBy { it.entry.time ?: LocalTime.MAX })
        val top = sorted.filter { it.score == sorted.first().score }
        // "Delete the call" with "Call Maria" and "Call the bank": ask rather than pick one.
        // (Same title on different days, e.g. a copy, still takes the nearest one.)
        val titles = top.map { VoiceParser.normalize(it.entry.title).trim() }.toSet()
        return if (titles.size > 1) Target.Several(top.take(3)) else Target.One(sorted.first())
    }

    private fun act(action: Action, text: String, entries: List<Entry>, now: LocalDateTime, greek: Boolean, scope: SeriesScope? = null): Reply {
        val n = VoiceParser.normalize(text.trim())
        val verb = when (action) {
            Action.DELETE -> DELETE.find(n)
            Action.MOVE -> MOVE.find(n)
            Action.DONE -> DONE.find(n)
        }
        var rest = text.trim()
        // remove the leading verb (if the verb is at the start)
        if (verb != null && verb.range.first <= 7) rest = rest.substring(minOf(rest.length, verb.range.last + 1))
        // for "move X to Y", split target / destination
        var destination: String? = null
        /** "an hour later", «μισή ώρα νωρίτερα»: minutes to shift the time by. */
        var shift: Long? = null
        if (action == Action.MOVE) {
            val nr = VoiceParser.normalize(rest)
            val dir = SHIFT_DIR.find(nr)
            val amount = dir?.let { Clock.duration(nr) }
            if (dir != null && amount != null) {
                shift = (amount / 60L) * (if (Regex("earlier|forward|νωριτερα|νωρισ").containsMatchIn(dir.value)) -1 else 1)
                // The entry is named before the amount: "the dentist an hour later", "the dentist back an hour".
                SHIFT_START.findAll(nr).firstOrNull { it.range.first > 0 }?.let { rest = rest.substring(0, it.range.first) }
            } else {
                // "to" / «για» marks the destination even when a time follows it («... για την Παρασκευή στις 6»).
                val to = Regex("${B0}(to|until|till|για)$B1").findAll(nr).lastOrNull()
                if (to != null) {
                    destination = rest.substring(to.range.first)
                    rest = rest.substring(0, to.range.first)
                } else {
                    // Without one, «στις» / «την» / «σε» start it («Μετέφερε τον γιατρό τη Δευτέρα στις 5»): the earliest
                    // place where what comes before names one entry, else the last one.
                    val cuts = Regex("${B0}(στισ|στην|στη|την|τη|το|σε)$B1").findAll(nr).filter { it.range.first > 0 }.toList()
                    val cut = cuts.firstOrNull { findTarget(rest.substring(0, it.range.first), entries, now) is Target.One } ?: cuts.lastOrNull()
                    if (cut != null) {
                        destination = rest.substring(cut.range.first)
                        rest = rest.substring(0, cut.range.first)
                    }
                }
            }
        }
        if (action == Action.DONE) {
            rest = rest.replace(Regex("(?i)\\b(is |as |it'?s )?(done|completed|finished)\\b"), " ")
                .replace(Regex("(?i)(ολοκληρωμέν\\p{L}*|ολοκληρώθηκε|έγινε)"), " ")
        }
        val today = now.toLocalDate()
        val hit = when (val t = findTarget(rest, entries, now)) {
            null -> return Reply.NotFound(if (greek) "Δεν το βρήκα στο πρόγραμμά σας." else "I couldn't find that in your schedule.")
            is Target.Several -> {
                val names = t.hits.joinToString(if (greek) " ή " else " or ") { h ->
                    h.entry.title + " " + when_(h.date, today, greek) + (h.entry.time?.let { (if (greek) " στις " else " at ") + VoiceParser.fmtTime(it) } ?: "")
                }
                return Reply.NotFound(
                    if (greek) "Ποιο από αυτά εννοείτε: $names; Πείτε το ξανά με το όνομα." else "Which one do you mean: $names? Say it again with the name.",
                    ambiguous = true,
                )
            }
            is Target.One -> t.hit
        }
        val e = hit.entry
        val d = hit.date
        val at = (if (greek) " " else " ") + when_(d, today, greek) + (e.time?.let { (if (greek) " στις " else " at ") + VoiceParser.fmtTime(it) } ?: "")
        return when (action) {
            Action.DONE -> Reply.Act(
                if (greek) "Ολοκληρώθηκε" else "Done",
                Change(upserts = listOf(e.copy(completedDates = e.completedDates + d))),
                Change(upserts = listOf(e)),
                if (greek) "Έγινε. Σημείωσα ως ολοκληρωμένο: ${e.title}." else "Done. I marked ${e.title} as complete.",
            )
            Action.DELETE -> if (e.isRecurring) {
                val ask = SeriesAsk(SeriesAction.DELETE, e, d)
                if (scope == null) Reply.AskScope(ask, Series.question(ask, greek)) else applyScope(ask, scope, now, greek)
            } else Reply.Act(
                if (greek) "Ακυρώθηκε" else "Cancelled",
                Change(deletes = listOf(e.id)),
                Change(upserts = listOf(e)),
                if (greek) "Ακύρωσα: ${e.title},$at." else "I cancelled ${e.title},$at.",
            )
            Action.MOVE -> {
                var newDate = d
                var newTime = e.time
                if (shift != null && e.time != null) {
                    val at2 = LocalDateTime.of(d, e.time).plusMinutes(shift)
                    newDate = at2.toLocalDate(); newTime = at2.toLocalTime()
                } else {
                    val dest = destination ?: return Reply.NotFound(if (greek) "Για πότε να το μεταφέρω;" else "When should I move it to?")
                    var dp = VoiceParser.parse("x " + dest, now)
                    // "Move the dentist to 12": a bare number after "to" is a time.
                    if (dp.draft.time == null && dp.dateImplicit) {
                        Regex("^(?:to|until|till|για)\\s+(\\d{1,2}(?:[:.]\\d{2})?)$").find(VoiceParser.normalize(dest.trim()))?.let {
                            dp = VoiceParser.parse("x at " + it.groupValues[1], now)
                        }
                    }
                    newDate = if (dp.dateImplicit) d else dp.draft.date
                    newTime = dp.draft.time ?: e.time
                }
                if (newDate == d && newTime == e.time) return Reply.NotFound(if (greek) "Για πότε να το μεταφέρω;" else "When should I move it to?")
                if (e.isRecurring) {
                    val ask = SeriesAsk(SeriesAction.MOVE, e, d, moved = e.copy(date = newDate, time = newTime))
                    return if (scope == null) Reply.AskScope(ask, Series.question(ask, greek)) else applyScope(ask, scope, now, greek)
                }
                val moved = Change(upserts = listOf(e.copy(date = newDate, time = newTime)))
                val undo = Change(upserts = listOf(e))
                val to = when_(newDate, today, greek) + (newTime?.let { (if (greek) " στις " else " at ") + VoiceParser.fmtTime(it) } ?: "")
                Reply.Act(
                    if (greek) "Μεταφέρθηκε" else "Moved", moved, undo,
                    if (greek) "Μετέφερα ${e.title} για $to." else "I moved ${e.title} to $to.",
                )
            }
        }
    }

    /** Carry out a cancel / move of a repeat once its scope is known (by voice or a tap). */
    fun applyScope(ask: SeriesAsk, scope: SeriesScope, now: LocalDateTime, greek: Boolean): Reply.Act {
        val e = ask.entry
        val d = ask.date
        val today = now.toLocalDate()
        fun whenAt(day: LocalDate, t: LocalTime?) = when_(day, today, greek) + (t?.let { (if (greek) " στις " else " at ") + VoiceParser.fmtTime(it) } ?: "")
        val eff = Series.effective(e, d, scope)
        return when (ask.action) {
            SeriesAction.DELETE -> {
                val r = Series.delete(e, d, eff)
                val at = whenAt(d, e.time)
                Reply.Act(
                    if (greek) "Ακυρώθηκε" else "Cancelled", r.change, r.undo,
                    when (eff) {
                        SeriesScope.THIS -> if (greek) "Ακύρωσα: ${e.title}, $at. Οι υπόλοιπες επαναλήψεις μένουν." else "I cancelled ${e.title}, $at. The rest of the series stays."
                        SeriesScope.FOLLOWING -> if (greek) "Ακύρωσα: ${e.title}, από $at και μετά. Τα προηγούμενα μένουν." else "I cancelled ${e.title} from $at on. Earlier ones stay."
                        SeriesScope.ALL -> if (greek) "Διέγραψα όλες τις επαναλήψεις: ${e.title}." else "I deleted ${e.title}, all of it."
                    },
                )
            }
            SeriesAction.MOVE -> {
                val moved = ask.moved ?: e
                val r = Series.change(e, d, eff, moved)
                val to = whenAt(moved.date, moved.time)
                val next = r.updated?.nextOccurrence(today)
                Reply.Act(
                    if (greek) "Μεταφέρθηκε" else "Moved", r.change, r.undo,
                    when (eff) {
                        SeriesScope.THIS -> if (greek) "Μετέφερα ${e.title} για $to." else "I moved ${e.title} to $to."
                        SeriesScope.FOLLOWING -> if (greek) "Μετέφερα ${e.title} για $to, και τα επόμενα μαζί." else "I moved ${e.title} to $to, and the following ones with it."
                        SeriesScope.ALL -> {
                            val nx = next?.let { whenAt(it, r.updated?.time) }
                            if (greek) "Μετέφερα όλες τις επαναλήψεις: ${e.title}." + (nx?.let { " Η επόμενη: $it." } ?: "")
                            else "I moved every ${e.title}." + (nx?.let { " Next one: $it." } ?: "")
                        }
                    },
                )
            }
        }
    }

    // ---------------- follow-up answers ----------------
    /** Map a spoken answer ("the 15th", "evening", «το πρωί», "second one") to a clarification option. */
    fun resolve(answer: String, c: Clarification, now: LocalDateTime): ClarOption? {
        val n = VoiceParser.normalize(answer.trim())
        val opts = c.options
        if (opts.isEmpty()) return null
        when (c.kind) {
            Clarification.Kind.TIME -> {
                if (Regex("${B0}(morning|midnight|am|a\\.m|early|μεσανυχτα|πρωι|π\\.?μ|νωρισ)").containsMatchIn(n)) return opts.firstOrNull { (it.time?.hour ?: 0) < 12 }
                if (Regex("${B0}(evening|afternoon|midday|noon|night|pm|p\\.m|tonight|later|απογευμα|βραδυ|μ\\.?μ|αποψε|μεσημερι)").containsMatchIn(n)) return opts.firstOrNull { (it.time?.hour ?: 0) >= 12 }
                Regex("(\\d{1,2})").find(n)?.groupValues?.get(1)?.toIntOrNull()?.let { h -> opts.firstOrNull { it.time?.hour == h }?.let { return it } }
            }
            Clarification.Kind.DATE -> {
                // "That time has passed" offers times too: "8 in the evening" / "tomorrow" / "keep it"
                if (opts.any { it.time != null }) {
                    if (Regex("${B0}(keep|as it is|as is|leave it|κρατα|αφησ|ετσι)").containsMatchIn(n)) return opts.last()
                    if (Regex("${B0}(evening|afternoon|night|pm|p\\.m|tonight|απογευμα|βραδυ|μ\\.?μ|αποψε)").containsMatchIn(n) && !Regex("${B0}(tomorrow|αυριο)").containsMatchIn(n))
                        opts.firstOrNull { (it.time?.hour ?: 0) >= 12 && it.date == now.toLocalDate() }?.let { return it }
                    if (Regex("${B0}(tomorrow|αυριο)").containsMatchIn(n)) opts.firstOrNull { it.date == now.toLocalDate().plusDays(1) }?.let { return it }
                }
                if (c.anyDate) {
                    // A deadline: any spoken date works ("Thursday", "the 15th", "end of the week").
                    val p = VoiceParser.parse("x $answer", now)
                    if (!p.dateImplicit) return opts.firstOrNull { it.date == p.draft.date } ?: ClarOption(answer.trim(), date = p.draft.date)
                    Regex("${B0}(\\d{1,2})(?:st|nd|rd|th)?$B1").find(n)?.groupValues?.get(1)?.toIntOrNull()?.let { dd ->
                        val today = now.toLocalDate()
                        val d = runCatching { today.withDayOfMonth(dd) }.getOrNull()?.let { if (it.isBefore(today)) it.plusMonths(1) else it }
                        if (d != null) return ClarOption(answer.trim(), date = d)
                    }
                }
                Regex("(\\d{1,2})").find(n)?.groupValues?.get(1)?.toIntOrNull()?.let { dd -> opts.firstOrNull { it.date?.dayOfMonth == dd }?.let { return it } }
                if (Regex("${B0}(today|σημερα)").containsMatchIn(n)) opts.firstOrNull { it.date == now.toLocalDate() }?.let { return it }
                if (Regex("${B0}(second|later|the other|following|after|next week|the next one|δευτερ|αλλη|αλλο|επομενη εβδομαδα|μεθεπομεν|την αλλη|μετα)").containsMatchIn(n)) return opts.getOrNull(1)
                if (Regex("${B0}(first|this|sooner|earlier|upcoming|coming|this week|the first one|πρωτ|αυτη|αυτο|ερχομεν|πιο κοντα)").containsMatchIn(n)) return opts.getOrNull(0)
                val p = VoiceParser.parse("x $answer", now)
                if (!p.dateImplicit) opts.firstOrNull { it.date == p.draft.date }?.let { return it }
            }
        }
        if (Regex("${B0}(first|πρωτ)").containsMatchIn(n)) return opts.getOrNull(0)
        if (Regex("${B0}(second|δευτερ)").containsMatchIn(n)) return opts.getOrNull(1)
        return null
    }
}
