package com.tempo.planner.data

import com.tempo.planner.core.BackupCrypto
import com.tempo.planner.core.BackupException
import com.tempo.planner.core.Entry
import org.json.JSONException
import org.json.JSONObject
import java.time.LocalDateTime

/** Setting names for privacy and backup (see SecurityPrefs). */
object SecurityKeys {
    const val APP_LOCK = "appLock"
    const val HIDE_ON_LOCK = "hideOnLockScreen"
    const val BACKUP_REMINDER = "backupReminder"
    const val LAST_BACKUP = "lastBackupAt"
    const val LAST_NUDGE = "lastBackupNudgeAt"
    const val FIRST_USE = "firstUseAt"
}

/** What a backup holds once it is opened. */
data class BackupContents(
    val entries: List<Entry>,
    /** Settings by key; values are Boolean, Int, Long, Float, String or Set<String>. */
    val settings: Map<String, Any>,
    val createdAt: LocalDateTime,
    val appVersion: String,
)

/**
 * The readable content of a backup (JSON), before encryption.
 * {"format":1, "app":"0.2.1", "createdAt":"…", "entries":[…], "settings":{"key":{"t":"b","v":true}, …}}
 */
object BackupFile {
    /** Settings that belong to this phone, not to the schedule: never copied to another phone. */
    val DEVICE_ONLY_SETTINGS = setOf(
        "askedNotif", "askedCallPhone", "askedSendSms", SecurityKeys.APP_LOCK, SecurityKeys.LAST_BACKUP, SecurityKeys.LAST_NUDGE, SecurityKeys.FIRST_USE,
        "lastCarOffer", Prefs.KEY_CALL_TOKEN, Prefs.KEY_ALARM_WATERMARK, Prefs.KEY_INTRO_SEEN,
        // Weather cache and rough position: this phone only.
        ExtrasPrefs.KEY_WEATHER_SPOT, ExtrasPrefs.KEY_WEATHER_CACHE, ExtrasPrefs.KEY_WEATHER_CACHE_AT, ExtrasPrefs.KEY_BDAY_SYNC,
        // Running timers live in this phone's Clock app.
        ExtrasPrefs.KEY_TIMERS,
    )

    /** How restoring [backup] over this phone's [current] settings changes them. */
    data class SettingsPlan(val put: Map<String, Any>, val remove: Set<String>)

    /**
     * Restore replaces the backed-up settings as a whole set: every key in the backup is written, and any
     * other setting on this phone (notes, lists, place reminders… that the backup doesn't have) is removed.
     * Device-only settings stay exactly as they are on this phone.
     */
    fun restorePlan(current: Map<String, Any>, backup: Map<String, Any>): SettingsPlan {
        val put = backup.filterKeys { it !in DEVICE_ONLY_SETTINGS }
        val remove = current.keys.filter { it !in DEVICE_ONLY_SETTINGS && it !in put }.toSet()
        return SettingsPlan(put, remove)
    }

    fun build(contents: BackupContents): String = JSONObject().apply {
        put("format", BackupCrypto.FORMAT_VERSION)
        put("app", contents.appVersion)
        put("createdAt", contents.createdAt.toString())
        put("entries", EntryJson.listToJson(contents.entries))
        put("settings", settingsToJson(contents.settings))
    }.toString()

    fun parse(text: String): BackupContents {
        val o = try {
            JSONObject(text)
        } catch (_: JSONException) {
            throw BackupException.NotABackup()
        }
        if (o.optInt("format", 0) > BackupCrypto.FORMAT_VERSION) throw BackupException.TooNew()
        val arr = o.optJSONArray("entries") ?: throw BackupException.NotABackup()
        return BackupContents(
            entries = EntryJson.listFromJson(arr),
            settings = o.optJSONObject("settings")?.let(::settingsFromJson) ?: emptyMap(),
            createdAt = runCatching { LocalDateTime.parse(o.getString("createdAt")) }.getOrDefault(LocalDateTime.MIN),
            appVersion = o.optString("app", ""),
        )
    }

    /** Whole round trip: contents → encrypted file bytes. */
    fun encrypt(contents: BackupContents, password: CharArray, iterations: Int = BackupCrypto.DEFAULT_ITERATIONS): ByteArray =
        BackupCrypto.encrypt(build(contents).toByteArray(Charsets.UTF_8), password, iterations)

    /** Encrypted file bytes → contents. Throws [BackupException] with a user-friendly message. */
    fun decrypt(file: ByteArray, password: CharArray): BackupContents =
        parse(String(BackupCrypto.decrypt(file, password), Charsets.UTF_8))

    private fun settingsToJson(map: Map<String, Any>) = JSONObject().apply {
        map.toSortedMap().forEach { (k, v) ->
            if (k in DEVICE_ONLY_SETTINGS) return@forEach
            val typed = when (v) {
                is Boolean -> "b" to v
                is Int -> "i" to v
                is Long -> "l" to v
                is Float -> "f" to v.toDouble()
                is String -> "s" to v
                is Set<*> -> "ss" to org.json.JSONArray(v.filterIsInstance<String>().sorted())
                else -> null
            } ?: return@forEach
            put(k, JSONObject().put("t", typed.first).put("v", typed.second))
        }
    }

    private fun settingsFromJson(o: JSONObject): Map<String, Any> {
        val out = mutableMapOf<String, Any>()
        o.keys().forEach { k ->
            if (k in DEVICE_ONLY_SETTINGS) return@forEach
            val item = o.optJSONObject(k) ?: return@forEach
            val v: Any? = runCatching {
                when (item.getString("t")) {
                    "b" -> item.getBoolean("v")
                    "i" -> item.getInt("v")
                    "l" -> item.getLong("v")
                    "f" -> item.getDouble("v").toFloat()
                    "s" -> item.getString("v")
                    "ss" -> item.getJSONArray("v").let { a -> (0 until a.length()).map { a.getString(it) }.toSet() }
                    else -> null
                }
            }.getOrNull()
            if (v != null) out[k] = v
        }
        return out
    }
}
