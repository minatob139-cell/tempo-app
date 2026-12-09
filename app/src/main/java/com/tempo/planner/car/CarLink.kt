package com.tempo.planner.car

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.net.Uri
import androidx.core.content.ContextCompat
import com.tempo.planner.core.CarPlan
import com.tempo.planner.core.Entry
import com.tempo.planner.data.Prefs
import com.tempo.planner.data.SecurityPrefs
import com.tempo.planner.data.SmartPrefs
import com.tempo.planner.reminders.CarReadService
import com.tempo.planner.reminders.Notifications
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Vektor and Android Auto outside the car screen itself: is the phone in the car, and saying
 * reminders and timers through the car speakers. Nothing here goes online.
 */
object CarLink {
    /** True while Vektor is open on the car screen. */
    @Volatile var screenOpen: Boolean = false

    /** Android Auto is running on the car's screen (Vektor open there or not). */
    fun isConnected(ctx: Context): Boolean = screenOpen || projecting(ctx)

    /**
     * Android Auto publishes its state through the Car App Library's connection provider
     * (the same one androidx.car.app.connection.CarConnection reads). 2 = projecting to a car.
     */
    private fun projecting(ctx: Context): Boolean = runCatching {
        ctx.contentResolver.query(Uri.parse("content://androidx.car.app.connection"), arrayOf("CarConnectionState"), null, null, null)
            ?.use { c -> c.moveToFirst() && c.getInt(0) == 2 } ?: false
    }.getOrDefault(false)

    /** Same privacy as the lock screen: "Hide details on lock screen" or App lock on. */
    fun hidesDetails(ctx: Context): Boolean = SecurityPrefs(ctx).let { it.hideOnLockScreen || it.appLock }

    /** Speech follows the listening language, like Vektor's spoken replies. */
    fun speaksGreek(ctx: Context): Boolean = Prefs(ctx).language == "el"

    private fun allowed(ctx: Context): Boolean = SmartPrefs(ctx).let { it.autoEnabled && it.autoSpeak }

    /** A reminder that just fired: said in the car (Settings → Modes & places → Android Auto), quiet mode respected. */
    fun sayReminder(ctx: Context, e: Entry, date: LocalDate) {
        if (!allowed(ctx) || !isConnected(ctx)) return
        if (Notifications.isQuietNow(ctx, e.id)) return
        val greek = speaksGreek(ctx)
        speak(ctx, CarPlan.spokenReminder(e, date, LocalDateTime.now(), hidesDetails(ctx), greek), greek)
    }

    fun sayTimerDone(ctx: Context, label: String?) {
        if (!allowed(ctx) || !isConnected(ctx)) return
        val greek = speaksGreek(ctx)
        val text = if (greek) "Το χρονόμετρο τελείωσε." else "Your timer is done."
        speak(ctx, if (label.isNullOrBlank() || hidesDetails(ctx)) text else "$text $label.", greek)
    }

    private fun speak(ctx: Context, text: String, greek: Boolean) {
        runCatching {
            ContextCompat.startForegroundService(
                ctx,
                Intent(ctx, CarReadService::class.java).setAction(CarReadService.ACTION_SPEAK)
                    .putExtra(CarReadService.EXTRA_TEXT, text).putExtra(CarReadService.EXTRA_GREEK, greek),
            )
        }
    }
}

/** Audio focus for Vektor's voice in the car: music gets quieter (or pauses) while Vektor talks or listens. */
object CarAudio {
    private fun request(ctx: Context, gain: Int): () -> Unit {
        val am = ctx.getSystemService(AudioManager::class.java) ?: return {}
        val req = AudioFocusRequest.Builder(gain)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ASSISTANT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build(),
            )
            .build()
        runCatching { am.requestAudioFocus(req) }
        return { runCatching { am.abandonAudioFocusRequest(req) } }
    }

    /** While speaking. Returns the release. */
    fun duckOthers(ctx: Context): () -> Unit = request(ctx, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK)

    /** While listening on the car microphone (required by Android Auto). Returns the release. */
    fun forListening(ctx: Context): () -> Unit = request(ctx, AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_EXCLUSIVE)
}
