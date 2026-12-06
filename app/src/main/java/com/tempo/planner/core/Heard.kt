package com.tempo.planner.core

/**
 * What the speech service heard, when its final answer goes missing.
 *
 * On many phones a short answer such as "yes" or «ναι» shows up as a live (partial) result, and then
 * the service ends with "no match" or "speech timeout", or with an empty final result. Without this,
 * the answer shown on screen would be thrown away and a waiting question (such as "Send it?")
 * would never get its reply.
 */
object Heard {
    /** SpeechRecognizer.ERROR_SPEECH_TIMEOUT and ERROR_NO_MATCH: the service ended without a final text. */
    private val ENDED_WITHOUT_TEXT = setOf(6, 7)

    /** The final text, or the last live text when the final one is empty. */
    fun final(result: String?, lastPartial: String): String? =
        result?.takeIf { it.isNotBlank() } ?: lastPartial.takeIf { it.isNotBlank() }

    /** After an error: the last live text, only when the service simply ended without a final text. */
    fun afterError(code: Int, lastPartial: String): String? =
        lastPartial.takeIf { code in ENDED_WITHOUT_TEXT && it.isNotBlank() }
}
