package com.tempo.planner.reminders

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import com.tempo.planner.core.Entry
import com.tempo.planner.data.Prefs
import com.tempo.planner.data.Repo
import com.tempo.planner.data.SmartPrefs
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Schedules exactly one pending Android alarm per entry: its next reminder.
 * When that alarm fires, the receiver shows the notification, catches up on anything that fell due while
 * the alarm was held back ([com.tempo.planner.core.ReminderCatchUp]), and schedules the following one.
 */
object Reminders {
    const val ACTION_FIRE = "com.tempo.planner.action.REMINDER"
    const val ACTION_DONE = "com.tempo.planner.action.DONE"
    const val ACTION_SNOOZE = "com.tempo.planner.action.SNOOZE"
    const val EXTRA_ID = "id"
    const val EXTRA_DATE = "date"
    const val EXTRA_TRIGGER = "trigger"
    const val EXTRA_TEST = "test"
    const val EXTRA_SNOOZED = "snoozed"
    const val EXTRA_BRIEFING = "briefing"
    const val EXTRA_WRAP = "wrap"
    const val ACTION_BRIEF_LATER = "com.tempo.planner.action.BRIEF_LATER"
    const val ACTION_WRAP_MOVE = "com.tempo.planner.action.WRAP_MOVE"
    const val ACTION_WRAP_UNDO = "com.tempo.planner.action.WRAP_UNDO"
    const val EXTRA_IDS = "ids"
    const val EXTRA_DATES = "dates"
    const val EXTRA_CAR_TIMER = "carTimer"
    const val EXTRA_LABEL = "label"

    private fun intent(ctx: Context, kind: String, id: String) =
        Intent(ctx, ReminderReceiver::class.java).setAction(ACTION_FIRE).setData(Uri.parse("tempo://$kind/$id"))

    private fun am(ctx: Context) = ctx.getSystemService(AlarmManager::class.java)

    fun canScheduleExact(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || am(ctx).canScheduleExactAlarms()

    fun toMillis(t: LocalDateTime): Long = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    fun fromMillis(m: Long): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(m), ZoneId.systemDefault())

    /** (Re)schedule the next reminder of [e] after [after]. Cancels any previous alarm for it. */
    fun schedule(ctx: Context, e: Entry, after: Instant = Instant.now()) {
        cancel(ctx, e.id, includeSnooze = false)
        val eff = effective(ctx, e)
        // Worked out on the real timeline (instants), so daylight-saving changes don't move alerts.
        val (date, at) = eff.nextReminderAt(after, ZoneId.systemDefault()) ?: return
        val millis = at.toEpochMilli()
        val i = intent(ctx, "entry", e.id)
            .putExtra(EXTRA_ID, e.id)
            .putExtra(EXTRA_DATE, date.toString())
            .putExtra(EXTRA_TRIGGER, millis)
        setAlarm(ctx, millis, i, alarmClock = true)
    }

    /** "Starting now" alert for every appointment (Settings → Reminders), without changing the stored entry. */
    fun effective(ctx: Context, e: Entry): Entry =
        if (e.time != null && 0 !in e.reminders && Prefs(ctx).notifyAtStart) e.copy(reminders = e.reminders + 0) else e

    /** Everything due up to [millis] has fired or is set: move the watermark forward (never back). */
    fun markAlive(ctx: Context, millis: Long) {
        val p = Prefs(ctx)
        if (millis > p.alarmWatermark) p.alarmWatermark = millis
    }

    /**
     * After the phone was switched off (or restarted), Android forgets every alarm. Reminders that fell
     * due while it was off are shown now (up to 12 hours old) instead of being lost.
     */
    fun catchUpAfterRestart(ctx: Context) {
        val since = Prefs(ctx).alarmWatermark
        if (since <= 0L) return
        Repo.init(ctx)
        val now = Instant.now()
        val zone = ZoneId.systemDefault()
        Repo.entries.value.forEach { e ->
            com.tempo.planner.core.ReminderCatchUp.missedDates(effective(ctx, e), Instant.ofEpochMilli(since), now, zone)
                .filter { !e.isDoneOn(it) }
                .forEach { runCatching { Notifications.showReminder(ctx, e, it) } }
        }
    }

    fun snooze(ctx: Context, id: String, date: LocalDate, minutes: Int) {
        val millis = System.currentTimeMillis() + minutes * 60_000L
        val i = intent(ctx, "snooze", id)
            .putExtra(EXTRA_ID, id)
            .putExtra(EXTRA_DATE, date.toString())
            .putExtra(EXTRA_SNOOZED, true)
        setAlarm(ctx, millis, i, alarmClock = true)
    }

    /**
     * "Set a timer for 10 minutes" in the car: Vektor's own timer (the Clock app can't be opened from the
     * car screen). One at a time; a new one replaces it. Rings as a reminder and is said in the car.
     */
    fun scheduleCarTimer(ctx: Context, seconds: Int, label: String?) {
        val millis = System.currentTimeMillis() + seconds * 1000L
        val i = intent(ctx, "cartimer", "car").putExtra(EXTRA_CAR_TIMER, true).putExtra(EXTRA_LABEL, label)
        setAlarm(ctx, millis, i, alarmClock = true)
    }

    fun cancelCarTimer(ctx: Context) {
        PendingIntent.getBroadcast(ctx, 0, intent(ctx, "cartimer", "car"), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
            ?.let { am(ctx).cancel(it); it.cancel() }
    }

    /** A real alarm through the same path as normal reminders, for testing on the phone. */
    fun scheduleTest(ctx: Context, seconds: Int) {
        val millis = System.currentTimeMillis() + seconds * 1000L
        val i = intent(ctx, "test", "test").putExtra(EXTRA_TEST, true)
        setAlarm(ctx, millis, i)
    }

    fun cancel(ctx: Context, id: String, includeSnooze: Boolean = true) {
        val kinds = if (includeSnooze) listOf("entry", "snooze") else listOf("entry")
        for (k in kinds) {
            PendingIntent.getBroadcast(ctx, 0, intent(ctx, k, id), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
                ?.let { am(ctx).cancel(it); it.cancel() }
        }
    }

    fun rescheduleAll(ctx: Context) {
        Repo.init(ctx)
        Repo.entries.value.forEach { schedule(ctx, it) }
        markAlive(ctx, System.currentTimeMillis())
        scheduleBriefing(ctx)
        scheduleWrap(ctx)
    }

    /** Evening "What's still open?" at the time set in Settings (or cancel it when turned off). */
    fun scheduleWrap(ctx: Context) {
        val i = intent(ctx, "wrap", "daily").putExtra(EXTRA_WRAP, true)
        val prefs = SmartPrefs(ctx)
        if (!prefs.wrapEnabled) {
            PendingIntent.getBroadcast(ctx, 0, i, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
                ?.let { am(ctx).cancel(it); it.cancel() }
            return
        }
        val now = LocalDateTime.now()
        var at = LocalDateTime.of(now.toLocalDate(), prefs.wrapTime)
        if (!at.isAfter(now)) at = at.plusDays(1)
        setAlarm(ctx, toMillis(at), i)
    }

    /** Daily morning summary at the time set in Settings (or cancel it when turned off). */
    fun scheduleBriefing(ctx: Context) {
        val i = intent(ctx, "briefing", "daily").putExtra(EXTRA_BRIEFING, true)
        val prefs = Prefs(ctx)
        if (!prefs.briefingEnabled) {
            PendingIntent.getBroadcast(ctx, 0, i, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)
                ?.let { am(ctx).cancel(it); it.cancel() }
            return
        }
        val now = LocalDateTime.now()
        var at = LocalDateTime.of(now.toLocalDate(), prefs.briefingTime)
        if (!at.isAfter(now)) at = at.plusDays(1)
        setAlarm(ctx, toMillis(at), i)
    }

    /** One extra brief, [com.tempo.planner.core.Briefing.LATER_MINUTES] from now ("Later" on the notification). */
    fun briefLater(ctx: Context) {
        val i = intent(ctx, "briefing", "later").putExtra(EXTRA_BRIEFING, true).putExtra(EXTRA_SNOOZED, true)
        setAlarm(ctx, toMillis(com.tempo.planner.core.Briefing.laterAt(LocalDateTime.now())), i)
    }

    private fun setAlarm(ctx: Context, millis: Long, i: Intent, alarmClock: Boolean = false) {
        val pi = PendingIntent.getBroadcast(ctx, 0, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val am = am(ctx)
        try {
            // "Never late" (Settings → Reminders): an alarm-clock alarm, which Android doesn't hold back
            // in deep sleep. Tapping the alarm icon's entry opens Vektor.
            if (alarmClock && Prefs(ctx).alarmClockTiming && canScheduleExact(ctx)) {
                val show = PendingIntent.getActivity(
                    ctx, 0, Intent(ctx, com.tempo.planner.ui.MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                am.setAlarmClock(AlarmManager.AlarmClockInfo(millis, show), pi)
            } else if (canScheduleExact(ctx)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)
        } catch (_: SecurityException) {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, pi)
        }
    }
}
