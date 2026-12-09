package com.tempo.planner.data

import android.content.Context
import com.tempo.planner.core.Category
import com.tempo.planner.core.Entry
import com.tempo.planner.core.FLEX_REMINDER_TIME
import com.tempo.planner.core.Recurrence
import com.tempo.planner.core.VoiceSettings
import com.tempo.planner.reminders.Notifications
import com.tempo.planner.reminders.Reminders
import com.tempo.planner.widget.TempoWidget
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Local-only storage: one JSON file in the app's private storage.
 * Every change re-schedules (or cancels) the matching Android alarm and refreshes the widget.
 */
object Repo {
    private var file: File? = null
    private val _entries = MutableStateFlow<List<Entry>>(emptyList())
    val entries: StateFlow<List<Entry>> = _entries

    @Synchronized
    fun init(ctx: Context) {
        if (file != null) return
        val f = File(ctx.applicationContext.filesDir, "entries.json")
        file = f
        _entries.value = load(f)
    }

    fun get(id: String): Entry? = _entries.value.find { it.id == id }

    fun upsert(ctx: Context, e: Entry) {
        init(ctx)
        update { list -> if (list.any { it.id == e.id }) list.map { if (it.id == e.id) e else it } else list + e }
        Reminders.schedule(ctx, e)
        TempoWidget.refresh(ctx)
    }

    fun delete(ctx: Context, id: String) {
        init(ctx)
        Reminders.cancel(ctx, id)
        Notifications.cancelAllFor(ctx, id)
        update { list -> list.filterNot { it.id == id } }
        TempoWidget.refresh(ctx)
    }

    /** Restore from a backup: swaps the whole schedule and re-arms every reminder. */
    fun replaceAll(ctx: Context, list: List<Entry>) {
        init(ctx)
        _entries.value.forEach { Reminders.cancel(ctx, it.id); Notifications.cancelAllFor(ctx, it.id) }
        update { list }
        list.forEach { Reminders.schedule(ctx, it) }
        TempoWidget.refresh(ctx)
    }

    fun setDone(ctx: Context, id: String, date: LocalDate, done: Boolean) {
        init(ctx)
        val e = get(id) ?: return
        val dates = if (done) e.completedDates + date else e.completedDates - date
        upsert(ctx, e.copy(completedDates = dates))
        if (done) Notifications.cancel(ctx, id, date)
    }

    @Synchronized
    private fun update(transform: (List<Entry>) -> List<Entry>) {
        val next = transform(_entries.value)
        save(next)
        _entries.value = next
    }

    private fun save(list: List<Entry>) {
        val f = file ?: return
        EntryStore(f).save(list)
    }

    private fun load(f: File): List<Entry> = EntryStore(f).load()
}

class Prefs(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("tempo_settings", Context.MODE_PRIVATE)

    /** "en" or "el": listening language (speech recognition and spoken replies). The app language is separate. */
    var language: String
        get() = sp.getString("lang", "en") ?: "en"
        set(v) = sp.edit().putString("lang", v).apply()

    /** App language for screens and notifications: "system", "en" or "el" (see AppLang; Android 13+ also keeps it itself). */
    var appLanguage: String
        get() = sp.getString("appLanguage", "system") ?: "system"
        set(v) = sp.edit().putString("appLanguage", v).apply()

    /** Minutes before for new timed entries; -1 = none. */
    var defaultReminder: Int
        get() = sp.getInt("defaultReminder", 15)
        set(v) = sp.edit().putInt("defaultReminder", v).apply()

    /** Default time for task reminders ("HH:mm"). */
    var taskReminderTime: LocalTime
        get() = runCatching { LocalTime.parse(sp.getString("taskReminderTime", "09:00")) }.getOrDefault(FLEX_REMINDER_TIME)
        set(v) = sp.edit().putString("taskReminderTime", v.toString()).apply()

    /** "auto", "compact" (cover layout) or "full". */
    var layoutMode: String
        get() = sp.getString("layout", "auto") ?: "auto"
        set(v) = sp.edit().putString("layout", v).apply()

    /** Save clear voice commands (date + time, nothing ambiguous) without confirmation. */
    var autoSave: Boolean
        get() = sp.getBoolean("autoSave", true)
        set(v) = sp.edit().putBoolean("autoSave", v).apply()

    /** Speak back what was understood. */
    var readBack: Boolean
        get() = sp.getBoolean("readBack", true)
        set(v) = sp.edit().putBoolean("readBack", v).apply()

    /** Also notify when a timed entry starts ("Starting now"), on top of the chosen reminders. */
    var notifyAtStart: Boolean
        get() = sp.getBoolean("notifyAtStart", true)
        set(v) = sp.edit().putBoolean("notifyAtStart", v).apply()

    var briefingEnabled: Boolean
        get() = sp.getBoolean("briefing", true)
        set(v) = sp.edit().putBoolean("briefing", v).apply()

    /** Add headlines to the morning briefing (downloads headline titles only; topics and region in [newsChoice]). */
    var newsEnabled: Boolean
        get() = sp.getBoolean("news", true)
        set(v) = sp.edit().putBoolean("news", v).apply()

    /** Which news topics, from where and how many (Settings → News). Saved as one short string. */
    var newsChoice: com.tempo.planner.core.NewsChoice
        get() = com.tempo.planner.core.NewsChoice.decode(sp.getString("newsChoice", null))
        set(v) = sp.edit().putString("newsChoice", v.encode()).apply()

    /** Read the headlines aloud after the schedule. */
    var newsSpeak: Boolean
        get() = sp.getBoolean("newsSpeak", true)
        set(v) = sp.edit().putBoolean("newsSpeak", v).apply()

    /** Long swipes used so far; the "Swipe right to complete" hint hides after a few. */
    var swipesUsed: Int
        get() = sp.getInt("swipesUsed", 0)
        set(v) = sp.edit().putInt("swipesUsed", v).apply()

    var briefingTime: LocalTime
        get() = runCatching { LocalTime.parse(sp.getString("briefingTime", "07:30")) }.getOrDefault(LocalTime.of(7, 30))
        set(v) = sp.edit().putString("briefingTime", v.toString()).apply()

    /** When the morning brief was last played in Vektor (a "Later" brief already heard is not shown again). Stays on the phone. */
    var briefingHeardAt: LocalDateTime?
        get() = sp.getString("briefingHeardAt", null)?.let { runCatching { LocalDateTime.parse(it) }.getOrNull() }
        set(v) = sp.edit().putString("briefingHeardAt", v?.toString()).apply()

    /** "day", "week" or "month" — last used main-screen view. */
    var view: String
        get() = sp.getString("view", "day") ?: "day"
        set(v) = sp.edit().putString("view", v).apply()

    /** Chosen text-to-speech voices (engine voice names; null = phone default), speed and pitch. */
    var voiceSettings: VoiceSettings
        get() = VoiceSettings(
            englishVoice = sp.getString("voiceEn", null),
            greekVoice = sp.getString("voiceEl", null),
            rate = sp.getFloat("voiceRate", VoiceSettings.DEFAULT_RATE),
            pitch = sp.getFloat("voicePitch", VoiceSettings.DEFAULT_PITCH),
        )
        set(v) = sp.edit()
            .putString("voiceEn", v.englishVoice).putString("voiceEl", v.greekVoice)
            .putFloat("voiceRate", v.rate).putFloat("voicePitch", v.pitch)
            .apply()

    var askedNotifications: Boolean
        get() = sp.getBoolean("askedNotif", false)
        set(v) = sp.edit().putBoolean("askedNotif", v).apply()

    /** Asked once whether Vektor may start calls itself (if not, it opens the dialler). */
    var askedCallPhone: Boolean
        get() = sp.getBoolean("askedCallPhone", false)
        set(v) = sp.edit().putBoolean("askedCallPhone", v).apply()

    /**
     * A random secret that only Vektor's own notifications carry. Vektor's screen can be opened by other
     * apps, so "look up and call this person" is only obeyed when it comes with this.
     */
    val callToken: String
        get() = sp.getString(KEY_CALL_TOKEN, null) ?: java.util.UUID.randomUUID().toString().also { sp.edit().putString(KEY_CALL_TOKEN, it).apply() }

    /** Asked once whether Vektor may send SMS itself (if not, it opens Messages ready to send). */
    var askedSendSms: Boolean
        get() = sp.getBoolean("askedSendSms", false)
        set(v) = sp.edit().putBoolean("askedSendSms", v).apply()

    /**
     * Reminders as alarm-clock alarms: Android never delays them, even in deep sleep (Doze), but the
     * phone shows an alarm icon while one is set.
     */
    var alarmClockTiming: Boolean
        get() = sp.getBoolean("alarmClockTiming", false)
        set(v) = sp.edit().putBoolean("alarmClockTiming", v).apply()

    /**
     * The latest moment up to which every reminder alarm is known to have fired or been set
     * (epoch millis, 0 = unknown). After a restart, anything due between this and now never fired.
     */
    var alarmWatermark: Long
        get() = sp.getLong(KEY_ALARM_WATERMARK, 0L)
        set(v) = sp.edit().putLong(KEY_ALARM_WATERMARK, v).apply()

    /** versionCode whose welcome / What's new card was last closed on this phone (0 = never). */
    var introSeenVersion: Int
        get() = sp.getInt(KEY_INTRO_SEEN, 0)
        set(v) = sp.edit().putInt(KEY_INTRO_SEEN, v).apply()

    companion object {
        const val KEY_ALARM_WATERMARK = "alarmWatermark"
        const val KEY_INTRO_SEEN = "introSeenVersion"
        const val KEY_CALL_TOKEN = "callToken"
    }
}
