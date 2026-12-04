package com.tempo.planner.speech

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.tempo.planner.core.VoiceOption
import com.tempo.planner.core.VoiceSettings
import com.tempo.planner.core.Voices
import java.util.Locale
import java.util.UUID

/**
 * Text-to-speech for the assistant's replies (English / Greek), using the phone's own engine (free, offline voices).
 * Uses the voice, speed and pitch from [settings]; a chosen voice that is no longer on the phone falls back to
 * the engine's default voice for the language.
 */
class Speaker(ctx: Context, initial: VoiceSettings = VoiceSettings()) {
    private val main = Handler(Looper.getMainLooper())
    private var ready = false
    private var pending: (() -> Unit)? = null
    private var pendingDone: (() -> Unit)? = null
    private val callbacks = mutableMapOf<String, () -> Unit>()

    /** The user's choice; read at every utterance, so changes apply at once. */
    var settings: VoiceSettings = initial

    /** True while speaking (drives the orb animation). */
    var speaking by mutableStateOf(false)
        private set

    /** Every voice the phone's speech engine offers (both languages), for the voice picker. */
    var voices by mutableStateOf<List<VoiceOption>>(emptyList())
        private set

    /** False until the engine has started (the picker shows "Loading voices…"). */
    var loaded by mutableStateOf(false)
        private set

    /** Display name of the phone's speech engine, e.g. "Speech Services by Google". */
    var engineName by mutableStateOf<String?>(null)
        private set

    private val tts: TextToSpeech = TextToSpeech(ctx.applicationContext) { status ->
        main.post {
            ready = status == TextToSpeech.SUCCESS
            loaded = true
            if (ready) {
                refreshVoices()
                pending?.let { pending = null; pendingDone = null; it() }
            }
        }
    }

    init {
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) { main.post { speaking = true } }
            override fun onDone(utteranceId: String?) { finish(utteranceId) }
            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) { finish(utteranceId) }
            override fun onError(utteranceId: String?, errorCode: Int) { finish(utteranceId) }
        })
    }

    private fun finish(id: String?) {
        main.post {
            speaking = false
            id?.let { callbacks.remove(it)?.invoke() }
        }
    }

    /** Re-reads the engine's voices (e.g. after the user downloaded one in the phone's settings). */
    fun refreshVoices() {
        if (!ready) return
        val raw: Set<Voice> = runCatching { tts.voices }.getOrNull() ?: emptySet()
        voices = raw.map { v ->
            VoiceOption(
                name = v.name,
                localeTag = v.locale.toLanguageTag(),
                quality = v.quality,
                needsNetwork = v.isNetworkConnectionRequired,
                installed = TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in (v.features ?: emptySet()),
                features = v.features ?: emptySet(),
            )
        }
        engineName = runCatching {
            val def = tts.defaultEngine
            tts.engines.firstOrNull { it.name == def }?.label
        }.getOrNull()
    }

    fun isGreekAvailable(): Boolean = ready &&
        tts.isLanguageAvailable(Locale.forLanguageTag("el-GR")) >= TextToSpeech.LANG_AVAILABLE

    /** Speak [text] with the saved voice; [onDone] runs on the main thread when finished (or at once if speech is unavailable). */
    fun speak(text: String, greek: Boolean, onDone: (() -> Unit)? = null) =
        say(text, greek, settings.voiceFor(greek), settings.rate, settings.pitch, onDone)

    /** Speak the sample line with a voice / speed / pitch that is not saved yet (Settings preview). */
    fun preview(greek: Boolean, voiceName: String?, rate: Float, pitch: Float) =
        say(Voices.sampleLine(greek), greek, voiceName, rate, pitch, null)

    private fun say(text: String, greek: Boolean, voiceName: String?, rate: Float, pitch: Float, onDone: (() -> Unit)?) {
        if (!ready) {
            pending = { say(text, greek, voiceName, rate, pitch, onDone) }
            pendingDone = onDone
            // If TTS never initialises, don't block the conversation.
            main.postDelayed({ if (!ready && pending != null) { val cb = pendingDone; pending = null; pendingDone = null; cb?.invoke() } }, 2500)
            return
        }
        if (!applyVoice(greek, voiceName)) { onDone?.invoke(); return }
        tts.setSpeechRate(Voices.clampRate(rate))
        tts.setPitch(Voices.clampPitch(pitch))
        val id = UUID.randomUUID().toString()
        if (onDone != null) callbacks[id] = onDone
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), id)
    }

    /** Selects the chosen voice, or the language's default. Returns false if nothing can speak this language. */
    private fun applyVoice(greek: Boolean, voiceName: String?): Boolean {
        val chosen = Voices.resolve(voiceName, voices, greek)
        if (chosen != null) {
            val v = runCatching { tts.voices?.firstOrNull { it.name == chosen.name } }.getOrNull()
            if (v != null && runCatching { tts.setVoice(v) }.getOrDefault(TextToSpeech.ERROR) == TextToSpeech.SUCCESS) return true
        }
        val locale = if (greek) Locale.forLanguageTag("el-GR") else Locale.forLanguageTag("en-GB")
        val res = tts.setLanguage(locale)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            if (greek) return false // no Greek voice installed: stay silent
            tts.language = Locale.US
        }
        return true
    }

    fun stop() {
        callbacks.clear()
        runCatching { tts.stop() }
        speaking = false
    }

    fun shutdown() {
        stop()
        runCatching { tts.shutdown() }
    }
}
