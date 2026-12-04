package com.tempo.planner.data

import android.content.Context
import com.tempo.planner.core.Category
import com.tempo.planner.core.Entry
import com.tempo.planner.core.Recurrence
import com.tempo.planner.reminders.Notifications
import com.tempo.planner.reminders.Reminders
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
 * Every change re-schedules (or cancels) the matching Android alarm.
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
    }

    fun delete(ctx: Context, id: String) {
        init(ctx)
        Reminders.cancel(ctx, id)
        Notifications.cancelAllFor(ctx, id)
        update { list -> list.filterNot { it.id == id } }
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
        put("id", e.id)
        put("title", e.title)
        put("date", e.date.toString())
        e.time?.let { put("time", it.toString()) }
        e.location?.let { put("location", it) }
        e.notes?.let { put("notes", it) }
        e.reminderMinutesBefore?.let { put("reminder", it) }
        put("recurrence", e.recurrence.name)
        put("weekDays", JSONArray(e.weekDays.map { it.name }))
        put("category", e.category.name)
        put("completed", JSONArray(e.completedDates.map { it.toString() }))
        put("createdAt", e.createdAt)
    }

    private fun fromJson(o: JSONObject): Entry {
        fun str(k: String) = if (o.has(k) && !o.isNull(k)) o.getString(k) else null
        val wd = o.optJSONArray("weekDays")
        val done = o.optJSONArray("completed")
        return Entry(
            id = o.getString("id"),
            title = o.getString("title"),
            date = LocalDate.parse(o.getString("date")),
            time = str("time")?.let { LocalTime.parse(it) },
            location = str("location"),
            notes = str("notes"),
            reminderMinutesBefore = if (o.has("reminder")) o.getInt("reminder") else null,
            recurrence = runCatching { Recurrence.valueOf(o.getString("recurrence")) }.getOrDefault(Recurrence.NONE),
            weekDays = if (wd == null) emptySet() else (0 until wd.length()).map { DayOfWeek.valueOf(wd.getString(it)) }.toSet(),
            category = runCatching { Category.valueOf(o.getString("category")) }.getOrDefault(Category.WORK),
            completedDates = if (done == null) emptySet() else (0 until done.length()).map { LocalDate.parse(done.getString(it)) }.toSet(),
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

    var defaultReminder: Int
        get() = sp.getInt("defaultReminder", 15)
        set(v) = sp.edit().putInt("defaultReminder", v).apply()

    /** "auto", "compact" (cover layout) or "full". */
    var layoutMode: String
        get() = sp.getString("layout", "auto") ?: "auto"
        set(v) = sp.edit().putString("layout", v).apply()

    var askedNotifications: Boolean
        get() = sp.getBoolean("askedNotif", false)
        set(v) = sp.edit().putBoolean("askedNotif", v).apply()
}
