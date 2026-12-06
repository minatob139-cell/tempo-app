package com.tempo.planner.core

/**
 * What Android reported for a text sent from the phone. A message counts as sent only when every
 * part's "sent" callback came back OK; until then it is "Sending…".
 */
sealed interface SmsOutcome {
    data object Sent : SmsOutcome
    data class Failed(val reason: SmsFailure) : SmsOutcome
    /** No answer from Android in time: it may still go out; the Messages app shows the final state. */
    data object NoAnswer : SmsOutcome
}

enum class SmsFailure { NO_SERVICE, RADIO_OFF, NO_DEFAULT_SIM, GENERIC, OTHER }

object SmsStatus {
    // Values of android.app.Activity.RESULT_OK and android.telephony.SmsManager.RESULT_ERROR_*,
    // kept here so the logic can be tested without the phone.
    const val RESULT_OK = -1
    const val ERROR_GENERIC_FAILURE = 1
    const val ERROR_RADIO_OFF = 2
    const val ERROR_NULL_PDU = 3
    const val ERROR_NO_SERVICE = 4
    /** SmsManager.RESULT_NO_DEFAULT_SMS_APP / no subscription for SMS (API 30+). */
    const val ERROR_NO_DEFAULT_SMS_APP = 32

    fun failureFor(code: Int): SmsFailure = when (code) {
        ERROR_NO_SERVICE -> SmsFailure.NO_SERVICE
        ERROR_RADIO_OFF -> SmsFailure.RADIO_OFF
        ERROR_NO_DEFAULT_SMS_APP -> SmsFailure.NO_DEFAULT_SIM
        ERROR_GENERIC_FAILURE, ERROR_NULL_PDU -> SmsFailure.GENERIC
        else -> SmsFailure.OTHER
    }

    /**
     * Collects the per-part result codes of one message ([parts] parts, multipart included).
     * Returns null while parts are still outstanding, otherwise the final outcome. The first failure wins.
     */
    class Tracker(val parts: Int) {
        private val codes = mutableListOf<Int>()
        var outcome: SmsOutcome? = null
            private set

        fun onPart(code: Int): SmsOutcome? {
            if (outcome != null) return null // already decided; ignore late parts
            codes += code
            val failed = codes.firstOrNull { it != RESULT_OK }
            outcome = when {
                failed != null -> SmsOutcome.Failed(failureFor(failed))
                codes.size >= parts -> SmsOutcome.Sent
                else -> null
            }
            return outcome
        }

        fun timeout(): SmsOutcome? {
            if (outcome != null) return null
            outcome = SmsOutcome.NoAnswer
            return outcome
        }
    }

    fun sendingSpeech(c: Contact, greek: Boolean) =
        if (greek) "Αποστολή στον/στην ${c.name}…" else "Sending to ${c.name}…"

    fun failedSpeech(c: Contact, reason: SmsFailure, greek: Boolean): String = if (greek) when (reason) {
        SmsFailure.NO_SERVICE -> "Δεν στάλθηκε στον/στην ${c.name}: δεν υπάρχει σήμα δικτύου. Δοκιμάστε ξανά αργότερα."
        SmsFailure.RADIO_OFF -> "Δεν στάλθηκε στον/στην ${c.name}: το δίκτυο είναι κλειστό (λειτουργία πτήσης;)."
        SmsFailure.NO_DEFAULT_SIM -> "Δεν στάλθηκε: δεν έχει οριστεί κάρτα SIM για μηνύματα. Άνοιξα τα Μηνύματα για να διαλέξετε."
        else -> "Δεν στάλθηκε το μήνυμα στον/στην ${c.name}. Δοκιμάστε από τα Μηνύματα."
    } else when (reason) {
        SmsFailure.NO_SERVICE -> "Not sent to ${c.name}: there's no mobile signal. Try again later."
        SmsFailure.RADIO_OFF -> "Not sent to ${c.name}: the mobile network is off (airplane mode?)."
        SmsFailure.NO_DEFAULT_SIM -> "Not sent: no SIM is set for texts. I opened Messages so you can pick one."
        else -> "The message to ${c.name} wasn't sent. Try from the Messages app."
    }

    fun noAnswerSpeech(c: Contact, greek: Boolean) =
        if (greek) "Η αποστολή στον/στην ${c.name} δεν επιβεβαιώθηκε ακόμα. Ελέγξτε τα Μηνύματα."
        else "Android hasn't confirmed the text to ${c.name} yet. Check the Messages app."
}
