package com.tempo.planner.core

import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Timers and alarms by voice, handed to the phone's own Clock app (so they ring even if Vektor is closed):
 * "timer 10 minutes", "set a timer for an hour and a half", "wake me at 7", "set an alarm for 6:30 tomorrow",
 * «χρονόμετρο 10 λεπτά», «ξύπνα με στις 7», «βάλε ξυπνητήρι για αύριο στις 6:30».
 */
sealed interface ClockRequest {
    val greek: Boolean
    data class Timer(val seconds: Int, val label: String?, override val greek: Boolean) : ClockRequest
    data class Alarm(val time: LocalTime, val label: String?, override val greek: Boolean) : ClockRequest
    /**
     * An alarm on another day or a repeating one ("wake me up at 7 on Friday", "every weekday at 7"): the
     * Clock app can only be given the next time round, so it becomes a Vektor reminder at that time instead.
     */
    data class AlarmOnDay(val parse: ParseResult, override val greek: Boolean) : ClockRequest
    /** "Set an alarm" with no time said: ask for it. */
    data class AlarmNoTime(override val greek: Boolean) : ClockRequest
    /**
     * "Cancel the timer", «ακύρωσε το χρονόμετρο». Android gives apps no way to stop or read the Clock app's
     * timers, so Vektor clears its own countdown and opens the Clock app's timers to stop it there.
     */
    data class CancelTimer(override val greek: Boolean) : ClockRequest
}

object Clock {
    private const val LEAD = "^(?:(?:hey|ok|okay|please|vektor|tempo|can you|could you|παρακαλω|μπορεισ να)[, ]+)*"

    private val NUM_WORDS = mapOf(
        "a" to 1, "an" to 1, "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "seven" to 7,
        "eight" to 8, "nine" to 9, "ten" to 10, "eleven" to 11, "twelve" to 12, "fifteen" to 15, "twenty" to 20,
        "twenty five" to 25, "thirty" to 30, "forty" to 40, "forty five" to 45, "fifty" to 50, "sixty" to 60, "ninety" to 90,
        "ενα" to 1, "μια" to 1, "μισο" to 1, "δυο" to 2, "τρια" to 3, "τρεισ" to 3, "τεσσερα" to 4, "τεσσερισ" to 4,
        "πεντε" to 5, "εξι" to 6, "επτα" to 7, "εφτα" to 7, "οκτω" to 8, "οχτω" to 8, "εννεα" to 9, "εννια" to 9, "δεκα" to 10,
        "εντεκα" to 11, "δωδεκα" to 12, "δεκαπεντε" to 15, "εικοσι" to 20, "εικοσι πεντε" to 25, "τριαντα" to 30,
        "σαραντα" to 40, "σαραντα πεντε" to 45, "πενηντα" to 50, "εξηντα" to 60, "ενενηντα" to 90,
    )
    private val NUM = "(\\d+(?:[.,]\\d+)?|" + NUM_WORDS.keys.sortedByDescending { it.length }.joinToString("|") { Regex.escape(it) } + ")"

    private fun num(s: String): Double? = s.replace(',', '.').toDoubleOrNull() ?: NUM_WORDS[s]?.toDouble()

    private val HOUR_U = "(?:hours?|hrs?|ωρα|ωρεσ|ωρων|ωρη)"
    private val MIN_U = "(?:minutes?|mins?|λεπτα|λεπτο|λεπτων)"
    private val SEC_U = "(?:seconds?|secs?|δευτερολεπτα|δευτερολεπτο|δευτ)"

    /** "10 minutes", "1 hour 30", "an hour and a half", "half an hour", «μισή ώρα», «μιάμιση ώρα», «ένα τέταρτο». */
    fun duration(text: String): Int? {
        var n = VoiceParser.normalize(text).replace(Regex("\\s+"), " ").trim()
        // Spoken fractions become plain minutes first.
        n = n.replace(Regex("(?:an|one|1) hour and a half|(?:one|1) and a half hours?|1[.,]5 hours?|μιαμιση ωρα|μια ωρα και μιση|1[.,]5 ωρα|μιαμιση"), "90 minutes")
            .replace(Regex("half an hour|half hour|μιση ωρα|μισαωρο"), "30 minutes")
            .replace(Regex("(?:a )?quarter of an hour|a quarter hour|ενα τεταρτο|τεταρτο"), "15 minutes")
            .replace(Regex("(?:a )?minute and a half|εναμιση λεπτο|εναμισι λεπτο"), "90 seconds")
        var total = 0.0
        var found = false
        run {
            Regex("(?<![\\p{L}\\p{N}])$NUM ?$HOUR_U(?![\\p{L}])(?: (?:and )?(?:a half|μιση|και μιση))?").findAll(n).forEach { m ->
                val v = num(m.groupValues[1]) ?: return@forEach
                total += v * 3600 + (if (m.value.contains("half") || m.value.contains("μιση")) 1800 else 0)
                found = true
            }
            Regex("(?<![\\p{L}\\p{N}])$NUM ?$MIN_U(?![\\p{L}])").findAll(n).forEach { m ->
                total += (num(m.groupValues[1]) ?: return@forEach) * 60; found = true
            }
            Regex("(?<![\\p{L}\\p{N}])$NUM ?$SEC_U(?![\\p{L}])").findAll(n).forEach { m ->
                total += num(m.groupValues[1]) ?: return@forEach; found = true
            }
            // "1 hour 30" (minutes left out)
            Regex("$HOUR_U (?:and )?(\\d{1,2})$").find(n)?.let { m -> total += m.groupValues[1].toInt() * 60 }
        }
        val s = total.toInt()
        return if (found && s in 1..(24 * 3600)) s else null
    }

    private val EN_TIMER = Regex("${LEAD}(?:(?:set|start|put on|make|create|give me)\\s+)?(?:a |an |the |my )?(?:\\S+ (?:minute |hour |second )?)?(?:timer|countdown)(?:\\s|$)|${LEAD}time me|${LEAD}count down")
    private val EL_TIMER = Regex("${LEAD}(?:(?:βαλε|βαλτε|ξεκινα|ξεκινησε|ρυθμισε)\\s+)?(?:ενα |το )?(?:χρονομετρο|χρονοδιακοπτη|αντιστροφη μετρηση|τιμερ|timer)")
    private val EN_CANCEL_TIMER = Regex("${LEAD}(?:cancel|stop|clear|end|kill|delete|remove|reset|dismiss|turn off|switch off)\\s+(?:the |my |a |that |this |all |all the |all my )?(?:\\S+ (?:minute |hour |second )?)?(?:timers?|countdown)(?:\\s|$)|${LEAD}(?:timers?|countdown) (?:off|cancel|cancelled|canceled|stop)$")
    private val EL_CANCEL_TIMER = Regex("${LEAD}(?:ακυρωσε|ακυρωστε|σταματα|σταματησε|σταματηστε|σβησε|σβηστε|κλεισε|κλειστε|διαγραψε|μηδενισε)\\s+(?:το |τα |ολα τα )?(?:χρονομετρα|χρονομετρο|χρονοδιακοπτη|ταιμερ|τιμερ|timer|αντιστροφη μετρηση)")
    private val EN_ALARM = Regex("${LEAD}(?:wake me(?: up)?|get me up)(?:\\s|$)|${LEAD}(?:(?:set|put|make|create)\\s+)?(?:an |my |the |a )?alarm(?:\\s|$)")
    private val EL_ALARM = Regex("${LEAD}(?:ξυπνα με|ξυπνησε με|ξυπνηστε με|να με ξυπνησεισ)|${LEAD}(?:(?:βαλε|βαλτε|ρυθμισε|κανε)\\s+)?(?:ενα |το )?(?:ξυπνητηρι|συναγερμο|αφυπνιση)")

    private val EN_WAKE = Regex("${LEAD}(?:wake me|get me up)")
    private val EL_WAKE = Regex("${LEAD}(?:ξυπνα με|ξυπνησε με|ξυπνηστε με|να με ξυπνησεισ)")
    private val ALARM_WORDS = setOf(
        "set", "put", "make", "create", "an", "my", "the", "a", "alarm", "for", "at", "on", "tomorrow", "today", "tonight",
        "morning", "evening", "afternoon", "in", "am", "pm", "a.m", "p.m", "a.m.", "p.m.", "o'clock", "oclock", "please", "half", "past", "quarter", "to",
        "me", "up", "hey", "ok", "okay", "vektor", "noon", "midday", "midnight", "this", "can", "you", "could",
        "βαλε", "βαλτε", "ρυθμισε", "κανε", "ενα", "το", "ξυπνητηρι", "συναγερμο", "αφυπνιση", "για", "στισ", "αυριο",
        "σημερα", "πρωι", "απογευμα", "βραδυ", "και", "μιση", "τεταρτο", "παρα", "μου", "παρακαλω", "μ.μ", "π.μ", "μεσημερι",
        "τισ", "στη", "στην", "τη", "την", "το", "μεσανυχτα",
    )

    /** Words that are neither alarm words, a time nor a day. */
    private fun leftover(n: String): List<String> =
        n.split(Regex("[\\s,]+")).filter { it.isNotBlank() && it !in ALARM_WORDS && it !in NUM_WORDS && !Regex("^[\\d:.]+(?:am|pm)?$").matches(it) }

    fun parse(text: String, now: LocalDateTime = LocalDateTime.now()): ClockRequest? {
        val orig = text.trim().replace(Regex("\\s+"), " ").trimEnd('?', '.', '!', ';')
        val n = VoiceParser.normalize(orig)
        val greek = Assistant.isGreek(orig)
        if (EN_CANCEL_TIMER.containsMatchIn(n) || EL_CANCEL_TIMER.containsMatchIn(n)) return ClockRequest.CancelTimer(greek)
        if (EN_TIMER.containsMatchIn(n) || EL_TIMER.containsMatchIn(n)) {
            val s = duration(n) ?: return null
            val label = Regex("(?:timer|countdown|χρονομετρο).*? (?:for|για) (?:the |my |το |τα |τη |την )?([\\p{L} ]{3,30})$").find(n)
                ?.groupValues?.get(1)?.trim()?.takeIf { duration(it) == null }
                ?.let { l -> orig.substring(orig.length - l.length) }
            return ClockRequest.Timer(s, label?.replaceFirstChar { it.titlecase() }, greek)
        }
        if (EN_ALARM.containsMatchIn(n) || EL_ALARM.containsMatchIn(n)) {
            // "Alarm company visit tomorrow at 9" is an appointment: besides the time and day, only alarm words may be said.
            if (!EN_WAKE.containsMatchIn(n) && !EL_WAKE.containsMatchIn(n) && leftover(n).isNotEmpty()) return null
            val t = alarmTime(n) ?: return if (Regex("^(?:set |βαλε )?(?:an |my |a |ενα )?(?:alarm|ξυπνητηρι)$").matches(n.removePrefix("please ").trim())) ClockRequest.AlarmNoTime(greek) else null
            return alarmFor(orig, t, greek, now)
        }
        // "Remind me in 10 minutes" stays a reminder; "10 minute timer" is caught above.
        return null
    }

    /**
     * The Clock app rings at the next [t] that comes round. A day said that isn't that one ("wake me up at 7
     * on Friday", "alarm for 11 tomorrow" said at 10 in the morning) or a repeat ("every weekday") can't be
     * set there, so it is left to the normal reminder instead of ringing on the wrong day.
     * "Tomorrow at 7" said after midnight still means the coming morning.
     */
    /** The Clock app's alarm, or a reminder when it is for another day or repeats (see [isNextAlarm]). */
    fun alarmFor(text: String, t: LocalTime, greek: Boolean, now: LocalDateTime = LocalDateTime.now()): ClockRequest {
        if (isNextAlarm(text, t, now)) return ClockRequest.Alarm(t, null, greek)
        val p = VoiceParser.parse(text, now)
        val draft = p.draft.copy(title = if (greek) "Ξυπνητήρι" else "Alarm", time = t, reminders = listOf(0))
        return ClockRequest.AlarmOnDay(p.copy(draft = draft, clarifications = emptyList(), dateImplicit = false), greek)
    }

    fun isNextAlarm(text: String, t: LocalTime, now: LocalDateTime): Boolean {
        val p = VoiceParser.parse(text, now)
        if (p.draft.recurrence != Recurrence.NONE) return false
        if (p.dateImplicit) return true
        val today = now.toLocalDate()
        val next = if (t.isAfter(now.toLocalTime())) today else today.plusDays(1)
        return p.draft.date == next || (now.hour < 5 && next == today && p.draft.date == today.plusDays(1))
    }

    /** "7", "7am", "6:30", "6.45", "half past 6", "quarter to 7", «7 και μισή», «7 παρά τέταρτο», "19:00". AM unless said otherwise. */
    fun alarmTime(n: String): LocalTime? {
        val pm = Regex("(?<![\\p{L}])(pm|p\\.m|in the evening|in the afternoon|tonight|this evening|το απογευμα|το βραδυ|απογευματοσ|βραδυ|μ\\.?μ\\.?)(?![\\p{L}])").containsMatchIn(n)
        val noon = Regex("(?<![\\p{L}])(noon|midday|μεσημερι)(?![\\p{L}])").containsMatchIn(n)
        fun fix(h: Int, m: Int): LocalTime? {
            if (h !in 0..23 || m !in 0..59) return null
            val hh = when {
                h in 1..11 && (pm || (noon && h < 5)) -> h + 12
                h == 12 && !pm && !noon && Regex("(?<![\\p{L}])(am|a\\.m|midnight|μεσανυχτα)").containsMatchIn(n) -> 0
                else -> h
            }
            return LocalTime.of(hh, m)
        }
        Regex("(?<![\\p{L}])(?:half past|μιση μετα τισ) (\\d{1,2}|${NUM_WORDS.keys.joinToString("|") { Regex.escape(it) }})").find(n)?.let { m ->
            num(m.groupValues[1])?.toInt()?.let { return fix(it, 30) }
        }
        Regex("(?<![\\p{L}])quarter (past|to) (\\d{1,2})").find(n)?.let { m ->
            val h = m.groupValues[2].toInt()
            return if (m.groupValues[1] == "past") fix(h, 15) else fix((h + 23) % 24, 45)
        }
        Regex("(?<![\\p{L}\\p{N}])(\\d{1,2})(?:[:.](\\d{2})| (\\d{2})(?![\\p{L}\\p{N}]))?\\s*(?:(και μιση|και τεταρτο|παρα τεταρτο)|(am|a\\.m\\.?|pm|p\\.m\\.?|ο'?clock))?").findAll(n).forEach { m ->
            // Skip numbers that are durations ("in 10 minutes").
            val after = n.substring(m.range.last + 1).trimStart()
            if (Regex("^(?:minutes?|mins?|hours?|λεπτ|ωρ)").containsMatchIn(after)) return@forEach
            var h = m.groupValues[1].toInt()
            var min = (m.groupValues[2].ifEmpty { m.groupValues[3] }).ifEmpty { "0" }.toInt()
            when (m.groupValues[4]) {
                "και μιση" -> min = 30
                "και τεταρτο" -> min = 15
                "παρα τεταρτο" -> { h = (h + 23) % 24; min = 45 }
            }
            if (m.groupValues[5].startsWith("am") || m.groupValues[5].startsWith("a.m")) {
                return LocalTime.of(if (h == 12) 0 else h % 24, min).takeIf { h in 1..12 }
            }
            return fix(h, min)
        }
        // "seven", «εφτά»
        Regex("(?:at|for|στισ|για τισ) (${NUM_WORDS.keys.filter { (NUM_WORDS[it] ?: 0) in 1..12 && it !in setOf("a", "an") }.joinToString("|") { Regex.escape(it) }})(?![\\p{L}])").find(n)?.let { m ->
            num(m.groupValues[1])?.toInt()?.let { return fix(it, 0) }
        }
        return null
    }

    fun timerSpeech(r: ClockRequest.Timer): String {
        val h = r.seconds / 3600
        val m = (r.seconds % 3600) / 60
        val s = r.seconds % 60
        val parts = mutableListOf<String>()
        if (r.greek) {
            if (h > 0) parts += if (h == 1) "1 ώρα" else "$h ώρες"
            if (m > 0) parts += if (m == 1) "1 λεπτό" else "$m λεπτά"
            if (s > 0) parts += if (s == 1) "1 δευτερόλεπτο" else "$s δευτερόλεπτα"
            return "Χρονόμετρο για " + parts.joinToString(" και ") + (r.label?.let { ", $it" } ?: "") + "."
        }
        if (h > 0) parts += if (h == 1) "1 hour" else "$h hours"
        if (m > 0) parts += if (m == 1) "1 minute" else "$m minutes"
        if (s > 0) parts += if (s == 1) "1 second" else "$s seconds"
        return "Timer set for " + parts.joinToString(" and ") + (r.label?.let { ", $it" } ?: "") + "."
    }

    fun alarmSpeech(r: ClockRequest.Alarm): String =
        if (r.greek) "Ξυπνητήρι για τις ${VoiceParser.fmtTime(r.time)}." else "Alarm set for ${VoiceParser.fmtTime(r.time)}."

    /**
     * Said after "cancel the timer". [had] = Vektor was showing one. Either way the Clock app's timers open
     * next, because only there can a running timer be stopped.
     */
    fun cancelTimerSpeech(greek: Boolean, had: Boolean): String = when {
        greek && had -> "Το έβγαλα από το Vektor. Σταματήστε το και στο Ρολόι."
        greek -> "Ανοίγω τα χρονόμετρα στο Ρολόι."
        had -> "Cleared from Vektor. Stop it in the Clock app too."
        else -> "Opening your timers in the Clock app."
    }

    fun askTimeSpeech(greek: Boolean) = if (greek) "Για τι ώρα να βάλω το ξυπνητήρι;" else "What time should the alarm be?"

    fun noClockSpeech(greek: Boolean) =
        if (greek) "Δεν βρήκα εφαρμογή ρολογιού στο τηλέφωνο." else "I couldn't find a clock app on this phone."
}
