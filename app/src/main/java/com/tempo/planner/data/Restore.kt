package com.tempo.planner.data

import android.content.Context
import com.tempo.planner.location.Geofences
import com.tempo.planner.reminders.Reminders
import com.tempo.planner.widget.TempoWidget

/** Replaces this phone's schedule and settings with a backup; see [RestoreJournal] for the crash safety. */
object Restore {
    private fun journal(ctx: Context) = RestoreJournal(ctx.applicationContext.filesDir)

    /** Replace this phone's schedule and settings with [b]. */
    fun run(ctx: Context, b: BackupContents) {
        val j = journal(ctx)
        j.write(b)
        apply(ctx, b)
        j.clear()
    }

    /** Call at app start: finishes a restore that was interrupted. */
    fun resumeIfPending(ctx: Context) {
        val j = journal(ctx)
        if (!j.isPending) return
        val b = j.read()
        if (b != null) apply(ctx, b)
        j.clear()
    }

    private fun apply(ctx: Context, b: BackupContents) {
        Repo.replaceAll(ctx, b.entries)
        val sp = ctx.applicationContext.getSharedPreferences("tempo_settings", Context.MODE_PRIVATE)
        val current = sp.all.filterValues { it != null }.mapValues { it.value!! }
        val plan = BackupFile.restorePlan(current, b.settings)
        val e = sp.edit()
        plan.remove.forEach { e.remove(it) }
        plan.put.forEach { (k, v) ->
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
        // commit (not apply): the settings are on disk before the journal is removed.
        e.commit()
        Extras.reload(ctx)
        Geofences.sync(ctx)
        Reminders.rescheduleAll(ctx)
        TempoWidget.refresh(ctx)
    }
}
