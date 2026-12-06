package com.tempo.planner.core

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/**
 * Commitment catcher: turns "I promised Maria the numbers by Thursday" or
 * «Υποσχέθηκα στη Μαρία να στείλω τα νούμερα μέχρι την Πέμπτη» into a promise
 * (a task due on the deadline, with a nudge the day before).
 *
 * Rule-based. Works on the accent-free, lower-case copy from [VoiceParser.normalize], which keeps
 * the same character positions as the original, so names and titles are cut from the original text.
 */
object Commitments {
    private const val B0 = "(?<![\\p{L}\\p{N}])"
    private const val B1 = "(?![\\p{L}\\p{N}])"

    private const val FILLERS = "(?:(?:hey|ok|okay|so|and|also|note|remember|note that|remember that|just so you know|tempo|λοιπον|και|σημειωσε οτι|θυμησου οτι|να ξερεισ)[ ,]+)*"

    // English: who-verbs take a person next; say-verbs need "I'd / I will" after them.
    private val EN = Regex("^$FILLERS(?:i(?: just| also| already)? (promised|owe|told|assured|said|committed|agreed)$B1)")
    // Greek
    private val GR = Regex("^$FILLERS(υποσχεθηκα|εχω υποσχεθει|δεσμευτηκα|χρωσταω|χρωστω|ειπα|ταξα|εταξα)$B1")
    // "Maria is expecting the numbers (from me) by Thursday"
    private val EXPECTING = Regex("^$FILLERS([\\p{L}'-]+(?: [\\p{L}'-]+)?) (?:is|are) (?:expecting|waiting for|waiting on) ")

    private val EN_VERB_START = setOf(
        "send", "call", "get", "give", "finish", "deliver", "prepare", "review", "check", "look", "update", "share",
        "email", "mail", "write", "draft", "sign", "pay", "book", "set", "sort", "fix", "find", "do", "make", "bring",
        "follow", "reply", "answer", "confirm", "talk", "speak", "meet", "organise", "organize", "arrange", "help",
        "introduce", "submit", "complete", "provide", "return", "forward", "ring", "text", "approve", "read",
    )
    private val NOT_PERSON_EN = setOf("that", "i", "i'd", "i'll", "i'm", "to", "myself", "him", "her", "them", "it", "we", "you", "a", "an", "the", "my", "our") + EN_VERB_START
    private val PRONOUN_OBJ = setOf("him", "her", "them")

    /** Phrases that end the "what" and start the deadline; removed from the title if left over. */
    private val DEADLINE_WORDS_EN = listOf("no later than", "by", "before", "until", "till", "due")
    private val DEADLINE_WORDS_GR = listOf("το αργοτερο", "μεχρι", "εωσ", "ωσ", "πριν", "για")

    const val DEADLINE_QUESTION = "By when?"

    /** Returns a [ParseResult] for a promise, or null if [input] is not one. */
    fun parse(input: String, now: LocalDateTime, taskReminderTime: LocalTime = FLEX_REMINDER_TIME): ParseResult? {
        val text = input.trim().trimEnd('.', '!')
        val n = VoiceParser.normalize(text)
        val greek = Assistant.isGreek(text)
        val found = (if (greek) grabGreek(text, n) else grabEnglish(text, n)) ?: return null
        var (person, what, article) = found
        what = what.trim()
        if (what.isBlank()) return null

        val p = VoiceParser.parse(what, now, -1, taskReminderTime)
        val hasDeadline = !p.dateImplicit || p.draft.time != null
        var title = stripDeadlineWords(p.draft.title, greek)
        if (title.isBlank() || title == "Reminder" || title == "Υπενθύμιση") return null
        if (person != null) {
            title = if (greek) "$title για ${article?.let { "$it " } ?: ""}$person" else "$title for $person"
        }
        val today = now.toLocalDate()
        val clar = mutableListOf<Clarification>()
        val date: LocalDate
        if (hasDeadline) {
            // "by Friday" said on a Friday means next Friday, not today: no need to ask.
            val sameDay = p.clarifications.firstOrNull { it.kind == Clarification.Kind.DATE && it.options.firstOrNull()?.date == today }
            date = sameDay?.options?.getOrNull(1)?.date ?: p.draft.date
            clar += p.clarifications.filter { it.kind == Clarification.Kind.DATE && it !== sameDay }
        } else {
            date = today.plusDays(1)
            clar += deadlineQuestion(today)
        }
        return ParseResult(
            draft = Draft(
                title = title, date = date, time = null, reminders = emptyList(), taskReminderTime = taskReminderTime,
                category = p.draft.category, promise = true, promisedTo = person,
            ),
            clarifications = clar,
            transcript = input.trim(),
            greek = greek,
            dateImplicit = !hasDeadline,
        )
    }

    /** "By when?" with a few likely answers; any spoken date is accepted too. */
    fun deadlineQuestion(today: LocalDate): Clarification {
        val fmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
        val tomorrow = today.plusDays(1)
        var friday = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.FRIDAY))
        if (friday <= tomorrow) friday = friday.plusWeeks(1)
        val monday = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY))
        val opts = listOf(
            ClarOption("Tomorrow (${tomorrow.format(fmt)})", date = tomorrow),
            ClarOption("End of week (${friday.format(fmt)})", date = friday),
            ClarOption("Next week (${monday.format(fmt)})", date = monday),
        ).distinctBy { it.date }
        return Clarification(Clarification.Kind.DATE, DEADLINE_QUESTION, opts, anyDate = true)
    }

    // ------------------------------------------------------------ typed promises (the "+ New promise" form)

    /** A blank promise for the form: due tomorrow, nudged at [reminderTime] the day before and on the day. */
    fun newDraft(today: LocalDate, reminderTime: LocalTime = FLEX_REMINDER_TIME): Draft =
        Draft(title = "", date = today.plusDays(1), time = null, taskReminderTime = reminderTime, promise = true)

    private val GREEK_ARTICLES = "(?:τη|την|το|τον|τους|τις|τα|στη|στην|στο|στον)"

    /**
     * The "what" of a promise title, without the "for Maria" / «για τη Μαρία» ending that names [person],
     * so the form can show the two apart. Titles that don't end with the person come back unchanged.
     */
    fun whatOf(title: String, person: String?): String {
        val who = person?.trim().orEmpty()
        if (who.isEmpty()) return title.trim()
        val q = Regex.escape(who)
        val en = Regex("(?i)\\s+for\\s+$q\\s*$")
        val gr = Regex("(?i)\\s+για(?:\\s+$GREEK_ARTICLES)?\\s+$q\\s*$")
        val stripped = title.trim().replace(en, "").replace(gr, "").trim()
        return stripped.ifEmpty { title.trim() }
    }

    /**
     * Title saved for a promise: "Send the numbers for Maria", or «Στείλε τα νούμερα για Μαρία» when the
     * "what" is in Greek. Safe to call again on a title that already ends with the person.
     */
    fun titleFor(what: String, person: String?): String {
        val w = what.trim()
        val who = person?.trim().orEmpty()
        if (who.isEmpty() || w.isEmpty()) return w
        if (whatOf(w, who) != w) return w
        return if (Assistant.isGreek(w)) "$w για $who" else "$w for $who"
    }

    /**
     * A promise draft ready to save: title joined with the person, a blank person cleared, no clock time.
     * When editing [original] without changing the what or the person, its title is kept as it was
     * (so a spoken «για τη Μαρία» keeps its article).
     */
    fun finish(d: Draft, original: Entry? = null): Draft {
        if (!d.promise) return d
        val who = d.promisedTo?.trim()?.ifEmpty { null }
        val unchanged = original != null && original.promise && original.promisedTo?.trim()?.ifEmpty { null } == who &&
            whatOf(original.title, original.promisedTo) == d.title.trim()
        val title = if (unchanged) original!!.title else titleFor(d.title, who)
        return d.copy(title = title, promisedTo = who, time = null, reminders = emptyList())
    }

    /** The same draft as the form shows it: "what" and "to whom" apart. */
    fun forForm(d: Draft): Draft = if (d.promise) d.copy(title = whatOf(d.title, d.promisedTo)) else d

    private data class Found(val person: String?, val what: String, val article: String?)

    // ------------------------------------------------------------ English
    private fun grabEnglish(text: String, n: String): Found? {
        EXPECTING.find(n)?.let { m ->
            val g = m.groups[1]!!
            val person = personName(text.substring(g.range.first, g.range.last + 1))
            if (person.lowercase() in setOf("i", "we", "it", "this", "that", "everyone", "nobody", "she", "he", "they", "who", "what")) return null
            val what = text.substring(m.range.last + 1).replace(Regex("(?i)\\bfrom me\\b"), " ")
            return Found(person, what, null)
        }
        val m = EN.find(n) ?: return null
        val verb = m.groupValues[1]
        var pos = m.range.last + 1
        fun rest() = n.substring(pos)
        fun skip(r: Regex): Boolean {
            val x = r.find(rest()) ?: return false
            pos += x.range.last + 1; return true
        }
        var person: String? = null
        val connector = Regex("^,? (?:that )?(?:i'?d|i would|i will|i'?ll|i'?m going to|i am going to|i'?d have|i was going to)$B1")
        when (verb) {
            "said", "committed", "agreed" -> {
                // "I said I'd …", "I committed to …", "I agreed to …", "I said to Maria I'd …"
                if (verb == "said" && Regex("^ to ([\\p{L}'-]+)").find(rest())?.let { it.groupValues[1] !in NOT_PERSON_EN } == true) {
                    skip(Regex("^ to "))
                    person = takePerson(text, n, pos)?.let { (name, end) -> pos = end; name }
                }
                val ok = skip(connector) || (verb != "said" && skip(Regex("^ to$B1")))
                if (!ok) return null
            }
            "told", "assured" -> {
                val tp = takePerson(text, n, pos) ?: return null
                person = tp.first; pos = tp.second
                if (!skip(connector)) return null
            }
            else -> { // promised, owe
                skip(Regex("^ to(?= )(?! (?:${EN_VERB_START.joinToString("|")})$B1)"))
                val tp = takePerson(text, n, pos)
                    // "I owe the summary to Maria": "the summary" is the thing, not the person
                    ?.takeUnless { it.first.startsWith("the ") && Regex("${B0}(?:to|for) \\p{Lu}").containsMatchIn(text.substring(it.second)) }
                if (tp != null) { person = tp.first; pos = tp.second }
                if (!skip(connector)) skip(Regex("^,? (?:that )?(?:to)$B1"))
            }
        }
        var what = text.substring(pos)
        if (person == null) {
            // "I promised to send the report to Maria by Friday"
            Regex("${B0}(?:to|for) (\\p{Lu}[\\p{L}'-]+(?: \\p{Lu}[\\p{L}'-]+)?)").find(what)?.let { pm ->
                person = pm.groupValues[1]
                what = what.removeRange(pm.range)
            }
        }
        if (person != null && person!!.lowercase() in PRONOUN_OBJ) person = null
        return Found(person, what, null)
    }

    /** A person right after [pos] in [n]: "Maria", "Maria Papadopoulou", "my boss", "the client". Returns (name, end). */
    private fun takePerson(text: String, n: String, pos: Int): Pair<String, Int>? {
        val r = Regex("^ ((?:my|the|our) [\\p{L}'-]+|[\\p{L}'-]+)")
        val m = r.find(n.substring(pos)) ?: return null
        val first = m.groupValues[1]
        if (first in NOT_PERSON_EN || first.split(" ").last() in setOf("numbers", "report", "deck", "proposal")) return null
        var end = pos + m.range.last + 1
        // a second capitalised word in the original: "Maria Papadopoulou"
        if (!first.contains(' ')) {
            Regex("^ (\\p{Lu}[\\p{L}'-]+)").find(text.substring(end))?.let { s ->
                if (s.groupValues[1].lowercase() !in NOT_PERSON_EN) end += s.range.last + 1
            }
        }
        val raw = text.substring(pos + 1, end)
        return personName(raw) to end
    }

    private fun personName(raw: String): String {
        val t = raw.trim()
        val lower = t.lowercase()
        if (lower.startsWith("my ") || lower.startsWith("the ") || lower.startsWith("our ")) return lower
        return t.split(" ").joinToString(" ") { it.replaceFirstChar { c -> c.titlecase() } }
    }

    // ------------------------------------------------------------ Greek
    private val GR_ART = mapOf("στον" to "τον", "στην" to "την", "στη" to "τη", "στο" to "το", "στουσ" to "τους", "στισ" to "τις")

    private fun grabGreek(text: String, n: String): Found? {
        val m = GR.find(n) ?: return null
        val verb = m.groupValues[1]
        var pos = m.range.last + 1
        var person: String? = null
        var article: String? = null
        // person: "στη Μαρία", "στον κύριο Παπαδόπουλο", "σε έναν πελάτη" (skipped)
        Regex("^ (στον|στην|στη|στο|στουσ|στισ|σε) ((?:κυριο|κυρια) )?(\\p{L}+)").find(n.substring(pos))?.let { pm ->
            val word = pm.groupValues[3]
            if (word in setOf("ενα", "εναν", "μια", "μενα", "σενα")) return@let
            article = GR_ART[pm.groupValues[1]]
            val start = pos + pm.groups[2].let { it?.range?.first ?: pm.groups[3]!!.range.first }
            var end = pos + pm.range.last + 1
            Regex("^ (\\p{Lu}\\p{L}+)").find(text.substring(end))?.let { s -> end += s.range.last + 1 }
            person = text.substring(start, end).trim().split(" ").joinToString(" ") { it.replaceFirstChar { c -> c.titlecase() } }
            pos = end
        }
        val connector = Regex("^,? (?:οτι |πωσ )?(?:θα|να)(?: (?:τησ|του|τουσ|σου|σασ|τον|την|τη|το|τα|τισ))?$B1")
        val hasConnector = Regex("^,? (?:οτι |πωσ )?(?:θα|να)$B1").containsMatchIn(n.substring(pos))
        if (verb == "ειπα" && (person == null || !hasConnector)) return null
        val cm = connector.find(n.substring(pos))
        if (cm != null) pos += cm.range.last + 1
        var what = text.substring(pos)
        if (person == null) {
            // "Υποσχέθηκα να στείλω τα νούμερα στη Μαρία μέχρι την Πέμπτη" / "χρωστάω τα νούμερα στον Γιώργο"
            val wn = VoiceParser.normalize(what)
            Regex("${B0}(στον|στην|στη|στο) (?=\\p{L})").findAll(wn).forEach { am ->
                val nameStart = am.range.last + 1
                val nm = Regex("^(\\p{Lu}\\p{L}+)").find(what.substring(nameStart)) ?: return@forEach
                if (person != null) return@forEach
                article = GR_ART[am.groupValues[1]]
                person = nm.groupValues[1]
                what = what.removeRange(am.range.first, nameStart + nm.range.last + 1)
            }
        }
        return Found(person, what, article)
    }

    // ------------------------------------------------------------ helpers
    private fun stripDeadlineWords(title: String, greek: Boolean): String {
        var s = title.trim()
        val words = if (greek) DEADLINE_WORDS_GR else DEADLINE_WORDS_EN
        var changed = true
        while (changed) {
            changed = false
            val n = VoiceParser.normalize(s)
            for (w in words) {
                if (n.endsWith(" $w")) { s = s.substring(0, s.length - w.length).trim().trimEnd(',', ' '); changed = true; break }
            }
        }
        return VoiceParser.cleanTitle(s)
    }

    // ------------------------------------------------------------ questions about promises
    private val QUERY = Regex(
        "^(?:hey |ok |okay |so )?(?:what did i promise|what have i promised|what do i owe|what promises|which promises|(?:show|list|read)(?: me)? (?:all )?(?:my |the )?(?:open )?promises|my (?:open )?promises|(?:any|open) promises|what am i on the hook for|τι υποσχεθηκα|τι εχω υποσχεθει|τι χρωσταω|τι χρωστω|ποιεσ ειναι οι υποσχεσεισ|(?:δειξε μου |πεσ μου )?(?:τισ |οι )?υποσχεσεισ μου|εκκρεμεισ υποσχεσεισ)",
    )

    fun isQuery(normalized: String) = QUERY.containsMatchIn(normalized)

    /** "What did I promise (Maria)?" → open promises, oldest deadline first. */
    fun answer(text: String, entries: List<Entry>, now: LocalDateTime, greek: Boolean): Reply.Answer {
        val n = VoiceParser.normalize(text.trim()).trimEnd('?', '.', '!', ';')
        val today = now.toLocalDate()
        val m = QUERY.find(n)
        val restWords = (if (m != null) n.substring(m.range.last + 1) else "")
            .split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 2 && it !in QUERY_STOP }.map { it.take(5) }
        var list = GamePlanner.openPromises(entries)
        if (restWords.isNotEmpty()) {
            list = list.filter { e ->
                val words = VoiceParser.normalize((e.promisedTo ?: "") + " " + e.title).split(Regex("[^\\p{L}\\p{N}]+")).map { it.take(5) }
                restWords.any { it in words }
            }
        }
        val title = if (greek) "Υποσχέσεις" else "Promises"
        if (list.isEmpty()) {
            return Reply.Answer(title, emptyList(), if (greek) "Δεν έχετε ανοιχτές υποσχέσεις." else "You have no open promises.")
        }
        val sb = StringBuilder()
        sb.append(
            if (greek) (if (list.size == 1) "Έχετε μία ανοιχτή υπόσχεση. " else "Έχετε ${list.size} ανοιχτές υποσχέσεις. ")
            else (if (list.size == 1) "You have one open promise. " else "You have ${list.size} open promises. "),
        )
        list.take(5).forEach { e -> sb.append(e.title.trimEnd('.')).append(", ").append(due(e.date, today, greek)).append(". ") }
        if (list.size > 5) sb.append(if (greek) "Και ${list.size - 5} ακόμα." else "And ${list.size - 5} more.")
        return Reply.Answer(title, list.map { AnswerLine(it.date, null, it.title, it.id) }, sb.toString().trim())
    }

    private val QUERY_STOP = setOf("for", "to", "the", "about", "with", "στον", "στην", "στη", "στο", "για", "τον", "την")

    /** "due Thursday", "overdue since Monday", «έως αύριο». */
    fun due(d: LocalDate, today: LocalDate, greek: Boolean): String {
        val el = Locale.forLanguageTag("el-GR")
        val day = when (d) {
            today -> if (greek) "σήμερα" else "today"
            today.plusDays(1) -> if (greek) "αύριο" else "tomorrow"
            today.minusDays(1) -> if (greek) "χθες" else "yesterday"
            else -> d.format(DateTimeFormatter.ofPattern("EEEE d MMMM", if (greek) el else Locale.ENGLISH))
        }
        return when {
            d.isBefore(today) -> if (greek) "εκπρόθεσμη από $day" else "overdue since $day"
            greek -> "έως $day"
            else -> "due $day"
        }
    }
}
