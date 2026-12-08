package com.tempo.planner.ui

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tempo.planner.core.Headline
import com.tempo.planner.core.NewsParser
import com.tempo.planner.core.NewsTopic

/** Headlines under the briefing, grouped Economy / World. Tap a title to read it in the browser. */
@Composable
fun NewsCard(news: List<Headline>, loading: Boolean, greek: Boolean) {
    if (loading) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = Tempo.Muted)
            Spacer(Modifier.width(10.dp))
            Text(if (greek) "Φέρνω τους τίτλους ειδήσεων…" else "Getting the headlines…", style = MaterialTheme.typography.bodyMedium, color = Tempo.Muted)
        }
        return
    }
    if (news.isEmpty()) return
    val ctx = LocalContext.current
    NewsTopic.values().forEach { topic ->
        val list = news.filter { it.topic == topic }
        if (list.isEmpty()) return@forEach
        PremiumCard(modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.padding(vertical = 6.dp)) {
                Text(
                    (if (greek) "ΕΙΔΗΣΕΙΣ · " else "HEADLINES · ") + (if (greek) topic.labelEl else topic.label).caps(),
                    style = MaterialTheme.typography.labelSmall, color = Tempo.Muted,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 4.dp),
                )
                list.forEach { h ->
                    Column(
                        Modifier.fillMaxWidth()
                            .clickable(enabled = h.link != null) { h.link?.let { openArticle(ctx, it) } }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text(h.title, style = MaterialTheme.typography.bodyLarge, maxLines = 3, overflow = TextOverflow.Ellipsis)
                        Text(h.source + if (h.link != null) "  ↗" else "", style = MaterialTheme.typography.labelMedium, color = Tempo.Cyan)
                    }
                }
            }
        }
    }
}

/** Opens the article in the phone's browser. Only https links are ever opened. */
internal fun openArticle(ctx: Context, link: String) {
    val safe = NewsParser.cleanLink(link) ?: return
    val i = Intent(Intent.ACTION_VIEW, Uri.parse(safe))
        .addCategory(Intent.CATEGORY_BROWSABLE)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    try {
        ctx.startActivity(i)
    } catch (_: ActivityNotFoundException) {
    }
}
