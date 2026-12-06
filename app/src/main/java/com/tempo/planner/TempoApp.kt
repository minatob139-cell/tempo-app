package com.tempo.planner

import android.app.Application
import com.tempo.planner.data.Repo
import com.tempo.planner.reminders.Notifications

class TempoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Repo.init(this)
        // A restore cut off by a crash or a dead battery is finished before anything else runs.
        runCatching { com.tempo.planner.data.Restore.resumeIfPending(this) }
        Notifications.ensureChannel(this)
    }
}
