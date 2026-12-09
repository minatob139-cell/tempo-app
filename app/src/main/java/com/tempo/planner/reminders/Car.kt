package com.tempo.planner.reminders

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.tempo.planner.car.CarAudio
import com.tempo.planner.core.Assistant
import com.tempo.planner.core.PersonalDates
import com.tempo.planner.core.Reply
import com.tempo.planner.core.Wrap
import com.tempo.planner.data.Prefs
import com.tempo.planner.data.Repo
import com.tempo.planner.data.SmartPrefs
import com.tempo.planner.speech.Speaker
import java.time.LocalDateTime

/**
 * Car mode: when the phone connects to the Bluetooth device picked in Settings,
 * Vektor offers (by notification) to read the day's plan. Nothing is read without a tap.
 */
class CarReceiver : BroadcastReceiver() {
    @SuppressLint("MissingPermission")
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != BluetoothDevice.ACTION_ACL_CONNECTED) return
        val prefs = SmartPrefs(ctx)
        if (!prefs.carEnabled) return
        val device: BluetoothDevice? = if (Build.VERSION.SDK_INT >= 33)
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        else @Suppress("DEPRECATION") intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        val address = runCatching { device?.address }.getOrNull() ?: return
        if (!address.equals(prefs.carAddress, ignoreCase = true)) return
        // A quick stop for fuel shouldn't ask again: at most once every 2 hours.
        val now = System.currentTimeMillis()
        if (now - prefs.lastCarOffer < 2 * 60 * 60_000L) return
        prefs.lastCarOffer = now
        Repo.init(ctx)
        Notifications.showCarOffer(ctx, prefs.carName)
    }

    companion object {
        fun hasPermission(ctx: Context): Boolean =
            Build.VERSION.SDK_INT < 31 ||
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    }
}

/** Reads the rest of today's plan aloud (through the car speakers), then stops. Started from the car notification. */
class CarReadService : Service() {
    private var speaker: Speaker? = null
    private var releaseFocus: (() -> Unit)? = null
    private val main = Handler(Looper.getMainLooper())

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) { finish(); return START_NOT_STICKY }
        val stop = PendingIntent.getService(
            this, 7, Intent(this, CarReadService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val speakOnly = intent?.action == ACTION_SPEAK
        val n = Notifications.readingNotification(this, stop, speaking = speakOnly)
        runCatching {
            ServiceCompat.startForeground(
                this, Notifications.READING_ID, n,
                if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0,
            )
        }.onFailure { stopSelf(); return START_NOT_STICKY }
        val prefs = Prefs(this)
        val greek: Boolean
        val text: String
        if (speakOnly) {
            // A reminder or timer said in the car (Android Auto): the text was made by CarLink.
            greek = intent?.getBooleanExtra(EXTRA_GREEK, false) == true
            text = intent?.getStringExtra(EXTRA_TEXT).orEmpty()
            if (text.isBlank()) { finish(); return START_NOT_STICKY }
        } else {
            Notifications.cancelCarOffer(this)
            Repo.init(this)
            greek = prefs.language == "el"
            text = plan(greek)
        }
        val sp = speaker ?: Speaker(this, prefs.voiceSettings).also { speaker = it }
        releaseFocus?.invoke()
        releaseFocus = CarAudio.duckOthers(this)
        sp.speak(text, greek) { finish() }
        // Safety net: never keep running for long.
        main.postDelayed({ finish() }, 3 * 60_000L)
        return START_NOT_STICKY
    }

    private fun plan(greek: Boolean): String {
        val now = LocalDateTime.now()
        val entries = Repo.entries.value
        val q = if (greek) "τι έχω σήμερα" else "what do i have today"
        val day = (Assistant.interpret(q, entries, now) as? Reply.Answer)?.speech.orEmpty()
        val hello = if (greek) "Καλό δρόμο. " else "Drive safe. "
        val birthdays = PersonalDates.upcoming(entries, now.toLocalDate(), 1).map { it.first.title }
        val bday = if (birthdays.isEmpty()) "" else (if (greek) " Σήμερα: " else " Today: ") + birthdays.joinToString(", ") + "."
        val open = Wrap.openItems(entries, now.toLocalDate()).size
        val tasks = if (open == 0 || now.hour < 17) "" else
            (if (greek) " Έχετε ακόμα $open ανοιχτά." else " You still have $open open item" + (if (open == 1) "." else "s."))
        return (hello + day + bday + tasks).trim()
    }

    private fun finish() {
        releaseFocus?.invoke(); releaseFocus = null
        main.removeCallbacksAndMessages(null)
        speaker?.shutdown(); speaker = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        releaseFocus?.invoke(); releaseFocus = null
        main.removeCallbacksAndMessages(null)
        speaker?.shutdown(); speaker = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_STOP = "com.tempo.planner.action.STOP_READING"
        const val ACTION_SPEAK = "com.tempo.planner.action.SPEAK_IN_CAR"
        const val EXTRA_TEXT = "text"
        const val EXTRA_GREEK = "greek"
    }
}
