package com.tempo.planner.data

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.ContentResolver
import android.content.Context
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.net.Uri
import android.provider.Settings
import com.tempo.planner.core.AlertChannels
import com.tempo.planner.core.AlertKind
import com.tempo.planner.core.AlertSounds
import com.tempo.planner.core.SoundChoice
import com.tempo.planner.core.VektorTone

/**
 * Saves the sound chosen for each alert kind and keeps one notification channel per kind with that sound.
 * Choices live in the main settings file (so backups include them); the channel ids are kept apart,
 * because they only mean something on this phone.
 */
object AlertSoundStore {
    private fun settings(ctx: Context) = ctx.applicationContext.getSharedPreferences("tempo_settings", Context.MODE_PRIVATE)
    private fun channels(ctx: Context) = ctx.applicationContext.getSharedPreferences("tempo_channels", Context.MODE_PRIVATE)

    fun choice(ctx: Context, kind: AlertKind): SoundChoice = AlertSounds.choice(kind, settings(ctx).getString("sound_" + kind.key, null))

    /** Saves [choice] for [kind] and moves the kind to a channel with that sound. */
    @Synchronized
    fun setChoice(ctx: Context, kind: AlertKind, choice: SoundChoice) {
        if (choice == choice(ctx, kind) && soundMatches(ctx, kind)) return
        settings(ctx).edit().apply {
            val v = AlertSounds.toSave(kind, choice)
            if (v == null) remove("sound_" + kind.key) else putString("sound_" + kind.key, v)
        }.apply()
        ensure(ctx, kind, soundChanged = true)
    }

    /** Puts every kind back to its default sound. */
    fun resetAll(ctx: Context) = AlertKind.entries.forEach { setChoice(ctx, it, AlertSounds.defaultFor(it)) }

    /** Creates the channels that are missing (and tidies up old ones). */
    fun ensureAll(ctx: Context) = AlertKind.entries.forEach { ensure(ctx, it) }

    /**
     * Renames the existing alert channels to the app language (Android's notification settings show these names).
     * Only the name and description change; sound, vibration and importance stay as the user set them.
     */
    fun relabelAll(ctx: Context) = runCatching {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val greek = AppLang.isGreek(ctx)
        AlertKind.entries.forEach { kind ->
            val ch = currentChannel(ctx, kind) ?: return@forEach
            val name = kind.label(greek)
            if (ch.name?.toString() == name) return@forEach
            ch.name = name
            ch.description = kind.hint(greek)
            nm.createNotificationChannel(ch)
        }
    }

    /** The channel id to post a [kind] alert to. Creates it if needed. */
    @Synchronized
    fun ensure(ctx: Context, kind: AlertKind, soundChanged: Boolean = false): String {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        val existing = nm.notificationChannels.associateBy { it.id }
        val stored = channels(ctx).getString(kind.key, null)
        // The choice the current channel was made with. A restored backup can bring a different choice:
        // then the channel follows the saved choice.
        val wanted = choice(ctx, kind).encode()
        val madeWith = channels(ctx).getString(kind.key + "_sound", null)
        val changed = soundChanged || (stored != null && madeWith != null && madeWith != wanted)
        val plan = AlertChannels.plan(kind, stored, existing.keys, System.currentTimeMillis(), changed)
        if (plan.create) {
            // Start from the user's settings on the old channel of this kind (or its parent kind).
            val template = plan.delete.firstNotNullOfOrNull { existing[it] }
                ?: kind.parent?.let { p -> channels(ctx).getString(p.key, null)?.let { existing[it] } ?: p.legacyChannel?.let { existing[it] } }
            try {
                nm.createNotificationChannel(build(ctx, kind, plan.id, template, choice(ctx, kind)))
            } catch (_: Exception) {
                // A phone sound Vektor may not read (e.g. one on the SD card): use the phone's default instead.
                nm.createNotificationChannel(build(ctx, kind, plan.id, template, SoundChoice.PhoneDefault))
            }
        }
        plan.delete.forEach { runCatching { nm.deleteNotificationChannel(it) } }
        if (stored != plan.id || plan.create || madeWith == null) {
            channels(ctx).edit().putString(kind.key, plan.id).putString(kind.key + "_sound", wanted).commit()
        }
        return plan.id
    }

    /** False when the channel's sound was changed in Android's own settings (or differs from the choice). */
    fun soundMatches(ctx: Context, kind: AlertKind, channel: NotificationChannel? = currentChannel(ctx, kind)): Boolean {
        if (channel == null) return false
        return channel.sound?.toString() == uriFor(ctx, choice(ctx, kind))?.toString()
    }

    private fun currentChannel(ctx: Context, kind: AlertKind): NotificationChannel? {
        val id = channels(ctx).getString(kind.key, null) ?: kind.legacyChannel ?: return null
        return ctx.getSystemService(NotificationManager::class.java).getNotificationChannel(id)
    }

    fun uriFor(ctx: Context, choice: SoundChoice): Uri? = when (choice) {
        SoundChoice.PhoneDefault -> Settings.System.DEFAULT_NOTIFICATION_URI
        SoundChoice.Silent -> null
        is SoundChoice.Vektor -> toneUri(ctx, choice.tone)
        is SoundChoice.Phone -> runCatching { Uri.parse(choice.uri) }.getOrNull()
    }

    /** By name, not by number: the number can change between versions, the name cannot. */
    private fun toneUri(ctx: Context, t: VektorTone): Uri =
        Uri.Builder().scheme(ContentResolver.SCHEME_ANDROID_RESOURCE).authority(ctx.packageName)
            .appendPath("raw").appendPath(t.res).build()

    private val attributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_NOTIFICATION_EVENT)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    private fun build(ctx: Context, kind: AlertKind, id: String, template: NotificationChannel?, sound: SoundChoice): NotificationChannel {
        val greek = AppLang.isGreek(ctx) // channel names follow the app language
        val importance = template?.importance?.takeIf { it != NotificationManager.IMPORTANCE_UNSPECIFIED } ?: when (kind) {
            AlertKind.BRIEFING, AlertKind.WRAP -> NotificationManager.IMPORTANCE_DEFAULT
            else -> NotificationManager.IMPORTANCE_HIGH
        }
        return NotificationChannel(id, kind.label(greek), importance).apply {
            description = kind.hint(greek)
            lockscreenVisibility = template?.lockscreenVisibility ?: android.app.Notification.VISIBILITY_PUBLIC
            if (template != null) {
                enableVibration(template.shouldVibrate())
                template.vibrationPattern?.let { vibrationPattern = it }
                enableLights(template.shouldShowLights())
                setShowBadge(template.canShowBadge())
            } else if (importance >= NotificationManager.IMPORTANCE_HIGH) {
                enableVibration(true)
                vibrationPattern = longArrayOf(0, 350, 180, 350)
                enableLights(true)
            }
            setSound(uriFor(ctx, sound), attributes)
        }
    }

    // -----------------------------------------------------------------
    // Preview in Settings
    // -----------------------------------------------------------------

    private var playing: Ringtone? = null

    fun preview(ctx: Context, choice: SoundChoice) {
        stopPreview()
        val uri = uriFor(ctx, choice) ?: return
        playing = runCatching {
            RingtoneManager.getRingtone(ctx, uri)?.apply { audioAttributes = attributes; play() }
        }.getOrNull()
    }

    fun stopPreview() {
        runCatching { playing?.stop() }
        playing = null
    }

    /** The name the phone gives a sound it picked, e.g. "Spacebar". */
    fun titleOf(ctx: Context, uri: Uri): String =
        runCatching { RingtoneManager.getRingtone(ctx, uri)?.getTitle(ctx) }.getOrNull().orEmpty()
}
