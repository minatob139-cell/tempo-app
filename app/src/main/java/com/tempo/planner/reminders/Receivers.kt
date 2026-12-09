package com.tempo.planner.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.tempo.planner.car.CarLink
import com.tempo.planner.core.WeatherSpeech
import com.tempo.planner.data.ExtrasPrefs
import com.tempo.planner.data.NewsStore
import com.tempo.planner.data.WeatherStore
import com.tempo.planner.location.Geofences
import com.tempo.planner.data.Extras
import com.tempo.planner.data.Prefs
import com.tempo.planner.data.Repo
import com.tempo.planner.core.ReminderCatchUp
import com.tempo.planner.core.Wrap
import com.tempo.planner.widget.TempoWidget
import java.time.LocalDate
import java.time.LocalDateTime

class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Repo.init(ctx)
        Notifications.ensureChannel(ctx)
        val id = intent.getStringExtra(Reminders.EXTRA_ID)
        val date = intent.getStringExtra(Reminders.EXTRA_DATE)?.let { LocalDate.parse(it) } ?: LocalDate.now()
        when (intent.action) {
            Reminders.ACTION_FIRE -> {
                if (intent.getBooleanExtra(Reminders.EXTRA_TEST, false)) {
                    Notifications.showTest(ctx); return
                }
                if (intent.getBooleanExtra(Reminders.EXTRA_CAR_TIMER, false)) {
                    val label = intent.getStringExtra(Reminders.EXTRA_LABEL)
                    Notifications.showCarTimer(ctx, label)
                    CarLink.sayTimerDone(ctx, label)
                    return
                }
                if (intent.getBooleanExtra(Reminders.EXTRA_WRAP, false)) {
                    Reminders.scheduleWrap(ctx)
                    val items = Wrap.openItems(Repo.entries.value, LocalDate.now())
                    if (items.isNotEmpty()) Notifications.showWrap(ctx, items)
                    return
                }
                if (intent.getBooleanExtra(Reminders.EXTRA_BRIEFING, false)) {
                    if (intent.getBooleanExtra(Reminders.EXTRA_SNOOZED, false)) {
                        // "Later": not needed if the brief was played in Vektor meanwhile.
                        if (Prefs(ctx).briefingHeardAt?.toLocalDate() == LocalDate.now()) return
                    } else Reminders.scheduleBriefing(ctx)
                    TempoWidget.refresh(ctx)
                    val newsOn = Prefs(ctx).newsEnabled
                    val weatherOn = ExtrasPrefs(ctx).weatherInBriefing && WeatherStore.spot(ctx) != null
                    if (!newsOn && !weatherOn) {
                        Notifications.showBriefing(ctx)
                        return
                    }
                    // The briefing goes up right away; headlines follow off the main thread (a few seconds at most).
                    // So a slow network, or Android stopping the work early, can never cost you the briefing.
                    runCatching { Notifications.showBriefing(ctx) }
                    val pending = goAsync()
                    Thread {
                        try {
                            if (weatherOn) {
                                // Same notification again, now with today's weather on top.
                                val today = runCatching { WeatherStore.forecast(ctx)?.on(LocalDate.now()) }.getOrNull()
                                if (today != null) runCatching { Notifications.showBriefing(ctx, WeatherSpeech.short(today, com.tempo.planner.data.AppLang.isGreek(ctx))) }
                            }
                            if (!newsOn) return@Thread
                            val news = runCatching { NewsStore.briefing(ctx) }.getOrDefault(emptyList())
                            runCatching { Notifications.showHeadlines(ctx, news) }
                        } finally {
                            pending.finish()
                        }
                    }.start()
                    return
                }
                val e = Repo.get(id ?: return) ?: return
                if (!e.isDoneOn(date)) {
                    Notifications.showReminder(ctx, e, date)
                    // Android Auto on: also said through the car speakers (Settings → Modes & places → Android Auto).
                    runCatching { CarLink.sayReminder(ctx, e, date) }
                }
                TempoWidget.refresh(ctx)
                if (!intent.getBooleanExtra(Reminders.EXTRA_SNOOZED, false)) {
                    // Chain the next occurrence (recurring entries). Never re-fire the same trigger.
                    val trig = intent.getLongExtra(Reminders.EXTRA_TRIGGER, System.currentTimeMillis())
                    Reminders.markAlive(ctx, trig)
                    val firedAt = java.time.Instant.ofEpochMilli(trig)
                    val now = java.time.Instant.now()
                    // Fired late (phone asleep)? Show what fell due in the meantime instead of skipping it.
                    val zone = java.time.ZoneId.systemDefault()
                    val withStart = Reminders.effective(ctx, e)
                    ReminderCatchUp.missedDates(withStart, firedAt, now, zone)
                        .filter { it != date && !e.isDoneOn(it) }
                        .forEach { Notifications.showReminder(ctx, e, it) }
                    Reminders.schedule(ctx, e, if (firedAt.isAfter(now)) firedAt else now)
                }
            }
            Reminders.ACTION_DONE -> {
                if (id != null) Repo.setDone(ctx, id, date, true)
                if (id != null) Notifications.cancel(ctx, id, date)
            }
            Reminders.ACTION_WRAP_MOVE -> {
                // Only the items the notification listed; an old notification can't move newer tasks.
                // An evening list tapped after midnight would move the wrong day: show the review instead.
                val postedOn = intent.getStringExtra(Reminders.EXTRA_DATE)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                if (Wrap.isMoveExpired(postedOn, LocalDate.now())) { Notifications.showWrapExpired(ctx); return }
                val ids = intent.getStringArrayExtra(Reminders.EXTRA_IDS)?.toList() ?: emptyList()
                val (change, undo) = Wrap.moveListed(Repo.entries.value, ids, LocalDate.now())
                if (change.upserts.isEmpty()) { androidx.core.app.NotificationManagerCompat.from(ctx).cancel(Notifications.WRAP_ID); return }
                change.upserts.forEach { Repo.upsert(ctx, it) }
                Notifications.showWrapDone(ctx, undo.upserts.associate { it.id to it.date }, LocalDate.now().plusDays(1))
            }
            Reminders.ACTION_WRAP_UNDO -> {
                val ids = intent.getStringArrayExtra(Reminders.EXTRA_IDS) ?: return
                val dates = intent.getStringArrayExtra(Reminders.EXTRA_DATES) ?: return
                val before = ids.zip(dates).mapNotNull { (i, d) -> runCatching { i to LocalDate.parse(d) }.getOrNull() }.toMap()
                val movedTo = date
                val change = Wrap.undoMove(Repo.entries.value, before, movedTo)
                change.upserts.forEach { Repo.upsert(ctx, it) }
                Notifications.showWrapUndone(ctx, change.upserts.size)
            }
            Reminders.ACTION_BRIEF_LATER -> {
                Reminders.briefLater(ctx)
                androidx.core.app.NotificationManagerCompat.from(ctx).cancel(Notifications.BRIEFING_ID)
            }
            Reminders.ACTION_SNOOZE -> {
                if (id != null) {
                    Reminders.snooze(ctx, id, date, 10)
                    Notifications.cancel(ctx, id, date)
                }
            }
        }
    }
}

/** Alarms are wiped on reboot, app update and clock/time-zone changes: restore all future reminders. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        Notifications.ensureChannel(ctx)
        // Switched off or restarted: show reminders that fell due meanwhile (not after a clock change).
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == "android.intent.action.QUICKBOOT_POWERON") {
            runCatching { Reminders.catchUpAfterRestart(ctx) }
        }
        Reminders.rescheduleAll(ctx)
        TempoWidget.refresh(ctx)
        // The phone forgets geofences on restart: set the place reminders up again.
        runCatching { Extras.reload(ctx); Geofences.sync(ctx) }
    }
}
