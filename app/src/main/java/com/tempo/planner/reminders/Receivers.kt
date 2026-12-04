package com.tempo.planner.reminders

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.tempo.planner.data.NewsStore
import com.tempo.planner.data.Prefs
import com.tempo.planner.data.Repo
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
                if (intent.getBooleanExtra(Reminders.EXTRA_WRAP, false)) {
                    Reminders.scheduleWrap(ctx)
                    val items = Wrap.openItems(Repo.entries.value, LocalDate.now())
                    if (items.isNotEmpty()) Notifications.showWrap(ctx, items)
                    return
                }
                if (intent.getBooleanExtra(Reminders.EXTRA_BRIEFING, false)) {
                    Reminders.scheduleBriefing(ctx)
                    TempoWidget.refresh(ctx)
                    if (!Prefs(ctx).newsEnabled) {
                        Notifications.showBriefing(ctx)
                        return
                    }
                    // Fetch headlines off the main thread (a few seconds at most). Whatever happens
                    // online, the briefing itself is always shown.
                    val pending = goAsync()
                    Thread {
                        try {
                            val news = runCatching { NewsStore.briefing(ctx) }.getOrDefault(emptyList())
                            Notifications.showBriefing(ctx)
                            runCatching { Notifications.showHeadlines(ctx, news) }
                        } catch (_: Throwable) {
                            runCatching { Notifications.showBriefing(ctx) }
                        } finally {
                            pending.finish()
                        }
                    }.start()
                    return
                }
                val e = Repo.get(id ?: return) ?: return
                if (!e.isDoneOn(date)) Notifications.showReminder(ctx, e, date)
                TempoWidget.refresh(ctx)
                if (!intent.getBooleanExtra(Reminders.EXTRA_SNOOZED, false)) {
                    // Chain the next occurrence (recurring entries). Never re-fire the same trigger.
                    val trig = intent.getLongExtra(Reminders.EXTRA_TRIGGER, System.currentTimeMillis())
                    val firedAt = Reminders.fromMillis(trig)
                    val now = LocalDateTime.now()
                    Reminders.schedule(ctx, e, if (firedAt.isAfter(now)) firedAt else now)
                }
            }
            Reminders.ACTION_DONE -> {
                if (id != null) Repo.setDone(ctx, id, date, true)
                if (id != null) Notifications.cancel(ctx, id, date)
            }
            Reminders.ACTION_WRAP_MOVE -> {
                val today = LocalDate.now()
                val items = Wrap.openItems(Repo.entries.value, today)
                val (change, _) = Wrap.moveAllToTomorrow(items, today)
                change.upserts.forEach { Repo.upsert(ctx, it) }
                Notifications.showWrapDone(ctx, items.size)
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
        Reminders.rescheduleAll(ctx)
        TempoWidget.refresh(ctx)
    }
}
