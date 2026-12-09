@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.tempo.planner.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import com.tempo.planner.core.WideLayout
import androidx.compose.material3.VerticalDivider
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Surface
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimeInput
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.tempo.planner.core.AppLanguage
import com.tempo.planner.core.NewsChoice
import com.tempo.planner.core.NewsRegion
import com.tempo.planner.core.NewsSources
import com.tempo.planner.core.NewsTopic
import com.tempo.planner.core.SettingsMenu
import com.tempo.planner.core.SettingsPage
import com.tempo.planner.core.VoiceOption
import com.tempo.planner.core.VoiceSettings
import com.tempo.planner.core.Voices
import java.time.LocalTime

/**
 * Help for adding Tempo to the cover screen and the widget. Hidden for now to keep Settings short;
 * set to true to show it again (the text is kept in [CoverScreenHelp]).
 */
private const val SHOW_WIDGET_HELP = false

/** How to download more voices, shown when a voice or the Greek voice is missing. */
private val VOICE_DOWNLOAD_HELP: String get() = tr(
    "To add voices: tap Get voices. Choose Speech Services by Google as the preferred engine, tap ⚙ next to it, " +
        "then Install voice data, pick English or Ελληνικά and download. Come back here and the new voices are listed.",
    "Για περισσότερες φωνές: πατήστε Λήψη φωνών. Επιλέξτε Speech Services by Google ως προτιμώμενη μηχανή, πατήστε ⚙ δίπλα της, " +
        "μετά Εγκατάσταση φωνητικών δεδομένων, διαλέξτε English ή Ελληνικά και κατεβάστε. Επιστρέψτε εδώ και οι νέες φωνές θα εμφανιστούν.",
)

/** What the Settings screen needs from the phone's speech engine. */
class VoiceUi(
    val voices: List<VoiceOption>,
    val loaded: Boolean,
    val engineName: String?,
    val onPreview: (greek: Boolean, voiceName: String?, rate: Float, pitch: Float) -> Unit,
    val onOpenSpeechSettings: () -> Unit,
)

@Composable
fun SettingsScreen(
    vm: MainViewModel,
    compact: Boolean,
    status: SetupStatus,
    voiceUi: VoiceUi,
    onFixNotifications: () -> Unit,
    onFixExact: () -> Unit,
    onFixBattery: () -> Unit,
    onFixMic: () -> Unit,
) {
    val pad = if (compact) 12.dp else 20.dp
    var pickBriefing by remember { mutableStateOf(false) }
    var pickVoiceGreek by remember { mutableStateOf<Boolean?>(null) }
    // Big screen (Fold inner screen, tablet): the menu stays on the left and the open page shows
    // beside it (list + detail). On a phone the menu and each page take the whole screen, as before.
    val wide = isWideScreen(compact)
    val page = if (wide && vm.settingsPage == SettingsPage.MENU) SettingsPage.GROUPS.first() else vm.settingsPage
    val pageBody: @Composable (SettingsPage) -> Unit = { shown ->
        // Each page starts at its top.
        key(shown) { Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = pad).padding(top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            when (shown) {
                SettingsPage.MENU -> SettingsMenuList(status, onWelcome = vm::openWelcome, onWhatsNew = vm::openWhatsNew) { vm.settingsPage = it }
                SettingsPage.VOICE -> {
                    Section(tr("Language", "Γλώσσα")) {
                        Label(tr("App language", "Γλώσσα εφαρμογής"))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            PillChip(tr("Phone language", "Γλώσσα τηλεφώνου"), vm.appLanguage == AppLanguage.SYSTEM, compact) { vm.changeAppLanguage(AppLanguage.SYSTEM) }
                            PillChip("English", vm.appLanguage == AppLanguage.ENGLISH, compact) { vm.changeAppLanguage(AppLanguage.ENGLISH) }
                            PillChip("Ελληνικά", vm.appLanguage == AppLanguage.GREEK, compact) { vm.changeAppLanguage(AppLanguage.GREEK) }
                        }
                        Hint(tr("Screens, buttons, notifications and the widget.", "Οθόνες, κουμπιά, ειδοποιήσεις και widget."))
                        RowDivider()
                        Label(tr("Listening language", "Γλώσσα ομιλίας"))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            PillChip("English", vm.language == "en", compact) { vm.changeLanguage("en") }
                            PillChip("Ελληνικά", vm.language == "el", compact) { vm.changeLanguage("el") }
                        }
                        Hint(tr("The language you speak to Vektor. It answers out loud in the same language.", "Η γλώσσα που μιλάτε στο Vektor. Σας απαντά φωναχτά στην ίδια γλώσσα."))
                    }
                    Section(tr("Assistant", "Βοηθός")) {
                        NavRow(tr("Voice commands", "Φωνητικές εντολές"), tr("Everything you can say, in English and Greek. Or just say “help”.", "Όλα όσα μπορείτε να πείτε, στα αγγλικά και στα ελληνικά. Ή απλώς πείτε «βοήθεια».")) { vm.openVoiceHelp(Screen.SETTINGS) }
                        RowDivider()
                        NavRow(tr("What Vektor can do", "Τι μπορεί να κάνει το Vektor"), tr("The welcome cards again, with examples to try.", "Ξανά οι κάρτες καλωσορίσματος, με παραδείγματα.")) { vm.openWelcome() }
                        RowDivider()
                        SwitchRow(tr("Auto-save clear commands", "Αυτόματη αποθήκευση σαφών εντολών"), tr("A spoken date and time with nothing unclear is saved at once, with Undo.", "Μια ημερομηνία και ώρα που ειπώθηκαν χωρίς ασάφεια αποθηκεύονται αμέσως, με Αναίρεση."), vm.autoSave, vm::changeAutoSave)
                        RowDivider()
                        SwitchRow(tr("Talk back", "Φωνητικές απαντήσεις"), tr("Vektor reads back what it understood, asks follow-up questions and answers you.", "Το Vektor λέει τι κατάλαβε, κάνει διευκρινιστικές ερωτήσεις και σας απαντά."), vm.readBack, vm::changeReadBack)
                    }
                    VoiceSection(vm, compact, voiceUi) { pickVoiceGreek = it }
                }
                SettingsPage.HOME -> {
                    DeckSettings(vm)
                    Section(tr("Layout", "Διάταξη")) {
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("auto" to tr("Automatic", "Αυτόματη"), "compact" to tr("Cover style", "Εξωτερική οθόνη"), "full" to tr("Full", "Πλήρης")).forEach { (m, l) ->
                                PillChip(l, vm.layoutMode == m, compact) { vm.changeLayout(m) }
                            }
                        }
                        Hint(tr("Automatic uses the compact layout when folded and the full one when unfolded.", "Η αυτόματη χρησιμοποιεί τη συμπαγή διάταξη όταν είναι κλειστό και την πλήρη όταν είναι ανοιχτό."))
                    }
                }
                SettingsPage.REMINDERS -> {
                    Section(tr("Reminders", "Υπενθυμίσεις")) {
                        SwitchRow(
                            tr("Notify when it starts", "Ειδοποίηση στην έναρξη"), tr("A “Starting now” notification for every appointment, in addition to the reminders you choose.", "Μια ειδοποίηση «Ξεκινά τώρα» για κάθε ραντεβού, εκτός από τις υπενθυμίσεις που επιλέγετε."),
                            vm.notifyAtStart, vm::changeNotifyAtStart,
                        )
                        RowDivider()
                        SwitchRow(
                            tr("Never late", "Ποτέ αργά"), tr("Alarm-clock timing, so Android never holds reminders back. An alarm icon shows while one is waiting.", "Χρονισμός ξυπνητηριού, ώστε το Android να μην καθυστερεί τις υπενθυμίσεις. Εμφανίζεται εικονίδιο ξυπνητηριού όσο περιμένει μία."),
                            vm.alarmClockTiming, vm::changeAlarmClockTiming,
                        )
                        RowDivider()
                        Label(tr("Default reminder before appointments", "Προεπιλεγμένη υπενθύμιση πριν από ραντεβού"))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(-1 to tr("None", "Καμία"), 0 to tr("At start", "Στην έναρξη"), 5 to tr("5 min", "5 λεπτά"), 10 to tr("10 min", "10 λεπτά"), 15 to tr("15 min", "15 λεπτά"), 30 to tr("30 min", "30 λεπτά"), 60 to tr("1 h", "1 ώρα")).forEach { (m, l) ->
                                PillChip(l, vm.defaultReminder == m, compact) { vm.changeDefaultReminder(m) }
                            }
                        }
                        RowDivider()
                        Label(tr("When a task says “remind me”", "Όταν μια εργασία λέει «θύμισέ μου»"))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(LocalTime.of(8, 0), LocalTime.of(9, 0), LocalTime.of(10, 0), LocalTime.of(12, 0)).forEach { t ->
                                PillChip(t.format(HHMM), vm.taskReminderTime == t, compact) { vm.changeTaskReminderTime(t) }
                            }
                        }
                    }
                    AlertSoundsSettings()
                }
                SettingsPage.DAY -> {
                    Section(tr("Morning briefing", "Πρωινή ενημέρωση")) {
                        SwitchRow(
                            tr("Daily briefing", "Καθημερινή ενημέρωση"), tr("A notification with today's plan. Tap it and Vektor reads your day.", "Μια ειδοποίηση με το πρόγραμμα της ημέρας. Πατήστε την και το Vektor σας διαβάζει τη μέρα σας."),
                            vm.briefingEnabled,
                        ) { vm.changeBriefing(it) }
                        if (vm.briefingEnabled) {
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                val presets = listOf(LocalTime.of(6, 30), LocalTime.of(7, 0), LocalTime.of(7, 30), LocalTime.of(8, 0), LocalTime.of(8, 30))
                                presets.forEach { t -> PillChip(t.format(HHMM), vm.briefingTime == t, compact) { vm.changeBriefing(true, t) } }
                                PillChip(if (vm.briefingTime !in presets) vm.briefingTime.format(HHMM) else tr("Other…", "Άλλη…"), vm.briefingTime !in presets, compact) { pickBriefing = true }
                            }
                        }
                    }
                    NewsSettings(vm, compact)
                    ExtrasSettings(vm, compact, setOf(ExtrasPart.WEATHER))
                    SmartModesSettings(compact, setOf(SmartPart.WRAP))
                }
                SettingsPage.MODES -> {
                    SmartModesSettings(compact, setOf(SmartPart.QUIET, SmartPart.CAR))
                    ExtrasSettings(vm, compact, setOf(ExtrasPart.PLACES))
                    // One place for birthdays: the early reminder, then the ones read from contacts.
                    SmartModesSettings(compact, setOf(SmartPart.BIRTHDAYS))
                    ExtrasSettings(vm, compact, setOf(ExtrasPart.CONTACT_BIRTHDAYS), contactsTitled = false)
                }
                SettingsPage.PRIVACY -> {
                    PrivacyBackupSettings(vm)
                    Text(
                        com.tempo.planner.core.Privacy.speechNote(greek = UiLang.greek),
                        style = MaterialTheme.typography.labelMedium, color = Tempo.Muted,
                    )
                }
                SettingsPage.PHONE -> {
                    Section(tr("Phone setup", "Ρύθμιση τηλεφώνου")) {
                        StatusRow(tr("Notifications allowed", "Ειδοποιήσεις επιτρέπονται"), status.notifications, tr("Allow", "Να επιτρέπεται"), onFixNotifications)
                        StatusRow(tr("Exact alarm timing", "Ακριβής χρονισμός ειδοποιήσεων"), status.exactAlarms, tr("Allow", "Να επιτρέπεται"), onFixExact)
                        StatusRow(tr("Battery: unrestricted", "Μπαταρία: χωρίς περιορισμούς"), status.battery, tr("Fix", "Διόρθωση"), onFixBattery)
                        StatusRow(tr("Microphone", "Μικρόφωνο"), status.microphone, tr("Allow", "Να επιτρέπεται"), onFixMic)
                        StatusRow(tr("Speech recognition", "Αναγνώριση ομιλίας"), status.speech, null, null)
                        MoreInfo(tr("Privacy: what happens to your voice", "Απόρρητο: τι γίνεται με τη φωνή σας"), tr("Voice: the phone's speech service (usually Google's) turns speech into text and may send the audio to its provider. Offline speech packs keep it on the phone. Your schedule itself never leaves the phone.", "Φωνή: η υπηρεσία ομιλίας του τηλεφώνου (συνήθως της Google) μετατρέπει την ομιλία σε κείμενο και μπορεί να στέλνει τον ήχο στον πάροχό της. Τα πακέτα ομιλίας εκτός σύνδεσης τον κρατούν στο τηλέφωνο. Το πρόγραμμά σας δεν φεύγει ποτέ από το τηλέφωνο."))
                        RowDivider()
                        Label(tr("Test a real reminder", "Δοκιμή πραγματικής υπενθύμισης"))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { vm.testReminder(10) }, modifier = Modifier.weight(1f).height(48.dp)) { Text(tr("In 10 s", "Σε 10 δλ")) }
                            OutlinedButton(onClick = { vm.testReminder(60) }, modifier = Modifier.weight(1f).height(48.dp)) { Text(tr("In 1 min", "Σε 1 λεπτό")) }
                        }
                    }
                    if (SHOW_WIDGET_HELP) CoverScreenHelp()
                }
            }
        } }
    }
    if (wide) {
        Row(Modifier.fillMaxSize().ambientGlow().safeDrawingPadding()) {
            Column(Modifier.width(WideLayout.SETTINGS_MENU_DP.dp).fillMaxHeight()) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
                    // Leaves Settings in one step: the menu is already on screen.
                    IconButton(onClick = { vm.settingsPage = SettingsPage.MENU; vm.back() }, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.ArrowBack, tr("Back", "Πίσω")) }
                    Text(SettingsPage.MENU.title(UiLang.greek), style = MaterialTheme.typography.titleLarge)
                }
                Column(
                    Modifier.verticalScroll(rememberScrollState()).padding(horizontal = pad).padding(top = 4.dp, bottom = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) { SettingsMenuList(status, onWelcome = vm::openWelcome, onWhatsNew = vm::openWhatsNew, selected = page) { vm.settingsPage = it } }
            }
            VerticalDivider(color = Tempo.Line)
            Column(Modifier.weight(1f).fillMaxHeight().wrapContentWidth(Alignment.Start).widthIn(max = WideLayout.READABLE_DP.dp)) {
                Text(page.title(UiLang.greek), style = MaterialTheme.typography.titleLarge, modifier = Modifier.padding(start = pad, end = pad, top = 16.dp, bottom = 8.dp))
                pageBody(page)
            }
        }
    } else {
        Column(Modifier.fillMaxSize().ambientGlow().safeDrawingPadding()) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
                IconButton(onClick = { vm.back() }, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.ArrowBack, tr("Back", "Πίσω")) }
                Text(page.title(UiLang.greek), style = MaterialTheme.typography.titleLarge)
            }
            pageBody(page)
        }
    }
    if (pickBriefing) {
        val st = rememberTimePickerState(vm.briefingTime.hour, vm.briefingTime.minute, true)
        AlertDialog(
            onDismissRequest = { pickBriefing = false },
            confirmButton = { TextButton(onClick = { vm.changeBriefing(true, LocalTime.of(st.hour, st.minute)); pickBriefing = false }) { Text(tr("OK", "OK")) } },
            dismissButton = { TextButton(onClick = { pickBriefing = false }) { Text(tr("Cancel", "Άκυρο")) } },
            text = { TimeInput(state = st) },
        )
    }
    pickVoiceGreek?.let { greek ->
        VoicePicker(vm, greek, voiceUi) { pickVoiceGreek = null }
    }
}

// ---------------------------------------------------------------------
// Voice
// ---------------------------------------------------------------------

@Composable
private fun VoiceSection(vm: MainViewModel, compact: Boolean, ui: VoiceUi, onPick: (greek: Boolean) -> Unit) {
    val v = vm.voice
    val english = remember(ui.voices) { Voices.forLanguage(ui.voices, greek = false) }
    val greek = remember(ui.voices) { Voices.forLanguage(ui.voices, greek = true) }
    val noGreek = ui.loaded && greek.none { it.installed }
    Section(tr("Voice", "Φωνή")) {
        VoiceRow(tr("English voice", "Αγγλική φωνή"), chosenLabel(v.englishVoice, english, ui), enabled = ui.loaded) { onPick(false) }
        RowDivider()
        VoiceRow(tr("Greek voice", "Ελληνική φωνή"), if (noGreek) tr("None on this phone yet", "Καμία ακόμα σε αυτό το τηλέφωνο") else chosenLabel(v.greekVoice, greek, ui), enabled = ui.loaded) { onPick(true) }
        if (noGreek) Hint(VOICE_DOWNLOAD_HELP, warn = true)
        RowDivider()
        SliderRow(
            tr("Speed", "Ταχύτητα"), Voices.describe(v.rate, VoiceSettings.DEFAULT_RATE, tr("Slower", "Πιο αργά"), tr("Faster", "Πιο γρήγορα"), tr("Normal", "Κανονική")),
            v.rate, VoiceSettings.MIN_RATE..VoiceSettings.MAX_RATE,
        ) { vm.changeVoice(v.copy(rate = it)) }
        SliderRow(
            tr("Pitch", "Τόνος"), Voices.describe(v.pitch, VoiceSettings.DEFAULT_PITCH, tr("Lower", "Πιο χαμηλά"), tr("Higher", "Πιο ψηλά"), tr("Normal", "Κανονικό")),
            v.pitch, VoiceSettings.MIN_PITCH..VoiceSettings.MAX_PITCH,
        ) { vm.changeVoice(v.copy(pitch = it)) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 4.dp)) {
            FilledTonalButton(onClick = { ui.onPreview(false, v.englishVoice, v.rate, v.pitch) }) {
                Icon(Icons.Filled.PlayArrow, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(tr("Preview English", "Δοκιμή αγγλικής"))
            }
            FilledTonalButton(onClick = { ui.onPreview(true, v.greekVoice, v.rate, v.pitch) }, enabled = !noGreek) {
                Icon(Icons.Filled.PlayArrow, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(tr("Preview Greek", "Δοκιμή ελληνικής"))
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val isDefault = v.rate == VoiceSettings.DEFAULT_RATE && v.pitch == VoiceSettings.DEFAULT_PITCH
            TextButton(onClick = { vm.changeVoice(v.copy(rate = VoiceSettings.DEFAULT_RATE, pitch = VoiceSettings.DEFAULT_PITCH)) }, enabled = !isDefault) {
                Text(tr("Reset speed & pitch", "Επαναφορά ταχύτητας & τόνου"))
            }
            TextButton(onClick = ui.onOpenSpeechSettings) { Text(tr("Get voices", "Λήψη φωνών")) }
        }
        Hint(
            tr("Uses your phone's free built-in voices", "Χρησιμοποιεί τις δωρεάν φωνές του τηλεφώνου σας") + (ui.engineName?.let { " ($it)" } ?: "") +
                tr(". Voices marked “Works offline” need no internet.", ". Οι φωνές με την ένδειξη «Λειτουργεί εκτός σύνδεσης» δεν χρειάζονται internet."),
        )
    }
}

private fun chosenLabel(name: String?, list: List<VoiceOption>, ui: VoiceUi): String {
    if (!ui.loaded) return tr("Loading voices…", "Φόρτωση φωνών…")
    if (name == null) return tr("Phone default", "Προεπιλογή τηλεφώνου")
    val v = list.firstOrNull { it.name == name && it.installed } ?: return tr("Phone default (chosen voice not found)", "Προεπιλογή τηλεφώνου (η επιλεγμένη φωνή δεν βρέθηκε)")
    return Voices.labels(list, UiLang.greek)[v.name] ?: v.name
}

@Composable
private fun VoiceRow(title: String, value: String, enabled: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(enabled = enabled, onClick = onClick).padding(vertical = 8.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(value, style = MaterialTheme.typography.bodyMedium, color = Tempo.Cyan)
        }
        Icon(Icons.Filled.KeyboardArrowRight, null, tint = Tempo.Muted)
    }
}

@Composable
private fun SliderRow(title: String, value: String, v: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
            Text(value, style = MaterialTheme.typography.bodyMedium, color = Tempo.Muted)
        }
        Slider(
            value = v, onValueChange = { onChange(kotlin.math.round(it * 20f) / 20f) }, valueRange = range,
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Tempo.Violet, inactiveTrackColor = Tempo.Line),
        )
    }
}

/** List of the phone's voices for one language; tapping one selects it and plays a sample. */
@Composable
private fun VoicePicker(vm: MainViewModel, greek: Boolean, ui: VoiceUi, onClose: () -> Unit) {
    val list = remember(ui.voices, greek) { Voices.forLanguage(ui.voices, greek) }
    val labels = remember(list, UiLang.greek) { Voices.labels(list, UiLang.greek) }
    val v = vm.voice
    val current = v.voiceFor(greek)
    var showHelp by remember { mutableStateOf(list.none { it.installed }) }
    fun choose(name: String?) {
        vm.changeVoice(if (greek) v.copy(greekVoice = name) else v.copy(englishVoice = name))
        ui.onPreview(greek, name, v.rate, v.pitch)
    }
    AlertDialog(
        onDismissRequest = onClose,
        containerColor = Tempo.CardHigh,
        title = { Text(if (greek) tr("Greek voice", "Ελληνική φωνή") else tr("English voice", "Αγγλική φωνή")) },
        text = {
            Column {
                if (showHelp) Hint(VOICE_DOWNLOAD_HELP, warn = true, modifier = Modifier.padding(bottom = 8.dp))
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    item {
                        PickerRow(tr("Phone default", "Προεπιλογή τηλεφώνου"), tr("The engine's standard voice", "Η βασική φωνή της μηχανής"), selected = current == null || list.none { it.name == current && it.installed }, enabled = true) { choose(null) }
                    }
                    items(list, key = { it.name }) { o ->
                        PickerRow(labels[o.name] ?: o.name, Voices.details(o, UiLang.greek), selected = o.name == current && o.installed, enabled = o.installed) {
                            if (o.installed) choose(o.name) else showHelp = true
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(tr("Done", "Τέλος")) } },
        dismissButton = { TextButton(onClick = { ui.onOpenSpeechSettings() }) { Text(tr("Get voices", "Λήψη φωνών")) } },
    )
}

@Composable
private fun PickerRow(title: String, sub: String, selected: Boolean, enabled: Boolean, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp),
    ) {
        RadioButton(selected = selected, onClick = onClick, colors = RadioButtonDefaults.colors(selectedColor = Tempo.Violet))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = if (enabled) Color.White else Tempo.Muted)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = if (enabled) Tempo.Muted else Tempo.Amber)
        }
    }
}

// ---------------------------------------------------------------------
// Hidden for now (see SHOW_WIDGET_HELP)
// ---------------------------------------------------------------------

@Composable
private fun CoverScreenHelp() {
    Section(tr("Cover screen & widget", "Εξωτερική οθόνη & widget")) {
        listOf(
            "App on the cover: Good Lock → MultiStar → I ♡ Galaxy Foldable → Launcher Widget → add Vektor; then Settings → Cover screen → Widgets → MultiStar → Launcher.",
            "Vektor widget (next appointment + mic): Settings → Cover screen → Widgets → look for Vektor. If it isn't listed there, add it on the home screen (long-press → Widgets → Vektor).",
            "Reminders on the locked cover: Settings → Notifications → Lock screen notifications → show content.",
        ).forEach { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
}

// ---------------------------------------------------------------------
// Building blocks
// ---------------------------------------------------------------------

/** Settings → News in the briefing: on/off, topics, region, how many, read aloud, privacy note. */
@Composable
internal fun NewsSettings(vm: MainViewModel, compact: Boolean) {
    Section(tr("News in the briefing", "Ειδήσεις στην ενημέρωση")) {
        val choice = vm.newsChoice
        SwitchRow(
            tr("Top headlines", "Κύριες ειδήσεις"),
            tr("${choice.count} headlines with your morning briefing. Tap one to read it in your browser.", "${choice.count} τίτλοι με την πρωινή ενημέρωση. Πατήστε έναν για να τον διαβάσετε στον browser."),
            vm.newsEnabled, vm::changeNews,
        )
        if (vm.newsEnabled) {
            RowDivider()
            Label(tr("Topics", "Θέματα"))
            Hint(tr("Pick one or more. The headlines are shared between them.", "Επιλέξτε ένα ή περισσότερα. Οι τίτλοι μοιράζονται ανάμεσά τους."))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NewsTopic.values().forEach { t -> PillChip(tr(t.label, t.labelEl), t in choice.topics, compact) { vm.toggleNewsTopic(t) } }
            }
            Label(tr("From", "Από"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NewsRegion.values().forEach { r -> PillChip(tr(r.label, r.labelEl), choice.region == r, compact) { vm.changeNewsChoice(choice.copy(region = r)) } }
            }
            Hint(tr("Greece: Greek outlets, in Greek. World: international outlets, in English.", "Ελλάδα: ελληνικά μέσα, στα ελληνικά. Κόσμος: διεθνή μέσα, στα αγγλικά."))
            Label(tr("How many", "Πόσοι τίτλοι"))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NewsChoice.COUNTS.forEach { n -> PillChip("$n", choice.count == n, compact) { vm.changeNewsChoice(choice.copy(count = n)) } }
            }
            Hint(newsSplitText(choice))
            RowDivider()
            SwitchRow(
                tr("Read headlines aloud", "Ανάγνωση τίτλων"),
                tr("Vektor reads them after your schedule when you tap the briefing. Each voice reads the headlines in its own language; the rest stay on screen.", "Το Vektor τους διαβάζει μετά το πρόγραμμά σας όταν πατάτε την ενημέρωση. Κάθε φωνή διαβάζει τους τίτλους στη γλώσσα της· οι υπόλοιποι μένουν στην οθόνη."),
                vm.newsSpeak, vm::changeNewsSpeak,
            )
        }
        RowDivider()
        val outlets = NewsSources.outletNames(choice).joinToString(", ")
        MoreInfo(
            tr("Privacy: what is downloaded", "Απόρρητο: τι κατεβαίνει"),
            tr(
                "Vektor downloads public headline titles only from the outlets you chose ($outlets) " +
                    "over a secure (HTTPS) connection, at most a few times a day. It sends nothing about you or your schedule, uses no account, cookies or ads, " +
                    "and downloads text only, never apps or code. Turn this off and Vektor never downloads headlines.",
                "Το Vektor κατεβάζει δημόσιους τίτλους ειδήσεων μόνο από τα μέσα που επιλέξατε ($outlets) " +
                    "μέσω ασφαλούς σύνδεσης (HTTPS), το πολύ λίγες φορές τη μέρα. Δεν στέλνει τίποτα για εσάς ή το πρόγραμμά σας, δεν χρησιμοποιεί λογαριασμό, cookies ή διαφημίσεις " +
                    "και κατεβάζει μόνο κείμενο, ποτέ εφαρμογές ή κώδικα. Αν το απενεργοποιήσετε, το Vektor δεν κατεβάζει ποτέ τίτλους.",
            ),
        )
    }
}

/** "3 Top stories + 2 Economy" under the count chips. */
private fun newsSplitText(c: NewsChoice): String =
    c.split().entries.joinToString(" + ") { (t, n) -> "$n " + tr(t.label, t.labelEl) }

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title.caps(), style = MaterialTheme.typography.labelSmall, color = Tempo.Cyan, modifier = Modifier.padding(start = 4.dp))
        PremiumCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun NavRow(title: String, sub: String, onClick: () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 6.dp)) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(sub, style = MaterialTheme.typography.bodyMedium, color = Tempo.Muted)
        }
        Icon(Icons.Filled.KeyboardArrowRight, null, tint = Tempo.Orange)
    }
}

@Composable
private fun RowDivider() = HorizontalDivider(color = Tempo.Line, modifier = Modifier.padding(vertical = 4.dp))

@Composable
private fun Label(text: String) = Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(top = 2.dp))

@Composable
private fun Hint(text: String, warn: Boolean = false, modifier: Modifier = Modifier) =
    Text(text, style = MaterialTheme.typography.bodySmall, color = if (warn) Tempo.Amber else Tempo.Muted, modifier = modifier)

@Composable
private fun SwitchRow(title: String, sub: String, checked: Boolean, onChange: (Boolean) -> Unit) {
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

@Composable
internal fun StatusRow(label: String, ok: Boolean, fix: String?, onFix: (() -> Unit)?) {
    ActionRow(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(vertical = 2.dp), text = {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                if (ok) Icons.Filled.CheckCircle else Icons.Filled.Warning, null,
                tint = if (ok) Tempo.Green else Tempo.Amber, modifier = Modifier.size(20.dp),
            )
            Spacer(Modifier.width(10.dp))
            Text(label, style = MaterialTheme.typography.bodyLarge)
        }
    }) {
        if (!ok && fix != null && onFix != null) TextButton(onClick = onFix) { Text(fix, maxLines = 1, softWrap = false) }
    }
}

/** The Settings menu: the phone-setup line, then one row per group. */
@Composable
private fun SettingsMenuList(
    status: SetupStatus,
    onWelcome: () -> Unit,
    onWhatsNew: () -> Unit,
    selected: SettingsPage? = null,
    onOpen: (SettingsPage) -> Unit,
) {
    val greek = UiLang.greek
    val problems = listOf(status.notifications, status.exactAlarms, status.battery, status.microphone, status.speech).count { !it }
    val ok = problems == 0
    Surface(
        onClick = { onOpen(SettingsPage.PHONE) },
        shape = RoundedCornerShape(20.dp),
        color = if (ok) PhoneOkBg else PhoneWarnBg,
        border = BorderStroke(if (selected == SettingsPage.PHONE) 2.dp else 1.dp, if (selected == SettingsPage.PHONE) Tempo.Orange else if (ok) PhoneOkLine else PhoneWarnLine),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (ok) Icons.Filled.CheckCircle else Icons.Filled.Warning, null, tint = if (ok) Tempo.Green else Tempo.Amber, modifier = Modifier.size(24.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(SettingsMenu.phoneLine(problems, greek), style = MaterialTheme.typography.bodyLarge)
                Text(SettingsMenu.phoneSub(problems, greek), style = MaterialTheme.typography.bodyMedium, color = Tempo.Muted)
            }
            Icon(Icons.Filled.KeyboardArrowRight, null, tint = Tempo.Muted)
        }
    }
    PremiumCard(modifier = Modifier.fillMaxWidth()) {
        Column {
            SettingsPage.GROUPS.forEachIndexed { i, g ->
                if (i > 0) HorizontalDivider(color = Tempo.Line)
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 64.dp)
                        // Wide Settings: the open page's row is lit, so it's clear which page is beside the menu.
                        .then(if (g == selected) Modifier.background(Tempo.CardHigh) else Modifier)
                        .clickable { onOpen(g) }.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(Tempo.CardHigh), contentAlignment = Alignment.Center) {
                        Icon(g.icon(), null, tint = Tempo.Orange, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(g.title(greek), style = MaterialTheme.typography.bodyLarge)
                        Text(g.sub(greek), style = MaterialTheme.typography.bodyMedium, color = Tempo.Muted, maxLines = 2)
                    }
                    Icon(Icons.Filled.KeyboardArrowRight, null, tint = Tempo.Muted)
                }
            }
        }
    }
    // Help: the welcome cards and the update notes, any time.
    PremiumCard(modifier = Modifier.fillMaxWidth()) {
        Column {
            HelpRow(Icons.Filled.Info, tr("What Vektor can do", "Τι μπορεί να κάνει το Vektor"), tr("A quick tour with examples to try", "Μια γρήγορη ξενάγηση με παραδείγματα"), onWelcome)
            HorizontalDivider(color = Tempo.Line)
            HelpRow(Icons.Filled.Star, tr("What's new", "Τι νέο υπάρχει"), tr("Recent updates", "Πρόσφατες ενημερώσεις"), onWhatsNew)
        }
    }
}

@Composable
private fun HelpRow(icon: ImageVector, title: String, sub: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick).padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, null, tint = Tempo.Muted, modifier = Modifier.size(22.dp).padding(1.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(sub, style = MaterialTheme.typography.bodyMedium, color = Tempo.Muted, maxLines = 2)
        }
        Icon(Icons.Filled.KeyboardArrowRight, null, tint = Tempo.Muted)
    }
}

private val PhoneOkBg = Color(0xFF17221A)
private val PhoneOkLine = Color(0xFF2C4431)
private val PhoneWarnBg = Color(0xFF2A2112)
private val PhoneWarnLine = Color(0xFF4D3B1C)

private fun SettingsPage.icon(): ImageVector = when (this) {
    SettingsPage.VOICE -> Icons.Filled.Face
    SettingsPage.HOME -> Icons.Filled.Home
    SettingsPage.REMINDERS -> Icons.Filled.Notifications
    SettingsPage.DAY -> Icons.Filled.DateRange
    SettingsPage.MODES -> Icons.Filled.Place
    SettingsPage.PRIVACY -> Icons.Filled.Lock
    SettingsPage.MENU, SettingsPage.PHONE -> Icons.Filled.Settings
}
