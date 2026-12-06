@file:OptIn(
    androidx.compose.material3.ExperimentalMaterial3Api::class,
    androidx.compose.foundation.layout.ExperimentalLayoutApi::class,
)

package com.tempo.planner.ui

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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.tempo.planner.core.NewsSources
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
private const val VOICE_DOWNLOAD_HELP =
    "To add voices: tap Get voices. Choose Speech Services by Google as the preferred engine, tap ⚙ next to it, " +
        "then Install voice data, pick English or Ελληνικά and download. Come back here and the new voices are listed."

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
    Column(Modifier.fillMaxSize().ambientGlow().safeDrawingPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp)) {
            IconButton(onClick = { vm.screen = Screen.HOME }, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.ArrowBack, "Back") }
            Text("Settings", style = MaterialTheme.typography.titleLarge)
        }
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = pad).padding(top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            DeckSettings(vm)

            Section("Assistant") {
                NavRow("Voice commands", "Everything you can say, in English and Greek. Or just say “help”.") { vm.openVoiceHelp(Screen.SETTINGS) }
                RowDivider()
                SwitchRow("Auto-save clear commands", "A spoken date and time with nothing unclear is saved at once, with Undo.", vm.autoSave, vm::changeAutoSave)
                RowDivider()
                SwitchRow("Talk back", "Vektor reads back what it understood, asks follow-up questions and answers you.", vm.readBack, vm::changeReadBack)
                RowDivider()
                Label("Listening language")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PillChip("English", vm.language == "en", compact) { vm.changeLanguage("en") }
                    PillChip("Ελληνικά", vm.language == "el", compact) { vm.changeLanguage("el") }
                }
            }

            VoiceSection(vm, compact, voiceUi) { pickVoiceGreek = it }

            Section("Reminders") {
                SwitchRow(
                    "Notify when it starts", "A “Starting now” notification for every appointment, in addition to the reminders you choose.",
                    vm.notifyAtStart, vm::changeNotifyAtStart,
                )
                RowDivider()
                SwitchRow(
                    "Never late", "Reminders are set like alarm-clock alarms, so Android never holds them back while the phone sleeps. The phone shows an alarm icon while one is waiting.",
                    vm.alarmClockTiming, vm::changeAlarmClockTiming,
                )
                RowDivider()
                Label("Default reminder before appointments")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(-1 to "None", 0 to "At start", 5 to "5 min", 10 to "10 min", 15 to "15 min", 30 to "30 min", 60 to "1 h").forEach { (m, l) ->
                        PillChip(l, vm.defaultReminder == m, compact) { vm.changeDefaultReminder(m) }
                    }
                }
                RowDivider()
                Label("When a task says “remind me”")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(LocalTime.of(8, 0), LocalTime.of(9, 0), LocalTime.of(10, 0), LocalTime.of(12, 0)).forEach { t ->
                        PillChip(t.format(HHMM), vm.taskReminderTime == t, compact) { vm.changeTaskReminderTime(t) }
                    }
                }
            }

            AlertSoundsSettings()

            Section("Morning briefing") {
                SwitchRow(
                    "Daily briefing", "A notification with today's plan. Tap it and Vektor reads your day.",
                    vm.briefingEnabled,
                ) { vm.changeBriefing(it) }
                if (vm.briefingEnabled) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        val presets = listOf(LocalTime.of(6, 30), LocalTime.of(7, 0), LocalTime.of(7, 30), LocalTime.of(8, 0), LocalTime.of(8, 30))
                        presets.forEach { t -> PillChip(t.format(HHMM), vm.briefingTime == t, compact) { vm.changeBriefing(true, t) } }
                        PillChip(if (vm.briefingTime !in presets) vm.briefingTime.format(HHMM) else "Other…", vm.briefingTime !in presets, compact) { pickBriefing = true }
                    }
                }
            }

            Section("News in the briefing") {
                SwitchRow(
                    "Top headlines", "3 economy and 3 world headlines with your morning briefing. Tap one to read it in your browser.",
                    vm.newsEnabled, vm::changeNews,
                )
                if (vm.newsEnabled) {
                    RowDivider()
                    SwitchRow("Read headlines aloud", "Vektor reads them after your schedule when you tap the briefing.", vm.newsSpeak, vm::changeNewsSpeak)
                }
                RowDivider()
                Hint(
                    "Privacy: this is the only thing Vektor does online. Once a morning it downloads public headline titles from " +
                        NewsSources.outletNames.joinToString(", ") +
                        " over a secure (HTTPS) connection. It sends nothing about you or your schedule, uses no account, cookies or ads, " +
                        "and downloads text only, never apps or code. Turn this off and Vektor never goes online.",
                )
            }

            ExtrasSettings(vm, compact)

            PrivacyBackupSettings(vm)

            SmartModesSettings(compact)

            Section("Layout") {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("auto" to "Automatic", "compact" to "Cover style", "full" to "Full").forEach { (m, l) ->
                        PillChip(l, vm.layoutMode == m, compact) { vm.changeLayout(m) }
                    }
                }
                Hint("Automatic uses the compact layout when folded and the full one when unfolded.")
            }

            Section("Messages") {
                Hint("Messages go out as SMS. WhatsApp and Viber are off unless you turn them on here.")
                RowDivider()
                SwitchRow(
                    "WhatsApp", "“WhatsApp Maria …” opens WhatsApp itself (never a browser) with the text ready; you press send there.",
                    vm.whatsappEnabled, vm::changeWhatsapp,
                )
                RowDivider()
                SwitchRow("Viber", "“Viber Maria …” opens Viber with the text ready; you pick the person and press send.", vm.viberEnabled, vm::changeViber)
            }

            Section("Phone setup") {
                StatusRow("Notifications allowed", status.notifications, "Allow", onFixNotifications)
                StatusRow("Exact alarm timing", status.exactAlarms, "Allow", onFixExact)
                StatusRow("Battery: unrestricted", status.battery, "Fix", onFixBattery)
                StatusRow("Microphone", status.microphone, "Allow", onFixMic)
                StatusRow("Speech recognition", status.speech, null, null)
                Hint("Voice: the phone's speech service (usually Google's) turns speech into text and may send the audio to its provider. Offline speech packs keep it on the phone. Your schedule itself never leaves the phone.")
                RowDivider()
                Label("Test a real reminder")
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { vm.testReminder(10) }, modifier = Modifier.weight(1f).height(48.dp)) { Text("In 10 s") }
                    OutlinedButton(onClick = { vm.testReminder(60) }, modifier = Modifier.weight(1f).height(48.dp)) { Text("In 1 min") }
                }
            }

            if (SHOW_WIDGET_HELP) CoverScreenHelp()

            Text(
                com.tempo.planner.core.Privacy.speechNote(greek = false),
                style = MaterialTheme.typography.labelMedium, color = Tempo.Muted,
            )
        }
    }
    if (pickBriefing) {
        val st = rememberTimePickerState(vm.briefingTime.hour, vm.briefingTime.minute, true)
        AlertDialog(
            onDismissRequest = { pickBriefing = false },
            confirmButton = { TextButton(onClick = { vm.changeBriefing(true, LocalTime.of(st.hour, st.minute)); pickBriefing = false }) { Text("OK") } },
            dismissButton = { TextButton(onClick = { pickBriefing = false }) { Text("Cancel") } },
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
    Section("Voice") {
        VoiceRow("English voice", chosenLabel(v.englishVoice, english, ui), enabled = ui.loaded) { onPick(false) }
        RowDivider()
        VoiceRow("Greek voice", if (noGreek) "None on this phone yet" else chosenLabel(v.greekVoice, greek, ui), enabled = ui.loaded) { onPick(true) }
        if (noGreek) Hint(VOICE_DOWNLOAD_HELP, warn = true)
        RowDivider()
        SliderRow(
            "Speed", Voices.describe(v.rate, VoiceSettings.DEFAULT_RATE, "Slower", "Faster"),
            v.rate, VoiceSettings.MIN_RATE..VoiceSettings.MAX_RATE,
        ) { vm.changeVoice(v.copy(rate = it)) }
        SliderRow(
            "Pitch", Voices.describe(v.pitch, VoiceSettings.DEFAULT_PITCH, "Lower", "Higher"),
            v.pitch, VoiceSettings.MIN_PITCH..VoiceSettings.MAX_PITCH,
        ) { vm.changeVoice(v.copy(pitch = it)) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 4.dp)) {
            FilledTonalButton(onClick = { ui.onPreview(false, v.englishVoice, v.rate, v.pitch) }) {
                Icon(Icons.Filled.PlayArrow, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Preview English")
            }
            FilledTonalButton(onClick = { ui.onPreview(true, v.greekVoice, v.rate, v.pitch) }, enabled = !noGreek) {
                Icon(Icons.Filled.PlayArrow, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Preview Greek")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            val isDefault = v.rate == VoiceSettings.DEFAULT_RATE && v.pitch == VoiceSettings.DEFAULT_PITCH
            TextButton(onClick = { vm.changeVoice(v.copy(rate = VoiceSettings.DEFAULT_RATE, pitch = VoiceSettings.DEFAULT_PITCH)) }, enabled = !isDefault) {
                Text("Reset speed & pitch")
            }
            TextButton(onClick = ui.onOpenSpeechSettings) { Text("Get voices") }
        }
        Hint("Uses your phone's free built-in voices" + (ui.engineName?.let { " ($it)" } ?: "") + ". Voices marked “Works offline” need no internet.")
    }
}

private fun chosenLabel(name: String?, list: List<VoiceOption>, ui: VoiceUi): String {
    if (!ui.loaded) return "Loading voices…"
    if (name == null) return "Phone default"
    val v = list.firstOrNull { it.name == name && it.installed } ?: return "Phone default (chosen voice not found)"
    return Voices.labels(list)[v.name] ?: v.name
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
    val labels = remember(list) { Voices.labels(list) }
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
        title = { Text(if (greek) "Greek voice" else "English voice") },
        text = {
            Column {
                if (showHelp) Hint(VOICE_DOWNLOAD_HELP, warn = true, modifier = Modifier.padding(bottom = 8.dp))
                LazyColumn(Modifier.heightIn(max = 420.dp)) {
                    item {
                        PickerRow("Phone default", "The engine's standard voice", selected = current == null || list.none { it.name == current && it.installed }, enabled = true) { choose(null) }
                    }
                    items(list, key = { it.name }) { o ->
                        PickerRow(labels[o.name] ?: o.name, Voices.details(o), selected = o.name == current && o.installed, enabled = o.installed) {
                            if (o.installed) choose(o.name) else showHelp = true
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("Done") } },
        dismissButton = { TextButton(onClick = { ui.onOpenSpeechSettings() }) { Text("Get voices") } },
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
    Section("Cover screen & widget") {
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

@Composable
private fun Section(title: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title.uppercase(), style = MaterialTheme.typography.labelSmall, color = Tempo.Cyan, modifier = Modifier.padding(start = 4.dp))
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
