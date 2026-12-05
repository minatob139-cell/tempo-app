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

/** "Promises" beside Day / Week / Month, with an orange count of open promises. */
@Composable
fun PromisesButton(open: Int, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        contentPadding = PaddingValues(start = 14.dp, end = if (open > 0) 10.dp else 14.dp),
        border = BorderStroke(1.dp, Tempo.Line),
        modifier = Modifier.height(40.dp),
    ) {
        Text("Promises", color = Tempo.Paper, maxLines = 1, softWrap = false)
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

