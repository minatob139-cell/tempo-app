package com.tempo.planner.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.tempo.planner.R
import com.tempo.planner.core.Privacy
import com.tempo.planner.core.Schedule
import com.tempo.planner.data.Repo
import com.tempo.planner.data.SecurityPrefs
import com.tempo.planner.ui.MainActivity
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Home/cover-screen widget: next appointment, today's count and a mic that opens Tempo listening. */
class TempoWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        Repo.init(ctx)
        val v = views(ctx)
        ids.forEach { mgr.updateAppWidget(it, v) }
    }

    companion object {
        fun refresh(ctx: Context) {
            runCatching {
                val mgr = AppWidgetManager.getInstance(ctx) ?: return
                val ids = mgr.getAppWidgetIds(ComponentName(ctx, TempoWidget::class.java))
                if (ids.isNotEmpty()) mgr.updateAppWidget(ids, views(ctx))
            }
        }

        private fun views(ctx: Context): RemoteViews {
            val now = LocalDateTime.now()
            val today = now.toLocalDate()
            val entries = Repo.entries.value
            val next = Schedule.nextAppointment(entries, now)
            val a = Schedule.agenda(entries, today, today)
            val open = a.timed.count { !it.isDoneOn(today) && LocalDateTime.of(today, it.time).isAfter(now) } +
                a.tasks.count { !it.isDoneOn(today) } + a.carriedOver.size
            val v = RemoteViews(ctx.packageName, R.layout.widget_next)
            if (next == null) {
                v.setTextViewText(R.id.widget_title, "Nothing scheduled")
                v.setTextViewText(R.id.widget_when, "Tap the mic to add something")
            } else {
                val (e, at) = next
                val day = when (at.toLocalDate()) {
                    today -> "Today"
                    today.plusDays(1) -> "Tomorrow"
                    else -> at.format(DateTimeFormatter.ofPattern("EEE d MMM", Locale.ENGLISH))
                }
                // The cover screen shows widgets while the phone is locked, so "Hide details" applies here too.
                val hide = SecurityPrefs(ctx).hideOnLockScreen
                v.setTextViewText(R.id.widget_title, if (hide) Privacy.WIDGET_TITLE else e.title)
                v.setTextViewText(
                    R.id.widget_when,
                    "$day · ${at.format(DateTimeFormatter.ofPattern("HH:mm"))}" + (e.location?.takeIf { !hide }?.let { " · $it" } ?: ""),
                )
            }
            v.setTextViewText(R.id.widget_today, if (open == 0) "All clear today" else "Today · $open open")
            val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            val open1 = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            v.setOnClickPendingIntent(R.id.widget_root, PendingIntent.getActivity(ctx, 10, open1, flags))
            val voice = Intent(ctx, MainActivity::class.java).setAction(MainActivity.ACTION_VOICE)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            v.setOnClickPendingIntent(R.id.widget_mic, PendingIntent.getActivity(ctx, 11, voice, flags))
            return v
        }
    }
}
