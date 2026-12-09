package com.tempo.planner.car

import android.annotation.SuppressLint
import android.content.Intent
import android.media.AudioFormat
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.ParcelFileDescriptor
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import androidx.car.app.CarContext
import androidx.car.app.media.CarAudioRecord
import com.tempo.planner.core.Endpoint
import com.tempo.planner.core.Heard
import com.tempo.planner.speech.Dictation
import java.io.IOException

/**
 * Listening in the car. Android Auto gives apps the car's own microphone through [CarAudioRecord];
 * its sound is passed to the phone's speech service (Android 13+). If that doesn't work on this phone,
 * Vektor listens once more with the phone's own microphone, which also hears you in the car.
 *
 * Same speech service and privacy as on the phone (Settings → Privacy: speech note). Main thread only.
 */
class CarListener(private val car: CarContext) {
    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null
    private var record: CarAudioRecord? = null
    private var pump: Thread? = null
    private var releaseFocus: (() -> Unit)? = null
    private var session = 0

    private var startedAt = 0L
    private var lastWordsAt: Long? = null
    private var stoppedAt: Long? = null
    private var lastPartial = ""
    private var deliver: ((String?) -> Unit)? = null

    private val tick = object : Runnable {
        override fun run() {
            val r = recognizer ?: return
            when (Endpoint.next(SystemClock.elapsedRealtime(), startedAt, lastWordsAt, lastWordsAt != null, stoppedAt)) {
                Endpoint.Action.NONE -> {}
                Endpoint.Action.STOP_LISTENING -> { if (stoppedAt == null) stoppedAt = SystemClock.elapsedRealtime(); stopAudio(); runCatching { r.stopListening() } }
                Endpoint.Action.USE_LAST_TEXT -> { deliver?.invoke(lastPartial); return }
                Endpoint.Action.GIVE_UP -> { deliver?.invoke(null); return }
            }
            main.postDelayed(this, 250)
        }
    }

    /** The car's microphone can be used: Android 13+ and a car host that offers it (Car API level 5). */
    private val carMicPossible: Boolean
        get() = Build.VERSION.SDK_INT >= 33 && runCatching { car.carAppApiLevel >= 5 }.getOrDefault(false)

    /**
     * Listen once. [onResult] gets the words, or null if nothing was understood.
     * [onError] gets a speech-service error code (see [Dictation.message]) when nothing can be heard at all.
     */
    fun start(language: String, onResult: (String?) -> Unit, onError: (Int) -> Unit) {
        listen(language, useCarMic = carMicPossible, onResult, onError)
    }

    private fun listen(language: String, useCarMic: Boolean, onResult: (String?) -> Unit, onError: (Int) -> Unit) {
        cancel()
        if (!SpeechRecognizer.isRecognitionAvailable(car)) { onError(5); return }
        val mine = ++session
        val r = SpeechRecognizer.createSpeechRecognizer(car)
        recognizer = r
        startedAt = SystemClock.elapsedRealtime()
        lastWordsAt = null
        stoppedAt = null
        lastPartial = ""
        var heardAnything = false
        deliver = { text -> if (mine == session) { cancel(); onResult(text) } }

        val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            putExtra(RecognizerIntent.EXTRA_LANGUAGE, Dictation.languageTag(language))
            putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, Dictation.languageTag(language))
            putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, car.packageName)
            putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, 1800L)
        }
        releaseFocus = CarAudio.forListening(car)
        if (useCarMic && !attachCarMic(intent)) {
            // The car microphone could not start: use the phone's.
            return listen(language, useCarMic = false, onResult, onError)
        }

        r.setRecognitionListener(object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {}
            override fun onBeginningOfSpeech() { heardAnything = true }
            override fun onRmsChanged(rmsdB: Float) {}
            override fun onBufferReceived(buffer: ByteArray?) {}
            override fun onEndOfSpeech() { if (mine == session && stoppedAt == null) stoppedAt = SystemClock.elapsedRealtime(); stopAudio() }
            override fun onPartialResults(partialResults: Bundle?) {
                val text = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                if (mine != session || text.isBlank()) return
                if (text != lastPartial) lastWordsAt = SystemClock.elapsedRealtime()
                lastPartial = text
            }
            override fun onEvent(eventType: Int, params: Bundle?) {}
            override fun onResults(results: Bundle?) {
                deliver?.invoke(Heard.final(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull(), lastPartial))
            }
            override fun onError(error: Int) {
                if (mine != session) return
                val heard = Heard.afterError(error, lastPartial)
                if (heard != null) { deliver?.invoke(heard); return }
                // The phone's speech service didn't take the car's sound: try once with the phone's microphone.
                if (useCarMic && !heardAnything && error in CAR_MIC_FALLBACK) {
                    listen(language, useCarMic = false, onResult, onError)
                    return
                }
                cancel()
                if (error == SpeechRecognizer.ERROR_NO_MATCH || error == SpeechRecognizer.ERROR_SPEECH_TIMEOUT) onResult(null) else onError(error)
            }
        })
        r.startListening(intent)
        main.postDelayed(tick, 250)
    }

    /** Streams the car microphone into the speech service. False if it couldn't start. */
    @SuppressLint("MissingPermission") // checked by the car screen before listening
    private fun attachCarMic(intent: Intent): Boolean {
        if (Build.VERSION.SDK_INT < 33) return false
        return runCatching {
            val rec = CarAudioRecord.create(car)
            val pipe = ParcelFileDescriptor.createPipe()
            intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE, pipe[0])
            intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_CHANNEL_COUNT, 1)
            intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_ENCODING, AudioFormat.ENCODING_PCM_16BIT)
            intent.putExtra(RecognizerIntent.EXTRA_AUDIO_SOURCE_SAMPLING_RATE, CarAudioRecord.AUDIO_CONTENT_SAMPLING_RATE)
            rec.startRecording()
            record = rec
            val out = ParcelFileDescriptor.AutoCloseOutputStream(pipe[1])
            pump = Thread {
                val buf = ByteArray(CarAudioRecord.AUDIO_CONTENT_BUFFER_SIZE)
                try {
                    while (!Thread.currentThread().isInterrupted) {
                        val n = rec.read(buf, 0, buf.size)
                        if (n < 0) break
                        if (n > 0) out.write(buf, 0, n)
                    }
                } catch (_: IOException) {
                    // The speech service closed its end: done.
                } catch (_: RuntimeException) {
                } finally {
                    runCatching { out.close() }
                    runCatching { pipe[0].close() }
                }
            }.apply { name = "vektor-car-mic"; isDaemon = true; start() }
            true
        }.getOrElse { stopAudio(); false }
    }

    private fun stopAudio() {
        pump?.interrupt(); pump = null
        record?.let { runCatching { it.stopRecording() } }
        record = null
    }

    fun cancel() {
        session++
        main.removeCallbacks(tick)
        deliver = null
        stopAudio()
        recognizer?.let { runCatching { it.cancel() }; runCatching { it.destroy() } }
        recognizer = null
        releaseFocus?.invoke(); releaseFocus = null
    }

    private companion object {
        /** Errors that mean "this speech service can't use the car's sound", worth one try with the phone mic. */
        val CAR_MIC_FALLBACK = setOf(
            SpeechRecognizer.ERROR_AUDIO, SpeechRecognizer.ERROR_CLIENT, SpeechRecognizer.ERROR_SPEECH_TIMEOUT,
            SpeechRecognizer.ERROR_NO_MATCH, 14, /* ERROR_CANNOT_LISTEN_TO_DOWNLOAD_EVENTS */ 15, /* ERROR_CANNOT_CHECK_SUPPORT */
        )
    }
}
