package com.tempo.planner.location

import android.Manifest
import android.annotation.SuppressLint
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.location.Geofence
import com.google.android.gms.location.GeofencingEvent
import com.google.android.gms.location.GeofencingRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.tempo.planner.core.FenceProblem
import com.tempo.planner.core.FenceState
import com.tempo.planner.core.FenceStatus
import com.tempo.planner.core.Place
import com.tempo.planner.core.PlacePoint
import com.tempo.planner.core.PlaceTrigger
import com.tempo.planner.core.Places
import com.tempo.planner.data.Extras
import com.tempo.planner.data.ExtrasPrefs
import com.tempo.planner.reminders.Notifications
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Place reminders: the phone watches for arriving at / leaving home or work (Android geofences, run by
 * the phone itself). Vektor only asks to be told when it happens; your position never leaves the phone.
 * Fences exist only while a place reminder is waiting, so with none there's no location use at all.
 */
object Geofences {
    fun hasFine(ctx: Context) = granted(ctx, Manifest.permission.ACCESS_FINE_LOCATION)

    /** "Allow all the time" is needed so the phone can tell Vektor while it's closed. */
    fun hasBackground(ctx: Context) = Build.VERSION.SDK_INT < 29 || granted(ctx, Manifest.permission.ACCESS_BACKGROUND_LOCATION)

    fun canWatch(ctx: Context) = hasFine(ctx) && hasBackground(ctx)

    private fun granted(ctx: Context, p: String) = runCatching { ContextCompat.checkSelfPermission(ctx, p) == PackageManager.PERMISSION_GRANTED }.getOrDefault(false)

    private fun pendingIntent(ctx: Context): PendingIntent {
        val i = Intent(ctx, GeofenceReceiver::class.java).setAction(ACTION)
        // Must be mutable: the phone adds which fence was crossed.
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
        return PendingIntent.getBroadcast(ctx, 77, i, flags)
    }

    private val _state = MutableStateFlow<FenceState>(FenceState.Idle)
    /** Whether the phone really accepted the fences (saved is not the same as armed). */
    val state: StateFlow<FenceState> = _state

    /** Register exactly the fences that waiting reminders need (and remove the rest). */
    @SuppressLint("MissingPermission")
    fun sync(ctx: Context) {
        runCatching {
            val client = LocationServices.getGeofencingClient(ctx)
            val pi = pendingIntent(ctx)
            client.removeGeofences(pi)
            if (Extras.placeReminders.value.isEmpty()) { _state.value = FenceState.Idle; return }
            if (!canWatch(ctx)) { _state.value = FenceState.NotArmed(FenceProblem.NO_PERMISSION); return }
            val prefs = ExtrasPrefs(ctx)
            val fences = Places.needed(Extras.placeReminders.value).mapNotNull { (place, trigger) ->
                val pt = prefs.point(place) ?: return@mapNotNull null
                Geofence.Builder()
                    .setRequestId(Places.fenceId(place, trigger))
                    .setCircularRegion(pt.lat, pt.lon, pt.radiusM)
                    .setExpirationDuration(Geofence.NEVER_EXPIRE)
                    .setTransitionTypes(if (trigger == PlaceTrigger.ARRIVE) Geofence.GEOFENCE_TRANSITION_ENTER else Geofence.GEOFENCE_TRANSITION_EXIT)
                    .setNotificationResponsiveness(60_000)
                    .build()
            }
            if (fences.isEmpty()) { _state.value = FenceState.NotArmed(FenceProblem.NO_PLACE_SET); return }
            // No initial trigger: "when I get home" said at home means the next time you arrive.
            val req = GeofencingRequest.Builder().setInitialTrigger(0).addGeofences(fences).build()
            _state.value = FenceState.Arming
            // The phone answers later: only then is the reminder really armed.
            client.addGeofences(req, pi)
                .addOnSuccessListener { _state.value = FenceState.Armed }
                .addOnFailureListener { e ->
                    _state.value = FenceState.NotArmed(FenceStatus.problemFor((e as? ApiException)?.statusCode ?: -1))
                }
        }.onFailure { _state.value = FenceState.NotArmed(FenceProblem.OTHER) }
    }

    /** Where the phone is now (for "Set home here"). [done] gets null if it can't tell. */
    @SuppressLint("MissingPermission")
    fun here(ctx: Context, done: (PlacePoint?) -> Unit) {
        if (!hasFine(ctx)) { done(null); return }
        runCatching {
            LocationServices.getFusedLocationProviderClient(ctx)
                .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, CancellationTokenSource().token)
                .addOnSuccessListener { l -> done(l?.let { PlacePoint(it.latitude, it.longitude) }) }
                .addOnFailureListener { done(null) }
        }.onFailure { done(null) }
    }

    /** A fence was crossed: show its reminders once, then forget them. */
    fun onCrossed(ctx: Context, fenceIds: List<String>) {
        Extras.reload(ctx)
        var waiting = Extras.placeReminders.value
        for (id in fenceIds) {
            val (place, trigger) = Places.fromFenceId(id) ?: continue
            val (fire, keep) = Places.fire(waiting, place, trigger)
            fire.forEach { Notifications.showPlaceReminder(ctx, it) }
            waiting = keep
        }
        Extras.setPlaceReminders(ctx, waiting)
    }

    const val ACTION = "com.tempo.planner.GEOFENCE"
}

class GeofenceReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val ev = GeofencingEvent.fromIntent(intent) ?: return
        if (ev.hasError()) return
        val t = ev.geofenceTransition
        if (t != Geofence.GEOFENCE_TRANSITION_ENTER && t != Geofence.GEOFENCE_TRANSITION_EXIT) return
        val ids = ev.triggeringGeofences?.map { it.requestId }.orEmpty()
        Geofences.onCrossed(ctx, ids)
    }
}

/** Display text for a place spot in Settings. */
fun Place.label(greek: Boolean = false) = Places.placeName(this, greek)
