package com.tempo.planner.core

/**
 * Alert sounds: each kind of Vektor notification can have its own sound, chosen in Settings.
 *
 * Android fixes a notification channel's sound when the channel is created, so every kind has its own
 * channel and a new sound means a new channel (with a new id; see [AlertChannels]).
 */
enum class AlertKind(
    val key: String,
    val en: String,
    val el: String,
    val enHint: String,
    val elHint: String,
    /** Channel id used before alert sounds existed; kept so current installs keep their settings. */
    val legacyChannel: String? = null,
    /** Kind whose channel settings (importance, vibration) a new channel of this kind starts from. */
    val parentKey: String? = null,
) {
    REMINDER(
        "reminder", "Reminders", "Υπενθυμίσεις",
        "Appointments and tasks before they start", "Ραντεβού και εργασίες πριν ξεκινήσουν",
        legacyChannel = "reminders_v1",
    ),
    STARTING(
        "starting", "Starting now", "Ξεκινά τώρα",
        "When an appointment begins", "Όταν ξεκινά ένα ραντεβού",
        parentKey = "reminder",
    ),
    PROMISE(
        "promise", "Promises", "Υποσχέσεις",
        "The day before and on the day", "Την προηγούμενη και την ίδια μέρα",
        parentKey = "reminder",
    ),
    BIRTHDAY(
        "birthday", "Birthdays and dates", "Γενέθλια και επέτειοι",
        "Early reminders and on the day", "Νωρίτερα και την ίδια μέρα",
        parentKey = "reminder",
    ),
    PLACE(
        "place", "Place reminders", "Υπενθυμίσεις τοποθεσίας",
        "When you arrive or leave", "Όταν φτάνετε ή φεύγετε",
        parentKey = "reminder",
    ),
    BRIEFING(
        "briefing", "Morning briefing", "Πρωινή ενημέρωση",
        "Your day and the headlines", "Η μέρα σας και οι ειδήσεις",
        legacyChannel = "briefing_v1",
    ),
    WRAP(
        "wrap", "End-of-day wrap", "Απολογισμός ημέρας",
        "What's still open in the evening", "Τι έμεινε ανοιχτό το βράδυ",
        parentKey = "briefing",
    ),
    ;

    fun label(greek: Boolean) = if (greek) el else en
    fun hint(greek: Boolean) = if (greek) elHint else enHint
    val parent: AlertKind? get() = parentKey?.let { k -> entries.first { it.key == k } }

    companion object {
        fun ofKey(key: String?): AlertKind? = entries.firstOrNull { it.key == key }

        /** Which kind of alert a reminder notification is. "Starting now" wins over everything else. */
        fun forReminder(startingNow: Boolean, promise: Boolean, personalDate: Boolean): AlertKind = when {
            startingNow -> STARTING
            promise -> PROMISE
            personalDate -> BIRTHDAY
            else -> REMINDER
        }
    }
}

/** A sound bundled with Vektor, in res/raw/[res].ogg. Made for the app; free to use. */
data class VektorTone(val id: String, val en: String, val el: String, val res: String) {
    fun label(greek: Boolean) = if (greek) el else en
}

object VektorTones {
    val all = listOf(
        VektorTone("pulse", "Pulse", "Παλμός", "vektor_pulse"),
        VektorTone("signal", "Signal", "Σήμα", "vektor_signal"),
        VektorTone("beacon", "Beacon", "Φάρος", "vektor_beacon"),
        VektorTone("chime", "Chime", "Καμπανάκι", "vektor_chime"),
        VektorTone("glass", "Glass", "Κρύσταλλο", "vektor_glass"),
        VektorTone("ember", "Ember", "Θράκα", "vektor_ember"),
        VektorTone("orbit", "Orbit", "Τροχιά", "vektor_orbit"),
    )

    fun byId(id: String?): VektorTone? = all.firstOrNull { it.id == id }
}

/** What an alert sounds like. Stored as a short string (see [encode] / [decode]). */
sealed class SoundChoice {
    /** The phone's default notification sound (follows the phone's own setting). */
    data object PhoneDefault : SoundChoice()
    data object Silent : SoundChoice()
    data class Vektor(val tone: VektorTone) : SoundChoice()
    /** A sound picked from the phone's list. [title] is remembered for display. */
    data class Phone(val uri: String, val title: String) : SoundChoice()

    fun encode(): String = when (this) {
        PhoneDefault -> "default"
        Silent -> "silent"
        is Vektor -> "vektor:" + tone.id
        is Phone -> "phone:" + title.replace("\n", " ") + "\n" + uri
    }

    fun label(greek: Boolean): String = when (this) {
        PhoneDefault -> if (greek) "Προεπιλογή τηλεφώνου" else "Phone default"
        Silent -> if (greek) "Χωρίς ήχο" else "Silent"
        is Vektor -> "Vektor · " + tone.label(greek)
        is Phone -> title.ifBlank { if (greek) "Ήχος τηλεφώνου" else "Phone sound" }
    }

    companion object {
        /** Anything unreadable (or a bundled sound that no longer exists) falls back to [fallback]. */
        fun decode(s: String?, fallback: SoundChoice = PhoneDefault): SoundChoice {
            if (s.isNullOrBlank()) return fallback
            return when {
                s == "default" -> PhoneDefault
                s == "silent" -> Silent
                s.startsWith("vektor:") -> VektorTones.byId(s.removePrefix("vektor:"))?.let { Vektor(it) } ?: fallback
                s.startsWith("phone:") -> {
                    val body = s.removePrefix("phone:")
                    val title = body.substringBefore('\n')
                    val uri = body.substringAfter('\n', "")
                    if (uri.isBlank()) fallback else Phone(uri, title)
                }
                else -> fallback
            }
        }
    }
}

object AlertSounds {
    /**
     * Out of the box every kind sounds different, so you can tell them apart without looking.
     * Reminders and the briefing keep the phone's sound they always had.
     */
    fun defaultFor(kind: AlertKind): SoundChoice = when (kind) {
        AlertKind.REMINDER, AlertKind.BRIEFING -> SoundChoice.PhoneDefault
        AlertKind.STARTING -> tone("beacon")
        AlertKind.PROMISE -> tone("signal")
        AlertKind.BIRTHDAY -> tone("chime")
        AlertKind.PLACE -> tone("orbit")
        AlertKind.WRAP -> tone("ember")
    }

    private fun tone(id: String) = SoundChoice.Vektor(VektorTones.byId(id)!!)

    /** The saved choice for [kind], or its default. */
    fun choice(kind: AlertKind, saved: String?): SoundChoice = SoundChoice.decode(saved, defaultFor(kind))

    /** Value to save: null when it is the default, so a later change of default still applies. */
    fun toSave(kind: AlertKind, choice: SoundChoice): String? = if (choice == defaultFor(kind)) null else choice.encode()
}

/**
 * Which notification channel each alert kind uses.
 *
 * Android keeps a channel's sound once created, and re-creating a deleted id brings the old settings back.
 * So a new sound always gets a never-used id: `alert_<kind>_<stamp>`, where stamp is a fresh time code.
 * The old channel of that kind is then deleted, so the phone's settings never show duplicates.
 */
object AlertChannels {
    const val PREFIX = "alert_"

    fun idFor(kind: AlertKind, stamp: Long): String = PREFIX + kind.key + "_" + stamp.toString(36)

    /** True if [channelId] is one of this kind's channels (current, older or the pre-sounds one). */
    fun belongsTo(kind: AlertKind, channelId: String): Boolean =
        channelId == kind.legacyChannel || channelId.startsWith(PREFIX + kind.key + "_")

    /** What to do so that [kind] has exactly one working channel. */
    data class Plan(
        /** The channel to post to. */
        val id: String,
        /** Create [id] (with the chosen sound) before posting. */
        val create: Boolean,
        /** Channels of this kind to delete (after [id] exists). */
        val delete: List<String>,
    )

    /**
     * @param stored the channel id saved for [kind], or null on first run.
     * @param existing ids of the channels the app has now.
     * @param stamp a fresh time code, used if a new id is needed.
     * @param soundChanged the user just picked a new sound: always move to a new channel.
     */
    fun plan(kind: AlertKind, stored: String?, existing: Collection<String>, stamp: Long, soundChanged: Boolean = false): Plan {
        val current = when {
            soundChanged -> null
            stored != null && stored in existing && belongsTo(kind, stored) -> stored
            // First run after the update: keep the pre-sounds channel (and the user's settings on it).
            stored == null && kind.legacyChannel != null && kind.legacyChannel in existing -> kind.legacyChannel
            else -> null
        }
        val id = current ?: newId(kind, stamp, existing + listOfNotNull(stored))
        val delete = existing.filter { it != id && belongsTo(kind, it) }
        return Plan(id, create = current == null, delete = delete)
    }

    /** A fresh id that differs from every id used so far (also if the clock went back). */
    private fun newId(kind: AlertKind, stamp: Long, used: Collection<String>): String {
        var s = stamp
        while (idFor(kind, s) in used) s++
        return idFor(kind, s)
    }
}
