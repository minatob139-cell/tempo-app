package com.tempo.planner.core

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Lists and notes by voice: "add milk and eggs to the shopping list", "read me my shopping list",
 * "remove milk from the shopping list", "note: Nikos' new number is 69…", «βάλε γάλα στη λίστα για ψώνια»,
 * «διάβασέ μου τις σημειώσεις». Everything stays on the phone.
 */
data class ListItem(
    val id: String = UUID.randomUUID().toString(),
    /** List key: [Lists.SHOPPING], [Lists.NOTES] or a list's own name in lower case. */
    val list: String,
    val text: String,
    val createdAt: Long = System.currentTimeMillis(),
)

sealed interface ListCommand {
    val greek: Boolean
    data class Add(val list: String, val items: List<String>, override val greek: Boolean) : ListCommand
    data class Read(val list: String, override val greek: Boolean) : ListCommand
    data class Remove(
        val list: String, val items: List<String>, override val greek: Boolean,
        /** "I bought …": if it isn't on the list, it wasn't about the list after all. */
        val soft: Boolean = false,
    ) : ListCommand
    data class Clear(val list: String, override val greek: Boolean) : ListCommand
    data class Note(val text: String, override val greek: Boolean) : ListCommand
}

/** The result of a list command: the new items, what to say, and how to undo it (null = nothing changed). */
data class ListOutcome(val items: List<ListItem>, val speech: String, val undo: List<ListItem>?, val shown: List<String> = emptyList())

object Lists {
    const val SHOPPING = "shopping"
    const val NOTES = "notes"

    private val SHOPPING_WORDS = setOf(
        "shopping", "groceries", "grocery", "supermarket", "super market", "shop", "the shop", "the shops",
        "ψωνια", "τα ψωνια", "σουπερ μαρκετ", "σουπερμαρκετ", "το σουπερ μαρκετ", "αγορεσ", "τισ αγορεσ", "μπακαλικο",
    )

    /** Spoken list name → list key ("groceries", «ψώνια» → shopping). */
    fun key(spoken: String): String {
        val n = VoiceParser.normalize(spoken).replace(Regex("[^\\p{L}\\p{N} ]"), " ").replace(Regex("\\s+"), " ").trim()
            .removePrefix("the ").removePrefix("my ").removePrefix("our ")
            .replace(Regex("^(?:τη|την|το|τα|τον|του|τησ|των) "), "")
        if (n in SHOPPING_WORDS || n.removeSuffix("s") in SHOPPING_WORDS) return SHOPPING
        if (n in setOf("notes", "note", "σημειωσεισ", "σημειωση")) return NOTES
        return n
    }

    fun name(key: String, greek: Boolean): String = when (key) {
        SHOPPING -> if (greek) "Ψώνια" else "Shopping"
        NOTES -> if (greek) "Σημειώσεις" else "Notes"
        else -> key.replaceFirstChar { it.titlecase() }
    }

    /** "the shopping list" / «η λίστα για ψώνια», for speech. */
    private fun listPhrase(key: String, greek: Boolean): String = when (key) {
        SHOPPING -> if (greek) "τη λίστα για ψώνια" else "the shopping list"
        NOTES -> if (greek) "τις σημειώσεις" else "your notes"
        else -> if (greek) "τη λίστα «${name(key, true)}»" else "the ${key} list"
    }

    // ------------------------------------------------------------------
    // Understanding
    // ------------------------------------------------------------------
    private const val LEAD = "^(?:(?:hey|ok|okay|please|vektor|tempo|can you|could you|παρακαλω|μπορεισ να)[, ]+)*"
    // «στη λίστα για ψώνια», «στη λίστα με τα ψώνια», «στη λίστα του σούπερ μάρκετ»
    private const val EL_OF = "(?: (?:για τα|για το|για τη|για την|για τον|για|με τα|με|των|του|τησ|τα|το|τη|την))?"

    private val EN_ADD = Regex("${LEAD}(?:add|put|stick|write|pop|throw|include)\\s+(.+?)\\s+(?:to|on|onto|in|into)\\s+(?:the |my |our )?(.+?)(?: list)?$")
    private val EN_NEED = Regex("${LEAD}(?:we need|we'?re out of|we are out of|we ran out of|buy|get some|i need to buy|i have to buy|we need to buy)\\s+(?!to\\s)(.+)$")
    private val EN_READ = Regex(
        "${LEAD}(?:read(?: me)?|what'?s on|what is on|what'?s in|what is in|show(?: me)?|tell me|open|check|go through)\\s+(?:the |my |our )?(.+?) list$" +
            "|${LEAD}what(?:'s| is| do i have| have i got)? on (?:the |my |our )?(.+?) list$",
    )
    private val EN_NEED_Q = Regex("${LEAD}what do (?:i|we) need (?:to buy|from the (?:shop|shops|store|supermarket))|${LEAD}what(?:'s| is) on my shopping list")
    private val EN_REMOVE = Regex("${LEAD}(?:remove|delete|take|cross|cross off|tick off|scratch|strike)\\s+(.+?)\\s+(?:off|from|off of)\\s+(?:the |my |our )?(.+?)(?: list)?$")
    private val EN_BOUGHT = Regex("${LEAD}i (?:bought|got|picked up)\\s+(?:the |some )?(.+)$")
    private val EN_CLEAR = Regex("${LEAD}(?:clear|empty|wipe|reset|delete|clear out)\\s+(?:the |my |our |all )?(.+?) list$|${LEAD}(?:clear|delete|wipe) (?:all )?(?:my |the )?notes$")
    private val EN_NOTE = Regex("${LEAD}(?:note|take a note|make a note|new note|write down|jot down|note down|note that|take note|add a note)(?:[:,]| that)?\\s+(.+)$")
    private val EN_NOTES_READ = Regex("${LEAD}(?:read(?: me)?|show(?: me)?|what are|open|tell me)\\s+(?:all )?(?:my |the )?notes$|${LEAD}(?:my notes|any notes)$")

    private val EL_ADD = Regex("${LEAD}(?:βαλε|βαλτε|προσθεσε|προσθεστε|γραψε|γραψτε)(?: μου)?\\s+(.+?)\\s+(?:στη|στην|σε|για τη|για την)\\s+λιστα(?:$EL_OF\\s+(.+))?$")
    private val EL_ADD_FIRST = Regex("${LEAD}(?:βαλε|βαλτε|προσθεσε|προσθεστε|γραψε|γραψτε)(?: μου)?\\s+(?:στη|στην)\\s+λιστα(?:\\s+(?:για τα|για το|για τη|για την|για|με τα|του|τησ|των)\\s+(ψωνια|σουπερ μαρκετ|σουπερμαρκετ|\\S{3,}))?\\s+(.+)$")
    private val EL_ADD_SHOP = Regex("${LEAD}(?:βαλε|βαλτε|προσθεσε|προσθεστε|γραψε)(?: μου)?\\s+(.+?)\\s+(?:στα|για τα)\\s+(ψωνια)$")
    private val EL_NEED = Regex("${LEAD}(?:χρειαζομαστε|πρεπει να αγορασω|πρεπει να παρω|να αγορασω|τελειωσε το|τελειωσε η|τελειωσαν τα|τελειωσαν οι)\\s+(.+)$")
    private val EL_READ = Regex(
        "${LEAD}(?:διαβασε(?: μου)?|διαβαστε(?: μου)?|πεσ μου|πειτε μου|δειξε(?: μου)?|ανοιξε|τι εχει|τι γραφει|τι λεει)\\s+(?:τη |την |η )?λιστα$EL_OF\\s+(.+)$" +
            "|${LEAD}τι (?:εχω|εχει) (?:στη|στην) λιστα$EL_OF\\s+(.+)$",
    )
    private val EL_NEED_Q = Regex("${LEAD}τι (?:πρεπει να|να|θελω να|χρειαζεται να) (?:ψωνισω|αγορασω|παρω απο το σουπερ μαρκετ)|${LEAD}τι (?:ψωνια|χρειαζομαστε)")
    private val EL_REMOVE = Regex("${LEAD}(?:βγαλε|βγαλτε|σβησε|σβηστε|αφαιρεσε|αφαιρεστε|διεγραψε|διαγραψε)\\s+(.+?)\\s+(?:απο|απ'|απ)\\s*(?:τη |την )?λιστα(?:$EL_OF\\s+(.+))?$|${LEAD}(?:βγαλε|βγαλτε|σβησε|σβηστε|αφαιρεσε|αφαιρεστε)\\s+(.+?)\\s+απο τα (ψωνια)$")
    private val EL_BOUGHT = Regex("${LEAD}(?:αγορασα|ψωνισα)\\s+(.+)$")
    private val EL_CLEAR = Regex("${LEAD}(?:αδειασε|αδειαστε|καθαρισε|καθαριστε|σβησε|σβηστε|διεγραψε)(?: ολη| ολοκληρη)?\\s+(?:τη |την )?λιστα$EL_OF\\s+(.+)$|${LEAD}(?:σβησε|διεγραψε|καθαρισε) (?:ολεσ )?τισ σημειωσεισ(?: μου)?$")
    private val EL_NOTE = Regex("${LEAD}(?:σημειωση|σημειωσε|σημειωστε|κρατα σημειωση|κρατα μια σημειωση|γραψε σημειωση|νεα σημειωση|γραψε μια σημειωση)(?:[:,]| οτι)?\\s+(.+)$")
    private val EL_NOTES_READ = Regex("${LEAD}(?:διαβασε(?: μου)?|δειξε(?: μου)?|πεσ μου|ανοιξε|ποιεσ ειναι|τι)\\s+(?:τισ |οι )?σημειωσεισ(?: μου| εχω)?$|${LEAD}(?:οι σημειωσεισ μου|τι σημειωσεισ εχω)$")

    /** A list or note command, or null. Works on the text as said, so items keep their capitals. */
    fun parse(text: String): ListCommand? {
        val orig = text.trim().replace(Regex("\\s+"), " ").trimEnd('?', '.', '!', ';')
        if (orig.isEmpty()) return null
        val n = VoiceParser.normalize(orig) // same length as orig: one character for one character
        val greek = Assistant.isGreek(orig)
        fun g(m: MatchResult, i: Int) = m.groups[i]?.range?.let { orig.substring(it.first, it.last + 1) }
        fun first(m: MatchResult) = (1 until m.groupValues.size).firstNotNullOfOrNull { g(m, it) }

        // Notes first: "note: buy milk" is a note, not a shopping item.
        (EN_NOTE.find(n) ?: EL_NOTE.find(n))?.let { m -> return g(m, 1)?.trim()?.replace(Regex("^(?i)to self[:,]?\\s*"), "")?.takeIf { it.isNotEmpty() }?.let { ListCommand.Note(it.replaceFirstChar { c -> c.titlecase() }, greek) } }
        if (EN_NOTES_READ.matches(n) || EL_NOTES_READ.matches(n)) return ListCommand.Read(NOTES, greek)
        if (EN_NEED_Q.containsMatchIn(n) || EL_NEED_Q.containsMatchIn(n)) return ListCommand.Read(SHOPPING, greek)

        (EN_REMOVE.find(n) ?: EL_REMOVE.find(n))?.let { m ->
            val what = g(m, 1) ?: g(m, 3) ?: return@let
            val list = listFrom(g(m, 2) ?: g(m, 4), n.contains("λιστα") || n.endsWith(" list")) ?: return@let
            return ListCommand.Remove(list, items(what), greek)
        }
        (EN_CLEAR.find(n) ?: EL_CLEAR.find(n))?.let { m ->
            val spoken = first(m)
            return ListCommand.Clear(if (spoken == null) NOTES else key(spoken), greek)
        }
        (EN_READ.find(n) ?: EL_READ.find(n))?.let { m -> first(m)?.let { return ListCommand.Read(key(it), greek) } }
        EL_ADD_FIRST.find(n)?.let { m ->
            val list = listFrom(g(m, 1), true) ?: return@let
            val its = items(g(m, 2)!!)
            if (its.isNotEmpty()) return ListCommand.Add(list, its, greek)
        }
        (EN_ADD.find(n) ?: EL_ADD.find(n) ?: EL_ADD_SHOP.find(n))?.let { m ->
            val list = listFrom(g(m, 2), n.contains("λιστα") || n.endsWith(" list")) ?: return@let
            val its = items(g(m, 1)!!)
            if (its.isNotEmpty()) return ListCommand.Add(list, its, greek)
        }
        (EN_BOUGHT.find(n) ?: EL_BOUGHT.find(n))?.let { m ->
            // "I bought milk" ticks it off the shopping list (only short phrases: "I got a call from…" isn't shopping).
            val what = g(m, 1)!!
            if (what.split(' ').size <= 4 && !Regex("\\d").containsMatchIn(what)) return ListCommand.Remove(SHOPPING, items(what), greek, soft = true)
        }
        (EN_NEED.find(n) ?: EL_NEED.find(n))?.let { m ->
            val what = g(m, 1)!!
            // "We need to talk tomorrow at 3" or a time/date: not shopping.
            if (Regex("\\d").containsMatchIn(what) || what.split(' ').size > 8) return@let
            val p = VoiceParser.parse(what, java.time.LocalDateTime.now())
            if (!p.dateImplicit || p.draft.time != null) return@let
            return ListCommand.Add(SHOPPING, items(what), greek)
        }
        return null
    }

    /** "shopping list", «ψώνια»: a list name. Without the word "list" only the shopping list is understood. */
    private fun listFrom(spoken: String?, saidList: Boolean): String? {
        val k = key(spoken ?: return if (saidList) SHOPPING else null)
        if (k.isBlank()) return null
        if (k == "list" || k == "λιστα") return SHOPPING
        if (!saidList && k != SHOPPING) return null
        // "Add Maria to the meeting on Friday": not a list.
        if (k.split(' ').size > 3) return null
        return k
    }

    private val ARTICLES = Regex(
        "^(?:some|a|an|the|a few|a couple of|more|another|any|λιγο|λιγη|λιγα|λιγεσ|λιγουσ|ενα|μια|ενασ|το|τη|την|τα|τον|τισ|τουσ|ο|η|οι|κι|και)\\s+",
    )

    /** "milk, eggs and bread" → [Milk, Eggs, Bread]. */
    fun items(spoken: String): List<String> =
        spoken.split(Regex("\\s*(?:,|;|&|(?<![\\p{L}])(?:and|και|κι|plus)(?![\\p{L}]))\\s*", RegexOption.IGNORE_CASE))
            .map { it.trim().trim('.', '"', '«', '»') }
            .map { s ->
                var t = s
                while (true) {
                    val m = ARTICLES.find(VoiceParser.normalize(t)) ?: break
                    t = t.substring(m.range.last + 1)
                }
                t.trim()
            }
            .filter { it.isNotEmpty() }
            .map { it.replaceFirstChar { c -> c.titlecase() } }

    // ------------------------------------------------------------------
    // Doing
    // ------------------------------------------------------------------
    private fun stem(w0: String): String { val w = if (w0.length > 3 && w0.endsWith("s") && !w0.endsWith("ss")) w0.dropLast(1) else w0; return if (w.length > 4) w.take(w.length - (if (w.length > 6) 2 else 1)) else w }
    private fun words(s: String) = VoiceParser.normalize(s).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length > 1 }.map(::stem).toSet()

    /** Does the spoken [what] mean this item? ("milk" ⇄ "Milk", «γάλα» ⇄ «Γάλα 2 λίτρα», "eggs" ⇄ "Egg") */
    fun matches(item: ListItem, what: String): Boolean {
        val w = words(what)
        if (w.isEmpty()) return false
        return w.all { it in words(item.text) } || words(item.text).all { it in w }
    }

    fun inList(all: List<ListItem>, key: String) = all.filter { it.list == key }

    fun apply(cmd: ListCommand, all: List<ListItem>, nowMillis: Long = System.currentTimeMillis()): ListOutcome {
        val greek = cmd.greek
        return when (cmd) {
            is ListCommand.Add -> {
                val existing = inList(all, cmd.list)
                val fresh = cmd.items.filter { it -> existing.none { e -> matches(e, it) && matches(ListItem(list = "", text = it), e.text) } }
                val added = fresh.map { ListItem(list = cmd.list, text = it, createdAt = nowMillis) }
                val what = joinWords(cmd.items, greek)
                val speech = when {
                    added.isEmpty() -> if (greek) "Το $what είναι ήδη στη λίστα." else "$what is already on ${listPhrase(cmd.list, false)}."
                    else -> if (greek) "Πρόσθεσα $what στ${listPhrase(cmd.list, true).removePrefix("τ")}." else "Added $what to ${listPhrase(cmd.list, false)}."
                }
                ListOutcome(all + added, speech, if (added.isEmpty()) null else all)
            }
            is ListCommand.Note -> {
                val note = ListItem(list = NOTES, text = cmd.text, createdAt = nowMillis)
                ListOutcome(all + note, if (greek) "Το σημείωσα." else "Noted.", all, listOf(cmd.text))
            }
            is ListCommand.Read -> {
                val items = inList(all, cmd.list).let { if (cmd.list == NOTES) it.sortedByDescending { n -> n.createdAt } else it }
                val speech = when {
                    items.isEmpty() && cmd.list == NOTES -> if (greek) "Δεν έχετε σημειώσεις." else "You have no notes."
                    items.isEmpty() -> if (greek) "Η λίστα «${name(cmd.list, true)}» είναι άδεια." else "Your ${name(cmd.list, false).lowercase()} list is empty."
                    cmd.list == NOTES -> {
                        val top = items.take(5)
                        (if (greek) "Έχετε ${items.size} ${if (items.size == 1) "σημείωση" else "σημειώσεις"}. " else "You have ${items.size} ${if (items.size == 1) "note" else "notes"}. ") +
                            top.joinToString(" ") { it.text.trimEnd('.') + "." } +
                            (if (items.size > 5) (if (greek) " Και ${items.size - 5} ακόμα στην εφαρμογή." else " And ${items.size - 5} more in the app.") else "")
                    }
                    else -> {
                        val listName = name(cmd.list, greek)
                        (if (greek) "Στη λίστα «$listName» ${if (items.size == 1) "έχετε ένα πράγμα" else "έχετε ${items.size}"}: " else "${listName}: ${items.size} ${if (items.size == 1) "item" else "items"}. ") +
                            joinWords(items.take(12).map { it.text }, greek) + "." +
                            (if (items.size > 12) (if (greek) " Και ${items.size - 12} ακόμα." else " And ${items.size - 12} more.") else "")
                    }
                }
                ListOutcome(all, speech, null, items.map { it.text })
            }
            is ListCommand.Remove -> {
                val gone = inList(all, cmd.list).filter { item -> cmd.items.any { matches(item, it) } }
                if (gone.isEmpty()) {
                    ListOutcome(all, if (greek) "Δεν το βρήκα στη λίστα." else "I couldn't find that on ${listPhrase(cmd.list, false)}.", null)
                } else {
                    val ids = gone.map { it.id }.toSet()
                    val left = all.filterNot { it.id in ids }
                    val what = joinWords(gone.map { it.text }, greek)
                    val rest = inList(left, cmd.list).size
                    val tail = if (cmd.list == SHOPPING && rest == 0) (if (greek) " Η λίστα για ψώνια είναι άδεια." else " Your shopping list is now empty.") else ""
                    ListOutcome(left, (if (greek) "Έβγαλα $what." else "Removed $what.") + tail, all)
                }
            }
            is ListCommand.Clear -> {
                val gone = inList(all, cmd.list)
                if (gone.isEmpty()) ListOutcome(all, if (greek) "Είναι ήδη άδεια." else "It's already empty.", null)
                else ListOutcome(
                    all.filterNot { it.list == cmd.list },
                    if (greek) "Άδειασα ${listPhrase(cmd.list, true)}: ${gone.size} ${if (gone.size == 1) "πράγμα" else "πράγματα"}."
                    else "Cleared ${listPhrase(cmd.list, false)}: ${gone.size} ${if (gone.size == 1) "item" else "items"}.",
                    all,
                )
            }
        }
    }

    private fun joinWords(items: List<String>, greek: Boolean): String {
        val l = items.map { it.lowercase() }
        return when (l.size) {
            0 -> ""
            1 -> l[0]
            else -> l.dropLast(1).joinToString(", ") + (if (greek) " και " else " and ") + l.last()
        }
    }

    /** List keys in a stable order: shopping first, then other lists, notes last. */
    fun keys(all: List<ListItem>): List<String> {
        val ks = all.map { it.list }.distinct()
        return listOf(SHOPPING) + ks.filter { it != SHOPPING && it != NOTES }.sorted() + listOf(NOTES)
    }

    // ------------------------------------------------------------------
    // Storage (a JSON string in the app's settings, so backups include it)
    // ------------------------------------------------------------------
    fun toJson(items: List<ListItem>): String = JSONArray().apply {
        items.forEach { put(JSONObject().put("id", it.id).put("list", it.list).put("text", it.text).put("at", it.createdAt)) }
    }.toString()

    fun fromJson(s: String?): List<ListItem> = runCatching {
        val a = JSONArray(s ?: return emptyList())
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val text = o.optString("text").takeIf { it.isNotBlank() } ?: return@mapNotNull null
            ListItem(o.optString("id", UUID.randomUUID().toString()), o.optString("list", NOTES), text, o.optLong("at", 0L))
        }
    }.getOrDefault(emptyList())
}
