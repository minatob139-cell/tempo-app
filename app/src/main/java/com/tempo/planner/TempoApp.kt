package com.tempo.planner

import android.app.Application
import com.tempo.planner.data.Repo
import com.tempo.planner.reminders.Notifications

class TempoApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Repo.init(this)
        Notifications.ensureChannel(this)
    }
}
