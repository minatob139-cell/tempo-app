package com.tempo.planner.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.tempo.planner.R
import com.tempo.planner.core.AppLanguage
import com.tempo.planner.core.Privacy
import com.tempo.planner.core.Schedule
import com.tempo.planner.data.AppLang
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
            val gr = AppLang.isGreek(ctx)
            v.setTextViewText(R.id.widget_label, if (gr) "ΕΠΟΜΕΝΟ" else "NEXT UP")
            // "Next move" countdown, ticking on the widget itself (cover screen too)
            val untilMs = next?.let { java.time.Duration.between(now, it.second).toMillis() } ?: -1L
            if (untilMs in 1 until 24 * 3600_000L) {
                v.setChronometer(R.id.widget_countdown, android.os.SystemClock.elapsedRealtime() + untilMs, if (gr) "σε %s" else "in %s", true)
                v.setChronometerCountDown(R.id.widget_countdown, true)
                v.setViewVisibility(R.id.widget_countdown, android.view.View.VISIBLE)
            } else {
                v.setChronometer(R.id.widget_countdown, android.os.SystemClock.elapsedRealtime(), null, false)
                v.setViewVisibility(R.id.widget_countdown, android.view.View.GONE)
            }
            if (next == null) {
                v.setTextViewText(R.id.widget_title, if (gr) "Τίποτα προγραμματισμένο" else "Nothing scheduled")
                v.setTextViewText(R.id.widget_when, if (gr) "Πατήστε το μικρόφωνο για προσθήκη" else "Tap the mic to add something")
            } else {
                val (e, at) = next
                val day = when (at.toLocalDate()) {
                    today -> if (gr) "Σήμερα" else "Today"
                    today.plusDays(1) -> if (gr) "Αύριο" else "Tomorrow"
                    else -> at.format(DateTimeFormatter.ofPattern("EEE d MMM", AppLanguage.locale(gr)))
                }
                // The cover screen shows widgets while the phone is locked, so "Hide details" applies here too.
                val hide = SecurityPrefs(ctx).hideOnLockScreen
                v.setTextViewText(R.id.widget_title, if (hide) Privacy.widgetTitle(gr) else e.title)
                v.setTextViewText(
                    R.id.widget_when,
                    "$day · ${at.format(DateTimeFormatter.ofPattern("HH:mm"))}" + (e.location?.takeIf { !hide }?.let { " · $it" } ?: ""),
                )
            }
            v.setTextViewText(R.id.widget_today, if (open == 0) (if (gr) "Όλα έτοιμα σήμερα" else "All clear today") else (if (gr) "Σήμερα · $open ανοιχτά" else "Today · $open open"))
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
