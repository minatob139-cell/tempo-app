package com.tempo.planner.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tempo.planner.core.Headline

/** tr("Promises", "Υποσχέσεις") beside Day / Week / Month, with an orange count of open promises. */
@Composable
fun PromisesButton(open: Int, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        contentPadding = PaddingValues(start = 14.dp, end = if (open > 0) 10.dp else 14.dp),
        border = BorderStroke(1.dp, Tempo.Line),
        modifier = Modifier.height(40.dp),
    ) {
        Text(tr("Promises", "Υποσχέσεις"), color = Tempo.Paper, maxLines = 1, softWrap = false)
        if (open > 0) {
            Spacer(Modifier.width(6.dp))
            Box(Modifier.clip(RoundedCornerShape(50)).background(Tempo.Orange).padding(horizontal = 6.dp)) {
                Text("$open", color = Tempo.OnAccent, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** The one news line on the Day view (News on only). Tapping opens the article. */
@Composable
fun HeadlineCard(h: Headline, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    PremiumCard(onClick = { h.link?.let { openArticle(ctx, it) } }, modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("NEWS", style = MaterialTheme.typography.labelSmall, color = Tempo.Orange)
            Text(h.title, style = MaterialTheme.typography.titleMedium, color = Tempo.Paper, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(h.source + if (h.link != null) "  ↗" else "", style = MaterialTheme.typography.labelMedium, color = Tempo.Muted, maxLines = 1)
        }
    }
}


private val EXAMPLES_EN = listOf("Lunch with Nikos tomorrow at 1 pm", "Remind me to call the bank tomorrow", "Meeting with the sales team on Friday at 11")
private val EXAMPLES_EL = listOf("Ραντεβού με τη Μαρία την Παρασκευή στις 6 το απόγευμα", "Θύμισέ μου να πάρω την τράπεζα αύριο", "Μεσημεριανό με τον Νίκο αύριο στη 1")

/**
 * A day with nothing on it: a friendly card instead of two grey hints. Each example opens
 * Quick add with that sentence filled in, so the person can change it before saving.
 */
@Composable
fun EmptyDayCard(isToday: Boolean, greek: Boolean, modifier: Modifier = Modifier, onTry: (String) -> Unit) {
    PremiumCard(modifier = modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 18.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(if (isToday) tr("Nothing planned today", "Τίποτα για σήμερα") else tr("Nothing planned", "Τίποτα προγραμματισμένο"), style = MaterialTheme.typography.headlineSmall, color = Tempo.Paper)
            Text(tr("A free day. Tap the mic and say something like:", "Ελεύθερη μέρα. Πατήστε το μικρόφωνο και πείτε κάτι σαν:"), style = MaterialTheme.typography.bodyMedium, color = Tempo.Muted)
            val examples = if (greek) EXAMPLES_EL else EXAMPLES_EN.take(2) + EXAMPLES_EL.first()
            examples.forEach { ex ->
                OutlinedButton(
                    onClick = { onTry(ex) },
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, Tempo.Line),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 10.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("“$ex”", color = Tempo.Paper, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.fillMaxWidth())
                }
            }
            Text(tr("Or tap one to start from it.", "Ή πατήστε ένα για να ξεκινήσετε από αυτό."), style = MaterialTheme.typography.labelMedium, color = Tempo.Muted)
        }
    }
}
