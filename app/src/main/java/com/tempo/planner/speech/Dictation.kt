package com.tempo.planner.speech

import com.tempo.planner.data.AppLang
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.tempo.planner.core.Heard

/**
 * In-app speech recognition (no system pop-up), so it works on the small cover screen.
 * Uses the phone's speech service (normally Google's). Must be used from the main thread.
 */
class Dictation(private val ctx: Context) {

    sealed interface State {
        data object Idle : State
        data class Listening(val partial: String = "", val level: Float = 0f) : State
        data object Processing : State
        data class Failed(val message: String, val canUseSystemDialog: Boolean) : State
    }

    var state: State by mutableStateOf(State.Idle)
        private set

    private var recognizer: SpeechRecognizer? = null

    val isAvailable: Boolean get() = SpeechRecognizer.isRecognitionAvailable(ctx)

    fun start(language: String, onResult: (String) -> Unit) {
        release()
        if (!isAvailable) {
            state = State.Failed(
                if (AppLang.isGreek(ctx)) "Δεν βρέθηκε υπηρεσία ομιλίας σε αυτό το τηλέφωνο. Χρησιμοποιήστε τη γρήγορη προσθήκη ή ενεργοποιήστε τη φωνητική πληκτρολόγηση Google."
                else "No speech service found on this phone. Use quick add, or enable Google voice typing.", false,
            )
            return
        }
        val r = SpeechRecognizer.createSpeechRecognizer(ctx)
        recognizer = r
        // The last live text: some phones show "yes" live, then end with "no match" and no final text.
        var lastPartial = ""
        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) { state = State.Listening() }
            override fun onBeginningOfSpeech() {}
            override fun onRmsChanged(rmsdB: Float) {
                val s = state
                if (s is State.Listening) state = s.copy(level = ((rmsdB + 2f) / 12f).coerceIn(0f, 1f))
            }
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { state = State.Processing }
            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                val s = state
                if (text.isNotBlank()) lastPartial = text
                if (text.isNotBlank()) state = if (s is State.Listening) s.copy(partial = text) else State.Listening(text)
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onResults(results: Bundle?) {
                val text = Heard.final(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull(), lastPartial)
                release()
                if (text.isNullOrBlank()) {
                    state = State.Failed(message(7, AppLang.isGreek(ctx)), true)
                } else {
                    state = State.Idle
                    onResult(text)
                }
            }
            override fun onError(error: Int) {
                if (state == State.Idle) return
                release()
                val heard = Heard.afterError(error, lastPartial)
                if (heard != null) { state = State.Idle; onResult(heard); return }
                state = State.Failed(message(error, AppLang.isGreek(ctx)), error != 9)
            }
        })
        val tag = languageTag(language)
        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, tag)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, tag)
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, ctx.packageName)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
        }
        state = State.Listening()
        r.startListening(intent)
    }

    /** Stop listening and process what was said so far. */
    fun finish() { recognizer?.stopListening() }

    fun cancel() {
        recognizer?.cancel()
        release()
        state = State.Idle
    }

    fun dismissError() { if (state is State.Failed) state = State.Idle }

    fun release() {
        recognizer?.let { runCatching { it.destroy() } }
        recognizer = null
    }

    companion object {
        fun languageTag(language: String) = if (language == "el") "el-GR" else "en-US"

        /** Intent for the system voice dialog (fallback; may ask you to unfold the phone). */
        fun systemDialogIntent(language: String): Intent =
            Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, languageTag(language))
                putExtra(RecognizerIntent.EXTRA_PROMPT, if (language == "el") "Πείτε την υπενθύμιση" else "Say your reminder")
            }

        /** On-screen error text, in the app language. */
        fun message(code: Int, greek: Boolean): String = if (greek) when (code) {
            1, 2 -> "Πρόβλημα δικτύου. Ελέγξτε τη σύνδεση ή κατεβάστε τη γλώσσα ομιλίας εκτός σύνδεσης στις ρυθμίσεις Google."
            3 -> "Σφάλμα μικροφώνου. Δοκιμάστε ξανά."
            5 -> "Σφάλμα υπηρεσίας ομιλίας. Δοκιμάστε ξανά."
            6, 7 -> "Δεν το έπιασα. Πατήστε το μικρόφωνο και δοκιμάστε ξανά."
            8 -> "Η υπηρεσία ομιλίας είναι απασχολημένη. Δοκιμάστε σε λίγο."
            9 -> "Λείπει η άδεια μικροφώνου. Επιτρέψτε τη στις Ρυθμίσεις → Εφαρμογές → Vektor → Άδειες."
            11 -> "Η υπηρεσία ομιλίας αποσυνδέθηκε. Δοκιμάστε ξανά."
            12, 13 -> "Αυτή η γλώσσα δεν υπάρχει στην υπηρεσία ομιλίας σας. Εγκαταστήστε τη από Google → Ρυθμίσεις → Φωνή."
            else -> "Η αναγνώριση ομιλίας απέτυχε (κωδικός $code). Δοκιμάστε ξανά ή χρησιμοποιήστε τη γρήγορη προσθήκη."
        } else when (code) {
            1, 2 -> "Network problem. Check your connection, or download the offline speech language in Google settings."
            3 -> "Microphone error. Try again."
            5 -> "Speech service error. Try again."
            6, 7 -> "I didn't catch that. Tap the mic and try again."
            8 -> "Speech service is busy. Try again in a moment."
            9 -> "Microphone permission is missing. Allow it in Settings → Apps → Vektor → Permissions."
            11 -> "Speech service disconnected. Try again."
            12, 13 -> "This language isn't available in your speech service. Install it in Google → Settings → Voice."
            else -> "Speech recognition failed (code $code). Try again or use quick add."
        }
    }
}
