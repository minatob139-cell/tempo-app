@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.tempo.planner.ui

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothManager
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tempo.planner.core.Countdown
import com.tempo.planner.core.Entry
import com.tempo.planner.core.Wrap
import com.tempo.planner.data.SmartPrefs
import com.tempo.planner.reminders.CarReceiver
import com.tempo.planner.reminders.Reminders
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

// =====================================================================
// Settings: end-of-day wrap, quiet mode, car mode, birthdays
// =====================================================================

private enum class TimePick { WRAP, NIGHT_START, NIGHT_END }

/** The cards of [SmartModesSettings], so each Settings page shows only its own. */
enum class SmartPart { WRAP, QUIET, CAR, BIRTHDAYS }

@Composable
fun SmartModesSettings(compact: Boolean, parts: Set<SmartPart> = SmartPart.values().toSet()) {
    val ctx = LocalContext.current
    val p = remember { SmartPrefs(ctx) }
    var wrap by remember { mutableStateOf(p.wrapEnabled) }
    var wrapTime by remember { mutableStateOf(p.wrapTime) }
    var qAppt by remember { mutableStateOf(p.quietInAppointments) }
    var qNight by remember { mutableStateOf(p.quietAtNight) }
    var nStart by remember { mutableStateOf(p.nightStart) }
    var nEnd by remember { mutableStateOf(p.nightEnd) }
    var car by remember { mutableStateOf(p.carEnabled) }
    var carName by remember { mutableStateOf(p.carName) }
    var lead by remember { mutableStateOf(p.personalLeadDays) }
    var auto by remember { mutableStateOf(p.autoEnabled) }
    var autoSpeak by remember { mutableStateOf(p.autoSpeak) }
    var pickTime by remember { mutableStateOf<TimePick?>(null) }
    var pickCar by remember { mutableStateOf(false) }
    var btDenied by remember { mutableStateOf(false) }

    val btLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        btDenied = !ok
        if (ok) { car = true; p.carEnabled = true; pickCar = true }
    }

    if (SmartPart.WRAP in parts) SmartCard(tr("End-of-day wrap", "Κλείσιμο ημέρας")) {
        SmartSwitch(
            tr("What's still open?", "Τι έμεινε ανοιχτό;"), tr("In the evening Vektor lists unfinished tasks. Move them all to tomorrow with one tap, or say “move everything to tomorrow”.", "Το βράδυ το Vektor δείχνει τις εργασίες που δεν ολοκληρώθηκαν. Μεταφέρετέ τες όλες για αύριο με ένα πάτημα ή πείτε «μετάφερέ τα όλα για αύριο»."),
            wrap,
        ) { wrap = it; p.wrapEnabled = it; Reminders.scheduleWrap(ctx) }
        if (wrap) {
            TimeChips(listOf(18, 19, 20, 21).map { LocalTime.of(it, 0) }, wrapTime, compact) { t ->
                if (t == null) pickTime = TimePick.WRAP else { wrapTime = t; p.wrapTime = t; Reminders.scheduleWrap(ctx) }
            }
        }
    }

    if (SmartPart.QUIET in parts) SmartCard(tr("Quiet mode", "Αθόρυβη λειτουργία")) {
        SmartSwitch(tr("Silent during appointments", "Σίγαση κατά τη διάρκεια ραντεβού"), tr("Reminders still arrive, without sound or vibration, while another appointment is on (counted as 1 hour).", "Οι υπενθυμίσεις έρχονται κανονικά, χωρίς ήχο ή δόνηση, όσο διαρκεί άλλο ραντεβού (υπολογίζεται 1 ώρα)."), qAppt) {
            qAppt = it; p.quietInAppointments = it
        }
        SmartDivider()
        SmartSwitch(tr("Silent at night", "Σίγαση τη νύχτα"), tr("Reminders arrive without sound or vibration between ${nStart.format(HHMM)} and ${nEnd.format(HHMM)}.", "Οι υπενθυμίσεις έρχονται χωρίς ήχο ή δόνηση από ${nStart.format(HHMM)} έως ${nEnd.format(HHMM)}."), qNight) {
            qNight = it; p.quietAtNight = it
        }
        if (qNight) {
            Text(tr("From", "Από"), style = MaterialTheme.typography.labelMedium, color = Tempo.Muted)
            TimeChips(listOf(21, 22, 23).map { LocalTime.of(it, 0) }, nStart, compact) { t ->
                if (t == null) pickTime = TimePick.NIGHT_START else { nStart = t; p.nightStart = t }
            }
            Text(tr("Until", "Έως"), style = MaterialTheme.typography.labelMedium, color = Tempo.Muted)
            TimeChips(listOf(6, 7, 8).map { LocalTime.of(it, 0) }, nEnd, compact) { t ->
                if (t == null) pickTime = TimePick.NIGHT_END else { nEnd = t; p.nightEnd = t }
            }
        }
    }

    if (SmartPart.CAR in parts) SmartCard(tr("Car mode", "Λειτουργία αυτοκινήτου")) {
        SmartSwitch(tr("Offer to read my plan in the car", "Πρόταση ανάγνωσης του προγράμματος στο αυτοκίνητο"), tr("When the phone connects to your car's Bluetooth, Vektor asks if you want to hear the day's plan.", "Όταν το τηλέφωνο συνδέεται στο Bluetooth του αυτοκινήτου, το Vektor ρωτά αν θέλετε να ακούσετε το πρόγραμμα της ημέρας."), car) { on ->
            if (on && !CarReceiver.hasPermission(ctx)) {
                if (Build.VERSION.SDK_INT >= 31) btLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
            } else {
                car = on; p.carEnabled = on
                if (on && p.carAddress == null) pickCar = true
            }
        }
        if (btDenied) SmartHint(tr("Vektor needs the “Nearby devices” permission to notice your car. You can allow it in the phone's app settings.", "Το Vektor χρειάζεται την άδεια «Κοντινές συσκευές» για να αναγνωρίζει το αυτοκίνητό σας. Μπορείτε να την επιτρέψετε στις ρυθμίσεις εφαρμογών του τηλεφώνου."), warn = true)
        if (car) {
            SmartDivider()
            ActionRow(Modifier.fillMaxWidth().clickable { pickCar = true }.padding(vertical = 6.dp), text = {
                Column {
                    Text(tr("Your car", "Το αυτοκίνητό σας"), style = MaterialTheme.typography.bodyLarge)
                    Text(carName ?: tr("Not chosen yet", "Δεν έχει επιλεγεί ακόμα"), style = MaterialTheme.typography.bodyMedium, color = if (carName == null) Tempo.Amber else Tempo.Muted)
                }
            }) {
                TextButton(onClick = { pickCar = true }) { Text(if (carName == null) tr("Choose", "Επιλογή") else tr("Change", "Αλλαγή"), maxLines = 1, softWrap = false) }
            }
        }
    }

    if (SmartPart.CAR in parts) SmartCard("Android Auto") {
        SmartSwitch(
            tr("Vektor on the car screen", "Το Vektor στην οθόνη του αυτοκινήτου"),
            tr("Today's plan and the mic on your car's screen when the phone uses Android Auto. Nothing runs until you're in the car.",
                "Το πρόγραμμα της ημέρας και το μικρόφωνο στην οθόνη του αυτοκινήτου, όταν το τηλέφωνο χρησιμοποιεί Android Auto. Τίποτα δεν τρέχει πριν μπείτε στο αυτοκίνητο."),
            auto,
        ) { auto = it; p.autoEnabled = it }
        if (auto) {
            SmartDivider()
            SmartSwitch(
                tr("Read reminders aloud in the car", "Ανάγνωση υπενθυμίσεων στο αυτοκίνητο"),
                tr("When a reminder is due, Vektor says it through the car speakers. Quiet mode still applies.",
                    "Όταν έρθει η ώρα μιας υπενθύμισης, το Vektor τη λέει από τα ηχεία του αυτοκινήτου. Η αθόρυβη λειτουργία ισχύει κανονικά."),
                autoSpeak,
            ) { autoSpeak = it; p.autoSpeak = it }
            SmartHint(tr("With “Hide details on lock screen” or App lock on, the car screen and spoken reminders give only the time. Tap an item to hear it.",
                "Με την «Απόκρυψη λεπτομερειών στην οθόνη κλειδώματος» ή το κλείδωμα εφαρμογής, η οθόνη του αυτοκινήτου και οι υπενθυμίσεις λένε μόνο την ώρα. Πατήστε ένα στοιχείο για να το ακούσετε."))
            SmartHint(tr("Vektor isn't from the Play Store, so turn on “Unknown sources” in Android Auto's developer settings once. Steps are in the README.",
                "Το Vektor δεν είναι από το Play Store, οπότε ενεργοποιήστε μία φορά τις «Άγνωστες πηγές» στις ρυθμίσεις προγραμματιστή του Android Auto. Τα βήματα είναι στο README."))
        }
    }

    if (SmartPart.BIRTHDAYS in parts) SmartCard(tr("Birthdays & personal dates", "Γενέθλια & προσωπικές ημερομηνίες")) {
        Text(tr("Remind me before", "Υπενθύμιση πριν"), style = MaterialTheme.typography.bodyLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf(0 to tr("Only on the day", "Μόνο την ίδια μέρα"), 1 to tr("1 day", "1 μέρα"), 3 to tr("3 days", "3 μέρες"), 7 to tr("1 week", "1 εβδομάδα")).forEach { (d, l) ->
                PillChip(l, lead == d, compact) { lead = d; p.personalLeadDays = d }
            }
        }
        SmartHint(tr("Say “Maria's birthday is on 12 March” or «Τα γενέθλια της Μαρίας είναι στις 12 Μαρτίου». It repeats every year. Ask “whose birthday is coming up?” any time.", "Πείτε «Τα γενέθλια της Μαρίας είναι στις 12 Μαρτίου» ή “Maria's birthday is on 12 March”. Επαναλαμβάνεται κάθε χρόνο. Ρωτήστε «ποιος έχει γενέθλια σύντομα;» όποτε θέλετε."))
    }

    pickTime?.let { which ->
        val cur = when (which) { TimePick.WRAP -> wrapTime; TimePick.NIGHT_START -> nStart; TimePick.NIGHT_END -> nEnd }
        val st = rememberTimePickerState(cur.hour, cur.minute, true)
        AlertDialog(
            onDismissRequest = { pickTime = null },
            confirmButton = {
                TextButton(onClick = {
                    val t = LocalTime.of(st.hour, st.minute)
                    when (which) {
                        TimePick.WRAP -> { wrapTime = t; p.wrapTime = t; Reminders.scheduleWrap(ctx) }
                        TimePick.NIGHT_START -> { nStart = t; p.nightStart = t }
                        TimePick.NIGHT_END -> { nEnd = t; p.nightEnd = t }
                    }
                    pickTime = null
                }) { Text("OK") }
            },
            dismissButton = { TextButton(onClick = { pickTime = null }) { Text(tr("Cancel", "Άκυρο")) } },
            text = { TimeInput(state = st) },
        )
    }

    if (pickCar) {
        val devices = remember { pairedDevices(ctx) }
        AlertDialog(
            onDismissRequest = { pickCar = false },
            title = { Text(tr("Which one is your car?", "Ποιο είναι το αυτοκίνητό σας;")) },
            text = {
                Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState())) {
                    if (devices.isEmpty()) {
                        SmartHint(tr("No paired Bluetooth devices found. Pair the phone with your car first, then come back here.", "Δεν βρέθηκαν συζευγμένες συσκευές Bluetooth. Συνδέστε πρώτα το τηλέφωνο με το αυτοκίνητο και επιστρέψτε εδώ."))
                    }
                    devices.forEach { (name, address) ->
                        Text(
                            name, style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable {
                                p.carAddress = address; p.carName = name; carName = name; pickCar = false
                            }.padding(vertical = 12.dp, horizontal = 8.dp),
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickCar = false }) { Text(tr("Cancel", "Άκυρο")) } },
        )
    }
}

/** Paired Bluetooth devices as (name, address), cars and headsets alike. */
@SuppressLint("MissingPermission")
private fun pairedDevices(ctx: Context): List<Pair<String, String>> = runCatching {
    if (!CarReceiver.hasPermission(ctx)) return emptyList()
    val adapter = ctx.getSystemService(BluetoothManager::class.java)?.adapter ?: return emptyList()
    adapter.bondedDevices.orEmpty().map { (it.name ?: it.address) to it.address }.sortedBy { it.first.lowercase() }
}.getOrDefault(emptyList())

@Composable
private fun TimeChips(presets: List<LocalTime>, value: LocalTime, compact: Boolean, onPick: (LocalTime?) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        presets.forEach { t -> PillChip(t.format(HHMM), value == t, compact) { onPick(t) } }
        PillChip(if (value !in presets) value.format(HHMM) else tr("Other…", "Άλλη…"), value !in presets, compact) { onPick(null) }
    }
}

@Composable
private fun SmartCard(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title.caps(), style = MaterialTheme.typography.labelSmall, color = Tempo.Cyan, modifier = Modifier.padding(start = 4.dp))
        PremiumCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { content() }
        }
    }
}

@Composable
private fun SmartDivider() = HorizontalDivider(color = Tempo.Line, modifier = Modifier.padding(vertical = 4.dp))

@Composable
private fun SmartHint(text: String, warn: Boolean = false) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = if (warn) Tempo.Amber else Tempo.Muted)

@Composable
private fun SmartSwitch(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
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

// =====================================================================
// End-of-day wrap sheet
// =====================================================================

@Composable
fun WrapDialog(vm: MainViewModel, entries: List<Entry>) {
    val today = vm.now.toLocalDate()
    val items = remember(entries, today) { Wrap.openItems(entries, today) }
    val greek = UiLang.greek
    AlertDialog(
        onDismissRequest = vm::closeWrap,
        containerColor = Tempo.Card,
        title = { Text(Wrap.title(greek)) },
        text = {
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (items.isEmpty()) {
                    Text(if (greek) "Όλα έγιναν για σήμερα. 🎉" else "Everything's done for today. 🎉", style = MaterialTheme.typography.bodyLarge)
                }
                items.forEach { item ->
                    // Title on its own line, buttons under it: fits the cover screen and large fonts.
                    Column(Modifier.fillMaxWidth()) {
                        Text(item.entry.title, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (item.date != today) Text(dayLabel(item.date, today), style = MaterialTheme.typography.labelMedium, color = Tempo.Muted)
                        if (item.entry.promise) Text(if (greek) "Υπόσχεση · κρατά την προθεσμία" else "Promise · keeps its deadline", style = MaterialTheme.typography.labelMedium, color = Tempo.Muted)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { vm.setDone(item.entry, item.date, true) }) { Text(if (greek) "Έγινε" else "Done") }
                            // Promises keep their deadline: change one on purpose from its own form.
                            if (!item.entry.promise) TextButton(onClick = { vm.moveTo(item.entry, today.plusDays(1)) }) { Text(if (greek) "Αύριο" else "Tomorrow") }
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (Wrap.movable(items).isNotEmpty()) Button(onClick = { vm.wrapMoveAll() }) { Text(if (greek) "Όλα για αύριο" else "All to tomorrow") }
        },
        dismissButton = { OutlinedButton(onClick = vm::closeWrap) { Text(if (greek) "Κλείσιμο" else "Close") } },
    )
}

// =====================================================================
// Cover screen "next move": the next appointment and a live countdown
// =====================================================================

@Composable
fun NextMoveCard(next: Pair<Entry, LocalDateTime>?, start: LocalDateTime, onClick: (Entry, LocalDate) -> Unit, modifier: Modifier = Modifier) {
    // Ticks on its own: every second in the last hour, so the countdown is live on the cover screen.
    val startedAt = remember(start) { System.currentTimeMillis() }
    var now by remember(start) { mutableStateOf(start) }
    LaunchedEffect(start, next?.second) {
        while (true) {
            delay(Countdown.tickMillis(now, next?.second))
            now = start.plusNanos((System.currentTimeMillis() - startedAt) * 1_000_000L)
        }
    }
    val shape = RoundedCornerShape(24.dp)
    Box(
        modifier.fillMaxWidth().clip(shape).background(Tempo.brandSoft).border(1.dp, Tempo.edge, shape)
            .clickable(enabled = next != null) { next?.let { onClick(it.first, it.second.toLocalDate()) } }
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        if (next == null) {
            Column {
                Text(tr("NEXT MOVE", "ΕΠΟΜΕΝΗ ΚΙΝΗΣΗ"), style = MaterialTheme.typography.labelSmall, color = Tempo.Cyan)
                Spacer(Modifier.height(6.dp))
                Text(tr("You're all clear", "Δεν έχετε τίποτα"), style = MaterialTheme.typography.titleLarge, color = Color.White)
            }
            return@Box
        }
        val (e, at) = next
        val parts = Countdown.parts(now, at)
        Column {
            Text(tr("NEXT MOVE", "ΕΠΟΜΕΝΗ ΚΙΝΗΣΗ"), style = MaterialTheme.typography.labelSmall, color = Tempo.Cyan)
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    parts.big, color = Tempo.Orange, fontWeight = FontWeight.Bold, fontSize = 44.sp, lineHeight = 48.sp, maxLines = 1,
                )
                Spacer(Modifier.width(8.dp))
                Text(parts.small, color = Tempo.Muted, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 8.dp))
            }
            Text(e.title, color = Color.White, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val day = if (at.toLocalDate() == now.toLocalDate()) "" else dayLabel(at.toLocalDate(), now.toLocalDate()) + " · "
            Text(
                day + at.format(HHMM) + (e.location?.let { " · $it" } ?: ""), color = Tempo.Paper,
                style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
