package com.tempo.planner.core

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * Place reminders: "remind me to call mum when I get home", "when I leave work remind me to buy bread",
 * «θύμισέ μου να πάρω τη μαμά όταν φτάσω σπίτι», «όταν φύγω από τη δουλειά θύμισέ μου να…».
 * Home and work are set once in Settings. The phone itself notices when you arrive or leave;
 * your location never leaves the phone.
 */
enum class Place { HOME, WORK }
enum class PlaceTrigger { ARRIVE, LEAVE }

data class PlaceReminder(
    val id: String = UUID.randomUUID().toString(),
    val text: String,
    val place: Place,
    val trigger: PlaceTrigger,
    val createdAt: Long = System.currentTimeMillis(),
)

/** A saved spot (home or work), with the circle that counts as "there". */
data class PlacePoint(val lat: Double, val lon: Double, val radiusM: Float = 150f) {
    fun encode() = "$lat,$lon,$radiusM"
    companion object {
        fun decode(s: String?): PlacePoint? = runCatching {
            val p = s!!.split(',')
            PlacePoint(p[0].toDouble(), p[1].toDouble(), p.getOrNull(2)?.toFloat() ?: 150f)
        }.getOrNull()
    }
}

object Places {
    private const val LEAD = "^(?:(?:hey|ok|okay|please|vektor|tempo|can you|could you|παρακαλω|μπορεισ να)[, ]+)*"
    private const val REMIND_EN = "(?:remind me|remember|don'?t let me forget|tell me|nudge me)"
    private const val WHEN_EN = "(?:when|once|as soon as|after|the moment|next time)"
    private const val ARRIVE_EN = "(?:get|arrive|come|am|'?m|reach|walk in|get back|come back|go|head|drive)"
    private const val LEAVE_EN = "(?:leave|exit|walk out of|head out of|get out of|go out of|finish at|am leaving|'?m leaving)"
    private const val WHERE_EN = "(?:home|the house|my house|my place|work|the office|my office|office|my job|the job)"

    private val EN_AFTER = Regex(
        "${LEAD}$REMIND_EN(?: to| that| about)?\\s+(.+?),?\\s+$WHEN_EN i\\s*($LEAVE_EN|$ARRIVE_EN)(?: back)?(?: (?:to|at|from|into|in))?\\s+($WHERE_EN)$",
    )
    private val EN_BEFORE = Regex(
        "${LEAD}$WHEN_EN i\\s*($LEAVE_EN|$ARRIVE_EN)(?: back)?(?: (?:to|at|from|into|in))?\\s+($WHERE_EN),?\\s+$REMIND_EN(?: to| that| about)?\\s+(.+)$",
    )

    private const val REMIND_EL = "(?:θυμισε μου|θυμισε μου|θυμησε μου|θυμιστε μου|να μου θυμισεισ|πεσ μου)"
    private const val WHEN_EL = "(?:οταν|μολισ|αμα|οποτε)"
    private const val ARRIVE_EL = "(?:φτασω|ερθω|γυρισω|μπω|ειμαι|παω|πηγαινω|φτανω|γυρναω)"
    private const val LEAVE_EL = "(?:φυγω|βγω|φευγω|σχολασω|σχολαω)"
    private const val WHERE_EL = "(?:σπιτι|δουλεια|γραφειο)"
    private const val ART_EL = "(?:(?:στο|στη|στην|απο το|απο τη|απο την|απ'? ?το|απ'? ?τη|απ'? ?την|το|τη|την)\\s+)?"

    private val EL_AFTER = Regex(
        "${LEAD}$REMIND_EL(?: να| οτι)?\\s+(.+?),?\\s+$WHEN_EL\\s+($LEAVE_EL|$ARRIVE_EL)\\s+$ART_EL($WHERE_EL)(?: μου)?$",
    )
    private val EL_BEFORE = Regex(
        "${LEAD}$WHEN_EL\\s+($LEAVE_EL|$ARRIVE_EL)\\s+$ART_EL($WHERE_EL)(?: μου)?,?\\s+$REMIND_EL(?: να| οτι)?\\s+(.+)$",
    )

    private fun place(w: String): Place = if (Regex("work|office|job|δουλεια|γραφειο").containsMatchIn(w)) Place.WORK else Place.HOME
    private fun trigger(v: String): PlaceTrigger =
        if (Regex("^(?:leave|exit|walk out|head out|get out|go out|finish|am leaving|'?m leaving|φυγω|βγω|φευγω|σχολα)").containsMatchIn(v.trim())) PlaceTrigger.LEAVE else PlaceTrigger.ARRIVE

    /** A place reminder, or null. The reminder text keeps the words as said ("Call mum"). */
    fun parse(text: String): PlaceReminder? {
        val orig = text.trim().replace(Regex("\\s+"), " ").trimEnd('?', '.', '!', ';')
        val n = VoiceParser.normalize(orig)
        fun g(m: MatchResult, i: Int) = m.groups[i]!!.range.let { orig.substring(it.first, it.last + 1) }
        fun clean(s: String) = s.trim().trim(',').let { VoiceParser.cleanTitle(it) }.ifBlank { s.trim() }.replaceFirstChar { it.titlecase() }
        (EN_AFTER.find(n) ?: EL_AFTER.find(n))?.let { m ->
            return PlaceReminder(text = clean(g(m, 1)), place = place(m.groupValues[3]), trigger = trigger(m.groupValues[2]))
        }
        (EN_BEFORE.find(n) ?: EL_BEFORE.find(n))?.let { m ->
            return PlaceReminder(text = clean(g(m, 3)), place = place(m.groupValues[2]), trigger = trigger(m.groupValues[1]))
        }
        return null
    }

    fun placeName(p: Place, greek: Boolean) = when (p) {
        Place.HOME -> if (greek) "Σπίτι" else "Home"
        Place.WORK -> if (greek) "Δουλειά" else "Work"
    }

    /** "When you get home" / «Όταν φτάσετε σπίτι». */
    fun whenText(r: PlaceReminder, greek: Boolean): String = when (r.trigger) {
        PlaceTrigger.ARRIVE -> if (greek) (if (r.place == Place.HOME) "Όταν φτάσετε σπίτι" else "Όταν φτάσετε στη δουλειά")
        else (if (r.place == Place.HOME) "When you get home" else "When you get to work")
        PlaceTrigger.LEAVE -> if (greek) (if (r.place == Place.HOME) "Όταν φύγετε από το σπίτι" else "Όταν φύγετε από τη δουλειά")
        else (if (r.place == Place.HOME) "When you leave home" else "When you leave work")
    }

    fun savedSpeech(r: PlaceReminder, greek: Boolean, placeSet: Boolean): String {
        val base = if (greek) "Εντάξει. ${whenText(r, true)}, θα σας θυμίσω: ${r.text.lowercase()}."
        else "Okay. ${whenText(r, false)}, I'll remind you: ${r.text.lowercase()}."
        if (placeSet) return base
        val where = if (r.place == Place.HOME) (if (greek) "το σπίτι" else "home") else (if (greek) "τη δουλειά" else "work")
        return base + if (greek) " Πρώτα ορίστε $where στις Ρυθμίσεις → Λειτουργίες & μέρη, όταν βρίσκεστε εκεί."
        else " First set $where in Settings → Modes & places, while you're there."
    }

    /** The geofences needed now: one per place and direction that has waiting reminders. */
    fun needed(reminders: List<PlaceReminder>): Set<Pair<Place, PlaceTrigger>> = reminders.map { it.place to it.trigger }.toSet()

    fun fenceId(p: Place, t: PlaceTrigger) = "vektor-${p.name.lowercase()}-${t.name.lowercase()}"

    fun fromFenceId(id: String): Pair<Place, PlaceTrigger>? = runCatching {
        val (_, p, t) = id.split('-')
        Place.valueOf(p.uppercase()) to PlaceTrigger.valueOf(t.uppercase())
    }.getOrNull()

    /** Which reminders fire for this fence, and which stay waiting. */
    fun fire(reminders: List<PlaceReminder>, place: Place, trigger: PlaceTrigger): Pair<List<PlaceReminder>, List<PlaceReminder>> =
        reminders.partition { it.place == place && it.trigger == trigger }

    fun toJson(list: List<PlaceReminder>): String = JSONArray().apply {
        list.forEach { put(JSONObject().put("id", it.id).put("text", it.text).put("place", it.place.name).put("trigger", it.trigger.name).put("at", it.createdAt)) }
    }.toString()

    fun fromJson(s: String?): List<PlaceReminder> = runCatching {
        val a = JSONArray(s ?: return emptyList())
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            PlaceReminder(
                id = o.optString("id", UUID.randomUUID().toString()),
                text = o.optString("text").takeIf { it.isNotBlank() } ?: return@mapNotNull null,
                place = runCatching { Place.valueOf(o.getString("place")) }.getOrDefault(Place.HOME),
                trigger = runCatching { PlaceTrigger.valueOf(o.getString("trigger")) }.getOrDefault(PlaceTrigger.ARRIVE),
                createdAt = o.optLong("at", 0L),
            )
        }
    }.getOrDefault(emptyList())
}

/**
 * Birthdays saved in the phone's contacts become yearly Vektor entries with the usual early reminder.
 * They're kept in step: a changed date is updated, a birthday removed from contacts is removed here.
 * Birthdays you added yourself are never touched, and a contact whose birthday you already have isn't added twice.
 */
data class ContactBirthday(val contactId: String, val name: String, val raw: String)

object ContactBirthdays {
    const val ID_PREFIX = "contact-bday-"
    const val NOTE_EN = "From your contacts"

    fun isFromContacts(e: Entry) = e.id.startsWith(ID_PREFIX)

    /** Contacts store birthdays as "1985-03-12", "--03-12" (no year), "19850312", "12/03/1985" or "12.03.1985". */
    fun parseDate(raw: String): Pair<java.time.MonthDay, Int?>? {
        val s = raw.trim()
        fun md(m: Int, d: Int, y: Int?) = runCatching { java.time.MonthDay.of(m, d) to y?.takeIf { it in 1850..2100 } }.getOrNull()
        Regex("^(\\d{4})-(\\d{1,2})-(\\d{1,2})").find(s)?.let { return md(it.groupValues[2].toInt(), it.groupValues[3].toInt(), it.groupValues[1].toInt()) }
        Regex("^--(\\d{1,2})-?(\\d{1,2})").find(s)?.let { return md(it.groupValues[1].toInt(), it.groupValues[2].toInt(), null) }
        Regex("^(\\d{4})(\\d{2})(\\d{2})$").find(s)?.let { return md(it.groupValues[2].toInt(), it.groupValues[3].toInt(), it.groupValues[1].toInt()) }
        Regex("^(\\d{1,2})[/.](\\d{1,2})(?:[/.](\\d{4}))?$").find(s)?.let { return md(it.groupValues[2].toInt(), it.groupValues[1].toInt(), it.groupValues[3].toIntOrNull()) }
        return null
    }

    fun title(name: String, greek: Boolean) = if (greek) "Γενέθλια: $name" else "$name's birthday"

    private fun firstWordKey(s: String) = Calling.key(s.trim().split(Regex("\\s+")).firstOrNull().orEmpty())

    /**
     * What to change so the entries match the contacts' birthdays. [enabled] false removes them all.
     * Keeps your own changes to an entry (done days, early reminder, skipped years).
     */
    fun sync(
        found: List<ContactBirthday>,
        entries: List<Entry>,
        today: java.time.LocalDate,
        greek: Boolean,
        leadDays: Int = PersonalDates.DEFAULT_LEAD_DAYS,
        reminderTime: java.time.LocalTime = FLEX_REMINDER_TIME,
        enabled: Boolean = true,
    ): Change {
        val mine = entries.filter(::isFromContacts).associateBy { it.id }
        if (!enabled) return Change(deletes = mine.keys.toList())
        val upserts = mutableListOf<Entry>()
        val keep = mutableSetOf<String>()
        for (c in found.distinctBy { it.contactId }) {
            val (md, year) = parseDate(c.raw) ?: continue
            val id = ID_PREFIX + c.contactId
            // Already there as your own entry (same day, same first name)? Leave it to you.
            val own = entries.any { e ->
                !isFromContacts(e) && e.recurrence == Recurrence.YEARLY && e.date.month == md.month && e.date.dayOfMonth == md.dayOfMonth &&
                    firstWordKey(c.name).let { k -> k.isNotEmpty() && VoiceParser.normalize(e.title).split(Regex("[^\\p{L}]+")).any { w -> Calling.key(w) == k } }
            }
            if (own) continue
            keep += id
            val firstYear = if (md.monthValue == 2 && md.dayOfMonth == 29) (today.year downTo today.year - 4).first { java.time.Year.isLeap(it.toLong()) } else today.year - 1
            val date = md.atYear(firstYear)
            val notes = NOTE_EN + (year?.let { " · born $it" } ?: "")
            val old = mine[id]
            val e = old?.copy(title = title(c.name, greek), date = date, notes = notes)
                ?: Entry(
                    id = id, title = title(c.name, greek), date = date, recurrence = Recurrence.YEARLY,
                    taskReminderTime = reminderTime, advanceDays = leadDays, category = Category.PERSONAL, notes = notes,
                )
            if (old == null || old.title != e.title || old.date != e.date || old.notes != e.notes) upserts += e
        }
        val deletes = mine.keys.filter { it !in keep }
        return Change(upserts = upserts, deletes = deletes)
    }
}

// =====================================================================
// Is the phone actually watching? (saved ≠ armed)
// =====================================================================
enum class FenceProblem { NO_PERMISSION, NO_PLACE_SET, LOCATION_OFF, TOO_MANY, TOO_FREQUENT, OTHER }

/** Whether the phone accepted the geofences for the waiting place reminders. */
sealed interface FenceState {
    /** No place reminder waiting: nothing to watch. */
    data object Idle : FenceState
    /** Asked the phone; its answer hasn't come back yet. */
    data object Arming : FenceState
    data object Armed : FenceState
    data class NotArmed(val why: FenceProblem) : FenceState
}

object FenceStatus {
    // com.google.android.gms.location.GeofenceStatusCodes, kept here so this can be tested off the phone.
    const val GEOFENCE_NOT_AVAILABLE = 1000
    const val GEOFENCE_TOO_MANY_GEOFENCES = 1001
    const val GEOFENCE_TOO_MANY_PENDING_INTENTS = 1002
    const val GEOFENCE_INSUFFICIENT_LOCATION_PERMISSION = 1004
    const val GEOFENCE_REQUEST_TOO_FREQUENT = 1005

    fun problemFor(statusCode: Int): FenceProblem = when (statusCode) {
        GEOFENCE_NOT_AVAILABLE -> FenceProblem.LOCATION_OFF
        GEOFENCE_TOO_MANY_GEOFENCES, GEOFENCE_TOO_MANY_PENDING_INTENTS -> FenceProblem.TOO_MANY
        GEOFENCE_INSUFFICIENT_LOCATION_PERMISSION -> FenceProblem.NO_PERMISSION
        GEOFENCE_REQUEST_TOO_FREQUENT -> FenceProblem.TOO_FREQUENT
        else -> FenceProblem.OTHER
    }

    /** The state for one reminder: a place that isn't set can't be armed, whatever the rest is. */
    fun forReminder(r: PlaceReminder, placeSet: Boolean, state: FenceState): FenceState =
        if (!placeSet) FenceState.NotArmed(FenceProblem.NO_PLACE_SET) else state

    /** Short line under a saved place reminder: "Saved · watching" / "Saved · not active: Location is off". */
    fun line(state: FenceState, greek: Boolean): String = when (state) {
        FenceState.Armed -> if (greek) "Αποθηκεύτηκε · ενεργή" else "Saved · active"
        FenceState.Arming, FenceState.Idle -> if (greek) "Αποθηκεύτηκε · ενεργοποίηση…" else "Saved · turning on…"
        is FenceState.NotArmed -> (if (greek) "Αποθηκεύτηκε · δεν είναι ενεργή: " else "Saved · not active: ") + reason(state.why, greek)
    }

    fun reason(p: FenceProblem, greek: Boolean): String = if (greek) when (p) {
        FenceProblem.NO_PERMISSION -> "η Τοποθεσία πρέπει να είναι «Να επιτρέπεται πάντα»"
        FenceProblem.NO_PLACE_SET -> "ορίστε το μέρος στις Ρυθμίσεις"
        FenceProblem.LOCATION_OFF -> "η Τοποθεσία του τηλεφώνου είναι κλειστή"
        FenceProblem.TOO_MANY -> "το τηλέφωνο έχει φτάσει το όριο περιοχών"
        FenceProblem.TOO_FREQUENT -> "πολλές αιτήσεις, δοκιμάστε σε λίγο"
        FenceProblem.OTHER -> "το τηλέφωνο δεν τη δέχτηκε"
    } else when (p) {
        FenceProblem.NO_PERMISSION -> "Location must be “Allow all the time”"
        FenceProblem.NO_PLACE_SET -> "set the place in Settings"
        FenceProblem.LOCATION_OFF -> "the phone's Location is off"
        FenceProblem.TOO_MANY -> "the phone's limit of watched places is reached"
        FenceProblem.TOO_FREQUENT -> "too many requests, try again shortly"
        FenceProblem.OTHER -> "the phone didn't accept it"
    }

    /** A retry can help (unlike a missing place, which needs Settings). */
    fun canRetry(state: FenceState) = state is FenceState.NotArmed && state.why != FenceProblem.NO_PLACE_SET
}
