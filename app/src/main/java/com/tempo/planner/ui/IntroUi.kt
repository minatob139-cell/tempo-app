package com.tempo.planner.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Done
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.tempo.planner.core.Intro
import com.tempo.planner.core.IntroCard
import com.tempo.planner.core.IntroIcon
import com.tempo.planner.core.IntroKind
import com.tempo.planner.core.ReleaseNotes
import kotlinx.coroutines.launch

/**
 * The welcome cards (swipe through, Skip any time) or the "What's new" card, drawn over everything.
 * Text follows the app language; tapping an example says it aloud.
 */
@Composable
fun IntroOverlay(
    state: IntroState,
    compact: Boolean,
    onHear: (text: String, greek: Boolean) -> Unit,
    onClose: () -> Unit,
    onToWelcome: () -> Unit,
    startPage: Int = 0,
) {
    Surface(Modifier.fillMaxSize(), color = Tempo.Ink) {
        Box(Modifier.fillMaxSize().ambientGlow().safeDrawingPadding()) {
            when (state.kind) {
                IntroKind.WELCOME -> WelcomePager(compact, state.fromSettings, onHear, onClose, startPage)
                IntroKind.WHATS_NEW -> WhatsNewCard(compact, state.notes, state.fromSettings, onClose, onToWelcome)
            }
        }
    }
}

@Composable
private fun WelcomePager(compact: Boolean, fromSettings: Boolean, onHear: (String, Boolean) -> Unit, onClose: () -> Unit, startPage: Int) {
    val cards = Intro.welcome
    val pager = rememberPagerState(initialPage = startPage) { cards.size }
    val scope = rememberCoroutineScope()
    val last = pager.currentPage == cards.lastIndex
    val pad = if (compact) 14.dp else 24.dp
    Column(Modifier.fillMaxSize()) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().padding(start = pad, end = 4.dp, top = 4.dp)) {
            Text(
                (if (fromSettings) tr("What Vektor can do", "Τι μπορεί να κάνει το Vektor") else tr("Welcome to Vektor", "Καλώς ήρθατε στο Vektor")).caps(),
                style = MaterialTheme.typography.labelSmall, color = Tempo.Orange, maxLines = 1, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onClose, modifier = Modifier.heightIn(min = 48.dp)) {
                Text(if (fromSettings) tr("Close", "Κλείσιμο") else tr("Skip", "Παράλειψη"), color = Tempo.Muted, maxLines = 1)
            }
        }
        HorizontalPager(state = pager, modifier = Modifier.weight(1f).fillMaxWidth()) { i ->
            WelcomePage(cards[i], compact, pad, onHear)
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.fillMaxWidth().padding(horizontal = pad, vertical = if (compact) 6.dp else 16.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                cards.indices.forEach { i ->
                    val on = i == pager.currentPage
                    Box(
                        Modifier.height(8.dp).width(if (on) 22.dp else 8.dp).clip(CircleShape)
                            .background(if (on) Tempo.Orange else Tempo.Line)
                            .clickable { scope.launch { pager.animateScrollToPage(i) } },
                    )
                }
            }
            Button(
                onClick = { if (last) onClose() else scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                colors = ButtonDefaults.buttonColors(containerColor = Tempo.Orange, contentColor = Tempo.OnAccent),
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 8.dp),
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text(
                    if (!last) tr("Next", "Επόμενο") else if (fromSettings) tr("Done", "Τέλος") else tr("Get started", "Ξεκινάμε"),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun WelcomePage(card: IntroCard, compact: Boolean, pad: androidx.compose.ui.unit.Dp, onHear: (String, Boolean) -> Unit) {
    val greek = UiLang.greek
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = pad).padding(top = if (compact) 4.dp else 32.dp, bottom = 8.dp),
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 14.dp),
    ) {
        if (compact) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(card.icon.vector(), 40.dp)
                Spacer(Modifier.width(12.dp))
                Text(card.title(greek), style = MaterialTheme.typography.titleLarge, color = Tempo.Paper)
            }
        } else {
            IconBadge(card.icon.vector(), 64.dp)
            Text(card.title(greek), style = MaterialTheme.typography.headlineMedium, color = Tempo.Paper)
        }
        Text(card.body(greek), style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge, color = Tempo.Muted)
        Text(
            tr("Try saying", "Δοκιμάστε να πείτε").caps(), style = MaterialTheme.typography.labelSmall, color = Tempo.Orange,
            modifier = Modifier.padding(top = if (compact) 2.dp else 8.dp),
        )
        card.examples.forEach { ex ->
            PremiumCard(modifier = Modifier.fillMaxWidth(), onClick = { onHear(ex.text(greek), greek) }) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp)) {
                    Icon(Icons.Filled.PlayArrow, tr("Hear it", "Ακούστε το"), tint = Tempo.Orange, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(10.dp))
                    Text("“${ex.text(greek)}”", style = MaterialTheme.typography.bodyLarge, color = Tempo.Paper)
                }
            }
        }
    }
}

@Composable
private fun WhatsNewCard(compact: Boolean, notes: List<ReleaseNotes>, history: Boolean, onClose: () -> Unit, onToWelcome: () -> Unit) {
    val greek = UiLang.greek
    val pad = if (compact) 14.dp else 24.dp
    Column(Modifier.fillMaxSize()) {
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = pad).padding(top = if (compact) 10.dp else 40.dp, bottom = 8.dp),
            verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconBadge(Icons.Filled.Star, if (compact) 40.dp else 56.dp)
                Spacer(Modifier.width(14.dp))
                Text(
                    if (history || notes.isEmpty()) tr("What's new", "Τι νέο υπάρχει") else Intro.heading(notes.first().versionName, greek),
                    style = if (compact) MaterialTheme.typography.titleLarge else MaterialTheme.typography.headlineSmall, color = Tempo.Paper,
                )
            }
            notes.forEachIndexed { i, r ->
                // One version: no label needed. Several (skipped updates, or the history in Settings): label each.
                if (notes.size > 1) {
                    Text(
                        tr("Version ${r.versionName}", "Έκδοση ${r.versionName}").caps(), style = MaterialTheme.typography.labelSmall,
                        color = if (i == 0) Tempo.Orange else Tempo.Muted, modifier = Modifier.padding(top = if (compact) 4.dp else 8.dp),
                    )
                }
                PremiumCard(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        r.items(greek).forEach { line ->
                            Row {
                                Box(Modifier.padding(top = 8.dp).size(6.dp).clip(CircleShape).background(Tempo.Orange))
                                Spacer(Modifier.width(12.dp))
                                Text(line, style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge, color = Tempo.Paper)
                            }
                        }
                    }
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.fillMaxWidth().padding(horizontal = pad - 8.dp, vertical = if (compact) 6.dp else 16.dp),
        ) {
            TextButton(onClick = onToWelcome, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Text(tr("What Vektor can do", "Τι μπορεί να κάνει"), color = Tempo.Orange, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Button(
                onClick = onClose,
                colors = ButtonDefaults.buttonColors(containerColor = Tempo.Orange, contentColor = Tempo.OnAccent),
                contentPadding = PaddingValues(horizontal = 22.dp, vertical = 8.dp),
                modifier = Modifier.heightIn(min = 48.dp),
            ) { Text(if (history) tr("Close", "Κλείσιμο") else tr("Got it", "Εντάξει"), maxLines = 1) }
        }
    }
}

@Composable
private fun IconBadge(icon: ImageVector, size: androidx.compose.ui.unit.Dp) {
    Box(Modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(Tempo.CardHigh), contentAlignment = Alignment.Center) {
        Icon(icon, null, tint = Tempo.Orange, modifier = Modifier.size(size * 0.5f))
    }
}

private fun IntroIcon.vector(): ImageVector = when (this) {
    IntroIcon.VOICE -> Icons.Filled.Face
    IntroIcon.DECK -> Icons.Filled.Home
    IntroIcon.TASKS -> Icons.Filled.Done
    IntroIcon.PRIVATE -> Icons.Filled.Lock
}
