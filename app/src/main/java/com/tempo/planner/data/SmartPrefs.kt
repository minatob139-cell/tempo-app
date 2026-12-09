package com.tempo.planner.data

import android.content.Context
import com.tempo.planner.core.PersonalDates
import com.tempo.planner.core.QuietSettings
import com.tempo.planner.core.Wrap
import java.time.LocalTime

/**
 * Settings for the end-of-day wrap, quiet and car modes and personal dates.
 * Same settings file as [Prefs] (so backups include them), kept separate so the code stays tidy.
 */
class SmartPrefs(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("tempo_settings", Context.MODE_PRIVATE)

    private fun time(k: String, def: LocalTime) = runCatching { LocalTime.parse(sp.getString(k, def.toString())) }.getOrDefault(def)
    private fun putTime(k: String, v: LocalTime) = sp.edit().putString(k, v.toString()).apply()

    /** "What's still open?" in the evening. Only shows up when something is open. */
    var wrapEnabled: Boolean
        get() = sp.getBoolean("wrap", true)
        set(v) = sp.edit().putBoolean("wrap", v).apply()

    var wrapTime: LocalTime
        get() = time("wrapTime", Wrap.DEFAULT_TIME)
        set(v) = putTime("wrapTime", v)

    /** Reminders without sound or vibration while another appointment is on. Off by default. */
    var quietInAppointments: Boolean
        get() = sp.getBoolean("quietAppt", false)
        set(v) = sp.edit().putBoolean("quietAppt", v).apply()

    /** Reminders without sound or vibration at night. Off by default. */
    var quietAtNight: Boolean
        get() = sp.getBoolean("quietNight", false)
        set(v) = sp.edit().putBoolean("quietNight", v).apply()

    var nightStart: LocalTime
        get() = time("nightStart", LocalTime.of(22, 0))
        set(v) = putTime("nightStart", v)

    var nightEnd: LocalTime
        get() = time("nightEnd", LocalTime.of(7, 0))
        set(v) = putTime("nightEnd", v)

    val quiet: QuietSettings
        get() = QuietSettings(quietInAppointments, quietAtNight, nightStart, nightEnd)

    /** Offer to read the day's plan when the phone connects to the car. Off by default. */
    var carEnabled: Boolean
        get() = sp.getBoolean("car", false)
        set(v) = sp.edit().putBoolean("car", v).apply()

    /** Bluetooth address and name of the car the user picked. */
    var carAddress: String?
        get() = sp.getString("carAddress", null)
        set(v) = sp.edit().putString("carAddress", v).apply()

    var carName: String?
        get() = sp.getString("carName", null)
        set(v) = sp.edit().putString("carName", v).apply()

    /** When the car offer was last shown (so short stops don't repeat it). */
    var lastCarOffer: Long
        get() = sp.getLong("lastCarOffer", 0L)
        set(v) = sp.edit().putLong("lastCarOffer", v).apply()

    /** Android Auto: show Vektor (Today list + mic) on the car screen. On by default. */
    var autoEnabled: Boolean
        get() = sp.getBoolean("autoScreen", true)
        set(v) = sp.edit().putBoolean("autoScreen", v).apply()

    /** Android Auto: say reminders through the car speakers when they fire. On by default. */
    var autoSpeak: Boolean
        get() = sp.getBoolean("autoSpeak", true)
        set(v) = sp.edit().putBoolean("autoSpeak", v).apply()

    /** Early reminder for birthdays and anniversaries, in days. */
    var personalLeadDays: Int
        get() = sp.getInt("personalLead", PersonalDates.DEFAULT_LEAD_DAYS)
        set(v) = sp.edit().putInt("personalLead", v).apply()
}
