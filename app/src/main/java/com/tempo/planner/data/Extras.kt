package com.tempo.planner.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import android.provider.ContactsContract
import androidx.core.content.ContextCompat
import com.tempo.planner.core.ContactBirthday
import com.tempo.planner.core.ContactBirthdays
import com.tempo.planner.core.Forecast
import com.tempo.planner.core.ListItem
import com.tempo.planner.core.Lists
import com.tempo.planner.core.Place
import com.tempo.planner.core.PlacePoint
import com.tempo.planner.core.PlaceReminder
import com.tempo.planner.core.Places
import com.tempo.planner.core.WeatherFetcher
import com.tempo.planner.core.WeatherFreshness
import com.tempo.planner.core.WeatherParser
import com.tempo.planner.core.WeatherSource
import com.tempo.planner.location.Geofences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Settings and data for weather, lists and notes, place reminders and contact birthdays.
 * Stored in the same settings file as everything else, so encrypted backups include lists, notes,
 * place reminders and your home/work spots. The weather cache stays on this phone only.
 */
class ExtrasPrefs(ctx: Context) {
    private val sp = ctx.applicationContext.getSharedPreferences("tempo_settings", Context.MODE_PRIVATE)

    /** Today's weather in the morning briefing. On by default; needs the rough location once. */
    var weatherInBriefing: Boolean
        get() = sp.getBoolean("weatherBrief", true)
        set(v) = sp.edit().putBoolean("weatherBrief", v).apply()

    /** Last rough position for the forecast ("lat,lon", about 10 km). */
    var weatherSpot: PlacePoint?
        get() = PlacePoint.decode(sp.getString(KEY_WEATHER_SPOT, null))
        set(v) = sp.edit().putString(KEY_WEATHER_SPOT, v?.encode()).apply()

    var weatherCache: String?
        get() = sp.getString(KEY_WEATHER_CACHE, null)
        set(v) = sp.edit().putString(KEY_WEATHER_CACHE, v).apply()

    var weatherCacheAt: Long
        get() = sp.getLong(KEY_WEATHER_CACHE_AT, 0L)
        set(v) = sp.edit().putLong(KEY_WEATHER_CACHE_AT, v).apply()

    var home: PlacePoint?
        get() = PlacePoint.decode(sp.getString("placeHome", null))
        set(v) = sp.edit().putString("placeHome", v?.encode()).apply()

    var work: PlacePoint?
        get() = PlacePoint.decode(sp.getString("placeWork", null))
        set(v) = sp.edit().putString("placeWork", v?.encode()).apply()

    fun point(p: Place) = if (p == Place.HOME) home else work
    fun setPoint(p: Place, v: PlacePoint?) { if (p == Place.HOME) home = v else work = v }

    var listsJson: String?
        get() = sp.getString("lists", null)
        set(v) = sp.edit().putString("lists", v).apply()

    var placeRemindersJson: String?
        get() = sp.getString("placeReminders", null)
        set(v) = sp.edit().putString("placeReminders", v).apply()

    /** Birthdays from the phone's contacts as yearly entries. On by default; works once contacts are allowed. */
    var contactBirthdays: Boolean
        get() = sp.getBoolean("contactBirthdays", true)
        set(v) = sp.edit().putBoolean("contactBirthdays", v).apply()

    var contactBirthdaysSyncedAt: Long
        get() = sp.getLong(KEY_BDAY_SYNC, 0L)
        set(v) = sp.edit().putLong(KEY_BDAY_SYNC, v).apply()

    /** Home screen as live tiles (the Deck). On by default; off = the Day / Week / Month screen as before. */
    var deckHome: Boolean
        get() = sp.getBoolean("deckHome", true)
        set(v) = sp.edit().putBoolean("deckHome", v).apply()

    /** A quiet animation on each Deck tile (see core/TileMotion). On by default. */
    var animatedTiles: Boolean
        get() = sp.getBoolean("animatedTiles", true)
        set(v) = sp.edit().putBoolean("animatedTiles", v).apply()

    /** Leave out Deck tiles with nothing to show (idle timer, empty lists, no promises). On by default. */
    var hideEmptyTiles: Boolean
        get() = sp.getBoolean("hideEmptyTiles", true)
        set(v) = sp.edit().putBoolean("hideEmptyTiles", v).apply()

    /** Which Deck tiles show and in which order (see core/DeckLayout). */
    var deckLayout: String?
        get() = sp.getString("deckLayout", null)
        set(v) = sp.edit().putString("deckLayout", v).apply()

    /** Timers handed to the Clock app, so the Deck can count them down. */
    var timersJson: String?
        get() = sp.getString(KEY_TIMERS, null)
        set(v) = sp.edit().putString(KEY_TIMERS, v).apply()

    companion object {
        const val KEY_WEATHER_SPOT = "weatherSpot"
        const val KEY_WEATHER_CACHE = "weatherCache"
        const val KEY_WEATHER_CACHE_AT = "weatherCacheAt"
        const val KEY_BDAY_SYNC = "contactBdaySyncAt"
        const val KEY_TIMERS = "deckTimers"
    }
}

/** Lists, notes and waiting place reminders, as live state for the screens. */
object Extras {
    private val _lists = MutableStateFlow<List<ListItem>>(emptyList())
    val lists: StateFlow<List<ListItem>> = _lists
    private val _places = MutableStateFlow<List<PlaceReminder>>(emptyList())
    val placeReminders: StateFlow<List<PlaceReminder>> = _places

    /** Read again from the settings file (on start, and after a backup is restored). */
    fun reload(ctx: Context) {
        val p = ExtrasPrefs(ctx)
        _lists.value = Lists.fromJson(p.listsJson)
        _places.value = Places.fromJson(p.placeRemindersJson)
    }

    @Synchronized
    fun setLists(ctx: Context, items: List<ListItem>) {
        ExtrasPrefs(ctx).listsJson = Lists.toJson(items)
        _lists.value = items
    }

    @Synchronized
    fun setPlaceReminders(ctx: Context, list: List<PlaceReminder>) {
        ExtrasPrefs(ctx).placeRemindersJson = Places.toJson(list)
        _places.value = list
        Geofences.sync(ctx)
    }
}

/**
 * The forecast: downloaded at most every 2 hours (see core/WeatherFreshness), only when something
 * asks for it, for the rough position saved on this phone.
 */
object WeatherStore {
    private const val MAX_AGE_MS = WeatherFreshness.REFRESH_AFTER_MIN * 60 * 1000L

    fun hasLocationPermission(ctx: Context) =
        granted(ctx, Manifest.permission.ACCESS_COARSE_LOCATION) || granted(ctx, Manifest.permission.ACCESS_FINE_LOCATION)

    private fun granted(ctx: Context, p: String) = runCatching { ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)

    /** Where to get the weather for: the phone's last rough position, else home. */
    fun spot(ctx: Context): PlacePoint? = ExtrasPrefs(ctx).let { it.weatherSpot ?: it.home }

    /**
     * Save the phone's last known rough position (no new location request, so no battery cost).
     * Called when the app opens; the morning briefing then uses it even with the app closed.
     */
    @SuppressLint("MissingPermission")
    fun refreshSpot(ctx: Context) {
        if (!hasLocationPermission(ctx)) return
        runCatching {
            val lm = ctx.getSystemService(LocationManager::class.java) ?: return
            val providers = buildList {
                if (Build.VERSION.SDK_INT >= 31) add(LocationManager.FUSED_PROVIDER)
                add(LocationManager.NETWORK_PROVIDER)
                add(LocationManager.PASSIVE_PROVIDER)
                add(LocationManager.GPS_PROVIDER)
            }
            val best = providers.mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }.maxByOrNull { it.time }
            if (best != null) {
                save(ctx, best.latitude, best.longitude)
            } else if (Build.VERSION.SDK_INT >= 30) {
                lm.getCurrentLocation(LocationManager.NETWORK_PROVIDER, null, ContextCompat.getMainExecutor(ctx)) { l ->
                    if (l != null) save(ctx, l.latitude, l.longitude)
                }
            }
        }
    }

    private fun save(ctx: Context, lat: Double, lon: Double) {
        val p = ExtrasPrefs(ctx)
        val rough = PlacePoint(WeatherSource.rough(lat), WeatherSource.rough(lon))
        val old = p.weatherSpot
        p.weatherSpot = rough
        if (old != null && (old.lat != rough.lat || old.lon != rough.lon)) p.weatherCacheAt = 0L // moved: fetch again
    }

    /**
     * Today's and the next days' forecast, or null without a position or internet. Call off the main thread.
     * [force] (the tile's refresh button) downloads again even when the saved one is still fresh.
     */
    fun forecast(ctx: Context, now: LocalDateTime = LocalDateTime.now(), force: Boolean = false): Forecast? {
        val p = ExtrasPrefs(ctx)
        val at = spot(ctx) ?: return null
        val cached = p.weatherCache
        val cachedAt = LocalDateTime.ofInstant(Instant.ofEpochMilli(p.weatherCacheAt), ZoneId.systemDefault())
        val age = System.currentTimeMillis() - p.weatherCacheAt
        val fresh = age in 0 until MAX_AGE_MS
        val old = cached?.let { c -> runCatching { WeatherParser.parse(c, cachedAt) }.getOrNull() }
        // An older download without the hourly temperatures is fetched again once.
        if (!force && old != null && fresh && old.hasHours) return old
        val json = WeatherFetcher.download(WeatherSource.url(at.lat, at.lon))
        if (json != null) {
            val f = runCatching { WeatherParser.parse(json, now) }.getOrNull()
            if (f != null) {
                p.weatherCache = json
                p.weatherCacheAt = System.currentTimeMillis()
                return f
            }
        }
        // Offline: an older forecast still knows today's weather.
        return old?.takeIf { it.on(now.toLocalDate()) != null }
    }
}

/** Birthdays saved in the phone's contacts → yearly entries (see core/ContactBirthdays). */
object ContactBirthdaySync {
    private const val EVERY_MS = 6 * 60 * 60 * 1000L

    fun canRead(ctx: Context) =
        runCatching { ContextCompat.checkSelfPermission(ctx, Manifest.permission.READ_CONTACTS) == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)

    fun read(ctx: Context): List<ContactBirthday> {
        if (!canRead(ctx)) return emptyList()
        val out = mutableListOf<ContactBirthday>()
        runCatching {
            ctx.contentResolver.query(
                ContactsContract.Data.CONTENT_URI,
                arrayOf(
                    ContactsContract.Data.CONTACT_ID,
                    ContactsContract.Data.DISPLAY_NAME_PRIMARY,
                    ContactsContract.CommonDataKinds.Event.START_DATE,
                ),
                "${ContactsContract.Data.MIMETYPE} = ? AND ${ContactsContract.CommonDataKinds.Event.TYPE} = ?",
                arrayOf(ContactsContract.CommonDataKinds.Event.CONTENT_ITEM_TYPE, ContactsContract.CommonDataKinds.Event.TYPE_BIRTHDAY.toString()),
                null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val id = c.getString(0) ?: continue
                    val name = c.getString(1)?.takeIf { it.isNotBlank() } ?: continue
                    val raw = c.getString(2)?.takeIf { it.isNotBlank() } ?: continue
                    out += ContactBirthday(id, name, raw)
                }
            }
        }
        return out
    }

    /**
     * Bring the entries in step with the contacts. Runs when the app opens (at most every 6 hours) and
     * when the setting changes. Returns how many birthdays come from contacts now.
     */
    fun run(ctx: Context, greek: Boolean, force: Boolean = false): Int {
        val p = ExtrasPrefs(ctx)
        Repo.init(ctx)
        val entries = Repo.entries.value
        if (!p.contactBirthdays || !canRead(ctx)) {
            // Turned off: take them away again. (No permission: leave them as they are.)
            if (!p.contactBirthdays) ContactBirthdays.sync(emptyList(), entries, LocalDate.now(), greek, enabled = false).deletes.forEach { Repo.delete(ctx, it) }
            return entries.count(ContactBirthdays::isFromContacts).takeIf { p.contactBirthdays } ?: 0
        }
        if (!force && System.currentTimeMillis() - p.contactBirthdaysSyncedAt < EVERY_MS) return entries.count(ContactBirthdays::isFromContacts)
        val found = read(ctx)
        val sp = SmartPrefs(ctx)
        val change = ContactBirthdays.sync(found, entries, LocalDate.now(), greek, sp.personalLeadDays, Prefs(ctx).taskReminderTime)
        change.deletes.forEach { Repo.delete(ctx, it) }
        change.upserts.forEach { Repo.upsert(ctx, it) }
        p.contactBirthdaysSyncedAt = System.currentTimeMillis()
        return Repo.entries.value.count(ContactBirthdays::isFromContacts)
    }
}
