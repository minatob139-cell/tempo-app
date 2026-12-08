package com.tempo.planner.core

import org.json.JSONArray
import org.json.JSONObject

// =====================================================================
// Deck: the home screen as a grid of live tiles
// =====================================================================

/** One tile on the Deck. [wide] tiles take a whole row; the others sit two to a row. */
enum class DeckTile(val wide: Boolean, val title: String, val titleEl: String, val addedAfter: String? = null) {
    NEXT(true, "Next up", "Επόμενο"),
    WEATHER(false, "Weather", "Καιρός"),
    TIMER(false, "Timer", "Χρονόμετρο"),
    TODAY(true, "Today", "Σήμερα"),
    SHOPPING(false, "Shopping list", "Λίστα αγορών"),
    PROMISES(false, "Promises", "Υποσχέσεις"),
    BIRTHDAY(false, "Birthdays", "Γενέθλια"),
    NOTES(false, "Notes", "Σημειώσεις"),
    ;

    fun title(greek: Boolean) = if (greek) titleEl else title

    /** Small enough for a quarter of the cover screen. */
    val fitsCover: Boolean get() = this != TODAY && this != NOTES
}

/**
 * Which tiles show, in which order. Saved as "NEXT,WEATHER,-NOTES" (a minus = hidden).
 * A saved name that is no longer a tile (BRIEF, removed in 0.8) is skipped.
 */
data class DeckLayout(val order: List<DeckTile> = DeckTile.values().toList(), val hidden: Set<DeckTile> = emptySet()) {
    val visible: List<DeckTile> get() = order.filter { it !in hidden }

    fun encode(): String = order.joinToString(",") { (if (it in hidden) "-" else "") + it.name }

    fun toggle(t: DeckTile): DeckLayout = copy(hidden = if (t in hidden) hidden - t else hidden + t)

    /** Move [t] one place up (-1) or down (+1). Does nothing at either end. */
    fun move(t: DeckTile, by: Int): DeckLayout {
        val i = order.indexOf(t)
        val j = i + by
        if (i < 0 || j !in order.indices) return this
        val m = order.toMutableList()
        m[i] = m[j].also { m[j] = m[i] }
        return copy(order = m)
    }

    companion object {
        val DEFAULT = DeckLayout()

        /** Unknown names are skipped; tiles added in a later version join at the end (or after [DeckTile.addedAfter]). */
        fun decode(s: String?): DeckLayout {
            if (s.isNullOrBlank()) return DEFAULT
            val order = mutableListOf<DeckTile>()
            val hidden = mutableSetOf<DeckTile>()
            s.split(',').map { it.trim() }.forEach { raw ->
                val off = raw.startsWith("-")
                val t = DeckTile.values().firstOrNull { it.name == raw.removePrefix("-") } ?: return@forEach
                if (t in order) return@forEach
                order += t
                if (off) hidden += t
            }
            DeckTile.values().forEach { t ->
                if (t in order) return@forEach
                // A tile added in a later version goes where it sits by default, not to the very bottom.
                val after = order.indexOfFirst { it.name == t.addedAfter }
                if (after >= 0) order.add(after + 1, t) else order += t
            }
            return DeckLayout(order, hidden)
        }
    }
}

/** A timer Vektor handed to the phone's Clock app, kept so the Deck can count it down. */
data class RunningTimer(val endsAt: Long, val label: String? = null, val seconds: Int = 0)

object Deck {
    /**
     * Rows for the grid: a wide tile alone; narrow tiles two by two in order. A narrow tile left
     * without a partner (a wide one comes next, or it is the last) gets a row of its own.
     */
    fun rows(tiles: List<DeckTile>): List<List<DeckTile>> {
        val out = mutableListOf<List<DeckTile>>()
        var pending: DeckTile? = null
        tiles.forEach { t ->
            if (t.wide) {
                pending?.let { out += listOf(it); pending = null }
                out += listOf(t)
            } else if (pending == null) {
                pending = t
            } else {
                out += listOf(pending!!, t)
                pending = null
            }
        }
        pending?.let { out += listOf(it) }
        return out
    }

    /** The three tiles on the cover screen (the fourth quarter is the mic). */
    fun coverTiles(layout: DeckLayout, empty: Set<DeckTile> = emptySet()): List<DeckTile> {
        val picks = layout.visible.filter { it.fitsCover && it !in empty }.take(3)
        if (picks.size == 3) return picks
        // Too many hidden: fill up with the defaults so the cover never has a hole.
        return (picks + listOf(DeckTile.NEXT, DeckTile.WEATHER, DeckTile.TIMER, DeckTile.SHOPPING).filter { it !in picks }).take(3)
    }

    // ---------- timers ----------
    /** The timers still running, soonest first. */
    fun active(timers: List<RunningTimer>, nowMillis: Long): List<RunningTimer> =
        timers.filter { it.endsAt > nowMillis }.sortedBy { it.endsAt }

    /**
     * The running timers without [gone]: stopped in the Clock app (which Vektor can't see) or cancelled
     * here. Finished ones go too.
     */
    fun without(timers: List<RunningTimer>, gone: RunningTimer, nowMillis: Long): List<RunningTimer> =
        active(timers, nowMillis).filter { it != gone }

    /** "6:12", "1:02:05"; "0:00" once it has rung. Rounded up so it never shows less than is left. */
    fun countdown(endsAt: Long, nowMillis: Long): String {
        val s = ((endsAt - nowMillis + 999) / 1000).coerceAtLeast(0)
        return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s % 3600) / 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
    }

    fun encodeTimers(list: List<RunningTimer>): String = JSONArray().apply {
        list.forEach { t -> put(JSONObject().put("end", t.endsAt).put("label", t.label ?: "").put("secs", t.seconds)) }
    }.toString()

    fun decodeTimers(s: String?): List<RunningTimer> = runCatching {
        val a = JSONArray(s ?: return emptyList())
        (0 until a.length()).map { i ->
            val o = a.getJSONObject(i)
            RunningTimer(o.getLong("end"), o.optString("label").takeIf { it.isNotBlank() }, o.optInt("secs"))
        }
    }.getOrDefault(emptyList())

    // ---------- next up ----------
    private val WITH = Regex("(?:^|\\s)(?:with|w/|με τον|με την|με τη|με το|με τους|με τις|με)\\s+(.+)$", RegexOption.IGNORE_CASE)
    private val STOP = setOf(
        "the team", "team", "the client", "client", "clients", "partners", "the partners", "everyone", "the board", "board",
        "την ομαδα", "ομαδα", "τον πελατη", "πελατη", "πελατεσ", "συνεργατεσ", "ολουσ",
    )

    /**
     * Who an appointment is with, to tell them you're late: "Lunch with Eleni" → "Eleni",
     * «Συνάντηση με τον Παπαδόπουλο» → "Παπαδόπουλο", "Call Nikos" → "Nikos". Null for "Gym", "Ops review with the team".
     */
    fun personOf(title: String): String? {
        Calling.targetOfTitle(title)?.let { r -> if (!r.loose) r.name?.let { return it } }
        val m = WITH.find(title.trim().trimEnd('.', '!', '?')) ?: return null
        var who = m.groupValues[1].trim()
        // "Eleni at Kifisias 44", "Eleni about the deal", «Μαρία για το deal», «Νίκο στο γραφείο»
        who = who.split(Regex("\\s+(?:at|about|re|for|in|on|to|για|στο|στη|στην|στον|σχετικα)\\s+", RegexOption.IGNORE_CASE)).first().trim()
        who = who.trimEnd(',', ';')
        if (who.isBlank() || who.length > 40) return null
        if (VoiceParser.normalize(who) in STOP) return null
        if (who.split(' ').size > 3) return null
        return who
    }

    /** The text for "Running late". */
    fun lateText(greek: Boolean, minutes: Int = 10): String =
        if (greek) "Καθυστερώ λίγο, θα είμαι εκεί σε περίπου $minutes λεπτά." else "Running a little late, I'll be there in about $minutes minutes."

    // ---------- weather ----------
    /**
     * Big and small line for the weather tile. [now] is the current reading (Forecast.now); without it
     * the hourly forecast is used. With either: the temperature now and the day's range, ("12°", "Cloudy · 9–15°") or ("12°", "Rain from 18:00"). Without it
     * (an older download): the day's high, ("14°", "Rain from 18:00") or ("21°", "Sunny").
     */
    fun weatherTile(d: DayForecast, nowHour: Int, greek: Boolean = false, now: HourWeather? = null): Pair<String, String> {
        val hour = now ?: d.hourAt(nowHour)
        val big = "${Math.round(hour?.temp ?: d.max)}°"
        val rain = WeatherSpeech.rainFrom(d, nowHour)
        val small = when {
            rain != null && rain <= nowHour -> if (greek) "Βρέχει τώρα" else "Rain now"
            rain != null -> (if (greek) "Βροχή από " else "Rain from ") + "%02d:00".format(rain)
            hour != null -> nightAware(hour.code ?: d.code, nowHour, greek) +
                " · ${Math.round(d.min)}–${Math.round(d.max)}°"
            else -> WeatherSpeech.describe(d.code, greek).replaceFirstChar { it.titlecase() }
        }
        return big to small
    }

    /** "Clear" rather than "Clear and sunny" after dark. */
    private fun nightAware(code: Int, hour: Int, greek: Boolean): String =
        if (code <= 1 && (hour >= 18 || hour < 7)) (if (greek) "Αίθριος" else "Clear")
        else WeatherSpeech.describe(code, greek).replaceFirstChar { it.titlecase() }

    // ---------- today ----------
    /**
     * The line under the Today count, split the same way as the count: "6 appointments · 4 tasks ·
     * last at 19:00", "1 task", "". [lastAt] shows only while appointments are left.
     */
    fun todayLine(appointmentsLeft: Int, tasksOpen: Int, lastAt: java.time.LocalTime?, greek: Boolean = false): String {
        val parts = mutableListOf<String>()
        if (appointmentsLeft > 0) parts += if (greek) "$appointmentsLeft ραντεβού" else if (appointmentsLeft == 1) "1 appointment" else "$appointmentsLeft appointments"
        if (tasksOpen > 0) parts += if (greek) (if (tasksOpen == 1) "1 εργασία" else "$tasksOpen εργασίες") else if (tasksOpen == 1) "1 task" else "$tasksOpen tasks"
        if (appointmentsLeft > 0 && lastAt != null) parts += (if (greek) "τελευταίο στις " else "last at ") + "%02d:%02d".format(lastAt.hour, lastAt.minute)
        return parts.joinToString(" · ")
    }

    /** Tiles with nothing to show that the Deck leaves out instead of showing an empty box. */
    fun hideWhenEmpty(t: DeckTile): Boolean = t == DeckTile.BIRTHDAY

    /**
     * The tiles to leave out today because they have nothing to show. An empty Birthday tile always
     * goes; with [hideEmpty] (Settings → Home screen, on by default) so do an idle Timer, an empty
     * Shopping list, no notes and no open promises. They come back by themselves once there is something.
     * Next up, Weather and Today always stay: they are the day at a glance.
     */
    fun emptyTiles(
        hideEmpty: Boolean,
        timersRunning: Int,
        shopping: Int,
        notes: Int,
        openPromises: Int,
        birthdaySoon: Boolean,
    ): Set<DeckTile> = buildSet {
        if (!birthdaySoon) add(DeckTile.BIRTHDAY)
        if (!hideEmpty) return@buildSet
        if (timersRunning == 0) add(DeckTile.TIMER)
        if (shopping == 0) add(DeckTile.SHOPPING)
        if (notes == 0) add(DeckTile.NOTES)
        if (openPromises == 0) add(DeckTile.PROMISES)
    }

    /** "3 open", "All done", "Nothing planned" for the Today tile (appointments and tasks together). */
    fun leftText(left: Int, total: Int, greek: Boolean = false): String = when {
        total == 0 -> if (greek) "Τίποτα στο πρόγραμμα" else "Nothing planned"
        left == 0 -> if (greek) "Όλα έγιναν" else "All done"
        else -> if (greek) "$left ανοιχτά" else "$left open"
    }
}
