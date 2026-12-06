package com.tempo.planner.core

import java.time.LocalDateTime

/**
 * Voice messages: "text Maria I'm running late", «στείλε μήνυμα στη Μαρία ότι αργώ».
 *
 * Vektor always reads the message back and sends only after a yes (or a tap on Send).
 * SMS goes out directly. WhatsApp and Viber are off unless turned on in Settings → Messages;
 * when on, they open (only inside their own app, never a browser) with the message ready and you
 * press send there. Names match as in [Calling].
 */
enum class MessageApp { SMS, WHATSAPP, VIBER }

data class MessageRequest(
    /** Everything after the verb: who and, usually, what ("Maria I'm running late"). */
    val rest: String,
    /** Set when the words said where the name ends ("Maria that I'm late", «στη Μαρία ότι αργώ»). */
    val name: String? = null,
    val body: String? = null,
    val app: MessageApp = MessageApp.SMS,
    val greek: Boolean = false,
)

/** Who to send to and what, once the name is settled against the contacts. */
data class MessageSplit(val name: String, val body: String)

object Messaging {
    private const val B0 = "(?<![\\p{L}\\p{N}])"
    private const val B1 = "(?![\\p{L}\\p{N}])"
    private const val LEAD = "^(?:(?:hey|ok|okay|please|vektor|tempo)[, ]+)*(?:can you |could you |would you |will you |i want to |i need to |i'd like to |παρακαλω |μπορεισ να |θελω να |θα ηθελα να )?"
    private const val APP = "(?:sms|text|message|whatsapp|viber|μηνυμα|μυνημα|sms)"

    private val EN = listOf(
        // "send a WhatsApp to Maria …", "send a message to Maria …", "send Maria a text …"
        Regex("${LEAD}send (?:an? )?(?:text message|text|message|sms|whatsapp(?: message)?|viber(?: message)?) to (.+)$"),
        Regex("${LEAD}send (.+?) an? (?:text message|text|message|sms|whatsapp(?: message)?|viber(?: message)?)(?:\\s+(.*))?$"),
        // "text Maria …", "message Maria …", "WhatsApp Maria …"
        Regex("${LEAD}(?:text|message|sms|whatsapp|viber)$B1\\s+(.+)$"),
    )
    private val EL = listOf(
        // «στείλε μήνυμα στη Μαρία …», «στείλε sms στον Νίκο …», «στείλε ένα viber στη Μαρία …»
        Regex("${LEAD}(?:στειλε|στειλτε|στειλω)\\s+(?:ενα\\s+)?(?:μηνυμα|μυνημα|sms|whatsapp|viber|γραπτο)(?:\\s+(?:στο|μεσω|με)\\s+(?:whatsapp|viber|sms))?\\s+(.+)$"),
        // «στείλε στη Μαρία μήνυμα …»
        Regex("${LEAD}(?:στειλε|στειλτε|στειλω)\\s+((?:στον|στην|στη|στο|σε)\\s+.+)$"),
        // «γράψε στη Μαρία …»
        Regex("${LEAD}(?:γραψε|γραψτε|γραψω)\\s+((?:στον|στην|στη|στο|σε)\\s+.+)$"),
    )

    /** Where the body starts when it is said: "that", "saying", «ότι», «πως», a colon. */
    private val SEPARATOR = Regex("\\s*(?::|,|\\s(?:that|saying|and say|and tell (?:him|her|them)|to say|οτι|πωσ|και πεσ (?:του|τησ|τουσ)|να (?:του|τησ|τουσ) πεισ))\\s+")
    private val APP_WORD = Regex("(?:^|\\s)(?:on|via|through|by|in|στο|μεσω|με|σε)\\s+(?:whatsapp|viber|sms|text)(?=\\s|$)|(?:^|\\s)(?:μηνυμα|μυνημα|sms|whatsapp|viber)(?=\\s|$)")
    private val LEADING = setOf("to", "στον", "στην", "στη", "στο", "σε", "τον", "την", "τη", "του", "τησ", "my", "the")

    /** "Text Maria I'm running late" → MessageRequest. Null when it isn't a message request. */
    fun parse(text: String): MessageRequest? {
        val raw = text.trim().trimEnd('.', '!', ';')
        val n = VoiceParser.normalize(raw)
        val greek = Assistant.isGreek(raw)
        val m = EN.firstNotNullOfOrNull { it.find(n) } ?: EL.firstNotNullOfOrNull { it.find(n) } ?: return null
        val app = when {
            Regex("whatsapp|γουατσαπ").containsMatchIn(n) -> MessageApp.WHATSAPP
            Regex("viber|βαιμπερ").containsMatchIn(n) -> MessageApp.VIBER
            else -> MessageApp.SMS
        }
        // «Στείλε στον Νίκο το αρχείο» is not a message: without an app word, only «γράψε» counts.
        if (m.value.let { v -> EL[1].matches(v) && !Regex("μηνυμα|μυνημα|sms|whatsapp|viber|γραπτο").containsMatchIn(v) }) return null
        // "send Maria a text saying hi": the name is group 1, the body group 2.
        val g1 = m.groups[1] ?: return null
        val g2 = if (m.groups.size > 2) m.groups[2] else null
        val first = raw.substring(g1.range.first, g1.range.last + 1)
        if (g2 != null) {
            val name = stripLeading(stripAppWords(first))
            val body = cleanBody(raw.substring(g2.range.first, g2.range.last + 1).replace(Regex("^(?i)(?:saying|that|to say)\\s+"), ""))
            return MessageRequest("$name ${body.orEmpty()}".trim(), name, body, app, greek)
        }
        val sep = SEPARATOR.find(VoiceParser.normalize(first))
        if (sep != null && sep.range.first > 0) {
            val name = stripLeading(stripAppWords(first.substring(0, sep.range.first)))
            if (name.isBlank()) return null
            val body = cleanBody(first.substring(sep.range.last + 1))
            return MessageRequest("$name ${body.orEmpty()}".trim(), name, body, app, greek)
        }
        // No split word: app words can only sit around the name, in the first few words.
        val words = first.trim().split(Regex("\\s+"))
        val rest = (stripAppWords(words.take(4).joinToString(" ")) + " " + words.drop(4).joinToString(" ")).trim()
        val clean = stripLeading(rest)
        if (clean.isBlank() || VoiceParser.normalize(clean) in setOf("me", "μου", "it")) return null
        return MessageRequest(clean, app = app, greek = greek)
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

    /** WhatsApp's package: the draft is handed to this app only, never to a browser. */
    const val WHATSAPP_PACKAGE = "com.whatsapp"
    const val VIBER_PACKAGE = "com.viber.voip"

    /**
     * WhatsApp's own app link (whatsapp://), not a wa.me web address: no browser can open it, and
     * the intent is also tied to [WHATSAPP_PACKAGE], so the number and text stay on the phone.
     */
    fun whatsappUri(number: String, body: String): String =
        "whatsapp://send?phone=${international(number)}&text=${encode(body)}"

    fun viberUri(body: String): String = "viber://forward?text=${encode(body)}"

    /** Percent-encoding for a URI query value (UTF-8, spaces as %20). */
    fun encode(s: String): String =
        java.net.URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    /** Whether the chosen app may be used, from Settings → Messages. SMS always may. */
    fun isAllowed(app: MessageApp, whatsappOn: Boolean, viberOn: Boolean) = when (app) {
        MessageApp.SMS -> true
        MessageApp.WHATSAPP -> whatsappOn
        MessageApp.VIBER -> viberOn
    }

    /** "WhatsApp is off": said when you ask for an app that is turned off in Settings. */
    fun appOffSpeech(app: MessageApp, greek: Boolean): String {
        val name = appName(app, greek)
        return if (greek) "Το $name είναι απενεργοποιημένο. Ενεργοποιήστε το στις Ρυθμίσεις → Μηνύματα, ή πείτε «στείλε μήνυμα» για SMS."
        else "$name is turned off. Turn it on in Settings → Messages, or say \"text\" to send an SMS."
    }

    /** Greek mobile numbers saved without a country code get +30, for WhatsApp links. */
    fun international(number: String, defaultCountry: String = "30"): String {
        val d = number.filter { it.isDigit() || it == '+' }
        return when {
            d.startsWith("+") -> d.drop(1)
            d.startsWith("00") -> d.drop(2)
            d.length == 10 && (d.startsWith("69") || d.startsWith("2")) -> defaultCountry + d
            else -> d
        }
    }

    // ---------------- what Vektor says ----------------
    fun appName(app: MessageApp, greek: Boolean) = when (app) {
        MessageApp.SMS -> if (greek) "μήνυμα" else "text"
        MessageApp.WHATSAPP -> "WhatsApp"
        MessageApp.VIBER -> "Viber"
    }

    fun confirmSpeech(c: Contact, body: String, app: MessageApp, greek: Boolean) = when (app) {
        MessageApp.SMS -> if (greek) "Μήνυμα προς ${c.name}: «$body». Να το στείλω;" else "Text to ${c.name}: \"$body\". Shall I send it?"
        else -> if (greek) "${appName(app, true)} προς ${c.name}: «$body». Να ανοίξω το ${appName(app, true)} για να το στείλετε;"
        else "${appName(app, false)} to ${c.name}: \"$body\". Shall I open ${appName(app, false)} so you can send it?"
    }

    fun askBodySpeech(c: Contact, greek: Boolean) = if (greek) "Τι να γράψω στον/στην ${c.name};" else "What should I say to ${c.name}?"

    fun sentSpeech(c: Contact, greek: Boolean) = if (greek) "Στάλθηκε στον/στην ${c.name}." else "Sent to ${c.name}."

    fun openedSpeech(c: Contact, app: MessageApp, greek: Boolean) = when (app) {
        MessageApp.VIBER -> if (greek) "Άνοιξα το Viber με το μήνυμα έτοιμο. Διαλέξτε ${c.name} και πατήστε αποστολή." else "Viber is open with the message ready. Pick ${c.name} and press send."
        else -> if (greek) "Άνοιξα τη συνομιλία με το μήνυμα έτοιμο. Πατήστε αποστολή." else "The chat is open with the message ready. Press send."
    }

    fun notFoundSpeech(rest: String, greek: Boolean) =
        if (greek) "Δεν βρήκα σε ποιον να το στείλω. Πείτε π.χ. «στείλε μήνυμα στη Μαρία ότι αργώ»."
        else "I couldn't find who to send it to. Try \"text Maria that I'm running late\"."
}
