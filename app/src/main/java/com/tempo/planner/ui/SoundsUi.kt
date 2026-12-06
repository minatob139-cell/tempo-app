package com.tempo.planner.ui

import android.app.Activity
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tempo.planner.core.AlertKind
import com.tempo.planner.core.AlertSounds
import com.tempo.planner.core.SoundChoice
import com.tempo.planner.core.VektorTones
import com.tempo.planner.data.AlertSoundStore

// =====================================================================
// Settings: a sound for each kind of alert
// =====================================================================

@Composable
fun AlertSoundsSettings(greek: Boolean = false) {
    val ctx = LocalContext.current
    val chosen = remember { mutableStateMapOf<AlertKind, SoundChoice>().apply { AlertKind.entries.forEach { put(it, AlertSoundStore.choice(ctx, it)) } } }
    var picking by remember { mutableStateOf<AlertKind?>(null) }
    DisposableEffect(Unit) { onDispose { AlertSoundStore.stopPreview() } }

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            (if (greek) "Ήχοι ειδοποιήσεων" else "Alert sounds").uppercase(),
            style = MaterialTheme.typography.labelSmall, color = Tempo.Cyan, modifier = Modifier.padding(start = 4.dp),
        )
        PremiumCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    if (greek) "Κάθε είδος ειδοποίησης μπορεί να ακούγεται διαφορετικά, για να ξέρετε τι είναι χωρίς να κοιτάξετε."
                    else "Give each kind of alert its own sound, so you know what it is without looking.",
                    style = MaterialTheme.typography.bodyMedium, color = Tempo.Muted, modifier = Modifier.padding(bottom = 4.dp),
                )
                AlertKind.entries.forEachIndexed { i, kind ->
                    if (i > 0) HorizontalDivider(color = Tempo.Line)
                    SoundRow(kind, chosen.getValue(kind), greek, onPreview = { AlertSoundStore.preview(ctx, chosen.getValue(kind)) }) { picking = kind }
                }
                HorizontalDivider(color = Tempo.Line, modifier = Modifier.padding(vertical = 4.dp))
                Text(
                    if (greek) "Η αθόρυβη λειτουργία εξακολουθεί να σιγάζει τις υπενθυμίσεις. Δόνηση και σημασία αλλάζουν στις ρυθμίσεις ειδοποιήσεων του Android."
                    else "Quiet mode still silences reminders. Vibration and importance are in Android's notification settings.",
                    style = MaterialTheme.typography.bodySmall, color = Tempo.Muted,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    val allDefault = AlertKind.entries.all { chosen[it] == AlertSounds.defaultFor(it) }
                    TextButton(
                        onClick = {
                            AlertSoundStore.resetAll(ctx)
                            AlertKind.entries.forEach { chosen[it] = AlertSounds.defaultFor(it) }
                        },
                        enabled = !allDefault,
                    ) { Text(if (greek) "Επαναφορά" else "Reset to defaults") }
                    TextButton(onClick = {
                        runCatching {
                            ctx.startActivity(
                                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                            )
                        }
                    }) { Text(if (greek) "Ρυθμίσεις Android" else "Android settings") }
                }
            }
        }
    }

    picking?.let { kind ->
        SoundPicker(
            kind = kind, current = chosen.getValue(kind), greek = greek,
            onPreview = { AlertSoundStore.preview(ctx, it) },
            onDone = { choice ->
                AlertSoundStore.stopPreview()
                if (choice != null) {
                    AlertSoundStore.setChoice(ctx, kind, choice)
                    chosen[kind] = choice
                }
                picking = null
            },
        )
    }
}

/** The card on its own, padded like Settings (used by the layout screenshots). */
@Composable
internal fun AlertSoundsPage(compact: Boolean) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = if (compact) 12.dp else 20.dp, vertical = 16.dp)) {
        AlertSoundsSettings()
    }
}

@Composable
private fun SoundRow(kind: AlertKind, choice: SoundChoice, greek: Boolean, onPreview: () -> Unit, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable(onClick = onClick).padding(vertical = 4.dp),
    ) {
        Column(Modifier.weight(1f).padding(end = 8.dp)) {
            Text(kind.label(greek), style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                choice.label(greek), style = MaterialTheme.typography.bodyMedium,
                color = if (choice == SoundChoice.Silent) Tempo.Muted else Tempo.Orange, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        IconButton(onClick = onPreview, enabled = choice != SoundChoice.Silent, modifier = Modifier.size(44.dp)) {
            Icon(Icons.Filled.PlayArrow, if (greek) "Ακρόαση" else "Play", tint = if (choice != SoundChoice.Silent) Tempo.Paper else Tempo.Line)
        }
        Icon(Icons.Filled.KeyboardArrowRight, null, tint = Tempo.Muted)
    }
}

/**
 * Pick a sound for one kind of alert. Tapping a sound plays it; Done saves it.
 * [onDone] gets null when the picker was cancelled.
 */
@Composable
internal fun SoundPicker(
    kind: AlertKind,
    current: SoundChoice,
    greek: Boolean,
    onPreview: (SoundChoice) -> Unit,
    onDone: (SoundChoice?) -> Unit,
) {
    val ctx = LocalContext.current
    var pick by remember { mutableStateOf(current) }
    // The phone sound shown in the list: the one picked now, or the one saved before.
    var phone by remember { mutableStateOf(current as? SoundChoice.Phone) }
    fun choose(c: SoundChoice) {
        pick = c
        onPreview(c)
    }
    val phonePicker = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
        if (r.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        @Suppress("DEPRECATION")
        val uri: Uri? = if (Build.VERSION.SDK_INT >= 33) r.data?.getParcelableExtra(RingtoneManager.EXTRA_RINGTONE_PICKED_URI, Uri::class.java)
        else r.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        if (uri != null) {
            val c = SoundChoice.Phone(uri.toString(), AlertSoundStore.titleOf(ctx, uri))
            phone = c
            choose(c)
        }
    }

    AlertDialog(
        onDismissRequest = { onDone(null) },
        containerColor = Tempo.CardHigh,
        title = { Text(kind.label(greek)) },
        text = {
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                Text(kind.hint(greek), style = MaterialTheme.typography.bodySmall, color = Tempo.Muted, modifier = Modifier.padding(bottom = 4.dp))
                ChoiceRow(SoundChoice.PhoneDefault.label(greek), if (greek) "Ο ήχος ειδοποιήσεων του τηλεφώνου" else "The phone's notification sound", pick == SoundChoice.PhoneDefault) {
                    choose(SoundChoice.PhoneDefault)
                }
                GroupLabel(if (greek) "Ήχοι Vektor" else "Vektor sounds")
                VektorTones.all.forEach { t ->
                    val c = SoundChoice.Vektor(t)
                    val isDefault = AlertSounds.defaultFor(kind) == c
                    ChoiceRow(t.label(greek), if (isDefault) (if (greek) "Προεπιλογή για αυτό" else "Default for this alert") else null, pick == c) { choose(c) }
                }
                GroupLabel(if (greek) "Ήχοι τηλεφώνου" else "Phone sounds")
                phone?.let { p -> ChoiceRow(p.label(greek), null, pick == p) { choose(p) } }
                ChoiceRow(
                    if (greek) "Επιλογή από το τηλέφωνο…" else "Choose from the phone…",
                    if (greek) "Όλοι οι ήχοι ειδοποιήσεων του τηλεφώνου" else "All the phone's notification sounds",
                    selected = null,
                ) {
                    runCatching {
                        phonePicker.launch(
                            Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_NOTIFICATION)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, false)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, kind.label(greek))
                                .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, (pick as? SoundChoice.Phone)?.uri?.let(Uri::parse)),
                        )
                    }
                }
                HorizontalDivider(color = Tempo.Line, modifier = Modifier.padding(vertical = 4.dp))
                ChoiceRow(SoundChoice.Silent.label(greek), if (greek) "Εμφανίζεται χωρίς ήχο" else "Shows without a sound", pick == SoundChoice.Silent) {
                    choose(SoundChoice.Silent)
                }
            }
        },
        confirmButton = { TextButton(onClick = { onDone(pick) }) { Text(if (greek) "Τέλος" else "Done") } },
        dismissButton = { TextButton(onClick = { onDone(null) }) { Text(if (greek) "Άκυρο" else "Cancel") } },
    )
}

@Composable
private fun GroupLabel(text: String) =
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = Tempo.Muted, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp, start = 4.dp))

/** One choice in the picker. [selected] null = an action row (no radio button). */
@Composable
private fun ChoiceRow(title: String, sub: String?, selected: Boolean?, onClick: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onClick).padding(vertical = 2.dp),
    ) {
        if (selected != null) {
            RadioButton(selected = selected, onClick = onClick, colors = RadioButtonDefaults.colors(selectedColor = Tempo.Orange))
        } else {
            Icon(Icons.Filled.KeyboardArrowRight, null, tint = Tempo.Orange, modifier = Modifier.padding(horizontal = 12.dp).size(24.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
            sub?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = Tempo.Muted) }
        }
    }
}
