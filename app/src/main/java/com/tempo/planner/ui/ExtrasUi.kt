@file:OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)

package com.tempo.planner.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.AlarmClock
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.tempo.planner.core.ClockRequest
import com.tempo.planner.core.FenceState
import com.tempo.planner.core.FenceStatus
import com.tempo.planner.core.Lists
import com.tempo.planner.core.Place
import com.tempo.planner.core.Places
import com.tempo.planner.data.ContactBirthdaySync
import com.tempo.planner.location.Geofences
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

// =====================================================================
// Permissions and the Clock app
// =====================================================================

/** Carries out [MainViewModel.extraEffect]: location and contacts permissions, timers and alarms. */
@Composable
fun ExtrasEffects(vm: MainViewModel) {
    val ctx = LocalContext.current
    var pendingLocation by remember { mutableStateOf<ExtraEffect.NeedLocation?>(null) }
    var explainBackground by remember { mutableStateOf<ExtraEffect.NeedLocation?>(null) }

    val roughLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        pendingLocation?.let { vm.onLocationResult(it, ok) }
        pendingLocation = null
    }
    val backgroundLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
        pendingLocation?.let { vm.onLocationResult(it, Geofences.canWatch(ctx)) }
        pendingLocation = null
    }
    val preciseLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { res ->
        val e = pendingLocation ?: return@rememberLauncherForActivityResult
        val fine = res[Manifest.permission.ACCESS_FINE_LOCATION] == true || Geofences.hasFine(ctx)
        when {
            !fine -> { vm.onLocationResult(e, false); pendingLocation = null }
            Geofences.hasBackground(ctx) -> { vm.onLocationResult(e, true); pendingLocation = null }
            else -> explainBackground = e // then ask for "all the time"
        }
    }
    val contactsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) vm.syncBirthdays(force = true)
        else vm.message = UiMessage(tr("Without contacts, Vektor can't see their birthdays. You can allow it later in the phone's Settings.", "Χωρίς τις επαφές, το Vektor δεν βλέπει τα γενέθλιά τους. Μπορείτε να το επιτρέψετε αργότερα στις Ρυθμίσεις του τηλεφώνου."))
    }

    LaunchedEffect(vm.extraEffect) {
        val e = vm.extraEffect ?: return@LaunchedEffect
        vm.extraEffect = null
        when (e) {
            is ExtraEffect.NeedLocation -> {
                pendingLocation = e
                if (!e.places) {
                    roughLauncher.launch(Manifest.permission.ACCESS_COARSE_LOCATION)
                } else if (!Geofences.hasFine(ctx)) {
                    preciseLauncher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
                } else if (!Geofences.hasBackground(ctx)) {
                    explainBackground = e
                } else {
                    vm.onLocationResult(e, true)
                    pendingLocation = null
                }
            }
            is ExtraEffect.NeedContacts -> contactsLauncher.launch(Manifest.permission.READ_CONTACTS)
            is ExtraEffect.SetClock -> when {
                !setClock(ctx, e.request) -> vm.onClockFailed(e.request.greek)
                e.request is ClockRequest.Timer -> vm.timerStarted(e.request)
                else -> {}
            }
            is ExtraEffect.OpenSms -> runCatching {
                ctx.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")).putExtra("sms_body", e.body).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure { vm.message = UiMessage(tr("No messages app found", "Δεν βρέθηκε εφαρμογή μηνυμάτων")) }
            is ExtraEffect.OpenMap -> runCatching {
                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0?q=" + Uri.encode(e.place))).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure { vm.message = UiMessage(tr("No maps app found", "Δεν βρέθηκε εφαρμογή χαρτών")) }
            is ExtraEffect.ShowTimers -> runCatching {
                ctx.startActivity(Intent(AlarmClock.ACTION_SHOW_TIMERS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.onFailure { vm.message = UiMessage(tr("Open the Clock app to see your timers", "Ανοίξτε την εφαρμογή Ρολόι για να δείτε τα χρονόμετρα")) }
        }
    }

    explainBackground?.let { e ->
        AlertDialog(
            onDismissRequest = { explainBackground = null; vm.onLocationResult(e, false); pendingLocation = null },
            title = { Text(tr("One more step", "Ένα βήμα ακόμα")) },
            text = {
                Text(
                    tr(
                        "So the phone can remind you when you arrive or leave, even with Vektor closed, choose " +
                            "“Allow all the time” on the next screen.\n\nYour location stays on the phone: Vektor never sends it anywhere.",
                        "Για να σας θυμίζει το τηλέφωνο όταν φτάνετε ή φεύγετε, ακόμα και με το Vektor κλειστό, επιλέξτε " +
                            "«Να επιτρέπεται πάντα» στην επόμενη οθόνη.\n\nΗ τοποθεσία σας μένει στο τηλέφωνο: το Vektor δεν τη στέλνει ποτέ πουθενά.",
                    ),
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    explainBackground = null
                    pendingLocation = e
                    if (Build.VERSION.SDK_INT >= 29) backgroundLauncher.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                    else { vm.onLocationResult(e, true); pendingLocation = null }
                }) { Text(tr("Continue", "Συνέχεια")) }
            },
            dismissButton = { TextButton(onClick = { explainBackground = null; vm.onLocationResult(e, false); pendingLocation = null }) { Text(tr("Not now", "Όχι τώρα")) } },
        )
    }
}

/** Hands a timer or an alarm to the phone's Clock app, without opening it. False if no app took it. */
private fun setClock(ctx: Context, r: ClockRequest): Boolean {
    val i = when (r) {
        is ClockRequest.Timer -> Intent(AlarmClock.ACTION_SET_TIMER)
            .putExtra(AlarmClock.EXTRA_LENGTH, r.seconds)
            .putExtra(AlarmClock.EXTRA_MESSAGE, r.label ?: "Vektor")
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        is ClockRequest.Alarm -> Intent(AlarmClock.ACTION_SET_ALARM)
            .putExtra(AlarmClock.EXTRA_HOUR, r.time.hour)
            .putExtra(AlarmClock.EXTRA_MINUTES, r.time.minute)
            .putExtra(AlarmClock.EXTRA_MESSAGE, r.label ?: "Vektor")
            .putExtra(AlarmClock.EXTRA_SKIP_UI, true)
        is ClockRequest.AlarmNoTime, is ClockRequest.AlarmOnDay, is ClockRequest.CancelTimer -> return true
    }
    return runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
}

// =====================================================================
// Lists & notes screen
// =====================================================================
private const val PLACES_TAB = "\u0000places"

@Composable
fun ListsScreen(vm: MainViewModel, compact: Boolean) {
    val items by vm.lists.collectAsState()
    val places by vm.placeReminders.collectAsState()
    val tabs = Lists.keys(items) + PLACES_TAB
    val open = vm.openList.takeIf { it in tabs } ?: Lists.SHOPPING
    var draft by remember(open) { mutableStateOf("") }
    val inputFocus = remember { FocusRequester() }
    val pad = if (compact) 12.dp else 20.dp
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp)) {
            IconButton(onClick = { vm.back() }, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.ArrowBack, tr("Back", "Πίσω")) }
            Text(tr("Lists & notes", "Λίστες & σημειώσεις"), style = MaterialTheme.typography.titleLarge)
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
            modifier = Modifier.padding(horizontal = pad),
        ) {
            tabs.forEach { k ->
                val n = if (k == PLACES_TAB) places.size else items.count { it.list == k }
                val label = (if (k == PLACES_TAB) tr("Places", "Μέρη") else Lists.name(k, UiLang.greek)) + if (n > 0) " · $n" else ""
                PillChip(label, k == open, compact) { vm.openList = k }
            }
        }
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            if (open == PLACES_TAB) {
                if (places.isEmpty()) EmptyHint(tr("No place reminders. Try “Remind me to call mum when I get home”.", "Καμία υπενθύμιση τοποθεσίας. Δοκιμάστε «Θύμισέ μου να πάρω τη μαμά όταν φτάσω σπίτι»."))
                val home = vm.placePoint(Place.HOME)
                val work = vm.placePoint(Place.WORK)
                val fence by Geofences.state.collectAsState()
                places.forEach { r ->
                    val placeSet = (r.place == Place.HOME && home != null) || (r.place == Place.WORK && work != null)
                    // Saved and armed are shown apart: armed only once the phone accepted the geofence.
                    ItemRow(r.text, Places.whenText(r, UiLang.greek) + " · " + FenceStatus.line(FenceStatus.forReminder(r, placeSet, fence), UiLang.greek)) {
                        vm.removePlaceReminder(r)
                    }
                }
                if (places.isNotEmpty() && FenceStatus.canRetry(fence)) {
                    TextButton(onClick = { vm.retryPlaceReminders() }, modifier = Modifier.padding(horizontal = pad)) { Text(tr("Try again", "Δοκιμάστε ξανά")) }
                }
                EmptyHint(tr("Each reminder shows once, then goes away. Set home and work in Settings → Modes & places.", "Κάθε υπενθύμιση εμφανίζεται μία φορά και μετά φεύγει. Ορίστε σπίτι και δουλειά στις Ρυθμίσεις → Λειτουργίες & μέρη."), Modifier.padding(top = 12.dp))
            } else {
                val isNotes = open == Lists.NOTES
                Row(Modifier.fillMaxWidth().padding(horizontal = pad, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        value = draft, onValueChange = { draft = it }, singleLine = !isNotes,
                        placeholder = { Text(if (isNotes) tr("New note", "Νέα σημείωση") else tr("Add to ", "Προσθήκη σε: ") + Lists.name(open, UiLang.greek).lowercase()) },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { vm.addListItems(open, draft); draft = "" }),
                        modifier = Modifier.weight(1f).focusRequester(inputFocus),
                    )
                    // Opened from the "+" sheet: straight into typing.
                    if (vm.listFocus) LaunchedEffect(open) { runCatching { inputFocus.requestFocus() }; vm.listFocus = false }
                    TextButton(onClick = { vm.addListItems(open, draft); draft = "" }, enabled = draft.isNotBlank()) { Text(tr("Add", "Προσθήκη")) }
                }
                val shown = items.filter { it.list == open }.let { if (isNotes) it.sortedByDescending { n -> n.createdAt } else it }
                if (shown.isEmpty()) EmptyHint(
                    if (isNotes) tr("No notes. Say “Note: Nikos' new number is …”.", "Καμία σημείωση. Πείτε «Σημείωση: το νέο νούμερο του Νίκου είναι …».")
                    else tr("Nothing here. Say “Add milk to the shopping list”.", "Τίποτα εδώ. Πείτε «Πρόσθεσε γάλα στη λίστα αγορών»."),
                )
                val fmt = DateTimeFormatter.ofPattern("d MMM, HH:mm", uiLocale())
                shown.forEach { item ->
                    val sub = if (isNotes && item.createdAt > 0) Instant.ofEpochMilli(item.createdAt).atZone(ZoneId.systemDefault()).format(fmt) else null
                    ItemRow(item.text, sub) { vm.removeListItem(item) }
                }
                if (shown.isNotEmpty()) {
                    TextButton(onClick = { vm.clearList(open) }, modifier = Modifier.padding(horizontal = pad)) {
                        Text(if (isNotes) tr("Delete all notes", "Διαγραφή όλων των σημειώσεων") else tr("Clear this list", "Άδειασμα λίστας"))
                    }
                }
            }
            Spacer(Modifier.height(24.dp))
        }
    }
}

@Composable
private fun ItemRow(text: String, sub: String?, onRemove: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 20.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(text, style = MaterialTheme.typography.bodyLarge, maxLines = 4, overflow = TextOverflow.Ellipsis)
            sub?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = Tempo.Muted) }
        }
        IconButton(onClick = onRemove) { Icon(Icons.Filled.Close, tr("Remove", "Αφαίρεση"), tint = Tempo.Muted) }
    }
    HorizontalDivider(color = Tempo.Line, modifier = Modifier.padding(horizontal = 20.dp))
}

// =====================================================================
// Settings: weather, places, birthdays from contacts
// =====================================================================
/** The cards of [ExtrasSettings], so each Settings page shows only its own. */
enum class ExtrasPart { WEATHER, PLACES, CONTACT_BIRTHDAYS }

@Composable
fun ExtrasSettings(vm: MainViewModel, compact: Boolean, parts: Set<ExtrasPart> = ExtrasPart.values().toSet(), contactsTitled: Boolean = true) {
    val ctx = LocalContext.current
    if (ExtrasPart.WEATHER in parts) XCard(tr("Weather", "Καιρός")) {
        XSwitch(
            tr("Weather in the briefing", "Καιρός στην ενημέρωση"), tr("Today's weather with your morning briefing, and whether to take an umbrella. Ask any time: “What's the weather tomorrow?”", "Ο σημερινός καιρός με την πρωινή ενημέρωση και αν χρειάζεστε ομπρέλα. Ρωτήστε όποτε θέλετε: «Τι καιρό θα κάνει αύριο;»"),
            vm.weatherInBriefing, vm::changeWeatherInBriefing,
        )
        XDivider()
        MoreInfo(
            tr("Privacy: what is sent", "Απόρρητο: τι στέλνεται"),
            tr(
                "Only a rough position (about 10 km) is sent to Open-Meteo, a free weather service, over a secure connection. " +
                    "No account, nothing else about you. The position is read from the phone when you open Vektor.",
                "Μόνο μια κατά προσέγγιση θέση (περίπου 10 χλμ.) στέλνεται στο Open-Meteo, μια δωρεάν υπηρεσία καιρού, μέσω ασφαλούς σύνδεσης. " +
                    "Χωρίς λογαριασμό, τίποτα άλλο για εσάς. Η θέση διαβάζεται από το τηλέφωνο όταν ανοίγετε το Vektor.",
            ),
        )
    }
    if (ExtrasPart.PLACES in parts) XCard(tr("Places", "Μέρη")) {
        // Read again when home/work change.
        @Suppress("UNUSED_VARIABLE") val v = vm.placesVersion
        Place.values().forEach { p ->
            val pt = vm.placePoint(p)
            PlaceRow(Places.placeName(p, UiLang.greek), isSet = pt != null, onClear = { vm.clearPlace(p) }, onHere = { vm.setPlaceHere(p) })
        }
        XDivider()
        MoreInfo(
            tr("How place reminders work", "Πώς λειτουργούν οι υπενθυμίσεις τοποθεσίας"),
            tr(
                "For “remind me … when I get home” or “when I leave work”. Tap “I'm here” while you're at that place. " +
                    "The phone itself notices when you arrive or leave; the position stays on the phone and is only used while a place reminder is waiting.",
                "Για το «θύμισέ μου … όταν φτάσω σπίτι» ή «όταν φύγω από τη δουλειά». Πατήστε «Είμαι εδώ» όταν βρίσκεστε σε αυτό το μέρος. " +
                    "Το ίδιο το τηλέφωνο καταλαβαίνει πότε φτάνετε ή φεύγετε· η θέση μένει στο τηλέφωνο και χρησιμοποιείται μόνο όσο περιμένει μια υπενθύμιση τοποθεσίας.",
            ),
        )
        val fence by Geofences.state.collectAsState()
        if (vm.placeReminders.collectAsState().value.isNotEmpty() && !Geofences.canWatch(ctx)) {
            XHint(tr("Location must be set to “Allow all the time” for place reminders.", "Η Τοποθεσία πρέπει να είναι «Να επιτρέπεται πάντα» για τις υπενθυμίσεις τοποθεσίας."), warn = true)
        } else if (fence is FenceState.NotArmed && FenceStatus.canRetry(fence)) {
            XHint(tr("Place reminders aren't active: ", "Οι υπενθυμίσεις τοποθεσίας δεν είναι ενεργές: ") + FenceStatus.reason((fence as FenceState.NotArmed).why, UiLang.greek) + ".", warn = true)
            TextButton(onClick = { vm.retryPlaceReminders() }) { Text(tr("Try again", "Δοκιμάστε ξανά")) }
        }
    }
    // Read again on every return to the app, so the row updates after the permission
    // dialog or after the user allows contacts in the phone's own settings.
    var contactsAllowed by remember { mutableStateOf(ContactBirthdaySync.canRead(ctx)) }
    var contactsBlocked by remember { mutableStateOf(false) }
    val contactsLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        contactsAllowed = ok || ContactBirthdaySync.canRead(ctx)
        if (contactsAllowed) vm.syncBirthdays(force = true)
        // Android stops showing the dialog after it was refused twice; send the user to settings then.
        else contactsBlocked = ctx.activity()?.let { !ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.READ_CONTACTS) } ?: false
    }
    LifecycleResumeEffect(Unit) {
        val now = ContactBirthdaySync.canRead(ctx)
        if (now && !contactsAllowed && vm.contactBirthdays) vm.syncBirthdays(force = true)
        contactsAllowed = now
        if (now) contactsBlocked = false
        onPauseOrDispose { }
    }
    if (ExtrasPart.CONTACT_BIRTHDAYS in parts) ContactBirthdaysCard(
        vm, allowed = contactsAllowed, blocked = contactsBlocked, titled = contactsTitled,
        onAllow = { contactsLauncher.launch(Manifest.permission.READ_CONTACTS) },
        onOpenSettings = {
            runCatching {
                ctx.startActivity(
                    Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
            }
        },
    )
    LaunchedEffect(Unit) { if (ExtrasPart.CONTACT_BIRTHDAYS in parts && ContactBirthdaySync.canRead(ctx)) vm.syncBirthdays() }
}

private tailrec fun android.content.Context.activity(): android.app.Activity? = when (this) {
    is android.app.Activity -> this
    is android.content.ContextWrapper -> baseContext.activity()
    else -> null
}

/** Home or Work, with tr("I'm here", "Είμαι εδώ") (and tr("Clear", "Διαγραφή") once set). */
@Composable
internal fun PlaceRow(name: String, isSet: Boolean, onClear: () -> Unit, onHere: () -> Unit) {
    ActionRow(Modifier.fillMaxWidth(), text = {
        Column {
            Text(name, style = MaterialTheme.typography.bodyLarge)
            Text(if (isSet) tr("Set", "Ορίστηκε") else tr("Not set", "Δεν έχει οριστεί"), style = MaterialTheme.typography.bodyMedium, color = if (isSet) Tempo.Muted else Tempo.Amber)
        }
    }) {
        if (isSet) TextButton(onClick = onClear) { Text(tr("Clear", "Διαγραφή"), maxLines = 1, softWrap = false) }
        OutlinedButton(onClick = onHere) { Text(if (isSet) tr("Here again", "Ξανά εδώ") else tr("I'm here", "Είμαι εδώ"), maxLines = 1, softWrap = false) }
    }
}

/** The tr("Birthdays from contacts", "Γενέθλια από τις επαφές") card. [allowed]: contacts permission granted; [blocked]: Android no longer shows the dialog. */
@Composable
internal fun ContactBirthdaysCard(vm: MainViewModel, allowed: Boolean, blocked: Boolean, onAllow: () -> Unit, onOpenSettings: () -> Unit, titled: Boolean = true) {
    XCard(if (titled) tr("Birthdays from contacts", "Γενέθλια από τις επαφές") else null) {
        XSwitch(
            tr("Add contacts' birthdays", "Προσθήκη γενεθλίων επαφών"), tr("Birthdays saved in your contacts appear as yearly birthdays, with the early reminder. Kept up to date.", "Τα γενέθλια που υπάρχουν στις επαφές σας εμφανίζονται ως ετήσια γενέθλια, με πρώιμη υπενθύμιση. Ενημερώνονται αυτόματα."),
            vm.contactBirthdays, vm::changeContactBirthdays,
        )
        if (vm.contactBirthdays) {
            XDivider()
            if (!allowed) {
                ActionRow(Modifier.fillMaxWidth(), text = {
                    if (blocked) XHint(tr("Contacts access is off for Vektor. Turn on Contacts under Permissions in the phone's settings.", "Η πρόσβαση στις επαφές είναι κλειστή για το Vektor. Ενεργοποιήστε τις Επαφές στις Άδειες, στις ρυθμίσεις του τηλεφώνου."), warn = true)
                    else XHint(tr("Vektor needs to read your contacts for this.", "Το Vektor χρειάζεται να διαβάσει τις επαφές σας για αυτό."), warn = true)
                }) {
                    if (blocked) TextButton(onClick = onOpenSettings) { Text(tr("Open settings", "Άνοιγμα ρυθμίσεων"), maxLines = 1, softWrap = false) }
                    else TextButton(onClick = onAllow) { Text(tr("Allow", "Να επιτρέπεται"), maxLines = 1, softWrap = false) }
                }
            } else {
                ActionRow(Modifier.fillMaxWidth(), text = {
                    Text(
                        tr("${vm.contactBirthdayCount} birthday" + (if (vm.contactBirthdayCount == 1) "" else "s") + " from contacts", "${vm.contactBirthdayCount} γενέθλια από τις επαφές"),
                        style = MaterialTheme.typography.bodyMedium, color = Tempo.Muted,
                    )
                }) {
                    TextButton(onClick = { vm.syncBirthdays(force = true) }) { Text(tr("Update now", "Ενημέρωση τώρα"), maxLines = 1, softWrap = false) }
                }
            }
        }
    }
}

@Composable
private fun XCard(title: String?, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (title != null) Text(title.caps(), style = MaterialTheme.typography.labelSmall, color = Tempo.Cyan, modifier = Modifier.padding(start = 4.dp))
        PremiumCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
        }
    }
}

@Composable
private fun XDivider() = HorizontalDivider(color = Tempo.Line, modifier = Modifier.padding(vertical = 4.dp))

@Composable
private fun XHint(text: String, warn: Boolean = false) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = if (warn) Tempo.Amber else Tempo.Muted)

@Composable
private fun XSwitch(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { onChange(!checked) }.padding(vertical = 6.dp)) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(sub, style = MaterialTheme.typography.bodyMedium, color = Tempo.Muted)
        }
        Switch(
            checked = checked, onCheckedChange = onChange,
            colors = SwitchDefaults.colors(checkedTrackColor = Tempo.Orange, checkedThumbColor = Tempo.OnAccent),
        )
    }
}
