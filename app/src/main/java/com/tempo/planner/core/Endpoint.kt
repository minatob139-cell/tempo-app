package com.tempo.planner.core

/**
 * Decides when listening should end, for phones whose speech service keeps listening after the
 * user has stopped talking (the words appear on screen, but nothing happens until the mic is
 * tapped again).
 *
 * The app checks this a few times a second while listening:
 *  - words were heard and no new words arrived for [QUIET_AFTER_WORDS_MS]: stop listening;
 *  - listening has gone on for [MAX_LISTEN_MS]: stop listening;
 *  - listening was stopped (by the app, by a tap, or by the service itself) but no final text
 *    came within [RESULT_WAIT_MS]: use the last words shown on screen, or give up if there were none.
 *
 * Pure logic with plain millisecond times, so it can be tested without a phone.
 */
object Endpoint {
    const val QUIET_AFTER_WORDS_MS = 2_000L
    const val RESULT_WAIT_MS = 2_500L
    const val MAX_LISTEN_MS = 20_000L

    enum class Action { NONE, STOP_LISTENING, USE_LAST_TEXT, GIVE_UP }

    /**
     * @param startedAt when listening started
     * @param lastWordsAt when the live text last changed, or null if nothing was heard yet
     * @param hasWords whether there is live text on screen
     * @param stoppedAt when listening was stopped and a final text is awaited, or null
     */
    fun next(now: Long, startedAt: Long, lastWordsAt: Long?, hasWords: Boolean, stoppedAt: Long?): Action {
        if (stoppedAt != null) {
            if (now - stoppedAt < RESULT_WAIT_MS) return Action.NONE
            return if (hasWords) Action.USE_LAST_TEXT else Action.GIVE_UP
        }
        if (hasWords && lastWordsAt != null && now - lastWordsAt >= QUIET_AFTER_WORDS_MS) return Action.STOP_LISTENING
        if (now - startedAt >= MAX_LISTEN_MS) return Action.STOP_LISTENING
        return Action.NONE
    }
}
