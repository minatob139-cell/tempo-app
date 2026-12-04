package com.tempo.planner.reminders

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.tempo.planner.R
import com.tempo.planner.core.Entry
import com.tempo.planner.ui.MainActivity
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

object Notifications {
    const val CHANNEL = "reminders_v1"

    fun ensureChannel(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(CHANNEL) != null) return
        val ch = NotificationChannel(CHANNEL, "Reminders", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Appointment and task reminders"
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 350, 180, 350)
            enableLights(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            )
        }
        nm.createNotificationChannel(ch)
    }

    fun canPost(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    }

    private fun notifId(id: String, date: LocalDate) = (id + date).hashCode()

    private fun openApp(ctx: Context): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        return PendingIntent.getActivity(ctx, 1, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun action(ctx: Context, action: String, id: String, date: LocalDate): PendingIntent {
        val i = Intent(ctx, ReminderReceiver::class.java).setAction(action)
            .setData(Uri.parse("tempo://${action.substringAfterLast('.')}/$id/$date"))
            .putExtra(Reminders.EXTRA_ID, id)
            .putExtra(Reminders.EXTRA_DATE, date.toString())
        return PendingIntent.getBroadcast(ctx, 0, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun showReminder(ctx: Context, e: Entry, date: LocalDate) {
        ensureChannel(ctx)
        val hhmm = DateTimeFormatter.ofPattern("HH:mm")
        val text = if (e.time != null) {
            val start = LocalDateTime.of(date, e.time)
            val mins = Duration.between(LocalDateTime.now(), start).toMinutes()
            val rel = when {
                mins <= 0 -> "now"
                mins < 60 -> "in $mins min"
                mins < 24 * 60 -> "in ${mins / 60} h ${mins % 60} min"
                else -> "on ${date.format(DateTimeFormatter.ofPattern("EEE d MMM"))}"
            }
            "${e.time.format(hhmm)} · starts $rel" + (e.location?.let { " · $it" } ?: "")
        } else {
            "Task for today" + (e.location?.let { " · $it" } ?: "")
        }
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(e.title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text + (e.notes?.let { "\n$it" } ?: "")))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setColor(0xFF4F46E5.toInt())
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .addAction(0, "Done", action(ctx, Reminders.ACTION_DONE, e.id, date))
            .addAction(0, "Snooze 10 min", action(ctx, Reminders.ACTION_SNOOZE, e.id, date))
            .build()
        post(ctx, notifId(e.id, date), n)
    }

    fun showTest(ctx: Context) {
        ensureChannel(ctx)
        val n = NotificationCompat.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle("Tempo test reminder")
            .setContentText("If you see this on the locked cover screen, reminders work.")
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setColor(0xFF4F46E5.toInt())
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .build()
        post(ctx, 4242, n)
    }

    private fun post(ctx: Context, id: Int, n: Notification) {
        if (!canPost(ctx)) return
        try {
            NotificationManagerCompat.from(ctx).notify(id, n)
        } catch (_: SecurityException) {
        }
    }

    fun cancel(ctx: Context, id: String, date: LocalDate) =
        NotificationManagerCompat.from(ctx).cancel(notifId(id, date))

    fun cancelAllFor(ctx: Context, id: String) {
        // Cancel notifications for the nearby occurrences (the only ones that can be showing).
        val today = LocalDate.now()
        for (d in -7L..7L) cancel(ctx, id, today.plusDays(d))
    }
}
