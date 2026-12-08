package com.tempo.planner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tempo.planner.core.AddKind

private fun AddKind.icon(): ImageVector = when (this) {
    AddKind.APPOINTMENT -> Icons.Filled.DateRange
    AddKind.TASK -> Icons.Filled.Check
    AddKind.PROMISE -> Icons.Filled.ThumbUp
    AddKind.BIRTHDAY -> Icons.Filled.Star
    AddKind.SHOPPING -> Icons.Filled.ShoppingCart
    AddKind.NOTE -> Icons.Filled.Edit
}

/**
 * The "+" sheet: six things to add by hand, two per row, and a link to type a sentence instead.
 * [compact]: the cover screen, where it fills the screen and has its own close button.
 */
@Composable
fun AddMenuContent(compact: Boolean, onPick: (AddKind) -> Unit, onSentence: () -> Unit, onClose: () -> Unit) {
    val greek = UiLang.greek
    Column(
        Modifier.fillMaxWidth().navigationBarsPadding().verticalScroll(rememberScrollState())
            .padding(start = if (compact) 12.dp else 20.dp, end = if (compact) 12.dp else 20.dp, bottom = 16.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("Add…", "Προσθήκη…"), style = MaterialTheme.typography.headlineSmall, color = Tempo.Paper, modifier = Modifier.weight(1f))
            if (compact) IconButton(onClick = onClose) { Icon(Icons.Filled.Close, tr("Close", "Κλείσιμο"), tint = Tempo.Muted) }
        }
        AddKind.values().toList().chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 10.dp)) {
                row.forEach { k -> AddChoice(k, greek, compact, Modifier.weight(1f)) { onPick(k) } }
            }
        }
        TextButton(onClick = onSentence, modifier = Modifier.align(Alignment.CenterHorizontally)) {
            Text(
                tr("Or type a sentence, like “Lunch with Eleni tomorrow 13:30”", "Ή γράψτε μια πρόταση, π.χ. «Μεσημεριανό με την Ελένη αύριο 13:30»"),
                style = MaterialTheme.typography.bodyMedium, color = Tempo.Orange,
            )
        }
    }
}

@Composable
private fun AddChoice(k: AddKind, greek: Boolean, compact: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier.heightIn(min = if (compact) 64.dp else 92.dp).clip(shape).background(Tempo.CardHigh).border(1.dp, Tempo.Line, shape)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = if (compact) 10.dp else 14.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(k.icon(), null, tint = Tempo.Orange, modifier = Modifier.size(if (compact) 18.dp else 22.dp))
        Text(k.label(greek), style = MaterialTheme.typography.titleSmall, color = Tempo.Paper, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (!compact) Text(k.sub(greek), style = MaterialTheme.typography.bodySmall, color = Tempo.Muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
