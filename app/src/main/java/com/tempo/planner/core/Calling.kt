package com.tempo.planner.core

import java.text.Normalizer
import java.time.LocalDateTime
import java.util.Locale

/**
 * Voice calling: "call Maria" / «πάρε τη Μαρία», and the Call button on reminders like "Call Nikos".
 *
 * Everything here is pure Kotlin (tested in CallingTest). The phone's contacts are read on the phone
 * by calls/PhoneContacts and passed in as [Contact]s; nothing leaves the phone.
 *
 * Names match across Greek and English: a contact saved as «Νίκος» is found when you say "Nikos" and
 * the other way round, without accents, in any case form (Νίκο, του Νίκου, τη Μαρία, της Μαρίας) and
 * with common English forms (George = Γιώργος, Helen = Ελένη, Mum = Μαμά).
 */

data class Contact(val id: String, val name: String, val phones: List<Phone>) {
    data class Phone(val number: String, val mobile: Boolean = false, val primary: Boolean = false)

    /** The number to dial: the one marked default, else a mobile, else the first. */
    val bestNumber: String? get() = (phones.firstOrNull { it.primary } ?: phones.firstOrNull { it.mobile } ?: phones.firstOrNull())?.number
}

/** What was asked for: a person's name, or a number said out loud. */
data class CallRequest(
    /** The name as said, in its original script ("Νίκο", "Maria Papadopoulou"). Null when a number was said. */
    val name: String?,
    val number: String? = null,
    /**
     * «Πάρε τη Μαρία» can also mean "take/buy" («πάρε ψωμί»): when no contact matches, treat it as a
     * normal request instead of saying "not found".
     */
    val loose: Boolean = false,
    val greek: Boolean = false,
)

sealed interface ContactMatch {
    /** One person. [sure] is false for a near miss ("Marina" for "Maria"): ask before dialling. */
    data class One(val contact: Contact, val sure: Boolean) : ContactMatch
    /** Several people fit equally well: ask which one. */
    data class Several(val contacts: List<Contact>) : ContactMatch
    data object None : ContactMatch
}

object Calling {

    // =====================================================================
    // Understanding "call X"
    // =====================================================================
    private const val B1 = "(?![\\p{L}\\p{N}])"
    private const val LEAD = "^(?:(?:hey|ok|okay|please|vektor|tempo)[, ]+)*(?:can you |could you |would you |will you |i want to |i need to |i'd like to |let's |let me |παρακαλω |μπορεισ να |θελω να |θα ηθελα να |να )?"

    // English: "call Maria", "phone Nikos", "ring mum", "dial Maria", "give Maria a call", "call Maria back".
    private val EN = Regex("${LEAD}(?:call|phone|ring|dial|telephone|facetime|video call|make a call to|place a call to)\\s+(?:up\\s+)?(.+)$")
    private val EN_GIVE = Regex("${LEAD}give\\s+(.+?)\\s+a\\s+(?:call|ring|buzz)$")

    // Greek, strict: «πάρε τηλέφωνο τη Μαρία», «πάρε τον Νίκο τηλέφωνο», «τηλεφώνησε στη Μαρία», «κάλεσε τον Νίκο».
    private val EL_STRICT = listOf(
        Regex("${LEAD}(?:παρε|παρτε|παρω)\\s+(?:μου\\s+)?(?:τηλεφωνο|τηλ\\.?)\\s+(.+)$"),
        Regex("${LEAD}(?:παρε|παρτε|παρω)\\s+(.+?)\\s+(?:στο\\s+)?(?:τηλεφωνο|τηλ\\.?|κινητο)$"),
        Regex("${LEAD}(?:τηλεφωνησε|τηλεφωνηστε|τηλεφωνησω|καλεσε|καλεστε|καλεσω|κανε\\s+(?:μια\\s+)?κληση|καντε\\s+(?:μια\\s+)?κληση)\\s+(.+)$"),
    )

    // Greek, loose: «πάρε τη Μαρία» (could also be «πάρε το ψωμί»).
    private val EL_LOOSE = Regex("${LEAD}(?:παρε|παρτε|παρω)\\s+(.+)$")

    /** Words that start the name part but aren't the name. */
    private val LEADING_WORDS = setOf(
        "the", "my", "to", "up", "mr", "mrs", "ms", "miss", "dr", "doctor",
        "τον", "την", "τη", "το", "στον", "στην", "στη", "στο", "σε", "του", "τησ", "τουσ", "τισ", "ο", "η",
        "μου", "κυριο", "κυρια", "κ", "κα", "γιατρο",
    )
    /** Trailing words: "call Maria back", "on her mobile", «τώρα». */
    private val TRAILING = Regex(
        "(?:\\s+(?:back|now|right now|please|for me|again|on (?:his|her|their|the|my) (?:mobile|cell|cellphone|phone|work phone|work number|number)|" +
            "on speaker|τωρα|αμεσωσ|σε παρακαλω|παρακαλω|ξανα|στο κινητο|στο κινητο τησ|στο κινητο του|στο τηλεφωνο|τηλεφωνο|πισω))+$",
    )
    /** Not a person: "call me", "call it a day", "call off the meeting", "call with Visa" (a meeting). "Home" is kept: it can be a contact. */
    private val NOT_A_NAME = setOf("me", "it", "us", "this", "that", "them", "him", "her", "με", "μασ", "το", "αυτο")
    private val NOT_A_NAME_START = Regex("^(?:(?:with|about|for|at|in|on|me|it|off|με|για|στισ)(?![\\p{L}\\p{N}])|σε \\d)")

    /**
     * "Call Maria" → CallRequest("Maria"). Null when it isn't a call request, including when a time or
     * a day is said ("call the bank on Friday" stays a task, "remind me to call mum at 5" a reminder).
     */
    fun parse(text: String, now: LocalDateTime = LocalDateTime.now()): CallRequest? {
        val raw = text.trim().trimEnd('.', '!', '?', ';', ',')
        val n = VoiceParser.normalize(raw)
        val greek = Assistant.isGreek(raw)
        var loose = false
        val m = EN.find(n) ?: EN_GIVE.find(n) ?: EL_STRICT.firstNotNullOfOrNull { it.find(n) }
            ?: EL_LOOSE.find(n)?.also { loose = true }
            ?: return null
        val g = m.groups[1] ?: return null
        // normalize() keeps every character in place, so the same range in the original keeps its spelling.
        val target = cleanTarget(raw.substring(g.range.first, g.range.last + 1)) ?: return null
        // A day or a time makes it something to do later, not a call now.
        val p = VoiceParser.parse(text, now)
        if (p.draft.time != null || !p.dateImplicit || p.draft.recurrence != Recurrence.NONE) return null
        val digits = target.filter { it.isDigit() || it == '+' }
        if (digits.count { it.isDigit() } >= 3 && target.all { it.isDigit() || it in "+ -()." }) {
            return CallRequest(name = null, number = digits, greek = greek)
        }
        return CallRequest(name = target, loose = loose, greek = greek)
    }

    /**
     * Who a reminder is about calling: "Call Nikos" → "Nikos", «Πάρε τον Νίκο τηλέφωνο» → "Νίκο",
     * «Τηλεφώνημα στη Μαρία» → "Μαρία". Null for "Call with Visa", "Team call", «Πάρε ψωμί» is returned
     * with loose = true (only show a Call button if it is really a contact).
     */
    fun targetOfTitle(title: String): CallRequest? {
        val raw = title.trim().trimEnd('.', '!', '?', ';', ',')
        val n = VoiceParser.normalize(raw)
        val greek = Assistant.isGreek(raw)
        val noun = Regex("^(?:(?:a |the )?(?:phone )?call (?:to|with)|τηλεφωνημα (?:σε|στον|στην|στη|στο|του|τησ)|κληση (?:σε|στον|στην|στη|στο))\\s+(.+)$").find(n)
        if (noun != null) {
            val g = noun.groups[1]!!
            if (Regex("^(?:a |the )?(?:phone )?call with ").containsMatchIn(n)) {
                // "Call with Visa": a meeting. Still offer a Call button if "Visa" is a contact.
                val t = cleanTarget(raw.substring(g.range.first, g.range.last + 1), allowWith = true) ?: return null
                return CallRequest(t, loose = true, greek = greek)
            }
            val t = cleanTarget(raw.substring(g.range.first, g.range.last + 1)) ?: return null
            return CallRequest(t, greek = greek)
        }
        var loose = false
        val m = EN.find(n) ?: EN_GIVE.find(n) ?: EL_STRICT.firstNotNullOfOrNull { it.find(n) }
            ?: EL_LOOSE.find(n)?.also { loose = true }
            ?: return null
        val g = m.groups[1] ?: return null
        val t = cleanTarget(raw.substring(g.range.first, g.range.last + 1)) ?: return null
        return CallRequest(t, loose = loose, greek = greek)
    }

    private fun cleanTarget(s: String, allowWith: Boolean = false): String? {
        var t = s.trim().trim(',', '.', '!', '?', ';', ':', '«', '»', '"', '\'')
        // Trailing words, found on the normalised copy (same length) and cut from the original.
        TRAILING.find(VoiceParser.normalize(t))?.let { t = t.substring(0, it.range.first).trim() }
        if (allowWith) t = t.replace(Regex("^(?i)with\\s+"), "")
        else if (NOT_A_NAME_START.containsMatchIn(VoiceParser.normalize(t) + " ")) return null
        // Leading articles and titles: "the", "my", «τον», «στη», …
        val words = t.split(Regex("\\s+")).toMutableList()
        while (words.size > 1 && VoiceParser.normalize(words.first()).trim('.') in LEADING_WORDS) words.removeAt(0)
        t = words.joinToString(" ")
        val tn = VoiceParser.normalize(t)
        if (tn in NOT_A_NAME || tn in LEADING_WORDS) return null
        return t.takeIf { it.any(Char::isLetterOrDigit) }
    }

    // =====================================================================
    // Finding the contact
    // =====================================================================
    /** A Greek case form (Νίκο for Νίκος) counts as the same spelling. */
    private enum class Tier(val sure: Boolean) { NONE(false), FUZZY(false), NICKNAME(true), EXACT(true) }

    private class Fit(val contact: Contact, val tier: Tier, val full: Boolean, val first: Boolean)

    /**
     * Finds who was meant among [contacts]. Every word said must fit a word of the contact's name
     * ("Maria" fits "Μαρία Παπαδοπούλου"; "Maria Ioannou" only fits Maria Ioannou).
     * The same name (also in another script or a Greek case form) beats a nickname, which beats a near miss.
     * A first name beats a surname that sounds the same.
     */
    fun find(spoken: String, contacts: List<Contact>): ContactMatch {
        val said = tokens(spoken).filter { it !in FILLER }
        if (said.isEmpty()) return ContactMatch.None
        val scored = contacts.filter { it.phones.isNotEmpty() }.mapNotNull { c ->
            val words = tokens(c.name)
            if (words.isEmpty()) return@mapNotNull null
            var worst = Tier.EXACT
            for (s in said) {
                val best = words.maxOf { tier(s, it) }
                if (best < worst) worst = best
                if (worst == Tier.NONE) break
            }
            if (worst == Tier.NONE) return@mapNotNull null
            Fit(
                contact = c, tier = worst,
                // The whole name said, word for word ("Maria Ioannou"): beats "Maria" inside "Maria Papadopoulou".
                full = said.size == words.size,
                // People say first names: «Κώστα» means Κώστας before Eleni Kosta.
                first = said.any { tier(it, words.first()) >= worst },
            )
        }
        if (scored.isEmpty()) return ContactMatch.None
        val top = scored.maxOf { it.tier }
        var best = scored.filter { it.tier == top }
        if (said.size > 1 && best.count { it.full } == 1) best = best.filter { it.full }
        if (best.any { it.first }) best = best.filter { it.first }
        // The same person saved twice (same number): one choice.
        val people = best.map { it.contact }.distinctBy { c -> c.bestNumber?.let(::digitsKey) ?: c.id }
        return if (people.size == 1) ContactMatch.One(people.single(), top.sure)
        else ContactMatch.Several(people.sortedBy { it.name.lowercase() })
    }

    /**
     * The answer to "Which Maria?": "the first one", «τη δεύτερη», "Papadopoulou", «Ιωάννου».
     * Null if it still isn't clear.
     */
    fun pick(answer: String, choices: List<Contact>): Contact? {
        val n = VoiceParser.normalize(answer.trim()).trimEnd('.', '!', '?', ';')
        val ordinals = listOf(
            Regex("${B0}(?:first|1st|one|πρωτ\\p{L}*|ενα|μια)$B1"),
            Regex("${B0}(?:second|2nd|two|δευτερ\\p{L}*|δυο)$B1"),
            Regex("${B0}(?:third|3rd|three|τριτ\\p{L}*|τρια)$B1"),
            Regex("${B0}(?:fourth|4th|four|τεταρτ\\p{L}*|τεσσερα)$B1"),
        )
        if (Regex("${B0}(?:last|τελευται\\p{L}*)$B1").containsMatchIn(n)) return choices.lastOrNull()
        // A name first ("Maria Ioannou" contains "one"? no: whole-word match only).
        when (val m = find(answer, choices)) {
            is ContactMatch.One -> return m.contact
            else -> Unit
        }
        ordinals.forEachIndexed { i, r -> if (r.containsMatchIn(n)) return choices.getOrNull(i) }
        return null
    }

    private const val B0 = "(?<![\\p{L}\\p{N}])"

    private fun digitsKey(number: String) = number.filter(Char::isDigit).takeLast(9)

    private val FILLER = setOf("the", "my", "mr", "mrs", "ms", "dr", "ton", "tin", "ti", "to", "ston", "stin", "sti", "tu", "tis", "kirio", "kiria")

    // =====================================================================
    // Comparing names across Greek and English
    // =====================================================================
    /** Words of a name, each reduced to a sound key that is the same for «Νίκος» and "Nikos". */
    fun tokens(name: String): List<String> =
        name.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotBlank() }.map(::key).filter { it.isNotEmpty() }

    private fun tier(said: String, word: String): Tier = when {
        said == word || caseForm(said, word) -> Tier.EXACT
        nicknameOf(said) != null && nicknameOf(said) == nicknameOf(word) -> Tier.NICKNAME
        nicknameOf(stem(said)) != null && nicknameOf(stem(said)) == nicknameOf(stem(word)) -> Tier.NICKNAME
        near(said, word) -> Tier.FUZZY
        else -> Tier.NONE
    }

    /** Greek case forms: Νίκο / Νίκου → Νίκος, Μαρίας → Μαρία, Γιάννη → Γιάννης, Κώστα → Κώστας. */
    private fun caseForm(a: String, b: String): Boolean {
        if (a.length < 3 || b.length < 3) return false
        return stem(a) == stem(b)
    }

    /** Drops a Greek case ending, in sound-key form: nikos, niko, niku → nik; maria, marias → mari. */
    private fun stem(k: String): String {
        val endings = listOf("os", "us", "is", "as", "es", "u", "o", "i", "a", "e", "s")
        for (e in endings) if (k.length - e.length >= 2 && k.endsWith(e)) return k.dropLast(e.length)
        return k
    }

    private fun near(a: String, b: String): Boolean {
        val shortest = minOf(a.length, b.length)
        if (shortest < 4) return false
        val limit = if (shortest >= 8) 2 else 1
        return levenshtein(stem(a), stem(b)) <= limit || levenshtein(a, b) <= limit
    }

    private fun levenshtein(a: String, b: String): Int {
        if (kotlin.math.abs(a.length - b.length) > 2) return 3
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1)
            cur[0] = i
            for (j in 1..b.length) {
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            }
            prev = cur
        }
        return prev[b.length]
    }

    /**
     * The sound of a name in plain Latin letters, so both scripts and the usual spellings meet:
     * Νίκος, Nikos, Nickos → nikos · Γιώργος, Giorgos, Yiorgos → giorgos · Χρήστος, Christos, Hristos → hristos ·
     * Κωνσταντίνος, Konstantinos, Constantinos → konstadinos · Λάμπρος, Lambros → labros · Αικατερίνη, Aikaterini → ekaterini.
     */
    fun key(word: String): String {
        var s = Normalizer.normalize(word.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace('ς', 'σ')
        if (s.any { it in 'α'..'ω' }) s = greekToLatin(s)
        s = s.filter { it in 'a'..'z' || it.isDigit() }
        // A leading "y" before a vowel sounds like Greek γ: Yiannis, Yorgos = Giannis, Giorgos.
        s = s.replace(Regex("^yi(?=[aeiou])"), "gi").replace(Regex("^y(?=[aeou])"), "gi")
        val rules = listOf(
            "ph" to "f", "ch" to "h", "kh" to "h", "gh" to "g", "dh" to "d", "ck" to "k",
            "x" to "ks", "c" to "k", "q" to "k", "w" to "v", "j" to "tz",
            "ou" to "u", "oo" to "u", "ai" to "e", "ei" to "i", "oi" to "i", "ee" to "i", "y" to "i",
            "mb" to "b", "mp" to "b", "nd" to "d", "nt" to "d", "ng" to "g", "gk" to "g",
        )
        for ((from, to) in rules) s = s.replace(from, to)
        // Double letters sound single: Anna = Άννα, Vassilis = Βασίλης.
        s = s.replace(Regex("(.)\\1+"), "$1")
        return s
    }

    private fun greekToLatin(s: String): String {
        val sb = StringBuilder()
        var i = 0
        fun at(k: Int) = s.getOrNull(k)
        while (i < s.length) {
            val c = s[i]
            val two = if (i + 1 < s.length) s.substring(i, i + 2) else ""
            val digraph = when (two) {
                "ου" -> "u"; "αι" -> "e"; "ει" -> "i"; "οι" -> "i"; "υι" -> "i"
                "αυ" -> if ((at(i + 2) ?: ' ') in "θκξπστφχψ" || at(i + 2) == null) "af" else "av"
                "ευ" -> if ((at(i + 2) ?: ' ') in "θκξπστφχψ" || at(i + 2) == null) "ef" else "ev"
                "μπ" -> "b"; "ντ" -> "d"; "γκ" -> "g"; "γγ" -> "g"; "γχ" -> "gh"; "τσ" -> "ts"; "τζ" -> "tz"
                else -> null
            }
            if (digraph != null) { sb.append(digraph); i += 2; continue }
            sb.append(
                when (c) {
                    'α' -> "a"; 'β' -> "v"; 'γ' -> "g"; 'δ' -> "d"; 'ε' -> "e"; 'ζ' -> "z"; 'η' -> "i"; 'θ' -> "th"
                    'ι' -> "i"; 'κ' -> "k"; 'λ' -> "l"; 'μ' -> "m"; 'ν' -> "n"; 'ξ' -> "x"; 'ο' -> "o"; 'π' -> "p"
                    'ρ' -> "r"; 'σ' -> "s"; 'τ' -> "t"; 'υ' -> "i"; 'φ' -> "f"; 'χ' -> "h"; 'ψ' -> "ps"; 'ω' -> "o"
                    else -> c.toString()
                },
            )
            i++
        }
        return sb.toString()
    }

    /**
     * The same name in other forms. Optional extras on top of the spelling match: a contact saved as
     * «Γιώργος» is also found for "George", «Μαμά» for "Mum".
     */
    private val NICKNAMES: List<List<String>> = listOf(
        listOf("giorgos", "georgios", "george", "γιωργος", "γιωργης"),
        listOf("giannis", "ioannis", "john", "johnny", "γιαννης", "ιωαννης"),
        listOf("nikos", "nikolaos", "nikolas", "nick", "nicholas", "νικος", "νικολαος", "νικολας"),
        listOf("maria", "mary", "marie", "μαρια"),
        listOf("eleni", "helen", "helena", "elena", "ελενη"),
        listOf("katerina", "aikaterini", "katherine", "catherine", "kate", "katie", "κατερινα", "αικατερινη"),
        listOf("alexandros", "alex", "alexander", "alekos", "αλεξανδροσ", "αλεξ", "αλεκος"),
        listOf("petros", "peter", "πετρος"),
        listOf("michalis", "michail", "michael", "mike", "μιχαλης", "μιχαηλ"),
        listOf("christos", "chris", "χρηστος"),
        listOf("dimitris", "dimitrios", "jim", "jimmy", "δημητρης", "δημητριος", "μιμης"),
        listOf("kostas", "konstantinos", "constantine", "dinos", "κωστας", "κωνσταντινος", "ντινος"),
        listOf("vasilis", "vasileios", "bill", "basil", "βασιλης", "βασιλειος"),
        listOf("panagiotis", "panos", "παναγιωτης", "πανος"),
        listOf("anastasios", "tasos", "αναστασιος", "τασος"),
        listOf("anastasia", "natasa", "natasha", "αναστασια", "νατασα"),
        listOf("sofia", "sophie", "σοφια"),
        listOf("angeliki", "angela", "αγγελικη"),
        listOf("theodoros", "thodoris", "theodore", "θεοδωρος", "θοδωρης"),
        listOf("evangelos", "vangelis", "ευαγγελος", "βαγγελης"),
        listOf("charalambos", "babis", "haris", "harry", "χαραλαμπος", "μπαμπης", "χαρης"),
        listOf("spyros", "spyridon", "σπυρος", "σπυριδων"),
        listOf("athanasios", "thanasis", "thanos", "αθανασιος", "θανασης", "θανος"),
        listOf("emmanouil", "manolis", "manos", "emmanuel", "εμμανουηλ", "μανωλης", "μανος"),
        listOf("ioanna", "joanna", "ιωαννα"),
        listOf("stavros", "σταυρος"),
        listOf("georgia", "γεωργια"),
        listOf("mum", "mom", "mummy", "mommy", "mother", "mama", "μαμα", "μητερα"),
        listOf("dad", "daddy", "father", "papa", "μπαμπας", "πατερας"),
        listOf("grandma", "granny", "γιαγια"),
        listOf("grandpa", "grandad", "παππους"),
    )
    private val NICK_INDEX: Map<String, Int> by lazy {
        val m = HashMap<String, Int>()
        NICKNAMES.forEachIndexed { i, group -> group.forEach { w -> m.putIfAbsent(key(w), i); m.putIfAbsent(stem(key(w)), i) } }
        m
    }

    private fun nicknameOf(k: String): Int? = NICK_INDEX[k]

    // =====================================================================
    // What Vektor says
    // =====================================================================
    fun callingSpeech(c: Contact, greek: Boolean) = if (greek) "Καλώ ${c.name}." else "Calling ${c.name}."
    fun callingNumberSpeech(number: String, greek: Boolean) = if (greek) "Καλώ το $number." else "Calling $number."

    fun whichSpeech(said: String, choices: List<Contact>, greek: Boolean): String {
        val names = choices.take(4).map { it.name }
        val list = if (names.size == 1) names[0] else names.dropLast(1).joinToString(", ") + (if (greek) " ή " else " or ") + names.last()
        return if (greek) "Ποιον από τους ${choices.size}; $list;" else "Which $said? $list?"
    }

    fun confirmSpeech(c: Contact, greek: Boolean) = if (greek) "Να καλέσω ${c.name};" else "Shall I call ${c.name}?"

    fun notFoundSpeech(said: String, greek: Boolean) =
        if (greek) "Δεν βρήκα «$said» στις επαφές σας."
        else "I couldn't find $said in your contacts."

    fun noNumberSpeech(c: Contact, greek: Boolean) =
        if (greek) "${c.name} δεν έχει αριθμό τηλεφώνου." else "${c.name} has no phone number saved."

    fun needContactsSpeech(greek: Boolean) =
        if (greek) "Για να βρω το άτομο χρειάζομαι πρόσβαση στις επαφές σας. Τίποτα δεν φεύγει από το τηλέφωνο."
        else "To find who to call I need access to your contacts. Nothing leaves your phone."
}
