package com.tempo.planner.data

import android.content.Context
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId

/** Privacy and backup settings. Same settings file as [Prefs], kept separate so the code stays tidy. */
class SecurityPrefs(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("tempo_settings", Context.MODE_PRIVATE)

    /** Ask for fingerprint, face or screen lock when Tempo opens. Off by default. */
    var appLock: Boolean
        get() = sp.getBoolean(SecurityKeys.APP_LOCK, false)
        set(v) = sp.edit().putBoolean(SecurityKeys.APP_LOCK, v).apply()

    /** Lock screen and widget show "Appointment at 15:00" instead of the title. Off by default. */
    var hideOnLockScreen: Boolean
        get() = sp.getBoolean(SecurityKeys.HIDE_ON_LOCK, false)
        set(v) = sp.edit().putBoolean(SecurityKeys.HIDE_ON_LOCK, v).apply()

    /** Remind me to back up about once a month. */
    var backupReminder: Boolean
        get() = sp.getBoolean(SecurityKeys.BACKUP_REMINDER, true)
        set(v) = sp.edit().putBoolean(SecurityKeys.BACKUP_REMINDER, v).apply()

    var lastBackup: LocalDateTime?
        get() = time(SecurityKeys.LAST_BACKUP)
        set(v) = setTime(SecurityKeys.LAST_BACKUP, v)

    var lastNudge: LocalDateTime?
        get() = time(SecurityKeys.LAST_NUDGE)
        set(v) = setTime(SecurityKeys.LAST_NUDGE, v)

    /** First time this version of Tempo was opened: the backup reminder counts from here. */
    val firstUse: LocalDateTime
        get() = time(SecurityKeys.FIRST_USE) ?: LocalDateTime.now().also { setTime(SecurityKeys.FIRST_USE, it) }

    /** Every setting, for the backup file (device-only ones are filtered out there). */
    fun allSettings(): Map<String, Any> = sp.all.filterValues { it != null }.mapValues { it.value!! }

    /** Put restored settings back. Device-only settings are never touched. */
    fun restoreSettings(values: Map<String, Any>) {
        val e = sp.edit()
        values.forEach { (k, v) ->
            if (k in BackupFile.DEVICE_ONLY_SETTINGS) return@forEach
            @Suppress("UNCHECKED_CAST")
            when (v) {
                is Boolean -> e.putBoolean(k, v)
                is Int -> e.putInt(k, v)
                is Long -> e.putLong(k, v)
                is Float -> e.putFloat(k, v)
                is String -> e.putString(k, v)
                is Set<*> -> e.putStringSet(k, v as Set<String>)
            }
        }
        e.apply()
    }

    private fun time(k: String): LocalDateTime? {
        val ms = sp.getLong(k, 0L)
        return if (ms == 0L) null else LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), ZoneId.systemDefault())
    }

    private fun setTime(k: String, v: LocalDateTime?) {
        sp.edit().putLong(k, v?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli() ?: 0L).apply()
    }
}
