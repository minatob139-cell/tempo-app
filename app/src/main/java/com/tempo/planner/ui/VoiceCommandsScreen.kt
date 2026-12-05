package com.tempo.planner.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tempo.planner.core.VoiceCommands

/**
 * Everything you can say to Vektor, grouped, in English or Greek (follows the listening language,
 * with a switch at the top). Tap an example to hear it; questions also have "Ask" to try them at once.
 */
@Composable
fun VoiceCommandsScreen(vm: MainViewModel, compact: Boolean, startGreek: Boolean = vm.language == "el") {
    var greek by remember { mutableStateOf(startGreek) }
    val pad = if (compact) 12.dp else 20.dp
    Column(Modifier.fillMaxSize().safeDrawingPadding()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp)) {
            IconButton(onClick = { vm.back() }, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.ArrowBack, if (greek) "Πίσω" else "Back") }
            Text(
                if (greek) "Φωνητικές εντολές" else "Voice commands",
                style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            PillChip("EN", !greek, compact) { greek = false }
            Spacer(Modifier.width(6.dp))
            PillChip("ΕΛ", greek, compact) { greek = true }
            Spacer(Modifier.width(8.dp))
        }
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(horizontal = pad).padding(top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            if (!compact) {
                Text(
                    if (greek) "Πατήστε ένα παράδειγμα για να το ακούσετε. Στις ερωτήσεις, το «Ρώτα» τη στέλνει αμέσως. Πείτε «βοήθεια» για να ανοίξει αυτή η λίστα."
                    else "Tap an example to hear it. For questions, Ask tries it right away. Say “help” to open this list.",
                    style = MaterialTheme.typography.bodyMedium, color = Tempo.Muted, modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
            VoiceCommands.groups.forEach { g ->
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(g.title(greek).uppercase(), style = MaterialTheme.typography.labelSmall, color = Tempo.Orange, modifier = Modifier.padding(start = 4.dp))
                    PremiumCard(modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                            if (!compact) {
                                Text(g.hint(greek), style = MaterialTheme.typography.bodySmall, color = Tempo.Muted, modifier = Modifier.padding(bottom = 4.dp))
                            }
                            g.examples.forEachIndexed { i, ex ->
                                if (i > 0) HorizontalDivider(color = Tempo.Line)
                                ExampleRow(
                                    text = ex.text(greek), note = ex.note(greek), canAsk = ex.check.safeToTry, greek = greek,
                                    onHear = { vm.speakExample(ex.text(greek), greek) },
                                    onAsk = { vm.tryExample(ex.text(greek)) },
                                )
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ExampleRow(text: String, note: String?, canAsk: Boolean, greek: Boolean, onHear: () -> Unit, onAsk: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(onClick = onHear).padding(vertical = 8.dp),
    ) {
        Icon(Icons.Filled.PlayArrow, null, tint = Tempo.Muted, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text("“$text”", style = MaterialTheme.typography.bodyLarge, color = Tempo.Paper)
            if (note != null) Text(note, style = MaterialTheme.typography.bodySmall, color = Tempo.Muted)
        }
        if (canAsk) {
            Spacer(Modifier.width(8.dp))
            OutlinedButton(
                onClick = onAsk,
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, Tempo.Orange),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Tempo.Orange),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                modifier = Modifier.height(36.dp),
            ) { Text(if (greek) "Ρώτα" else "Ask", maxLines = 1) }
        }
    }
}
