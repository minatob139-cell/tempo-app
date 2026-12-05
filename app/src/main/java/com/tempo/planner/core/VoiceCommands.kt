package com.tempo.planner.core

import java.util.Locale

/**
 * The "Voice commands" help list: what you can say to Vektor, grouped, in English and Greek.
 *
 * Every example here is checked by VoiceCommandsTest: it must reach the intent named in [check]
 * through the real parser and assistant. So when the parser changes, this list can't silently go stale.
 * Add an example here whenever a new voice command is added.
 */
object VoiceCommands {

    /** What an example must do when said. Used by the test, and to decide whether "Ask" is safe to offer. */
    enum class Check(val safeToTry: Boolean = false) {
        CREATE_TIMED, CREATE_TASK, REPEAT, REMINDER, BIRTHDAY, PROMISE,
        PROMISE_QUERY(true), GAME_PLAN(true), NEXT(true), DAY(true), WEEK(true), FREE(true),
        STILL_OPEN(true), BIRTHDAY_QUERY(true), NEWS(true), MORE_NEWS(true),
        /** "More" / «κι άλλα»: understood as more news only right after the headlines. */
        MORE_AFTER_NEWS,
        MOVE_ALL, CANCEL, MOVE, DONE, HELP,
        /** Dials a contact (names match in Greek and English). */
        CALL,
        /** A reminder whose notification has a Call button. */
        CALL_REMINDER,
        /** A message: read back, sent after a yes (SMS), or opened ready in WhatsApp / Viber. */
        MESSAGE,
    }

    data class Example(val en: String, val el: String, val check: Check, val noteEn: String? = null, val noteEl: String? = null) {
        fun text(greek: Boolean) = if (greek) el else en
        fun note(greek: Boolean) = if (greek) noteEl else noteEn
    }

    data class Group(val titleEn: String, val titleEl: String, val hintEn: String, val hintEl: String, val examples: List<Example>) {
        fun title(greek: Boolean) = if (greek) titleEl else titleEn
        fun hint(greek: Boolean) = if (greek) hintEl else hintEn
    }

    val groups: List<Group> = listOf(
        Group(
            "Add appointments and tasks", "Ραντεβού και εργασίες",
            "Say what, when and the time. With a date and a time it can save at once (with Undo). Without a time it becomes a task.",
            "Πείτε τι, πότε και τι ώρα. Με ημερομηνία και ώρα μπορεί να αποθηκευτεί αμέσως (με Αναίρεση). Χωρίς ώρα γίνεται εργασία.",
            listOf(
                Example("Dentist tomorrow at 10am", "Οδοντίατρος αύριο στις 10 το πρωί", Check.CREATE_TIMED),
                Example("Dinner with Nikos on Saturday at 9", "Δείπνο με τον Νίκο το Σάββατο στις 9", Check.CREATE_TIMED,
                    "Dinner, drinks or cinema at 9 means 9 in the evening.", "Δείπνο, ποτό ή σινεμά στις 9 σημαίνει 9 το βράδυ."),
                Example("Meeting with Anna on 12 December at 3pm", "Συνάντηση με την Άννα στις 12 Δεκεμβρίου στις 3 το μεσημέρι", Check.CREATE_TIMED),
                Example("Coffee with Eleni in half an hour", "Καφές με την Ελένη σε μισή ώρα", Check.CREATE_TIMED),
                Example("Call the bank on Friday", "Τηλεφώνημα στην τράπεζα την Παρασκευή", Check.CREATE_TASK),
            ),
        ),
        Group(
            "Repeats", "Επαναλήψεις",
            "Add every day, every Monday, every weekday, every month or every year.",
            "Προσθέστε κάθε μέρα, κάθε Δευτέρα, κάθε εργάσιμη, κάθε μήνα ή κάθε χρόνο.",
            listOf(
                Example("Gym every Monday and Wednesday at 7am", "Γυμναστήριο κάθε Δευτέρα και Τετάρτη στις 7 το πρωί", Check.REPEAT),
                Example("Team call every weekday at 9:30", "Σύσκεψη κάθε εργάσιμη στις 9:30", Check.REPEAT),
                Example("Vitamins every day at 9am", "Βιταμίνες κάθε μέρα στις 9 το πρωί", Check.REPEAT),
                Example("Board meeting the first Monday of every month at 10am", "Συμβούλιο κάθε πρώτη Δευτέρα του μήνα στις 10 το πρωί", Check.REPEAT),
                Example("Pay the rent on the 1st of every month", "Ενοίκιο στις 1 κάθε μήνα", Check.REPEAT),
            ),
        ),
        Group(
            "Reminders", "Υπενθυμίσεις",
            "Add one or more reminders to anything you create.",
            "Προσθέστε μία ή περισσότερες υπενθυμίσεις σε ό,τι δημιουργείτε.",
            listOf(
                Example("Flight to London on Friday at 6pm, remind me a day before and 2 hours before",
                    "Πτήση για Λονδίνο την Παρασκευή στις 6 το απόγευμα, θύμισέ μου μία μέρα πριν και 2 ώρες πριν", Check.REMINDER),
                Example("Doctor on Tuesday at 11am, remind me 30 minutes before", "Γιατρός την Τρίτη στις 11 το πρωί, θύμισέ μου 30 λεπτά πριν", Check.REMINDER),
                Example("Remind me to call mum in 20 minutes", "Θύμισέ μου να πάρω τη μαμά σε 20 λεπτά", Check.CREATE_TIMED),
            ),
        ),
        Group(
            "Calls and messages", "Κλήσεις και μηνύματα",
            "Say a name from your contacts, in Greek or English: Nikos finds Νίκος too. If two people fit, Vektor asks which one. Messages are read back and sent only after your yes; WhatsApp and Viber open with the message ready.",
            "Πείτε ένα όνομα από τις επαφές σας, στα ελληνικά ή στα αγγλικά: το Νίκος βρίσκει και τον Nikos. Αν ταιριάζουν δύο, σας ρωτάει ποιον. Τα μηνύματα διαβάζονται πρώτα και στέλνονται μόνο με το «ναι» σας· το WhatsApp και το Viber ανοίγουν με το μήνυμα έτοιμο.",
            listOf(
                Example("Call Maria", "Πάρε τη Μαρία τηλέφωνο", Check.CALL),
                Example("Call mum", "Τηλεφώνησε στη μαμά", Check.CALL),
                Example("Remind me to call Nikos at 5pm", "Θύμισέ μου να πάρω τον Νίκο στις 5 το απόγευμα", Check.CALL_REMINDER,
                    "The reminder has a Call button.", "Η υπενθύμιση έχει κουμπί Κλήση."),
                Example("Text Maria that I'm running late", "Στείλε μήνυμα στη Μαρία ότι αργώ", Check.MESSAGE),
                Example("WhatsApp Nikos that I'm on my way", "Στείλε viber στον Νίκο ότι έρχομαι", Check.MESSAGE),
            ),
        ),
        Group(
            "Promises", "Υποσχέσεις",
            "Start with “I promised” and say to whom, what and by when. You get a nudge the day before and on the day.",
            "Ξεκινήστε με «Υποσχέθηκα» και πείτε σε ποιον, τι και μέχρι πότε. Σας το θυμίζει την προηγούμενη μέρα και την ίδια μέρα.",
            listOf(
                Example("I promised Maria the numbers by Thursday", "Υποσχέθηκα στη Μαρία να στείλω τα νούμερα μέχρι την Πέμπτη", Check.PROMISE),
                Example("I owe Nikos a call by Friday", "Χρωστάω στον Νίκο ένα τηλεφώνημα μέχρι την Παρασκευή", Check.PROMISE),
                Example("What did I promise?", "Τι υποσχέθηκα;", Check.PROMISE_QUERY),
                Example("What did I promise Maria?", "Τι υποσχέθηκα στη Μαρία;", Check.PROMISE_QUERY),
            ),
        ),
        Group(
            "Ask about your schedule", "Ερωτήσεις για το πρόγραμμα",
            "Ask in your own words: today, tomorrow, a day or the week.",
            "Ρωτήστε με δικά σας λόγια: σήμερα, αύριο, μια μέρα ή την εβδομάδα.",
            listOf(
                Example("What's next?", "Τι ακολουθεί;", Check.NEXT),
                Example("What do I have tomorrow?", "Τι έχω αύριο;", Check.DAY),
                Example("What's my week?", "Τι έχω αυτή την εβδομάδα;", Check.WEEK),
                Example("Am I free at 3pm?", "Είμαι ελεύθερος στις 3 το μεσημέρι;", Check.FREE),
            ),
        ),
        Group(
            "Briefing and news", "Ενημέρωση και ειδήσεις",
            "The game plan is your day in one go: what's first, promises due and gaps.",
            "Το πλάνο είναι η μέρα σας με μια ματιά: τι είναι πρώτο, υποσχέσεις που λήγουν και κενά.",
            listOf(
                Example("What's my game plan?", "Ποιο είναι το πλάνο;", Check.GAME_PLAN),
                Example("What's the news?", "Πες μου τις ειδήσεις", Check.NEWS),
                Example("More news", "Κι άλλες ειδήσεις", Check.MORE_NEWS),
                Example("More", "Κι άλλα", Check.MORE_AFTER_NEWS,
                    "Right after the headlines.", "Αμέσως μετά τις ειδήσεις."),
            ),
        ),
        Group(
            "Change something", "Αλλαγές",
            "Name the entry and, if needed, the day. Every change has Undo. For a repeat, only that day changes.",
            "Πείτε ποιο ραντεβού και, αν χρειάζεται, ποια μέρα. Κάθε αλλαγή έχει Αναίρεση. Σε επανάληψη αλλάζει μόνο εκείνη η μέρα.",
            listOf(
                Example("Cancel the dentist tomorrow", "Ακύρωσε τον οδοντίατρο αύριο", Check.CANCEL),
                Example("Move the gym to Friday at 6pm", "Μετέφερε το γυμναστήριο για την Παρασκευή στις 6 το απόγευμα", Check.MOVE),
                Example("Mark the bank call as done", "Τελείωσα το τηλεφώνημα στην τράπεζα", Check.DONE),
            ),
        ),
        Group(
            "End of the day", "Τέλος της ημέρας",
            "See what's left and carry it over.",
            "Δείτε τι έμεινε και μεταφέρετέ το.",
            listOf(
                Example("What's still open?", "Τι έμεινε;", Check.STILL_OPEN),
                Example("Move everything to tomorrow", "Μετέφερε τα υπόλοιπα για αύριο", Check.MOVE_ALL),
            ),
        ),
        Group(
            "Birthdays", "Γενέθλια",
            "Birthdays and anniversaries repeat every year, with an early reminder.",
            "Γενέθλια και επέτειοι επαναλαμβάνονται κάθε χρόνο, με υπενθύμιση νωρίτερα.",
            listOf(
                Example("Maria's birthday on 12 March every year", "Γενέθλια Μαρίας 12 Μαρτίου κάθε χρόνο", Check.BIRTHDAY),
                Example("Whose birthday is coming up?", "Ποιος έχει γενέθλια;", Check.BIRTHDAY_QUERY),
            ),
        ),
        Group(
            "Help", "Βοήθεια",
            "Opens this list.",
            "Ανοίγει αυτή τη λίστα.",
            listOf(
                Example("What can I say?", "Βοήθεια", Check.HELP),
            ),
        ),
    )

    val all: List<Example> get() = groups.flatMap { it.examples }

    // Whole-request patterns only, so "Help Maria move on Saturday at 10" still creates an appointment.
    private val HELP = Regex(
        "^(?:hey |ok |okay |vektor,? |tempo,? )?(?:" +
            "help(?: me)?(?: please)?|i need help|" +
            "what can i (?:say|ask|do)|what can you do|what do i say|what should i say|how do i use (?:you|this|vektor)|" +
            "(?:show me |show |list |read me )?(?:the |all |your )?(?:voice )?commands|voice help|" +
            "βοηθεια|βοηθησε με|χρειαζομαι βοηθεια|τι μπορω να (?:πω|ρωτησω|κανω)|τι μπορεισ να κανεισ|τι να πω|" +
            "(?:δειξε μου |πεσ μου )?(?:τισ )?(?:φωνητικεσ )?εντολεσ" +
            ")(?: please)?[.!?;]*$",
    )

    fun isHelpRequest(text: String): Boolean = HELP.matches(normalize(text))

    /** What Vektor says when it opens the list. */
    fun openSpeech(greek: Boolean) =
        if (greek) "Αυτά μπορείτε να μου πείτε. Πατήστε ένα παράδειγμα για να το ακούσετε."
        else "Here's what you can say. Tap an example to hear it."

    private fun normalize(t: String): String =
        java.text.Normalizer.normalize(t.lowercase(Locale.ROOT).trim(), java.text.Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace('ς', 'σ')
            .replace(Regex("[,:]"), "")
            .replace(Regex("\\s+"), " ")
}
