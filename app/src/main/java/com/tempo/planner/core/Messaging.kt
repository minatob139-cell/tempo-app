package com.tempo.planner.core

import java.time.LocalDateTime

/**
 * Voice messages: "text Maria I'm running late", «στείλε μήνυμα στη Μαρία ότι αργώ».
 *
 * Vektor always reads the message back and sends only after a yes (or a tap on Send).
 * Messages go out as SMS only: Vektor never hands them to another chat app or a web link.
 * Names match as in [Calling].
 */

data class MessageRequest(
    /** Everything after the verb: who and, usually, what ("Maria I'm running late"). */
    val rest: String,
    /** Set when the words said where the name ends ("Maria that I'm late", «στη Μαρία ότι αργώ»). */
    val name: String? = null,
    val body: String? = null,
    val greek: Boolean = false,
)

/** Who to send to and what, once the name is settled against the contacts. */
data class MessageSplit(val name: String, val body: String)

object Messaging {
    private const val B0 = "(?<![\\p{L}\\p{N}])"
    private const val B1 = "(?![\\p{L}\\p{N}])"
    private const val LEAD = "^(?:(?:hey|ok|okay|please|vektor|tempo)[, ]+)*(?:can you |could you |would you |will you |i want to |i need to |i'd like to |παρακαλω |μπορεισ να |θελω να |θα ηθελα να )?"

    private val EN = listOf(
        // "send a message to Maria …", "send Maria a text …"
        Regex("${LEAD}send (?:an? )?(?:text message|text|message|sms) to (.+)$"),
        Regex("${LEAD}send (.+?) an? (?:text message|text|message|sms)(?:[:,]?\\s+(.*))?$"),
        // "tell Maria that I'm late", "tell Maria I'm late" (read back and sent only after a yes, like every message)
        Regex("${LEAD}tell (?!(?:me|us|myself)$B1)(\\S+(?: \\S+){0,2}?)(?:\\s+(?:that|saying)\\s+|\\s*[:,]\\s*|\\s+(?=(?:i|i'm|i'll|i'd|i've|i am|i will|we|we're|we'll)$B1))(.+)$"),
        // "text Maria …", "message Maria …"
        Regex("${LEAD}(?:text|message|sms)$B1\\s+(.+)$"),
    )
    private val EL = listOf(
        // «στείλε μήνυμα στη Μαρία …», «στείλε sms στον Νίκο …»
        Regex("${LEAD}(?:στειλε|στειλτε|στειλω)\\s+(?:ενα\\s+)?(?:μηνυμα|μυνημα|sms|γραπτο)(?:\\s+(?:στο|μεσω|με)\\s+sms)?\\s+(.+)$"),
        // «στείλε στη Μαρία μήνυμα …»
        Regex("${LEAD}(?:στειλε|στειλτε|στειλω)\\s+((?:στον|στην|στη|στο|σε)\\s+.+)$"),
        // «γράψε στη Μαρία …»
        Regex("${LEAD}(?:γραψε|γραψτε|γραψω)\\s+((?:στον|στην|στη|στο|σε)\\s+.+)$"),
        // «πες στη Μαρία ότι αργώ», «ενημέρωσε τον Νίκο πως έρχομαι»: only with «ότι» / «πως», so «πες μου…» stays a question.
        Regex("${LEAD}(?:πεσ|πειτε|ενημερωσε|ενημερωστε)\\s+((?:στον|στην|στη|στο|τον|την|τη)\\s+\\S+(?: \\S+){0,2}?\\s+(?:οτι|πωσ)\\s+.+)$"),
    )

    /** Where the body starts when it is said: "that", "saying", «ότι», «πως», a colon. */
    private val SEPARATOR = Regex("\\s*(?::|,|\\s(?:that|saying|and say|and tell (?:him|her|them)|to say|οτι|πωσ|και πεσ (?:του|τησ|τουσ)|να (?:του|τησ|τουσ) πεισ))\\s+")
    private val APP_WORD = Regex("(?:^|\\s)(?:on|via|through|by|in|στο|μεσω|με|σε)\\s+(?:sms|text)(?=\\s|$)|(?:^|\\s)(?:μηνυμα|μυνημα|sms)(?=\\s|$)")
    private val LEADING = setOf("to", "στον", "στην", "στη", "στο", "σε", "τον", "την", "τη", "του", "τησ", "my", "the")

    /** "Text Maria I'm running late" → MessageRequest. Null when it isn't a message request. */
    fun parse(text: String): MessageRequest? {
        val raw = text.trim().trimEnd('.', '!', ';')
        val n = VoiceParser.normalize(raw)
        val greek = Assistant.isGreek(raw)
        val m = EN.firstNotNullOfOrNull { it.find(n) } ?: EL.firstNotNullOfOrNull { it.find(n) } ?: return null
        // «Στείλε στον Νίκο το αρχείο» is not a message: without an app word, only «γράψε» counts.
        // «Στείλε στον Νίκο ότι έρχομαι» or «… : έρχομαι» says what the message is, so it counts.
        if (m.value.let { v -> EL[1].matches(v) && !Regex("μηνυμα|μυνημα|sms|γραπτο|${B0}(?:οτι|πωσ)$B1|:").containsMatchIn(v) }) return null
        // "send Maria a text saying hi": the name is group 1, the body group 2.
        val g1 = m.groups[1] ?: return null
        val g2 = if (m.groups.size > 2) m.groups[2] else null
        val first = raw.substring(g1.range.first, g1.range.last + 1)
        if (g2 != null) {
            val name = stripLeading(stripAppWords(first))
            val body = cleanBody(raw.substring(g2.range.first, g2.range.last + 1).replace(Regex("^(?i)(?:saying|that|to say)\\s+"), ""))
            return MessageRequest("$name ${body.orEmpty()}".trim(), name, body, greek)
        }
        val sep = SEPARATOR.find(VoiceParser.normalize(first))
        if (sep != null && sep.range.first > 0) {
            val name = stripLeading(stripAppWords(first.substring(0, sep.range.first)))
            if (name.isBlank()) return null
            val body = cleanBody(first.substring(sep.range.last + 1))
            return MessageRequest("$name ${body.orEmpty()}".trim(), name, body, greek)
        }
        // No split word: app words can only sit around the name, in the first few words.
        val words = first.trim().split(Regex("\\s+"))
        val rest = (stripAppWords(words.take(4).joinToString(" ")) + " " + words.drop(4).joinToString(" ")).trim()
        val clean = stripLeading(rest)
        if (clean.isBlank() || VoiceParser.normalize(clean) in setOf("me", "μου", "it")) return null
        return MessageRequest(clean, greek = greek)
    }

    private fun stripAppWords(s: String): String {
        val n = VoiceParser.normalize(s)
        val sb = StringBuilder(s)
        APP_WORD.findAll(n).toList().asReversed().forEach { sb.replace(it.range.first, it.range.last + 1, " ") }
        return sb.toString().replace(Regex("\\s+"), " ").trim()
    }

    private fun stripLeading(name: String): String {
        val w = name.trim().split(Regex("\\s+")).toMutableList()
        while (w.size > 1 && VoiceParser.normalize(w.first()) in LEADING) w.removeAt(0)
        return w.joinToString(" ")
    }

    private fun cleanBody(s: String): String? {
        val t = s.trim().trim(',', ':', ';', '"', '«', '»', ' ')
        if (t.isBlank()) return null
        return t.replaceFirstChar { it.uppercaseChar() }
    }

    /**
     * "Maria I'm running late" → name "Maria", body "I'm running late": the longest start (up to
     * 3 words) that is a contact. Null when no start of it is a contact.
     */
    fun split(req: MessageRequest, contacts: List<Contact>): MessageSplit? {
        if (req.name != null) return MessageSplit(req.name, req.body.orEmpty())
        val words = req.rest.split(Regex("\\s+"))
        for (k in minOf(3, words.size) downTo 1) {
            val name = words.take(k).joinToString(" ")
            val m = Calling.find(name, contacts)
            val fits = (m is ContactMatch.One && m.sure) || m is ContactMatch.Several
            if (fits) return MessageSplit(name, cleanBody(words.drop(k).joinToString(" ")).orEmpty())
        }
        return null
    }

    // ---------------- the yes that sends ----------------
    private val SEND_WORDS = Regex("^(?:send(?: it)?|στειλ\\p{L}*(?: το)?)$B1")
    /** Yes words that only make sense as an answer to "Send it?" (the general ones are in [Assistant.isYes]). */
    private val SEND_YES = Regex(
        "^(?:(?:yes|yeah|yep|ok|okay)[, ]+)*(?:please|absolutely|definitely|of course|sure thing|yes please|go for it|" +
            "nai|αμε|μαλιστα|σιγουρα|ασφαλωσ|βεβαιωσ|παρακαλω|ναι παρακαλω|προχωρα|σωστα|ετσι)$B1",
    )
    private val NEGATION = Regex("$B0(?:no|not|nope|don'?t|dont|do not|wait|hold on|cancel|stop|never ?mind|οχι|μην|μη|περιμενε|ακυρο|ακυρωσε|σταματα)$B1")

    /**
     * A message goes out only on a clear yes ("yes", "send it", «ναι», «στείλ' το»). A yes with a no in it
     * ("okay, don't send it", «εντάξει, όχι ακόμα») is not a yes: a text can't be taken back.
     */
    fun isSendYes(text: String): Boolean {
        val n = VoiceParser.normalize(text.trim())
        if (NEGATION.containsMatchIn(n)) return false
        // Speech services often add punctuation: «Ναι.», "Yes!".
        val t = n.trim().trimStart(',', '.', '!', '¡', '"', '«', ' ')
        return Assistant.isYes(t) || SEND_WORDS.containsMatchIn(t) || SEND_YES.containsMatchIn(t)
    }

    /** "No", "wait", "okay, don't send it": don't send. */
    fun isSendNo(text: String): Boolean =
        Assistant.isNo(text) || (NEGATION.containsMatchIn(VoiceParser.normalize(text.trim())) && text.trim().split(Regex("\\s+")).size <= 6)

    /**
     * "Text Maria tomorrow at 10" is something to do later, not a message now. True when a day or a time
     * is said and either no contact fits or the message would be nothing but that day or time.
     * "Text Maria I'll be there at 5" stays a message.
     */
    fun isForLater(text: String, split: MessageSplit?, now: LocalDateTime = LocalDateTime.now()): Boolean {
        if (text.isBlank()) return false
        val p = VoiceParser.parse(text, now)
        if (p.draft.time == null && p.dateImplicit && p.draft.recurrence == Recurrence.NONE) return false
        if (split == null || split.body.isBlank()) return true
        // With nothing left but the day or time, the parser falls back to its placeholder title.
        val body = VoiceParser.parse(split.body, now)
        return body.draft.title in setOf("Reminder", "Υπενθύμιση") && VoiceParser.normalize(split.body).let { "reminder" !in it && "υπενθυμιση" !in it }
    }

    // ---------------- what Vektor says ----------------
    fun confirmSpeech(c: Contact, body: String, greek: Boolean) =
        if (greek) "Μήνυμα προς ${c.name}: «$body». Να το στείλω;" else "Text to ${c.name}: \"$body\". Shall I send it?"

    fun askBodySpeech(c: Contact, greek: Boolean) = if (greek) "Τι να γράψω στον/στην ${c.name};" else "What should I say to ${c.name}?"

    fun sentSpeech(c: Contact, greek: Boolean) = if (greek) "Στάλθηκε στον/στην ${c.name}." else "Sent to ${c.name}."

    /** SMS permission refused: the Messages app opened with the text typed in. */
    fun openedSpeech(greek: Boolean) =
        if (greek) "Άνοιξα τα Μηνύματα με το κείμενο έτοιμο. Πατήστε αποστολή." else "Messages is open with the text ready. Press send."

    fun notFoundSpeech(rest: String, greek: Boolean) =
        if (greek) "Δεν βρήκα σε ποιον να το στείλω. Πείτε π.χ. «στείλε μήνυμα στη Μαρία ότι αργώ»."
        else "I couldn't find who to send it to. Try \"text Maria that I'm running late\"."
}
