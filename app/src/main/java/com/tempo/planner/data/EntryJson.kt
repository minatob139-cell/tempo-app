package com.tempo.planner.data

import com.tempo.planner.core.Category
import com.tempo.planner.core.Entry
import com.tempo.planner.core.FLEX_REMINDER_TIME
import com.tempo.planner.core.Recurrence
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/** How one entry is stored as JSON: in entries.json on the phone and inside backups. */
object EntryJson {
    fun toJson(e: Entry) = JSONObject().apply {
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
        if (e.promise) put("promise", true)
        e.promisedTo?.let { put("promisedTo", it) }
        if (e.advanceDays > 0) put("advanceDays", e.advanceDays)
        // Added after v0.5: older files simply don't have it (no end date).
        e.until?.let { put("until", it.toString()) }
    }

    fun fromJson(o: JSONObject): Entry {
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
            promise = o.optBoolean("promise", false),
            promisedTo = str("promisedTo"),
            advanceDays = o.optInt("advanceDays", 0),
            until = str("until")?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
        )
    }

    fun listToJson(list: List<Entry>) = JSONArray().apply { list.forEach { put(toJson(it)) } }

    /** Skips any single entry that can't be read instead of failing the whole list. */
    fun listFromJson(arr: JSONArray): List<Entry> =
        (0 until arr.length()).mapNotNull { i -> runCatching { fromJson(arr.getJSONObject(i)) }.getOrNull() }
}
