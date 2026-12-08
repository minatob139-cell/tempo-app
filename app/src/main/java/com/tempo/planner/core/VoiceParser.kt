package com.tempo.planner.core

import java.text.Normalizer
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** Editable result of a voice / quick-add command, shown to the user before saving. */
data class Draft(
    val title: String = "",
    val date: LocalDate = LocalDate.now(),
    val time: LocalTime? = null,
    val reminders: List<Int> = emptyList(),
    val taskReminderTime: LocalTime? = null,
    val recurrence: Recurrence = Recurrence.NONE,
    val weekDays: Set<DayOfWeek> = emptySet(),
    val monthlyWeek: Int? = null,
    val location: String? = null,
    val notes: String? = null,
    val category: Category = Category.WORK,
    val promise: Boolean = false,
    val promisedTo: String? = null,
    /** Early reminder N days before (birthdays and other personal dates). 0 = none. */
    val advanceDays: Int = 0,
) {
    fun toEntry(existing: Entry? = null): Entry {
        val base = existing ?: Entry(title = title, date = date)
        return base.copy(
            title = title.trim(),
            date = date,
            time = time,
            reminders = if (time != null) reminders.distinct().sortedDescending() else emptyList(),
            taskReminderTime = if (time == null) taskReminderTime else null,
            recurrence = recurrence,
            weekDays = if (recurrence == Recurrence.WEEKLY) weekDays else emptySet(),
            monthlyWeek = if (recurrence == Recurrence.MONTHLY) monthlyWeek else null,
            location = location?.trim()?.takeIf { it.isNotEmpty() },
            notes = notes?.trim()?.takeIf { it.isNotEmpty() },
            category = category,
            promise = promise,
            promisedTo = promisedTo?.trim()?.takeIf { it.isNotEmpty() },
            advanceDays = advanceDays.coerceAtLeast(0),
        )
    }

    companion object {
        fun from(e: Entry, occurrence: LocalDate? = null) = Draft(
            title = e.title, date = occurrence ?: e.date, time = e.time, reminders = e.reminders,
            taskReminderTime = e.taskReminderTime, recurrence = e.recurrence, weekDays = e.weekDays,
            monthlyWeek = e.monthlyWeek, location = e.location, notes = e.notes, category = e.category,
            promise = e.promise, promisedTo = e.promisedTo,
            advanceDays = e.advanceDays,
        )
    }
}

data class ClarOption(val label: String, val date: LocalDate? = null, val time: LocalTime? = null)

data class Clarification(
    val kind: Kind,
    val question: String,
    val options: List<ClarOption>,
    /** DATE only: any spoken date is a valid answer, not just the options (e.g. a promise's deadline). */
    val anyDate: Boolean = false,
    /** Spoken/Greek wording, when the generic Greek question would not fit. */
    val questionGreek: String? = null,
) {
    enum class Kind { DATE, TIME }
}

data class ParseResult(
    val draft: Draft,
    val clarifications: List<Clarification>,
    val transcript: String,
    val greek: Boolean,
    /** True when no date was spoken (so the date may roll to tomorrow once a time is chosen). */
    val dateImplicit: Boolean,
    /**
     * A repeat Vektor can't store yet ("every other Friday", "every 2 weeks", "until Christmas") was said.
     * The words stay in the title and the entry is never saved without the user seeing it.
     */
    val unsupportedRepeat: Boolean = false,
) {
    /** A spoken date and time, nothing ambiguous: safe to save without confirmation. */
    val isComplete: Boolean get() = clarifications.isEmpty() && draft.time != null && !dateImplicit && draft.title.isNotBlank() && !unsupportedRepeat

}

/**
 * Rule-based parser for English and Greek scheduling commands.
 * Works on an accent-stripped, lower-cased copy of the text that keeps the same character
 * positions as the original, so recognised phrases can be cut out of the original to form the title.
 */
object VoiceParser {

    private const val B0 = "(?<![\\p{L}\\p{N}])"
    private const val B1 = "(?![\\p{L}\\p{N}])"

    private fun rx(p: String) = Regex(p)

    // ---------- vocabularies (normalised: lower case, no accents, final sigma -> σ) ----------
    private val EN_NUM = linkedMapOf(
        "forty five" to 45, "forty-five" to 45, "fifteen" to 15, "twenty" to 20, "thirty" to 30,
        "forty" to 40, "sixty" to 60, "ninety" to 90, "eleven" to 11, "twelve" to 12, "one" to 1,
        "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7, "eight" to 8,
        "nine" to 9, "ten" to 10,
    )
    private val GR_NUM = linkedMapOf(
        "σαρανταπεντε" to 45, "δεκαπεντε" to 15, "τεσσερισ" to 4, "τεσσερα" to 4, "εικοσι" to 20,
        "τριαντα" to 30, "σαραντα" to 40, "εξηντα" to 60, "δωδεκα" to 12, "εντεκα" to 11,
        "εννεα" to 9, "εννια" to 9, "οχτω" to 8, "οκτω" to 8, "πεντε" to 5, "τρεισ" to 3,
        "τρια" to 3, "εφτα" to 7, "επτα" to 7, "δεκα" to 10, "μια" to 1, "ενα" to 1, "δυο" to 2,
        "εξι" to 6,
    )
    private val NUM_EN = "(\\d{1,3}|" + EN_NUM.keys.joinToString("|") + ")"
    private val NUM_GR = "(\\d{1,3}|" + GR_NUM.keys.joinToString("|") + ")"
    /** Non-capturing variant, for use inside another group. */
    private val NUMX_EN = "(?:\\d{1,3}|" + EN_NUM.keys.joinToString("|") + ")"

    private val EN_WD = linkedMapOf(
        "monday" to DayOfWeek.MONDAY, "tuesday" to DayOfWeek.TUESDAY, "wednesday" to DayOfWeek.WEDNESDAY,
        "thursday" to DayOfWeek.THURSDAY, "friday" to DayOfWeek.FRIDAY, "saturday" to DayOfWeek.SATURDAY,
        "sunday" to DayOfWeek.SUNDAY,
    )
    private val GR_WD = linkedMapOf(
        "δευτερα" to DayOfWeek.MONDAY, "τριτη" to DayOfWeek.TUESDAY, "τεταρτη" to DayOfWeek.WEDNESDAY,
        "πεμπτη" to DayOfWeek.THURSDAY, "παρασκευη" to DayOfWeek.FRIDAY, "σαββατο" to DayOfWeek.SATURDAY,
        "κυριακη" to DayOfWeek.SUNDAY,
    )
    private val WD_EN = "(" + EN_WD.keys.joinToString("|") + ")s?"
    private val WD_GR = "(" + GR_WD.keys.joinToString("|") + ")σ?"

    private val EN_MONTHS = listOf(
        "jan(?:uary)?", "feb(?:ruary)?", "mar(?:ch)?", "apr(?:il)?", "may", "june?", "july?",
        "aug(?:ust)?", "sep(?:t(?:ember)?)?", "oct(?:ober)?", "nov(?:ember)?", "dec(?:ember)?",
    )
    private val GR_MONTHS = listOf(
        "ιανουαρ\\p{L}*", "φεβρουαρ\\p{L}*", "μαρτ\\p{L}*", "απριλ\\p{L}*", "μαι\\p{L}*",
        "ιουν\\p{L}*", "ιουλ\\p{L}*", "αυγουστ\\p{L}*", "σεπτεμβρ\\p{L}*", "οκτωβρ\\p{L}*",
        "νοεμβρ\\p{L}*", "δεκεμβρ\\p{L}*",
    )
    private val MONTH_EN = "(" + EN_MONTHS.joinToString("|") { "(?:$it)" } + ")"
    private val MONTH_GR = "(" + GR_MONTHS.joinToString("|") { "(?:$it)" } + ")"

    private fun monthIndex(s: String, greek: Boolean): Int {
        val list = if (greek) GR_MONTHS else EN_MONTHS
        list.forEachIndexed { i, p -> if (Regex("^(?:$p)$").matches(s)) return i + 1 }
        return -1
    }

    private fun num(s: String?): Int? {
        if (s == null) return null
        s.toIntOrNull()?.let { return it }
        return EN_NUM[s] ?: GR_NUM[s]
    }

    /** Repeats the model can't hold yet: every other week, every N weeks/days/months, fortnightly. */
    private val UNSUPPORTED_REPEAT = Regex(
        "(?<![\\p{L}])(?:every other|every (?:second|2nd|2|two|3|three|4|four|6|six) (?:days?|weeks?|months?|years?)|" +
            "biweekly|bi-weekly|fortnightly|every fortnight|" +
            "καθε δευτερη|καθε δευτερο|καθε (?:2|δυο|3|τρεισ|15|δεκαπεντε) (?:μερεσ|ημερεσ|εβδομαδεσ|βδομαδεσ|μηνεσ)|ανα (?:2|δυο) (?:εβδομαδεσ|βδομαδεσ|μηνεσ))(?![\\p{L}])",
    )
    /** An end to a repeat ("until Christmas", «μέχρι τον Μάρτιο»), which isn't stored yet. */
    private val REPEAT_END = Regex("(?<![\\p{L}])(?:until|till|through|μεχρι|εωσ)(?![\\p{L}])")

    /** Activities that happen in the evening: a bare "at 8" with one of these means 20:00. */
    private val EVENING_WORDS = Regex(
        "(?<![\\p{L}])(?:dinner|supper|drinks|cocktails?|movies?|cinema|theat(?:re|er)|concert|opera|date night|" +
            "δειπνο|ποτο|ποτα|σινεμα|κινηματογραφ|θεατρο|συναυλια|ταβερνα)(?![\\p{L}])",
    )
    /** Activities that happen in the morning: a bare "at 7" with one of these means 07:00. */
    private val MORNING_WORDS = Regex("(?<![\\p{L}])(?:breakfast|πρωινο)(?![\\p{L}])")

    private val PERSONAL_WORDS = listOf(
        "dog", "walk", "gym", "run ", "doctor", "dentist", "mom", "mum", "dad", "kids", "school",
        "groceries", "shopping", "birthday", "dinner", "family", "wife", "husband", "pharmacy",
        "haircut", "yoga", "swim", "σκυλ", "βολτα", "γυμναστηρ", "γιατρ", "οδοντιατρ", "μαμα",
        "μπαμπα", "παιδια", "σχολει", "σουπερ", "ψωνια", "γενεθλια", "φαρμακει", "κουρειο",
        "γιογκα", "κολυμβ", "οικογενει",
    )

    // ---------- working buffer ----------
    private class Buf(val original: String) {
        val norm: String = buildString {
            for (c in original) {
                var n = Normalizer.normalize(c.toString(), Normalizer.Form.NFD)[0].lowercaseChar()
                if (n == 'ς') n = 'σ'
                if (n == '’' || n == '‘') n = '\''
                if (n == '\u00A0' || n == '\u202F' || n == '\u2007' || n == '\u2009') n = ' '
                append(n)
            }
        }
        private val live = CharArray(norm.length) { norm[it] }
        val text: String get() = String(live)

        fun find(r: Regex): MatchResult? = r.find(text)
        fun consume(range: IntRange) { for (i in range) if (i in live.indices) live[i] = ' ' }
        fun consume(m: MatchResult) = consume(m.range)
        fun remainingOriginal(): String =
            buildString { original.forEachIndexed { i, c -> append(if (live[i] == ' ' && norm[i] != ' ') ' ' else c) } }
    }

    private enum class DayPart { AM, PM }

    fun parse(
        input: String,
        now: LocalDateTime = LocalDateTime.now(),
        defaultReminder: Int = 15,
        taskReminderDefault: LocalTime = FLEX_REMINDER_TIME,
        /** Days of early warning for birthdays and other personal dates. */
        personalLeadDays: Int = PersonalDates.DEFAULT_LEAD_DAYS,
        /**
         * For a new entry: ask instead of guessing when "tomorrow" is said just after midnight,
         * or when the time has already passed. Off for edits, answers and queries, which read words literally.
         */
        askIfUnsure: Boolean = false,
    ): ParseResult {
        val text = input.trim()
        val b = Buf(text)
        val greek = text.any { it in 'Ͱ'..'Ͽ' || it in 'ἀ'..'῿' }
        val today = now.toLocalDate()
        val clar = mutableListOf<Clarification>()

        var date: LocalDate? = null
        var time: LocalTime? = null
        var dayPart: DayPart? = null
        /** "tonight", "at night", «το βράδυ», «απόψε»: 12 means midnight, 1-4 mean the small hours. */
        var night = false
        var saidTomorrow = false
        val reminders = mutableListOf<Int>()
        var recurrence = Recurrence.NONE
        var weekDays = emptySet<DayOfWeek>()
        var monthlyWeek: Int? = null
        var monthlyAnchor: DayOfWeek? = null
        var monthlyDay: Int? = null
        var location: String? = null

        // ---------- recurrence ----------
        run {
            val weekdaysAll = setOf(
                DayOfWeek.MONDAY, DayOfWeek.TUESDAY, DayOfWeek.WEDNESDAY, DayOfWeek.THURSDAY, DayOfWeek.FRIDAY,
            )
            val ordEn = mapOf("first" to 1, "1st" to 1, "second" to 2, "2nd" to 2, "third" to 3, "3rd" to 3, "fourth" to 4, "4th" to 4, "last" to -1)
            val ordGr = mapOf("πρωτη" to 1, "πρωτο" to 1, "δευτερη" to 2, "δευτερο" to 2, "τριτη" to 3, "τριτο" to 3, "τεταρτη" to 4, "τεταρτο" to 4, "τελευταια" to -1, "τελευταιο" to -1)
            b.find(rx("${B0}(?:on )?(?:the |every )?(first|1st|second|2nd|third|3rd|fourth|4th|last) $WD_EN(?: of (?:the |each |every )?month| (?:of )?every month| monthly)$B1"))?.let { m ->
                recurrence = Recurrence.MONTHLY; monthlyWeek = ordEn[m.groupValues[1]]
                monthlyAnchor = EN_WD[m.groupValues[2]]; b.consume(m); return@run
            }
            b.find(rx("${B0}(?:every|each) (first|1st|second|2nd|third|3rd|fourth|4th|last) $WD_EN$B1"))?.let { m ->
                recurrence = Recurrence.MONTHLY; monthlyWeek = ordEn[m.groupValues[1]]
                monthlyAnchor = EN_WD[m.groupValues[2]]; b.consume(m); return@run
            }
            b.find(rx("${B0}(?:καθε )?(πρωτη|πρωτο|δευτερη|δευτερο|τριτη|τριτο|τεταρτη|τεταρτο|τελευταια|τελευταιο) $WD_GR (?:του |καθε )?μηνα$B1|${B0}καθε (πρωτη|πρωτο|δευτερη|δευτερο|τριτη|τριτο|τεταρτη|τεταρτο|τελευταια|τελευταιο) $WD_GR$B1"))?.let { m ->
                val ord = m.groupValues[1].ifEmpty { m.groupValues[3] }
                val wd = m.groupValues[2].ifEmpty { m.groupValues[4] }
                recurrence = Recurrence.MONTHLY; monthlyWeek = ordGr[ord]
                monthlyAnchor = GR_WD[wd]; b.consume(m); return@run
            }
            b.find(rx("${B0}(?:on the |every )?(\\d{1,2})(?:st|nd|rd|th)? (?:of )?(?:every|each) month$B1|${B0}(?:every|each) month on the (\\d{1,2})(?:st|nd|rd|th)?$B1|${B0}(?:στισ )?(\\d{1,2}) καθε μηνα$B1|${B0}καθε (\\d{1,2}) (?:του )?μηνα$B1"))?.let { m ->
                val dom = (m.groupValues[1].ifEmpty { m.groupValues[2] }.ifEmpty { m.groupValues[3] }.ifEmpty { m.groupValues[4] }).toInt()
                recurrence = Recurrence.MONTHLY; monthlyDay = dom; b.consume(m); return@run
            }
            b.find(rx("${B0}(?:every year|each year|yearly|annually|once a year|καθε χρονο|καθε χρονια|καθε ετοσ|ετησια|μια φορα το χρονο)$B1"))
                ?.let { recurrence = Recurrence.YEARLY; b.consume(it); return@run }
            b.find(rx("${B0}(?:every month|each month|monthly|καθε μηνα|μηνιαια)$B1"))
                ?.let { recurrence = Recurrence.MONTHLY; b.consume(it); return@run }
            b.find(rx("${B0}(?:every|each|on) (?:weekday|working day|work day|business day)s?$B1|${B0}καθε εργασιμη(?: μερα)?$B1|${B0}τισ καθημερινεσ$B1"))
                ?.let { recurrence = Recurrence.WEEKLY; weekDays = weekdaysAll; b.consume(it); return@run }
            // "every weekend", «κάθε Σαββατοκύριακο» (before the weekdays: «Σαββατοκύριακο» starts with «Σάββατο»)
            b.find(rx("${B0}(?:every|each|on) weekends?$B1|${B0}καθε σαββατοκυριακο$B1|${B0}τα σαββατοκυριακα$B1"))?.let {
                recurrence = Recurrence.WEEKLY; weekDays = setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY); b.consume(it); return@run
            }
            b.find(rx("${B0}(?:every|each) ($WD_EN(?:\\s*(?:,|and|&)\\s*$WD_EN)*)"))?.let { m ->
                recurrence = Recurrence.WEEKLY
                weekDays = EN_WD.filterKeys { m.value.contains(it) }.values.toSet()
                b.consume(m); return@run
            }
            b.find(rx("${B0}καθε ($WD_GR(?:\\s*(?:,|και)\\s*$WD_GR)*)"))?.let { m ->
                recurrence = Recurrence.WEEKLY
                weekDays = GR_WD.filterKeys { m.value.contains(it) }.values.toSet()
                b.consume(m); return@run
            }
            b.find(rx("${B0}(?:every|each) (morning|evening|night)$B1|${B0}καθε (πρωι|βραδυ)$B1"))?.let { m ->
                recurrence = Recurrence.DAILY
                dayPart = if (m.value.contains("morning") || m.value.contains("πρωι")) DayPart.AM else DayPart.PM
                b.consume(m); return@run
            }
            b.find(rx("${B0}(?:every day|each day|daily|everyday|καθε μερα|καθε ημερα|καθημερινα)$B1"))
                ?.let { recurrence = Recurrence.DAILY; b.consume(it); return@run }
            b.find(rx("${B0}(?:every week|each week|weekly|καθε εβδομαδα|εβδομαδιαια)$B1"))
                ?.let { recurrence = Recurrence.WEEKLY; b.consume(it); return@run }
        }

        // ---------- reminder offsets (several allowed: "a day before and 30 minutes before") ----------
        val remindVerb = rx("${B0}(?:remind me|reminder|ping me|alert me|notify me|θυμισε μου|θυμησε μου|υπενθυμισε μου|υπενθυμιση|ειδοποιησε με)$B1")
        val wantsReminder = b.find(remindVerb) != null
        run {
            val before = "(?:before|beforehand|earlier|ahead|in advance|prior)"
            val lead = "(?:(?:and|also|plus) )?(?:(?:remind me|ping me|alert me|notify me|with a reminder|and) )?"
            val leadGr = "(?:(?:και|επισησ) )?(?:(?:θυμισε μου|θυμησε μου|υπενθυμισε μου|ειδοποιησε με) )?"
            val patterns: List<Pair<Regex, (MatchResult) -> Int>> = listOf(
                rx("${B0}$lead(?:an? )?hour and a half $before$B1") to { _ -> 90 },
                rx("${B0}$lead(?:a )?half an hour $before$B1") to { _ -> 30 },
                rx("${B0}$lead(?:a )?quarter of an hour $before$B1") to { _ -> 15 },
                rx("${B0}$lead(an|a|$NUMX_EN) (minutes?|mins?|hours?|hrs?|days?|weeks?) $before$B1") to { m ->
                    val n = if (m.groupValues[1] == "a" || m.groupValues[1] == "an") 1 else num(m.groupValues[1]) ?: 0
                    val u = m.groupValues[2]
                    n * when { u.startsWith("h") -> 60; u.startsWith("d") -> 1440; u.startsWith("w") -> 10080; else -> 1 }
                },
                rx("${B0}$leadGr(?:μια )?μιση ωρα (?:πριν|νωριτερα)$B1") to { _ -> 30 },
                rx("${B0}$leadGr(?:μιαμιση|μια και μιση) ωρα (?:πριν|νωριτερα)$B1") to { _ -> 90 },
                rx("${B0}$leadGr(?:ενα )?τεταρτο (?:πριν|νωριτερα)$B1") to { _ -> 15 },
                rx("${B0}$leadGr$NUM_GR (λεπτα|λεπτο|ωρεσ|ωρα|μερεσ|μερα|ημερεσ|ημερα|εβδομαδα|εβδομαδεσ) (?:πριν|νωριτερα)$B1") to { m ->
                    val n = num(m.groupValues[1]) ?: 0
                    val u = m.groupValues[2]
                    n * when { u.startsWith("ωρ") -> 60; u.startsWith("μερ") || u.startsWith("ημερ") -> 1440; u.startsWith("εβδ") -> 10080; else -> 1 }
                },
                rx("${B0}(?:the )?day before$B1|${B0}την προηγουμενη(?: μερα)?$B1") to { _ -> 1440 },
            )
            var found = true
            while (found) {
                found = false
                for ((r, f) in patterns) {
                    val m = b.find(r) ?: continue
                    reminders += f(m); b.consume(m); found = true; break
                }
            }
        }

        // ---------- relative time: "in 20 minutes" / "σε μιση ωρα" ----------
        run {
            b.find(rx("${B0}in half an hour$B1|${B0}σε μιση ωρα$B1"))?.let {
                val t = now.plusMinutes(30); date = t.toLocalDate(); time = t.toLocalTime().withSecond(0).withNano(0)
                b.consume(it); return@run
            }
            // "in a quarter of an hour", "in an hour and a half", «σε ένα τέταρτο», «σε μιάμιση ώρα»
            b.find(rx("${B0}in (?:a )?quarter of an hour$B1|${B0}σε (?:ενα )?τεταρτο$B1"))?.let {
                val t = now.plusMinutes(15); date = t.toLocalDate(); time = t.toLocalTime().withSecond(0).withNano(0)
                b.consume(it); return@run
            }
            b.find(rx("${B0}in (?:an|one) hour and a half$B1|${B0}σε μιαμιση ωρα$B1|${B0}σε μια ωρα και μιση$B1"))?.let {
                val t = now.plusMinutes(90); date = t.toLocalDate(); time = t.toLocalTime().withSecond(0).withNano(0)
                b.consume(it); return@run
            }
            b.find(rx("${B0}in (an|a|$NUMX_EN) (minutes?|mins?|hours?|hrs?)$B1"))?.let { m ->
                val n = if (m.groupValues[1] == "a" || m.groupValues[1] == "an") 1 else num(m.groupValues[1]) ?: 0
                val t = if (m.groupValues[2].startsWith("h")) now.plusHours(n.toLong()) else now.plusMinutes(n.toLong())
                date = t.toLocalDate(); time = t.toLocalTime().withSecond(0).withNano(0)
                b.consume(m); return@run
            }
            b.find(rx("${B0}σε $NUM_GR (λεπτα|λεπτο|ωρεσ|ωρα)$B1"))?.let { m ->
                val n = num(m.groupValues[1]) ?: 0
                val t = if (m.groupValues[2].startsWith("ωρ")) now.plusHours(n.toLong()) else now.plusMinutes(n.toLong())
                date = t.toLocalDate(); time = t.toLocalTime().withSecond(0).withNano(0)
                b.consume(m); return@run
            }
        }

        // ---------- dates ----------
        fun yearFor(month: Int, day: Int, year: String?): LocalDate? {
            val y = year?.toIntOrNull()?.let { if (it < 100) 2000 + it else it }
            return runCatching {
                if (y != null) LocalDate.of(y, month, day)
                else LocalDate.of(today.year, month, day).let { if (it.isBefore(today)) it.plusYears(1) else it }
            }.getOrNull()
        }
        run {
            if (date != null) return@run
            // 12 December / 12th of December / 12 Δεκεμβρίου
            b.find(rx("${B0}(?:on )?(?:the )?(\\d{1,2})(?:st|nd|rd|th)?(?: of)? $MONTH_EN(?: (\\d{4}))?$B1"))?.let { m ->
                yearFor(monthIndex(m.groupValues[2], false), m.groupValues[1].toInt(), m.groupValues[3].ifEmpty { null })
                    ?.let { date = it; b.consume(m); return@run }
            }
            b.find(rx("${B0}(?:on )?$MONTH_EN (?:the )?(\\d{1,2})(?:st|nd|rd|th)?(?:,? (\\d{4}))?$B1"))?.let { m ->
                yearFor(monthIndex(m.groupValues[1], false), m.groupValues[2].toInt(), m.groupValues[3].ifEmpty { null })
                    ?.let { date = it; b.consume(m); return@run }
            }
            b.find(rx("${B0}(?:(?:την|τη|στισ|στην|στη) )?(\\d{1,2}|${GR_NUM.keys.joinToString("|")}) $MONTH_GR(?: (\\d{4}))?$B1"))?.let { m ->
                val d = num(m.groupValues[1]) ?: 0
                yearFor(monthIndex(m.groupValues[2], true), d, m.groupValues[3].ifEmpty { null })
                    ?.let { date = it; b.consume(m); return@run }
            }
            // 12/12 or 12/12/2026 (day first)
            b.find(rx("${B0}(?:on |την |τη |στισ )?(\\d{1,2})/(\\d{1,2})(?:/(\\d{2,4}))?$B1"))?.let { m ->
                yearFor(m.groupValues[2].toInt(), m.groupValues[1].toInt(), m.groupValues[3].ifEmpty { null })
                    ?.let { date = it; b.consume(m); return@run }
            }
            // 12.12 or 12.12.2026, as dates are written in Greece. Not after "at"/«στις» (that's a time, "at 9.05"),
            // and the month must be 1-12, so "10.30" stays a time.
            b.find(rx("${B0}(?<!(?:at|by|around|from|στισ|στη|στην) )(?:on |την |τη )?(\\d{1,2})\\.(\\d{1,2})(?:\\.(\\d{2,4}))?$B1(?!\\s*(?:[ap]\\.?\\s?m|[πμ]\\.? ?μ|€|eur|euro|ευρω|%))"))?.let { m ->
                val month = m.groupValues[2].toInt()
                if (month !in 1..12) return@let
                yearFor(month, m.groupValues[1].toInt(), m.groupValues[3].ifEmpty { null })
                    ?.let { date = it; b.consume(m); return@run }
            }
            // relative words
            b.find(rx("${B0}(?:the )?day after tomorrow$B1|${B0}μεθαυριο$B1"))
                ?.let { date = today.plusDays(2); b.consume(it); return@run }
            b.find(rx("${B0}tomorrow$B1|${B0}αυριο$B1"))?.let { date = today.plusDays(1); saidTomorrow = true; b.consume(it); return@run }
            b.find(rx("${B0}tonight$B1|${B0}αποψε$B1"))?.let { date = today; dayPart = DayPart.PM; night = true; b.consume(it); return@run }
            b.find(rx("${B0}today$B1|${B0}σημερα$B1"))?.let { date = today; b.consume(it); return@run }
            b.find(rx("${B0}in (a|one|$NUMX_EN) (days?|weeks?)$B1"))?.let { m ->
                val n = if (m.groupValues[1] == "a") 1 else num(m.groupValues[1]) ?: 1
                date = if (m.groupValues[2].startsWith("w")) today.plusWeeks(n.toLong()) else today.plusDays(n.toLong())
                b.consume(m); return@run
            }
            b.find(rx("${B0}σε $NUM_GR (μερεσ|ημερεσ|μερα|ημερα|εβδομαδεσ|εβδομαδα)$B1"))?.let { m ->
                val n = num(m.groupValues[1]) ?: 1
                date = if (m.groupValues[2].startsWith("εβδ")) today.plusWeeks(n.toLong()) else today.plusDays(n.toLong())
                b.consume(m); return@run
            }
            b.find(rx("${B0}(?:this |the )?weekend$B1|${B0}(?:το |αυτο το )?σαββατοκυριακο$B1"))?.let {
                date = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY)); b.consume(it); return@run
            }
            b.find(rx("${B0}(?:by |at )?(?:the )?end of (?:the |this )?week$B1|${B0}(?:μεχρι )?το τελοσ τησ εβδομαδασ$B1"))?.let {
                date = today.with(TemporalAdjusters.nextOrSame(DayOfWeek.FRIDAY)); b.consume(it); return@run
            }
            b.find(rx("${B0}next week$B1|${B0}την (?:επομενη|αλλη|ερχομενη) εβδομαδα$B1"))?.let {
                date = today.with(TemporalAdjusters.next(DayOfWeek.MONDAY)); b.consume(it); return@run
            }
            // "on the 15th", «στις 15 του μήνα»: that day this month, or next month once it has passed
            b.find(rx("${B0}(?:on )?the (\\d{1,2})(?:st|nd|rd|th)$B1(?! (?:floor|time|round|place|step|try|attempt|option|one|of))|${B0}(?:στισ |την )?(\\d{1,2}) (?:του )?μηνα$B1"))?.let { m ->
                val dom = m.groupValues[1].ifEmpty { m.groupValues[2] }.toInt()
                val d = (0L..2L).firstNotNullOfOrNull { k ->
                    val ym = java.time.YearMonth.from(today).plusMonths(k)
                    if (dom > ym.lengthOfMonth()) null else ym.atDay(dom).takeIf { !it.isBefore(today) }
                }
                if (d != null) { date = d; b.consume(m); return@run }
            }
            // weekdays
            val en = b.find(rx("${B0}(?:(this coming|this|next|coming|on) )?$WD_EN$B1"))
            val gr = b.find(rx("${B0}(?:(αυτη την|αυτην την|αυτη τη|αυτο το|την επομενη|την αλλη|την ερχομενη|το επομενο|το αλλο|το ερχομενο|την|τη|το) )?$WD_GR$B1"))
            val m = en ?: gr ?: return@run
            val dow = (if (m === en) EN_WD[m.groupValues[2]] else GR_WD[m.groupValues[2]]) ?: return@run
            val mod = m.groupValues[1]
            val upcoming = today.with(TemporalAdjusters.next(dow)) // 1..7 days ahead
            val fmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
            when {
                mod == "next" || mod.contains("επομεν") || mod.contains("αλλη") || mod.contains("αλλο") -> {
                    val alt = upcoming.plusWeeks(1)
                    date = upcoming
                    clar += Clarification(
                        Clarification.Kind.DATE,
                        "Which ${dow.getDisplayName(TextStyle.FULL, Locale.ENGLISH)} do you mean?",
                        listOf(ClarOption(upcoming.format(fmt), date = upcoming), ClarOption(alt.format(fmt), date = alt)),
                    )
                }
                mod.startsWith("this") || mod.startsWith("αυτ") || mod == "coming" || mod.contains("ερχομεν") ->
                    date = today.with(TemporalAdjusters.nextOrSame(dow))
                today.dayOfWeek == dow && recurrence == Recurrence.NONE -> {
                    date = today
                    clar += Clarification(
                        Clarification.Kind.DATE,
                        "Today or next ${dow.getDisplayName(TextStyle.FULL, Locale.ENGLISH)}?",
                        listOf(ClarOption("Today (${today.format(fmt)})", date = today), ClarOption(upcoming.format(fmt), date = upcoming)),
                    )
                }
                else -> date = if (today.dayOfWeek == dow) today else upcoming
            }
            b.consume(m)
        }

        // ---------- time of day ----------
        var hour: Int? = null
        var minute = 0
        var explicitAmPm: DayPart? = null
        fun grMinutes(sign: String, part: String, h: Int) {
            val mins = when (part) { "" -> 0; "μιση" -> 30; "τεταρτο" -> 15; else -> num(part) ?: 0 }
            if (sign == "παρα") { hour = (h + 23) % 24; minute = 60 - mins } else { hour = h; minute = mins }
        }
        // a.m. / p.m. as speech recognisers write it: "pm", "p.m.", "P M", "p. m."
        val ampm = "(?:\\s*([ap])\\.?\\s?m(?:\\.|$B1))"
        // A day-part word right after a bare number: "3 in the afternoon", «3 το απόγευμα», «3 μ.μ.»
        val partAheadEn = "(?= (?:in the |this |at )?(?:morning|afternoon|evening|night)$B1| tonight$B1)"
        val partAheadGr = "(?= (?:το )?(?:πρωι|μεσημερι|απογευμα|βραδυ)$B1| ?[πμ]\\.? ?μ\\.?(?![\\p{L}])| τα ξημερωματα$B1)"
        run {
            if (time != null) return@run
            b.find(rx("${B0}(?:at |by |around )?(?:(?:12|twelve) )?(?:noon|midday)$B1|${B0}(?:στισ )?(?:12|δωδεκα) (?:το )?μεσημερι$B1"))?.let {
                hour = 12; explicitAmPm = DayPart.PM; b.consume(it); return@run
            }
            b.find(rx("${B0}(?:at |by |around )?(?:(?:12|twelve) )?midnight$B1|${B0}(?:στισ )?(?:12 |δωδεκα )?(?:τα )?μεσανυχτα$B1"))?.let {
                hour = 0; explicitAmPm = DayPart.AM; b.consume(it); return@run
            }
            // 15:30 / 3:30 pm / at 3.30 / 3.30 p.m. / 12:30. A bare "3.50" (no "at", no am/pm) is more
            // likely money ("pay 3.50 euros"), so it is only read as a time at the very end, if nothing else was said.
            val clockPrefix = "(?:at |by |around |from |στισ |στη |στην |γυρω στισ |κατα τισ )"
            b.find(rx("${B0}$clockPrefix?(\\d{1,2}):(\\d{2})(?!\\d)$ampm?|${B0}$clockPrefix(\\d{1,2})\\.(\\d{2})(?!\\d)$ampm?|${B0}(\\d{1,2})\\.(\\d{2})$ampm"))?.let { m ->
                val g = m.groupValues
                val (hs, ms, ap) = when {
                    g[1].isNotEmpty() -> Triple(g[1], g[2], g[3])
                    g[4].isNotEmpty() -> Triple(g[4], g[5], g[6])
                    else -> Triple(g[7], g[8], g[9])
                }
                val h = hs.toInt(); val mm = ms.toInt()
                // "25:00" or "9:75" is a mishearing: leave it out so the time is asked for instead of guessed.
                if (h > 24 || mm > 59) { b.consume(m); return@run }
                hour = h; minute = mm
                if (ap.isNotEmpty()) explicitAmPm = if (ap == "a") DayPart.AM else DayPart.PM
                b.consume(m); return@run
            }
            // 330 pm / 1230am (recognisers sometimes drop the colon)
            b.find(rx("${B0}(?:at |by |around |from )?(\\d{1,2})(\\d{2})$ampm"))?.let { m ->
                val h = m.groupValues[1].toInt(); val mm = m.groupValues[2].toInt()
                if (h !in 1..12 || mm > 59) return@let
                hour = h; minute = mm; explicitAmPm = if (m.groupValues[3] == "a") DayPart.AM else DayPart.PM
                b.consume(m); return@run
            }
            // half past three / quarter past / quarter to (before "7 pm", so "quarter to 7 pm" is 6:45 pm)
            b.find(rx("${B0}(?:at )?(half|quarter) (past|to) $NUM_EN(?:$ampm|$B1)"))?.let { m ->
                val h = num(m.groupValues[3]) ?: return@let
                if (m.groupValues[1] == "half") { hour = h; minute = 30 }
                else if (m.groupValues[2] == "past") { hour = h; minute = 15 }
                else { hour = (h + 11) % 12; if (hour == 0) hour = 12; minute = 45 }
                if (m.groupValues[4].isNotEmpty()) explicitAmPm = if (m.groupValues[4] == "a") DayPart.AM else DayPart.PM
                b.consume(m); return@run
            }
            // 3 pm / three p.m. / 3 thirty pm
            b.find(rx("${B0}(?:at |by |around |from )?$NUM_EN(?: (\\d{2}|thirty|fifteen|forty five|forty-five))?$ampm"))?.let { m ->
                val h = num(m.groupValues[1]) ?: return@let
                if (h !in 0..12) return@let
                hour = h; minute = num(m.groupValues[2].ifEmpty { null }) ?: 0
                explicitAmPm = if (m.groupValues[3] == "a") DayPart.AM else DayPart.PM
                b.consume(m); return@run
            }
            // 9 o'clock
            b.find(rx("${B0}(?:at |by |around )?$NUM_EN ?o'?\\s?clock$B1"))?.let { m ->
                hour = num(m.groupValues[1]); b.consume(m); return@run
            }
            // at 9 / at nine thirty / at 9 30
            b.find(rx("${B0}(?:at|by|around) $NUM_EN(?: (\\d{2}|thirty|fifteen|forty five|forty-five))?$B1(?! ?(?:minutes?|mins?|hours?|days?|%|percent))"))?.let { m ->
                val h = num(m.groupValues[1]) ?: return@let
                if (h > 23) return@let
                hour = h; minute = num(m.groupValues[2].ifEmpty { null }) ?: 0
                b.consume(m); return@run
            }
            // 3 in the afternoon / seven thirty in the evening (no "at")
            b.find(rx("${B0}$NUM_EN(?: (\\d{2}|thirty|fifteen|forty five|forty-five))?$partAheadEn"))?.let { m ->
                val h = num(m.groupValues[1]) ?: return@let
                if (h !in 1..12) return@let
                hour = h; minute = num(m.groupValues[2].ifEmpty { null }) ?: 0
                b.consume(m); return@run
            }
            // Greek: στις 9 / στις εννέα / στη μία, + και μισή / και τέταρτο / και 20 / παρά τέταρτο
            b.find(rx("${B0}(?:γυρω |κατα |περιπου )?(?:στισ|στη|στην|τισ) $NUM_GR(?: (και|παρα) (μιση|τεταρτο|$NUM_GR))?$B1(?! ?(?:λεπτα|ωρεσ|μερεσ))"))?.let { m ->
                val h = num(m.groupValues[1]) ?: return@let
                if (h > 24) return@let
                grMinutes(m.groupValues[2], m.groupValues[3], h)
                b.consume(m); return@run
            }
            // Greek without «στις»: «3 το απόγευμα», «τρεις μ.μ.», «10 και μισή το πρωί»
            b.find(rx("${B0}$NUM_GR(?: (και|παρα) (μιση|τεταρτο|$NUM_GR))?$partAheadGr"))?.let { m ->
                val h = num(m.groupValues[1]) ?: return@let
                if (h !in 1..12) return@let
                grMinutes(m.groupValues[2], m.groupValues[3], h)
                b.consume(m); return@run
            }
        }
        // Last resort: a bare "15.30" when no other time was said (and it isn't money).
        if (hour == null && time == null) {
            b.find(rx("${B0}(\\d{1,2})\\.(\\d{2})$B1(?!\\s*(?:€|eur|euro|ευρω|dollar|\\$|%|kg|km))"))?.let { m ->
                val h = m.groupValues[1].toInt(); val mm = m.groupValues[2].toInt()
                if (h <= 23 && mm <= 59) { hour = h; minute = mm; b.consume(m) }
            }
        }
        // day part words (after the time, e.g. "in the morning", "το πρωί", "π.μ.")
        run {
            // written a.m./p.m. in Greek count as explicit, like "pm"
            b.find(rx("${B0}π\\.? ?μ\\.?(?![\\p{L}])"))?.let {
                if (explicitAmPm == null) explicitAmPm = DayPart.AM
                b.consume(it); return@run
            }
            b.find(rx("${B0}μ\\.? ?μ\\.?(?![\\p{L}])"))?.let {
                if (explicitAmPm == null) explicitAmPm = DayPart.PM
                b.consume(it); return@run
            }
            b.find(rx("${B0}(?:in the |this )?morning$B1|${B0}(?:το )?πρωι$B1|${B0}τα ξημερωματα$B1"))?.let {
                dayPart = DayPart.AM; b.consume(it); return@run
            }
            b.find(rx("${B0}(?:at|in the) night$B1|${B0}(?:το )?βραδυ$B1"))?.let {
                dayPart = DayPart.PM; night = true; b.consume(it); return@run
            }
            // "tomorrow night" / "Friday night" (the day word is already taken, so look at the original)
            b.find(rx("${B0}night$B1"))?.let {
                val before = b.norm.substring(0, it.range.first).trimEnd()
                if (!Regex("(?:tomorrow|this|monday|tuesday|wednesday|thursday|friday|saturday|sunday)s?$").containsMatchIn(before)) return@let
                dayPart = DayPart.PM; night = true; b.consume(it); return@run
            }
            b.find(rx("${B0}(?:in the |this )?(afternoon|evening)$B1|${B0}(?:το )?απογευμα$B1"))?.let {
                dayPart = DayPart.PM; b.consume(it); return@run
            }
            b.find(rx("${B0}(?:το )?μεσημερι$B1|${B0}lunchtime$B1|${B0}at lunch$B1"))?.let {
                if (hour == null) { hour = 12 }
                dayPart = DayPart.PM; b.consume(it); return@run
            }
        }
        if (hour == null && dayPart != null && time == null) {
            // "tomorrow morning" without a clock time
            hour = if (dayPart == DayPart.AM) 9 else if (night) 21 else 18
        }
        hour?.let { h0 ->
            val h = h0.coerceIn(0, 23)
            val m = minute.coerceIn(0, 59)
            fun ask(q: String, qGr: String, a: LocalTime, aLabel: String, p: LocalTime, pLabel: String, guess: LocalTime): LocalTime {
                clar += Clarification(
                    Clarification.Kind.TIME, q,
                    listOf(ClarOption("${fmtTime(a)} ($aLabel)", time = a), ClarOption("${fmtTime(p)} ($pLabel)", time = p)),
                    questionGreek = qGr,
                )
                return guess
            }
            time = when {
                h >= 13 || h == 0 -> LocalTime.of(h, m)
                // Written "am"/"pm" (or π.μ./μ.μ.) always wins.
                explicitAmPm == DayPart.PM -> LocalTime.of(if (h == 12) 12 else h + 12, m)
                explicitAmPm == DayPart.AM -> LocalTime.of(if (h == 12) 0 else h, m)
                // "tonight at 12:30" / «12 το βράδυ» = just after midnight; "at 2 at night" = 02:00
                night && h == 12 -> LocalTime.of(0, m)
                night && h in 1..4 -> LocalTime.of(h, m)
                dayPart == DayPart.PM -> LocalTime.of(if (h == 12) 12 else h + 12, m)
                // "12:30 in the morning": people mean either, so ask rather than guess midnight.
                dayPart == DayPart.AM && h == 12 -> ask(
                    "Just after midnight or midday?", "Μετά τα μεσάνυχτα ή το μεσημέρι;",
                    LocalTime.of(0, m), "after midnight", LocalTime.of(12, m), "midday", LocalTime.of(12, m),
                )
                dayPart == DayPart.AM -> LocalTime.of(h, m)
                // A bare 12 is midday: nobody says "at 12:30" meaning half past midnight.
                h == 12 -> LocalTime.of(12, m)
                // "Dinner at 8", "drinks at 7": the activity says evening. "Breakfast at 7": morning.
                h in 5..11 && EVENING_WORDS.containsMatchIn(b.norm) -> LocalTime.of(h + 12, m)
                h in 5..11 && MORNING_WORDS.containsMatchIn(b.norm) -> LocalTime.of(h, m)
                // Business-day reading: 8-11 = morning, 1-4 = afternoon. Only 5-7 are truly ambiguous.
                h in 8..11 -> LocalTime.of(h, m)
                h in 1..4 -> LocalTime.of(h + 12, m)
                else -> ask(
                    "Morning or evening?", "Πρωί ή απόγευμα;",
                    LocalTime.of(h, m), "morning", LocalTime.of(h + 12, m), "afternoon/evening",
                    // working-hours guess until the user picks
                    if (h == 7) LocalTime.of(h, m) else LocalTime.of(h + 12, m),
                )
            }
        }

        // ---------- location ----------
        run {
            val stopEn = setOf("and", "with", "to", "for", "on", "at", "by", "about", "regarding", "remind", "re", "next", "this", "tomorrow", "today")
            val skipEn = setOf("morning", "afternoon", "evening", "night", "end", "weekend", "beginning", "moment", "latest", "same")
            b.find(rx("${B0}(?:at|in) the ([\\p{L}'-]+(?: [\\p{L}'-]+){0,3})"))?.let { m ->
                val words = m.groupValues[1].split(" ")
                if (words.first() in skipEn) return@let
                val kept = words.takeWhile { it !in stopEn }
                if (kept.isEmpty()) return@let
                val start = m.groups[1]!!.range.first
                val end = start + kept.joinToString(" ").length - 1
                location = text.substring(start, end + 1)
                b.consume(m.range.first..end); return@run
            }
            // "in Athens" / "at Visa HQ" — capitalised in the original transcript
            Regex("${B0}(?:at|in) (\\p{Lu}[\\p{L}'-]*(?: \\p{Lu}[\\p{L}'-]*){0,2})").find(b.remainingOriginal())?.let { m ->
                if (m.groupValues[1].lowercase() in setOf("monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday")) return@let
                location = m.groupValues[1]; b.consume(m.range); return@run
            }
            val stopGr = setOf("και", "να", "με", "για", "την", "τον", "το", "τη", "στισ", "σε", "οτι", "που")
            val skipGr = setOf("πρωι", "μεσημερι", "απογευμα", "βραδυ", "τηλεφωνο", "ωρα", "μεταξυ")
            // "στον Γιώργο" after a verb like τηλεφώνησε/στείλε is a person, not a place
            val talkVerb = rx("${B0}(?:τηλεφων|παρε τηλεφωνο|στειλ|πεσ|γραψ|μιλησ|ενημερωσ|απαντησ|email|mail)")
            if (b.find(talkVerb) != null) return@run
            b.find(rx("${B0}(?:στο|στη|στην|στα) (\\p{L}+(?: \\p{L}+){0,2})"))?.let { m ->
                val words = m.groupValues[1].split(" ")
                if (words.first() in skipGr || words.first() in stopGr) return@let
                val kept = words.takeWhile { it !in stopGr }
                if (kept.isEmpty()) return@let
                val start = m.groups[1]!!.range.first
                val end = start + kept.joinToString(" ").length - 1
                location = text.substring(start, end + 1)
                b.consume(m.range.first..end)
            }
        }

        // ---------- title ----------
        val title = cleanTitle(b.remainingOriginal()).ifEmpty { if (greek) "Υπενθύμιση" else "Reminder" }

        // ---------- defaults ----------
        val dateImplicit = date == null
        var d = date ?: today
        if (dateImplicit && time != null && !LocalDateTime.of(d, time).isAfter(now)) d = d.plusDays(1)
        val t0 = time
        val dayFmt = DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH)
        val dayFmtGr = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.forLanguageTag("el"))
        // "Friday night at 1" / "tonight at 12:30" = the small hours of the NEXT day
        // (but not when it's already the small hours: "tonight at 2" said at 00:50 means today).
        if (!dateImplicit && night && t0 != null && t0.hour < 5 && !(d == today && now.hour < 5)) d = d.plusDays(1)
        // Just after midnight, "tomorrow" often still means the day that has just started.
        if (askIfUnsure && saidTomorrow && now.hour < 5 && recurrence == Recurrence.NONE && d == today.plusDays(1) && clar.none { it.kind == Clarification.Kind.DATE } &&
            (t0 == null || LocalDateTime.of(today, t0).isAfter(now))
        ) {
            d = today
            clar += Clarification(
                Clarification.Kind.DATE,
                "It's after midnight. Do you mean today, ${today.format(dayFmt)}, or ${today.plusDays(1).format(dayFmt)}?",
                listOf(ClarOption("Today, ${today.format(dayFmt)}", date = today), ClarOption(today.plusDays(1).format(dayFmt), date = today.plusDays(1))),
                questionGreek = "Είναι μετά τα μεσάνυχτα. Εννοείτε σήμερα, ${today.format(dayFmtGr)}, ή ${today.plusDays(1).format(dayFmtGr)};",
            )
        }
        // Never save into the past without asking: "today at 9" said at 13:00, or a misheard a.m.
        if (askIfUnsure && !dateImplicit && t0 != null && recurrence == Recurrence.NONE && clar.isEmpty() &&
            LocalDateTime.of(d, t0).isBefore(now.withSecond(0).withNano(0))
        ) {
            val opts = mutableListOf<ClarOption>()
            if (explicitAmPm == null && t0.hour in 1..11 && LocalDateTime.of(d, t0.plusHours(12)).isAfter(now)) {
                opts += ClarOption("${fmtTime(t0.plusHours(12))} ${if (d == today) "today" else d.format(dayFmt)}", date = d, time = t0.plusHours(12))
            }
            val next = maxOf(d, today).let { if (LocalDateTime.of(it, t0).isAfter(now)) it else it.plusDays(1) }
            opts += ClarOption("${fmtTime(t0)} ${if (next == today.plusDays(1)) "tomorrow" else next.format(dayFmt)}", date = next, time = t0)
            opts += ClarOption("Keep ${fmtTime(t0)} ${if (d == today) "today" else d.format(dayFmt)} (already passed)", date = d, time = t0)
            clar += Clarification(
                Clarification.Kind.DATE,
                "${fmtTime(t0)} ${if (d == today) "today" else "on " + d.format(dayFmt)} has already passed. What did you mean?",
                opts,
                questionGreek = "Οι ${fmtTime(t0)} ${if (d == today) "σήμερα" else d.format(dayFmtGr)} έχουν ήδη περάσει. Τι εννοείτε;",
            )
        }
        if (recurrence == Recurrence.WEEKLY && weekDays.isNotEmpty() && d.dayOfWeek !in weekDays) {
            while (d.dayOfWeek !in weekDays) d = d.plusDays(1)
        }
        // monthly anchor: "every first Monday" -> start on the next such day
        if (recurrence == Recurrence.MONTHLY) {
            val anchor = monthlyAnchor
            val wk = monthlyWeek
            val dom = monthlyDay
            if (anchor != null && wk != null) {
                var c = d
                var guard = 0
                while (!(c.dayOfWeek == anchor && (if (wk == -1) c.plusDays(7).month != c.month else Entry.weekOfMonth(c) == wk)) && guard < 400) { c = c.plusDays(1); guard++ }
                d = c
            } else if (dom != null) {
                var c = d
                var guard = 0
                while (c.dayOfMonth != minOf(dom, c.lengthOfMonth()) && guard < 62) { c = c.plusDays(1); guard++ }
                d = c
            }
        }
        // Birthdays, name days, anniversaries: repeat every year, with an early reminder.
        val personalDate = PersonalDates.isPersonalDate(b.norm)
        if (personalDate && recurrence == Recurrence.NONE) recurrence = Recurrence.YEARLY
        // "3 days before" on a task (no time) becomes an early reminder on that day.
        var advanceDays = 0
        if (time == null && reminders.any { it >= 1440 }) {
            advanceDays = reminders.max() / 1440
            reminders.removeAll { it >= 1440 }
        } else if (personalDate && reminders.none { it >= 1440 }) {
            advanceDays = personalLeadDays.coerceAtLeast(0)
        }
        val finalReminders: List<Int> = when {
            time == null -> emptyList()
            reminders.isNotEmpty() -> reminders.distinct().sortedDescending()
            wantsReminder -> listOf(0)
            defaultReminder >= 0 -> listOf(defaultReminder)
            else -> emptyList()
        }
        val taskReminder: LocalTime? = if (time == null && (wantsReminder || reminders.isNotEmpty() || personalDate || advanceDays > 0)) taskReminderDefault else null

        val lowerAll = b.norm
        val category = if (personalDate || PERSONAL_WORDS.any { lowerAll.contains(it) }) Category.PERSONAL else Category.WORK

        val unsupported = UNSUPPORTED_REPEAT.containsMatchIn(b.norm) ||
            (recurrence != Recurrence.NONE && REPEAT_END.containsMatchIn(b.norm))

        return ParseResult(
            draft = Draft(
                title = title, date = d, time = time, reminders = finalReminders, taskReminderTime = taskReminder,
                recurrence = recurrence, weekDays = weekDays, monthlyWeek = monthlyWeek, location = location, category = category,
                advanceDays = advanceDays,
            ),
            clarifications = clar,
            transcript = text,
            greek = greek,
            dateImplicit = dateImplicit,
            unsupportedRepeat = unsupported,
        )
    }

    /** Apply a chosen clarification option to a draft. */
    fun apply(result: ParseResult, draft: Draft, option: ClarOption, now: LocalDateTime = LocalDateTime.now()): Draft {
        var d = draft
        option.date?.let { d = d.copy(date = it) }
        option.time?.let { t ->
            d = d.copy(time = t)
            if (result.dateImplicit) {
                val today = now.toLocalDate()
                d = d.copy(date = if (LocalDateTime.of(today, t).isAfter(now)) today else today.plusDays(1))
            }
        }
        return d
    }

    /** Lower-case, accent-free, final-sigma-folded copy (same length as the input). */
    fun normalize(s: String): String = norm(s)

    fun fmtTime(t: LocalTime): String = t.format(DateTimeFormatter.ofPattern("HH:mm"))

    // ---------- title cleanup ----------
    private val PREFIXES = listOf(
        // English
        "please", "hey", "ok", "okay", "can you", "could you", "would you", "i want to", "i need to", "i have to",
        "i must", "i have got", "i've got", "ive got", "i have", "make me", "book me", "set me up", "set me", "schedule me", "get me",
        "don't forget to", "dont forget to", "remember to", "remind me to", "remind me that",
        "remind me about", "remind me", "set a reminder to", "set a reminder for", "set a reminder", "set up",
        "schedule", "add", "create", "put", "book", "make", "new", "a task to", "a task for", "a task", "task to",
        "task", "a to-do to", "a todo to", "to-do", "todo", "a reminder to", "a reminder for", "a reminder",
        "reminder to", "reminder", "to", "a", "an", "for", "that",
        // Greek (normalised)
        "παρακαλω", "κλεισε μου", "βαλε μου",
        "κανε μου", "φτιαξε μου", "θυμισε μου να", "θυμισε μου οτι", "θυμισε μου για", "θυμισε μου", "θυμησε μου να",
        "θυμησε μου", "υπενθυμισε μου να", "υπενθυμισε μου", "προγραμματισε", "προσθεσε", "βαλε", "κλεισε",
        "φτιαξε", "καταχωρησε", "σημειωσε", "μια εργασια να", "μια εργασια για", "μια εργασια", "εργασια να",
        "εργασια", "μια υπενθυμιση να", "μια υπενθυμιση για", "μια υπενθυμιση", "υπενθυμιση να",
        "υπενθυμιση για", "υπενθυμιση", "πρεπει να", "εχω", "να", "ενα", "μια", "για",
    ).sortedByDescending { it.length }

    private val SUFFIXES = listOf(
        "and remind me", "remind me", "and", "please", "is", "will be", "ειναι", "for", "on", "at", "by", "with a reminder", "then",
        "και θυμισε μου", "θυμισε μου", "και", "παρακαλω", "στισ", "την", "τη", "το", "για", "σε",
    ).sortedByDescending { it.length }

    private fun norm(s: String) = buildString {
        for (c in s) {
            var n = Normalizer.normalize(c.toString(), Normalizer.Form.NFD)[0].lowercaseChar()
            if (n == 'ς') n = 'σ'
            if (n == '’') n = '\''
            append(n)
        }
    }

    fun cleanTitle(raw: String): String {
        var s = raw.replace(Regex("\\s+"), " ").trim().trim(',', '.', ';', ':', '!', '?', '-', ' ', '«', '»', '"')
        var changed = true
        while (changed && s.isNotEmpty()) {
            changed = false
            val n = norm(s)
            for (p in PREFIXES) {
                if (n.startsWith("$p ") || n == p) {
                    s = s.substring(p.length).trim().trimStart(',', '.', ':', ' ')
                    changed = true; break
                }
            }
            if (changed) continue
            val n2 = norm(s)
            for (p in SUFFIXES) {
                if (n2.endsWith(" $p") || n2 == p) {
                    s = s.substring(0, s.length - p.length).trim().trimEnd(',', '.', ':', ' ')
                    changed = true; break
                }
            }
            s = s.trim().trim(',', '.', ';', ':', '!', '?', '-', ' ', '«', '»', '"')
        }
        s = s.replace(Regex(" ([,.])"), "$1").replace(Regex(",\\s*,"), ",")
        return s.replaceFirstChar { it.titlecase() }
    }
}
