package com.tempo.planner.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.tempo.planner.core.SeriesScope

/** "Just this one, or all of them?" for a repeat being deleted or changed (swipe, or the form's Delete / Save). */
@Composable
fun SeriesScopeDialog(q: ScopeQuestion, greek: Boolean, onPick: (SeriesScope?) -> Unit) {
    Dialog(onDismissRequest = { onPick(null) }) {
        SeriesScopeCard(q, greek, onPick)
    }
}

/** The dialog's content, on its own so the layout checks can render it. */
@Composable
fun SeriesScopeCard(q: ScopeQuestion, greek: Boolean, onPick: (SeriesScope?) -> Unit, modifier: Modifier = Modifier) {
    Surface(modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), color = Tempo.Card) {
        Column(
            Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                when {
                    q.saving -> if (greek) "Αλλαγή επανάληψης" else "Change a repeat"
                    else -> if (greek) "Διαγραφή επανάληψης" else "Delete a repeat"
                },
                style = MaterialTheme.typography.titleLarge, color = Color.White,
            )
            Text(
                "“${q.entry.title}” " + (if (greek) "επαναλαμβάνεται. Ποια να " + (if (q.saving) "αλλάξω;" else "διαγράψω;")
                else "repeats. Which ones should " + (if (q.saving) "change?" else "go?")),
                style = MaterialTheme.typography.bodyLarge, color = Tempo.Muted, maxLines = 4, overflow = TextOverflow.Ellipsis,
            )
            val danger = !q.saving
            ScopeButton(if (greek) "Μόνο αυτό" else "Just this one", primary = true, danger = false) { onPick(SeriesScope.THIS) }
            if (q.offerFollowing) ScopeButton(if (greek) "Αυτό και τα επόμενα" else "This and following", primary = false, danger = false) { onPick(SeriesScope.FOLLOWING) }
            ScopeButton(if (greek) "Όλα" else "All of them", primary = false, danger = danger) { onPick(SeriesScope.ALL) }
            TextButton(onClick = { onPick(null) }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                Text(if (greek) "Άκυρο" else "Cancel")
            }
        }
    }
}

/** One full-width answer, at least 52 dp tall so it is easy to hit on the cover screen. */
@Composable
fun ScopeButton(label: String, primary: Boolean, danger: Boolean, onClick: () -> Unit) {
    val mod = Modifier.fillMaxWidth().heightIn(min = 52.dp)
    if (primary) {
        Button(onClick = onClick, modifier = mod) { Text(label, textAlign = TextAlign.Center, maxLines = 2) }
    } else {
        OutlinedButton(
            onClick = onClick, modifier = mod,
            colors = if (danger) ButtonDefaults.outlinedButtonColors(contentColor = Tempo.Red) else ButtonDefaults.outlinedButtonColors(),
        ) { Text(label, textAlign = TextAlign.Center, maxLines = 2) }
    }
}
