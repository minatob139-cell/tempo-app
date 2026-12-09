package com.tempo.planner.reminders

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.car.app.notification.CarAppExtender
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.tempo.planner.R
import com.tempo.planner.calls.PhoneCalls
import com.tempo.planner.core.AlertKind
import com.tempo.planner.core.Calling
import com.tempo.planner.core.ReminderCountdown
import com.tempo.planner.core.ContactMatch
import com.tempo.planner.core.Entry
import com.tempo.planner.core.PersonalDates
import com.tempo.planner.core.Privacy
import com.tempo.planner.core.Quiet
import com.tempo.planner.core.Wrap
import com.tempo.planner.data.AlertSoundStore
import com.tempo.planner.data.SmartPrefs
import com.tempo.planner.data.SecurityPrefs
import com.tempo.planner.ui.MainActivity
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

object Notifications {
    /** Same reminders without sound or vibration: used by quiet mode (meetings, night). */
    const val QUIET_CHANNEL = "reminders_quiet_v1"
    const val EXTRA_SPEAK_BRIEFING = "speak_briefing"

    /** Creates every channel: one per alert kind, each with the sound chosen in Settings, plus the quiet one. */
    fun ensureChannel(ctx: Context) {
        ensureQuiet(ctx)
        AlertSoundStore.ensureAll(ctx)
    }

    /** The channel for a [kind] alert, with its chosen sound. */
    private fun channel(ctx: Context, kind: AlertKind): String {
        ensureQuiet(ctx)
        return AlertSoundStore.ensure(ctx, kind)
    }

    private fun ensureQuiet(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (nm.getNotificationChannel(QUIET_CHANNEL) != null) return
        nm.createNotificationChannel(
            NotificationChannel(QUIET_CHANNEL, if (greek(ctx)) "Αθόρυβες υπενθυμίσεις" else "Quiet reminders", NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = if (greek(ctx)) "Υπενθυμίσεις κατά τη διάρκεια ραντεβού ή τη νύχτα (αθόρυβη λειτουργία): χωρίς ήχο ή δόνηση"
                else "Reminders during appointments or at night (quiet mode): no sound or vibration"
                setSound(null, null)
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
    }

    fun canPost(ctx: Context): Boolean {
        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return false
        return NotificationManagerCompat.from(ctx).areNotificationsEnabled()
    }

    private fun notifId(id: String, date: LocalDate) = (id + date).hashCode()

    private fun openApp(ctx: Context, speakBriefing: Boolean = false): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        if (speakBriefing) i.action = MainActivity.ACTION_BRIEFING
        return PendingIntent.getActivity(ctx, if (speakBriefing) 2 else 1, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Opens Tempo on the headlines list, where each title opens the article. */
    private fun openNews(ctx: Context): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .setAction(MainActivity.ACTION_NEWS)
        return PendingIntent.getActivity(ctx, 3, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Morning headlines, shown under the briefing. Tap = open Tempo with the tappable list. */
    fun showHeadlines(ctx: Context, headlines: List<com.tempo.planner.core.Headline>) {
        if (headlines.isEmpty()) return
        val ch = channel(ctx, AlertKind.BRIEFING)
        val style = NotificationCompat.InboxStyle()
        val gr = greek(ctx)
        headlines.take(8).forEach { h -> style.addLine("${if (gr) h.topic.labelEl else h.topic.label} · ${h.title}") }
        val text = headlines.first().title
        val n = NotificationCompat.Builder(ctx, ch)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (gr) "Κύριες ειδήσεις" else "Top headlines")
            .setContentText(text)
            .setStyle(style.setSummaryText(if (gr) "Πατήστε για τη λίστα" else "Tap to open the list"))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setColor(0xFFFF5A1F.toInt())
            .setAutoCancel(true)
            .setContentIntent(openNews(ctx))
            .build()
        post(ctx, 4344, n)
    }

    /** A place reminder ("When you get home: call mum"), with a Call button for calls. */
    fun showPlaceReminder(ctx: Context, r: com.tempo.planner.core.PlaceReminder) {
        val ch = channel(ctx, AlertKind.PLACE)
        val gr = greek(ctx)
        val title = com.tempo.planner.core.Places.whenText(r, gr)
        val asEntry = Entry(id = "place-" + r.id, title = r.text, date = LocalDate.now())
        val n = NotificationCompat.Builder(ctx, ch)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(r.text)
            .setContentText(title)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setColor(0xFFFF5A1F.toInt())
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .apply { callAction(ctx, asEntry, LocalDate.now())?.let { addAction(0, if (gr) "Κλήση" else "Call", it) } }
            .hideDetailsIfAsked(ctx, ch, title)
            .build()
        post(ctx, ("place" + r.id).hashCode(), n)
    }

    /** Morning summary: today's appointments and open tasks. Tap = open Tempo and hear it. [weather] is a short line like "Light rain · 9–15°". */
    fun showBriefing(ctx: Context, weather: String? = null) {
        val ch = channel(ctx, AlertKind.BRIEFING)
        val now = LocalDateTime.now()
        val reply = com.tempo.planner.core.Assistant.interpret("what do i have today", com.tempo.planner.data.Repo.entries.value, now.toLocalDate().atStartOfDay())
        val lines = (reply as? com.tempo.planner.core.Reply.Answer)?.lines ?: emptyList()
        val gr = greek(ctx)
        val title = if (gr) when {
            now.hour < 12 -> "Καλημέρα"
            now.hour < 18 -> "Καλό απόγευμα"
            else -> "Καλησπέρα"
        } + " — η μέρα σας" else when {
            now.hour < 12 -> "Good morning"
            now.hour < 18 -> "Good afternoon"
            else -> "Good evening"
        } + " — your day"
        val timed = lines.count { it.time != null }
        val tasks = lines.size - timed
        val text = if (lines.isEmpty()) (if (gr) "Τίποτα προγραμματισμένο σήμερα. Απολαύστε τη." else "Nothing scheduled today. Enjoy it.")
        else if (gr) listOfNotNull(
            if (timed > 0) "$timed ραντεβού" else null,
            if (tasks > 0) "$tasks " + (if (tasks > 1) "εργασίες" else "εργασία") else null,
        ).joinToString(" · ") + " · πατήστε Ανάγνωση για να το ακούσετε"
        else listOfNotNull(
            if (timed > 0) "$timed appointment" + (if (timed > 1) "s" else "") else null,
            if (tasks > 0) "$tasks task" + (if (tasks > 1) "s" else "") else null,
        ).joinToString(" · ") + " · tap Read aloud to hear it"
        val style = NotificationCompat.InboxStyle()
        weather?.let { style.addLine((if (gr) "Καιρός  " else "Weather  ") + it) }
        lines.take(7).forEach { l -> style.addLine((l.time?.format(DateTimeFormatter.ofPattern("HH:mm"))?.plus("  ") ?: "☐  ") + l.title) }
        val n = NotificationCompat.Builder(ctx, ch)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(weather?.let { "$it · $text" } ?: text)
            .setStyle(style.setSummaryText(text))
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setColor(0xFFFF5A1F.toInt())
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx, speakBriefing = true))
            .hideDetailsIfAsked(ctx, ch, Privacy.briefingText(timed, tasks, gr), title = if (gr) "Η μέρα σας" else "Your day")
            .addAction(0, if (gr) "Ανάγνωση" else "Read aloud", openApp(ctx, speakBriefing = true))
            .addAction(0, if (gr) "Αργότερα" else "Later", briefLater(ctx))
            .build()
        post(ctx, BRIEFING_ID, n)
    }

    const val BRIEFING_ID = 4343

    /** "Later": the brief comes back in [com.tempo.planner.core.Briefing.LATER_MINUTES] minutes. */
    private fun briefLater(ctx: Context): PendingIntent {
        val i = Intent(ctx, ReminderReceiver::class.java).setAction(Reminders.ACTION_BRIEF_LATER)
            .setData(Uri.parse("tempo://brief_later/today"))
        return PendingIntent.getBroadcast(ctx, 0, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun action(ctx: Context, action: String, id: String, date: LocalDate): PendingIntent {
        val i = Intent(ctx, ReminderReceiver::class.java).setAction(action)
            .setData(Uri.parse("tempo://${action.substringAfterLast('.')}/$id/$date"))
            .putExtra(Reminders.EXTRA_ID, id)
            .putExtra(Reminders.EXTRA_DATE, date.toString())
        return PendingIntent.getBroadcast(ctx, 0, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun showReminder(ctx: Context, e: Entry, date: LocalDate) {
        val hhmm = DateTimeFormatter.ofPattern("HH:mm")
        val gr = greek(ctx)
        var startingNow = false
        val where = e.location?.let { " · $it" } ?: ""
        val text = if (e.time != null) {
            // Real elapsed time (time-zone aware), so a clock change in between doesn't skew the countdown.
            val mins = ReminderCountdown.minutesUntil(date, e.time, java.time.Instant.now(), java.time.ZoneId.systemDefault())
            startingNow = mins <= 1
            val rel = ReminderCountdown.relative(mins, date, gr)
            if (startingNow) (if (gr) "Ξεκινά τώρα · " else "Starting now · ") + e.time.format(hhmm) + where
            else "${e.time.format(hhmm)} · " + (if (gr) "ξεκινά " else "starts ") + rel + where
        } else if (e.promise) {
            val tomorrow = date.isAfter(LocalDate.now())
            if (gr) "Υπόσχεση" + (e.promisedTo?.let { " · $it" } ?: "") + (if (tomorrow) " · λήγει αύριο" else " · λήγει σήμερα") + where
            else "Promise" + (e.promisedTo?.let { " to $it" } ?: "") + (if (tomorrow) " · due tomorrow" else " · due today") + where
        } else if (date.isAfter(LocalDate.now())) {
            // Early reminder, e.g. a birthday in 3 days
            PersonalDates.earlyText(date, LocalDate.now(), gr) + where
        } else {
            (if (PersonalDates.isPersonalDate(e)) (if (gr) "Σήμερα" else "Today") else (if (gr) "Εργασία για σήμερα" else "Task for today")) + where
        }
        val quiet = isQuietNow(ctx, e.id)
        val ch = channel(ctx, AlertKind.forReminder(startingNow, e.promise, PersonalDates.isPersonalDate(e)))
        val cake = if (PersonalDates.isPersonalDate(e)) "🎂 " else ""
        val n = NotificationCompat.Builder(ctx, if (quiet) QUIET_CHANNEL else ch)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (startingNow) "▶ ${e.title}" else cake + e.title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text + (e.notes?.let { "\n$it" } ?: "")))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(if (quiet) NotificationCompat.PRIORITY_DEFAULT else NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(if (quiet) 0 else NotificationCompat.DEFAULT_ALL)
            .setSilent(quiet)
            .setSubText(if (quiet) (if (gr) "Αθόρυβη λειτουργία" else "Quiet mode") else null)
            .setColor(0xFFFF5A1F.toInt())
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .addAction(0, if (gr) "Έγινε" else "Done", action(ctx, Reminders.ACTION_DONE, e.id, date))
            .addAction(0, if (gr) "Αναβολή 10 λεπτά" else "Snooze 10 min", action(ctx, Reminders.ACTION_SNOOZE, e.id, date))
            .apply { callAction(ctx, e, date)?.let { addAction(0, if (gr) "Κλήση" else "Call", it) } }
            .hideDetailsIfAsked(ctx, ch, Privacy.reminderText(e.time, date, LocalDate.now(), startingNow, gr))
            .forCar(ctx, (if (startingNow) "▶ " else cake) + e.title, text, Privacy.reminderText(e.time, date, LocalDate.now(), startingNow, gr))
            .build()
        post(ctx, notifId(e.id, date), n)
    }

    /**
     * "Call Nikos" reminders get a Call button. If Vektor can already tell who Nikos is, the button
     * dials him directly; otherwise it opens Vektor, which looks him up (and asks which one, if needed).
     * «Πάρε ψωμί» gets no button: a loose «πάρε …» needs a real contact.
     */
    private fun callAction(ctx: Context, e: Entry, date: LocalDate): PendingIntent? = runCatching {
        val req = Calling.targetOfTitle(e.title) ?: return null
        val name = req.name ?: return null
        val match = if (PhoneCalls.canReadContacts(ctx)) Calling.find(name, PhoneCalls.contacts(ctx)) else null
        val number = (match as? ContactMatch.One)?.takeIf { it.sure }?.contact?.bestNumber
        val reqCode = notifId(e.id, date) + 7
        when {
            number != null -> PendingIntent.getActivity(
                ctx, reqCode, PhoneCalls.callIntent(ctx, number),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            match == ContactMatch.None || (match == null && req.loose) -> null
            else -> {
                val i = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    .setAction(MainActivity.ACTION_CALL_CONTACT)
                    .setData(Uri.parse("tempo://call/${e.id}/$date"))
                    .putExtra(MainActivity.EXTRA_CALL_NAME, name)
                    .putExtra(MainActivity.EXTRA_CALL_TOKEN, com.tempo.planner.data.Prefs(ctx).callToken)
                PendingIntent.getActivity(ctx, reqCode, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
            }
        }
    }.getOrNull()

    /** Quiet mode (Settings): during another appointment or at night, notifications make no sound. */
    fun isQuietNow(ctx: Context, exceptId: String? = null): Boolean = runCatching {
        Quiet.reason(LocalDateTime.now(), com.tempo.planner.data.Repo.entries.value, SmartPrefs(ctx).quiet, exceptId) != null
    }.getOrDefault(false)

    /** Notifications follow the app language (Settings → App language), not the listening language. */
    private fun greek(ctx: Context) = com.tempo.planner.data.AppLang.isGreek(ctx)

    private fun openWrap(ctx: Context): PendingIntent {
        val i = Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .setAction(MainActivity.ACTION_WRAP)
        return PendingIntent.getActivity(ctx, 5, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Evening wrap: "What's still open?" with one-tap "Move all to tomorrow". Tap = Vektor asks by voice. */
    fun showWrap(ctx: Context, items: List<Wrap.Item>) {
        val ch = channel(ctx, AlertKind.WRAP)
        val gr = greek(ctx)
        val quiet = isQuietNow(ctx)
        val style = NotificationCompat.InboxStyle()
        items.take(6).forEach { style.addLine("☐  " + it.entry.title) }
        if (items.size > 6) style.addLine(if (gr) "και ${items.size - 6} ακόμα" else "and ${items.size - 6} more")
        // The button moves exactly the items listed here (never ones added later), and never promises.
        val movable = Wrap.movable(items)
        val move = PendingIntent.getBroadcast(
            ctx, 0, Intent(ctx, ReminderReceiver::class.java).setAction(Reminders.ACTION_WRAP_MOVE).setData(Uri.parse("tempo://wrap/move"))
                .putExtra(Reminders.EXTRA_IDS, movable.map { it.entry.id }.toTypedArray())
                .putExtra(Reminders.EXTRA_DATE, java.time.LocalDate.now().toString()),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        // The list is about today: the notification goes away at midnight (the receiver also rejects a late tap).
        val untilMidnight = Wrap.millisUntilMidnight(java.time.Instant.now(), java.time.ZoneId.systemDefault())
        val b = NotificationCompat.Builder(ctx, if (quiet) QUIET_CHANNEL else ch)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(Wrap.title(gr))
            .setContentText(Wrap.summary(items, gr))
            .setStyle(style)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setSilent(quiet)
            .setColor(0xFFFF5A1F.toInt())
            .setAutoCancel(true)
            .setContentIntent(openWrap(ctx))
            .setTimeoutAfter(untilMidnight)
        if (movable.isNotEmpty()) b.addAction(0, if (gr) "Όλα για αύριο" else "Move all to tomorrow", move)
        val n = b.addAction(0, if (gr) "Έλεγχος" else "Review", openWrap(ctx))
            .hideDetailsIfAsked(ctx, ch, if (gr) "${items.size} ανοιχτά" else "${items.size} open", title = Wrap.title(gr))
            .build()
        post(ctx, WRAP_ID, n)
    }

    /** "Move all to tomorrow" tapped after midnight: nothing is moved; tap opens the review. */
    fun showWrapExpired(ctx: Context) {
        ensureQuiet(ctx)
        val gr = greek(ctx)
        val n = NotificationCompat.Builder(ctx, QUIET_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (gr) "Αυτή η λίστα ήταν για χθες" else "That list was for yesterday")
            .setContentText(if (gr) "Δεν μετακινήθηκε τίποτα. Πάτα για έλεγχο." else "Nothing was moved. Tap to review what's open.")
            .setColor(0xFFFF5A1F.toInt())
            .setAutoCancel(true)
            .setTimeoutAfter(60_000)
            .setContentIntent(openWrap(ctx))
            .build()
        post(ctx, WRAP_ID, n)
    }

    fun showWrapUndone(ctx: Context, count: Int) {
        ensureQuiet(ctx)
        val gr = greek(ctx)
        val n = NotificationCompat.Builder(ctx, QUIET_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (gr) "Αναιρέθηκε · $count πίσω στη θέση τους" else "Undone · $count back where they were")
            .setColor(0xFFFF5A1F.toInt())
            .setAutoCancel(true)
            .setTimeoutAfter(8000)
            .setContentIntent(openApp(ctx))
            .build()
        post(ctx, WRAP_ID, n)
    }

    /** "Moved 3 items to tomorrow" with Undo (puts each back on its earlier date). */
    fun showWrapDone(ctx: Context, before: Map<String, java.time.LocalDate>, movedTo: java.time.LocalDate) {
        ensureQuiet(ctx)
        val gr = greek(ctx)
        val ids = before.keys.toTypedArray()
        val undo = PendingIntent.getBroadcast(
            ctx, 0, Intent(ctx, ReminderReceiver::class.java).setAction(Reminders.ACTION_WRAP_UNDO).setData(Uri.parse("tempo://wrap/undo"))
                .putExtra(Reminders.EXTRA_IDS, ids)
                .putExtra(Reminders.EXTRA_DATES, ids.map { before.getValue(it).toString() }.toTypedArray())
                .putExtra(Reminders.EXTRA_DATE, movedTo.toString()),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val n = NotificationCompat.Builder(ctx, QUIET_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(Wrap.movedSpeech(before.size, gr))
            .setColor(0xFFFF5A1F.toInt())
            .setAutoCancel(true)
            .setTimeoutAfter(60_000)
            .setContentIntent(openApp(ctx))
            .addAction(0, if (gr) "Αναίρεση" else "Undo", undo)
            .build()
        post(ctx, WRAP_ID, n)
    }

    /** Car mode: "Connected to <car>. Read today's plan?" The button reads it without unlocking the phone. */
    fun showCarOffer(ctx: Context, carName: String?) {
        val ch = channel(ctx, AlertKind.REMINDER)
        val gr = greek(ctx)
        val read = PendingIntent.getForegroundService(
            ctx, 6, Intent(ctx, CarReadService::class.java), PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val car = carName ?: if (gr) "το αυτοκίνητο" else "your car"
        val n = NotificationCompat.Builder(ctx, ch)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (gr) "Συνδέθηκε με $car" else "Connected to $car")
            .setContentText(if (gr) "Να σας διαβάσω το πρόγραμμα της ημέρας;" else "Shall I read you today's plan?")
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setColor(0xFFFF5A1F.toInt())
            .setAutoCancel(true)
            .setTimeoutAfter(10 * 60_000L)
            .setContentIntent(read)
            .addAction(0, if (gr) "Διάβασέ το" else "Read it", read)
            .build()
        post(ctx, CAR_ID, n)
    }

    fun cancelCarOffer(ctx: Context) = NotificationManagerCompat.from(ctx).cancel(CAR_ID)

    /** Shown while the plan is being read in the car (required for reading with the screen off). */
    fun readingNotification(ctx: Context, stop: PendingIntent, speaking: Boolean = false): Notification {
        ensureQuiet(ctx)
        val gr = greek(ctx)
        return NotificationCompat.Builder(ctx, QUIET_CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(
                if (speaking) (if (gr) "Το Vektor μιλά στο αυτοκίνητο" else "Vektor is speaking in the car")
                else if (gr) "Διαβάζω το πρόγραμμά σας" else "Reading your plan",
            )
            .setColor(0xFFFF5A1F.toInt())
            .setOngoing(true)
            .setSilent(true)
            .addAction(0, if (gr) "Σταμάτα" else "Stop", stop)
            .build()
    }

    const val WRAP_ID = 4345
    const val CAR_ID = 4346
    const val READING_ID = 4347
    const val CAR_TIMER_ID = 4348
    const val RESTORE_FAILED_ID = 4349

    /** A restore could not save the settings; it stays pending and is retried at the next start. */
    fun showRestoreFailed(ctx: Context) {
        val n = NotificationCompat.Builder(ctx, channel(ctx, AlertKind.REMINDER))
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (greek(ctx)) "Η επαναφορά δεν ολοκληρώθηκε" else "Restore not finished")
            .setContentText(if (greek(ctx)) "Το Vektor δεν μπόρεσε να αποθηκεύσει τις ρυθμίσεις σας. Θα ξαναδοκιμάσει την επόμενη φορά που θα ανοίξει."
            else "Vektor couldn't save your settings. It will try again next time it opens.")
            .setColor(0xFFFF5A1F.toInt())
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .build()
        post(ctx, RESTORE_FAILED_ID, n)
    }

    fun showTest(ctx: Context) {
        val n = NotificationCompat.Builder(ctx, channel(ctx, AlertKind.REMINDER))
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(if (greek(ctx)) "Δοκιμαστική υπενθύμιση Vektor" else "Vektor test reminder")
            .setContentText(if (greek(ctx)) "Αν το βλέπετε στην κλειδωμένη εξωτερική οθόνη, οι υπενθυμίσεις λειτουργούν."
            else "If you see this on the locked cover screen, reminders work.")
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setColor(0xFFFF5A1F.toInt())
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .build()
        post(ctx, 4242, n)
    }

    /**
     * "Hide details on lock screen": the notification shows only [publicText] (e.g. "Appointment at 15:00").
     *
     * Android shows a notification's "public version" on the lock screen only when the phone's own setting
     * hides sensitive content; with Samsung's default ("show content") the full text would still appear on
     * the locked phone and the cover screen. So the notification itself carries no title, place or notes
     * at all: nothing can leak whatever the phone's settings are. Tap it to see the details in Vektor.
     */
    private fun NotificationCompat.Builder.hideDetailsIfAsked(
        ctx: Context, channel: String, publicText: String, title: String = "Vektor",
    ): NotificationCompat.Builder {
        if (!SecurityPrefs(ctx).hideOnLockScreen) return this
        val public = NotificationCompat.Builder(ctx, channel)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(publicText)
            .setColor(0xFF4F46E5.toInt())
            .build()
        return setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setPublicVersion(public)
            .setContentTitle(title)
            .setContentText(publicText)
            .setStyle(null)
            .setSubText(null)
    }

    /**
     * Android Auto shows a car app's notification on the car screen only with a [CarAppExtender].
     * The car gets the same privacy as the lock screen: with "Hide details on lock screen" or App lock on,
     * only [hiddenText] ("Appointment at 15:00") is shown. Nothing is added when Vektor is off in Android Auto.
     */
    private fun NotificationCompat.Builder.forCar(ctx: Context, title: String, text: String, hiddenText: String): NotificationCompat.Builder {
        if (!SmartPrefs(ctx).autoEnabled) return this
        val sec = SecurityPrefs(ctx)
        val hide = sec.hideOnLockScreen || sec.appLock
        return runCatching {
            extend(
                CarAppExtender.Builder()
                    .setContentTitle(if (hide) "Vektor" else title)
                    .setContentText(if (hide) hiddenText else text)
                    .setSmallIcon(R.drawable.ic_notification)
                    .setImportance(NotificationManagerCompat.IMPORTANCE_HIGH)
                    .build(),
            )
        }.getOrDefault(this)
    }

    /** Vektor's own timer (set by voice in the car) is done. */
    fun showCarTimer(ctx: Context, label: String?) {
        val gr = greek(ctx)
        val title = if (gr) "Το χρονόμετρο τελείωσε" else "Timer done"
        val ch = channel(ctx, AlertKind.REMINDER)
        // The label is what the timer was for: kept off the lock screen and the car screen when details are hidden.
        val sec = SecurityPrefs(ctx)
        val shownLabel = label?.takeUnless { sec.hideOnLockScreen || sec.appLock }
        val n = NotificationCompat.Builder(ctx, ch)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .apply { shownLabel?.let { setContentText(it) } }
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_ALL)
            .setColor(0xFFFF5A1F.toInt())
            .setAutoCancel(true)
            .setContentIntent(openApp(ctx))
            .forCar(ctx, title, shownLabel.orEmpty(), "")
            .build()
        post(ctx, CAR_TIMER_ID, n)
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
