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
        val json = JSONArray().apply { list.forEach { put(toJson(it)) } }.toString()
        val tmp = File(f.parentFile, f.name + ".tmp")
        tmp.writeText(json)
        if (!tmp.renameTo(f)) {
            f.writeText(json); tmp.delete()
        }
    }

    private fun load(f: File): List<Entry> {
        if (!f.exists()) return emptyList()
        return runCatching {
            val arr = JSONArray(f.readText())
            (0 until arr.length()).mapNotNull { i -> runCatching { fromJson(arr.getJSONObject(i)) }.getOrNull() }
        }.getOrElse { emptyList() }
    }

    private fun toJson(e: Entry) = JSONObject().apply {
        put("v", 2)
        put("id", e.id)
        put("title", e.title)
        put("date", e.date.toString())
        e.time?.let { put("time", it.toString()) }
        e.location?.let { put("location", it) }
        e.notes?.let { put("notes", it) }
        put("reminders", JSONArray(e.reminders))
        e.taskReminderTime?.let { put("taskReminderTime", it.toString()) }
        put("recurrence", e.recurrence.name)
        put("weekDays", JSONArray(e.weekDays.map { it.name }))
        e.monthlyWeek?.let { put("monthlyWeek", it) }
        put("skipped", JSONArray(e.skippedDates.map { it.toString() }))
        put("category", e.category.name)
        put("completed", JSONArray(e.completedDates.map { it.toString() }))
        put("createdAt", e.createdAt)
    }

    private fun fromJson(o: JSONObject): Entry {
        fun str(k: String) = if (o.has(k) && !o.isNull(k)) o.getString(k) else null
        fun dates(k: String): Set<LocalDate> {
            val a = o.optJSONArray(k) ?: return emptySet()
            return (0 until a.length()).map { LocalDate.parse(a.getString(it)) }.toSet()
        }
        val time = str("time")?.let { LocalTime.parse(it) }
        // v1 stored a single "reminder" Int; v2 stores a list (+ task reminder time).
        val remArr = o.optJSONArray("reminders")
        val legacy = if (o.has("reminder")) o.getInt("reminder") else null
        val reminders = when {
            remArr != null -> (0 until remArr.length()).map { remArr.getInt(it) }
            legacy != null && time != null -> listOf(legacy)
            else -> emptyList()
        }
        val taskTime = str("taskReminderTime")?.let { LocalTime.parse(it) }
            ?: if (legacy != null && time == null) FLEX_REMINDER_TIME else null
        val wd = o.optJSONArray("weekDays")
        return Entry(
            id = o.getString("id"),
            title = o.getString("title"),
            date = LocalDate.parse(o.getString("date")),
            time = time,
            location = str("location"),
            notes = str("notes"),
            reminders = reminders,
            taskReminderTime = taskTime,
            recurrence = runCatching { Recurrence.valueOf(o.getString("recurrence")) }.getOrDefault(Recurrence.NONE),
            weekDays = if (wd == null) emptySet() else (0 until wd.length()).map { DayOfWeek.valueOf(wd.getString(it)) }.toSet(),
            monthlyWeek = if (o.has("monthlyWeek") && !o.isNull("monthlyWeek")) o.getInt("monthlyWeek") else null,
            skippedDates = dates("skipped"),
            category = runCatching { Category.valueOf(o.getString("category")) }.getOrDefault(Category.WORK),
            completedDates = dates("completed"),
            createdAt = o.optLong("createdAt", System.currentTimeMillis()),
        )
    }
}

class Prefs(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("tempo_settings", Context.MODE_PRIVATE)

    /** "en" or "el" — dictation language. */
    var language: String
        get() = sp.getString("lang", "en") ?: "en"
        set(v) = sp.edit().putString("lang", v).apply()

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

    /** Add top economy and world headlines to the morning briefing (downloads headline titles only). */
    var newsEnabled: Boolean
        get() = sp.getBoolean("news", true)
        set(v) = sp.edit().putBoolean("news", v).apply()

    /** Read the headlines aloud after the schedule. */
    var newsSpeak: Boolean
        get() = sp.getBoolean("newsSpeak", true)
        set(v) = sp.edit().putBoolean("newsSpeak", v).apply()

    var briefingTime: LocalTime
        get() = runCatching { LocalTime.parse(sp.getString("briefingTime", "07:30")) }.getOrDefault(LocalTime.of(7, 30))
        set(v) = sp.edit().putString("briefingTime", v.toString()).apply()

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
}
