package com.tempo.planner.core

import java.text.Normalizer
import java.time.LocalDateTime
import java.time.LocalTime
import java.util.Locale

// =====================================================================
// Morning brief on demand: replay it any time, and see whether today's was missed
// =====================================================================

/** Where today's morning brief stands, for the Brief tile. */
enum class BriefState {
    /** The daily brief is switched off in Settings (it can still be played on demand). */
    OFF,
    /** Today's brief time hasn't come yet. */
    UPCOMING,
    /** The brief time has passed today and it hasn't been heard. */
    MISSED,
    /** Heard (played in Vektor) today. */
    HEARD,
}

object Briefing {
    /** "Later" on the brief notification brings it back after this long. */
    const val LATER_MINUTES = 30L

    /**
     * [heardAt]: the last time the brief was played in Vektor (from the notification, the tile or by voice).
     * Only today's counts, so a new day starts fresh.
     */
    fun state(enabled: Boolean, time: LocalTime, now: LocalDateTime, heardAt: LocalDateTime?): BriefState = when {
        heardAt != null && heardAt.toLocalDate() == now.toLocalDate() && !heardAt.isAfter(now) -> BriefState.HEARD
        !enabled -> BriefState.OFF
        now.toLocalTime().isBefore(time) -> BriefState.UPCOMING
        else -> BriefState.MISSED
    }

    /** When "Later" should bring the brief back. */
    fun laterAt(now: LocalDateTime): LocalDateTime = now.plusMinutes(LATER_MINUTES).withSecond(0).withNano(0)

    /**
     * "Brief me", "play my morning brief", "replay the briefing", «ενημέρωση», «ενημέρωσέ με»:
     * the full brief (greeting, weather, game plan, headlines). Whole request only, so
     * "Briefing with the board at 10" still creates an appointment.
     */
    private val ASK = Regex(
        "^(?:(?:hey|ok|okay|so) )?(?:(?:vektor|tempo) )?(?:" +
            "brief me(?: again| now)?" +
            "|(?:(?:play|replay|read|give|tell|repeat)(?: me)? )?(?:(?:my|the|today'?s) )?(?:morning |daily )?brief(?:ing)?(?: again| now)?" +
            "|(?:what was|what'?s) (?:in )?(?:my|the|today'?s) (?:morning |daily )?brief(?:ing)?" +
            "|(?:η )?(?:πρωινη |ημερησια )?ενημερωση(?: τησ ημερασ)?(?: ξανα| τωρα)?" +
            "|(?:παιξε|πεσ|διαβασε|ξαναπεσ|επαναλαβε)(?: μου)?(?: ξανα)? (?:την )?(?:πρωινη |ημερησια )?ενημερωση(?: ξανα)?" +
            "|ενημερωσε με(?: ξανα| τωρα)?" +
            ")(?: please)?[.!?;]*$",
    )

    fun isBriefRequest(text: String): Boolean = ASK.matches(normalize(text))

    private fun normalize(t: String): String =
        Normalizer.normalize(t.lowercase(Locale.ROOT).trim(), Normalizer.Form.NFD)
            .replace(Regex("\\p{Mn}+"), "")
            .replace('ς', 'σ')
            .replace('’', '\'')
            .replace(Regex("[,:]"), "")
            .replace(Regex("\\s+"), " ")
}
