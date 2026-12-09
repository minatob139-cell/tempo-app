package com.tempo.planner.core

// =====================================================================
// Welcome cards (first launch), "What's new" (after an update) and the
// "What Vektor can do" page in Settings. All text is bundled: nothing is downloaded.
// =====================================================================

/** Which intro shows when the app opens. */
enum class IntroKind { WELCOME, WHATS_NEW }

/** The picture drawn at the top of a welcome card. */
enum class IntroIcon { VOICE, DECK, TASKS, PRIVATE }

/**
 * One welcome card: a title, two or three short lines and example commands to try.
 * The examples are taken from [VoiceCommands], so VoiceCommandsTest already checks that they work.
 */
data class IntroCard(
    val icon: IntroIcon,
    val titleEn: String, val titleEl: String,
    val bodyEn: String, val bodyEl: String,
    val examples: List<VoiceCommands.Example>,
) {
    fun title(greek: Boolean) = if (greek) titleEl else titleEn
    fun body(greek: Boolean) = if (greek) bodyEl else bodyEn
}

/** The "What's new" notes of one version, shown once after updating to it. */
data class ReleaseNotes(val versionCode: Int, val versionName: String, val itemsEn: List<String>, val itemsEl: List<String>) {
    fun items(greek: Boolean) = if (greek) itemsEl else itemsEn
}

object Intro {

    /** An example from the Voice commands list, found by its English text. */
    fun example(en: String): VoiceCommands.Example =
        VoiceCommands.groups.flatMap { it.examples }.firstOrNull { it.en == en }
            ?: error("No voice command example \"$en\"")

    val welcome: List<IntroCard> by lazy {
        listOf(
            IntroCard(
                IntroIcon.VOICE,
                "Just talk to it", "Απλώς μιλήστε του",
                "Tap the mic and say it the way you would to a person. Vektor writes the appointment, asks if something is unclear and reminds you on time. Every change has Undo.",
                "Πατήστε το μικρόφωνο και πείτε το όπως θα το λέγατε σε έναν άνθρωπο. Το Vektor γράφει το ραντεβού, ρωτά αν κάτι δεν είναι σαφές και σας θυμίζει στην ώρα σας. Κάθε αλλαγή έχει Αναίρεση.",
                listOf(example("Dentist tomorrow at 10am"), example("Gym every Monday and Wednesday at 7am")),
            ),
            IntroCard(
                IntroIcon.DECK,
                "Your day at a glance", "Η μέρα σας με μια ματιά",
                "The home screen shows live tiles: next up, weather, timer, shopping list, promises and birthdays. Ask for a brief in the morning and a recap in the evening.",
                "Η αρχική οθόνη δείχνει ζωντανά πλακίδια: επόμενο, καιρό, χρονόμετρο, λίστα για ψώνια, υποσχέσεις και γενέθλια. Ζητήστε ενημέρωση το πρωί και απολογισμό το βράδυ.",
                listOf(example("Brief me"), example("What's next?")),
            ),
            IntroCard(
                IntroIcon.TASKS,
                "It gets things done", "Κάνει δουλειές για εσάς",
                "Calls and texts your contacts, keeps lists and notes, sets timers and alarms, and reminds you when you get home. A text is read back first and sent only after your yes.",
                "Καλεί και στέλνει μηνύματα στις επαφές σας, κρατά λίστες και σημειώσεις, βάζει χρονόμετρα και ξυπνητήρια και σας θυμίζει όταν φτάνετε σπίτι. Ένα μήνυμα διαβάζεται πρώτα και φεύγει μόνο αφού πείτε ναι.",
                listOf(example("Text Maria that I'm running late"), example("Add milk and eggs to the shopping list")),
            ),
            IntroCard(
                IntroIcon.PRIVATE,
                "Yours, on this phone", "Δικό σας, σε αυτό το τηλέφωνο",
                "Your schedule, lists and notes stay on this phone: no account, no ads, no tracking. Weather and news go online only if you use them. Forgot a command? Say “help”.",
                "Το πρόγραμμα, οι λίστες και οι σημειώσεις σας μένουν σε αυτό το τηλέφωνο: χωρίς λογαριασμό, διαφημίσεις ή παρακολούθηση. Ο καιρός και οι ειδήσεις συνδέονται στο διαδίκτυο μόνο αν τα χρησιμοποιείτε. Ξεχάσατε μια εντολή; Πείτε «βοήθεια».",
                listOf(example("What can I say?")),
            ),
        )
    }

    /**
     * What's new, newest first. Add an entry with every release that has something to tell
     * (versionCode as in app/build.gradle.kts). Keep it to a few short lines; the README has the details.
     */
    val releases: List<ReleaseNotes> = listOf(
        ReleaseNotes(
            16, "0.10.0",
            listOf(
                "Android Auto: today's list on the car screen, the mic for voice commands and reminders read aloud while you drive.",
                "Big screens: on a Fold's inner screen or a tablet, the home screen and Settings use two columns.",
                "A short welcome for new installs, and this card after each update.",
                "Settings → What Vektor can do: the welcome cards and recent updates, any time.",
            ),
            listOf(
                "Android Auto: η λίστα της ημέρας στην οθόνη του αυτοκινήτου, μικρόφωνο για εντολές και υπενθυμίσεις φωναχτά.",
                "Μεγάλες οθόνες: σε εσωτερική οθόνη Fold ή σε tablet, η αρχική οθόνη και οι Ρυθμίσεις έχουν δύο στήλες.",
                "Ένα σύντομο καλωσόρισμα στην πρώτη εγκατάσταση, και αυτή η κάρτα μετά από κάθε ενημέρωση.",
                "Ρυθμίσεις → Τι μπορεί να κάνει το Vektor: οι κάρτες καλωσορίσματος και οι πρόσφατες ενημερώσεις, όποτε θέλετε.",
            ),
        ),
        ReleaseNotes(
            15, "0.9.0",
            listOf(
                "Settings is a short menu of six groups, with a line that says whether the phone is set up.",
                "+ Add next to the mic: appointment, task, promise, birthday, shopping item or note.",
                "Tiles with nothing to show step aside; weather has a refresh button.",
                "Choose your news topics, region and number of headlines.",
                "Vektor stops listening by itself when you stop talking.",
            ),
            listOf(
                "Οι Ρυθμίσεις είναι ένα σύντομο μενού με έξι ομάδες και μια γραμμή που λέει αν το τηλέφωνο είναι έτοιμο.",
                "+ Προσθήκη δίπλα στο μικρόφωνο: ραντεβού, εργασία, υπόσχεση, γενέθλια, είδος για ψώνια ή σημείωση.",
                "Τα πλακίδια χωρίς περιεχόμενο κρύβονται· ο καιρός έχει κουμπί ανανέωσης.",
                "Διαλέξτε θέματα, περιοχή και πλήθος ειδήσεων.",
                "Το Vektor σταματά να ακούει μόνο του όταν σταματάτε να μιλάτε.",
            ),
        ),
    )

    /** Most "What's new" lines shown on the card after an update (newest first). */
    const val MAX_NEW_ITEMS = 6

    /**
     * What to show when the app opens.
     * [lastSeen] is the version whose intro was last closed on this phone (0 = never recorded:
     * a new install, or an update from a version before this feature).
     * [freshInstall] is true when the app was installed, not updated, and holds no entries yet.
     * A new install gets the welcome only, never "What's new" as well.
     */
    fun decide(current: Int, lastSeen: Int, freshInstall: Boolean): IntroKind? = when {
        lastSeen >= current -> null
        lastSeen == 0 && freshInstall -> IntroKind.WELCOME
        lastSeen == 0 -> if (notesFor(current) != null) IntroKind.WHATS_NEW else null
        notesSince(lastSeen, current).isNotEmpty() -> IntroKind.WHATS_NEW
        else -> null
    }

    /** The newest notes for this version or earlier (a version with nothing new reuses the last ones). */
    fun notesFor(current: Int): ReleaseNotes? = releases.filter { it.versionCode <= current }.maxByOrNull { it.versionCode }

    /** Every version newer than [lastSeen] up to [current], newest first. */
    fun notesSince(lastSeen: Int, current: Int): List<ReleaseNotes> =
        releases.filter { it.versionCode in (lastSeen + 1)..current }.sortedByDescending { it.versionCode }

    /**
     * The versions shown on the card after an update: everything since [lastSeen]
     * (only the current version when that is unknown), newest first, at most [MAX_NEW_ITEMS] lines in all.
     */
    fun whatsNew(lastSeen: Int, current: Int): List<ReleaseNotes> {
        val all = if (lastSeen == 0) listOfNotNull(notesFor(current)) else notesSince(lastSeen, current)
        var left = MAX_NEW_ITEMS
        return all.mapNotNull { r ->
            if (left <= 0) return@mapNotNull null
            val n = minOf(left, r.itemsEn.size)
            left -= n
            r.copy(itemsEn = r.itemsEn.take(n), itemsEl = r.itemsEl.take(n))
        }
    }

    /** The heading of the "What's new" card: "What's new in 0.10" (the patch number is dropped when it is 0). */
    fun heading(versionName: String, greek: Boolean): String {
        val short = versionName.split('.').let { p -> if (p.size == 3 && p[2] == "0") "${p[0]}.${p[1]}" else versionName }
        return if (greek) "Τι νέο στην έκδοση $short" else "What's new in $short"
    }
}
