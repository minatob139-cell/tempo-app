package com.tempo.planner.speech

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale
import java.util.UUID

/** Text-to-speech for the assistant's replies (English / Greek). */
class Speaker(ctx: Context) {
    private val main = Handler(Looper.getMainLooper())
    private var ready = false
    private var pending: Triple<String, Boolean, (() -> Unit)?>? = null
    private val callbacks = mutableMapOf<String, () -> Unit>()

    /** True while speaking (drives the orb animation). */
    var speaking by mutableStateOf(false)
        private set

    private val tts: TextToSpeech = TextToSpeech(ctx.applicationContext) { status ->
        ready = status == TextToSpeech.SUCCESS
        if (ready) pending?.let { (t, g, cb) -> pending = null; speak(t, g, cb) }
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

    fun isGreekAvailable(): Boolean = ready &&
        tts.isLanguageAvailable(Locale.forLanguageTag("el-GR")) >= TextToSpeech.LANG_AVAILABLE

    /** Speak [text]; [onDone] runs on the main thread when finished (or immediately if TTS is unavailable). */
    fun speak(text: String, greek: Boolean, onDone: (() -> Unit)? = null) {
        if (!ready) {
            pending = Triple(text, greek, onDone)
            // If TTS never initialises, don't block the conversation.
            main.postDelayed({ if (!ready && pending != null) { val cb = pending?.third; pending = null; cb?.invoke() } }, 2500)
            return
        }
        val locale = if (greek) Locale.forLanguageTag("el-GR") else Locale.forLanguageTag("en-GB")
        val res = tts.setLanguage(locale)
        if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            if (greek) { onDone?.invoke(); return } // no Greek voice installed: stay silent
            tts.language = Locale.US
        }
        tts.setSpeechRate(1.05f)
        val id = UUID.randomUUID().toString()
        if (onDone != null) callbacks[id] = onDone
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, Bundle(), id)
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
