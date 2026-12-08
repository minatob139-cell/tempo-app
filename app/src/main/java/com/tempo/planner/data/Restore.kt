package com.tempo.planner.data

import android.content.Context
import com.tempo.planner.location.Geofences
import com.tempo.planner.reminders.Reminders
import com.tempo.planner.widget.TempoWidget

/** Replaces this phone's schedule and settings with a backup; see [RestoreJournal] for the crash safety. */
object Restore {
    private fun journal(ctx: Context) = RestoreJournal(ctx.applicationContext.filesDir)

    /**
     * Replace this phone's schedule and settings with [b]. Returns false if the settings could not be
     * saved: the journal is then kept and the restore is tried again at the next start.
     */
    fun run(ctx: Context, b: BackupContents): Boolean = journal(ctx).runWith(b) { apply(ctx, it) }

    /** Call at app start: finishes a restore that was interrupted. False = saving failed again. */
    fun resumeIfPending(ctx: Context): Boolean? = journal(ctx).resumeWith { apply(ctx, it) }

    /** True only when the settings were written to disk. */
    private fun apply(ctx: Context, b: BackupContents): Boolean {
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
        // commit (not apply): the settings are on disk before the journal is removed. commit() reports
        // whether the write worked; on failure the journal stays so the schedule and settings stay one set.
        val saved = e.commit()
        // The app language is part of the settings: apply the restored choice (Android 13+ keeps its own copy).
        val lang = Prefs(ctx).appLanguage
        if (lang != AppLang.choice(ctx)) AppLang.set(ctx, lang)
        Extras.reload(ctx)
        Geofences.sync(ctx)
        Reminders.rescheduleAll(ctx)
        TempoWidget.refresh(ctx)
        return saved
    }
}
