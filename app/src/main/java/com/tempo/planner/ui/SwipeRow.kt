package com.tempo.planner.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val ACTION_W = 72.dp

/**
 * Swipe on a card:
 * - a short swipe left opens quick actions (Done, Tomorrow, Delete); tap one, or tap the card to close;
 * - a long swipe left deletes, a long swipe right marks it done (both with Undo, as before).
 * The same actions are offered to TalkBack as custom actions.
 */
@Composable
fun SwipeActions(
    onDone: (() -> Unit)?,
    onDelete: () -> Unit,
    onMove: (() -> Unit)? = null,
    onSwiped: () -> Unit = {},
    content: @Composable () -> Unit,
) {
    val haptic = androidx.compose.ui.platform.LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val offset = remember { Animatable(0f) }
    val widthPx = remember { floatArrayOf(1f) }
    val actions = listOfNotNull(
        onDone?.let { Triple(tr("Done", "Έγινε"), Icons.Filled.Check, it) },
        onMove?.let { Triple(tr("Tomorrow", "Αύριο"), Icons.Filled.KeyboardArrowRight, it) },
        Triple(tr("Delete", "Διαγραφή"), Icons.Filled.Delete, onDelete),
    )
    val revealPx = with(density) { (ACTION_W * actions.size + 6.dp * (actions.size - 1) + 4.dp).toPx() }
    fun close() { scope.launch { offset.animateTo(0f) } }
    fun run(action: () -> Unit, long: Boolean) {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        if (long) onSwiped()
        scope.launch { offset.snapTo(0f) }
        action()
    }

    Box(
        Modifier.fillMaxWidth()
            .onSizeChanged { widthPx[0] = it.width.toFloat().coerceAtLeast(1f) }
            .semantics {
                customActions = actions.map { (label, _, act) -> CustomAccessibilityAction(label) { act(); true } }
            },
    ) {
        // Behind the card: quick actions on the right, the "Done" hint on the left.
        val x = offset.value
        if (x < 0f) {
            Row(
                Modifier.matchParentSize().padding(horizontal = 16.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.End),
            ) {
                actions.forEach { (label, icon, act) ->
                    val (bg, fg) = when (icon) {
                        Icons.Filled.Check -> Tempo.Green.copy(alpha = 0.18f) to Tempo.Green
                        Icons.Filled.Delete -> Tempo.Red.copy(alpha = 0.18f) to Tempo.Red
                        else -> Tempo.CardHigh to Tempo.Paper
                    }
                    ActionButton(label, icon, bg, fg) { run(act, long = false) }
                }
            }
        } else if (x > 0f && onDone != null) {
            Row(
                Modifier.matchParentSize().padding(horizontal = 16.dp, vertical = 4.dp).clip(RoundedCornerShape(20.dp))
                    .background(Tempo.Green.copy(alpha = 0.22f)).padding(horizontal = 20.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Check, null, tint = Tempo.Green)
                Spacer(Modifier.width(6.dp))
                Text(tr("Done", "Έγινε"), color = Tempo.Green, style = MaterialTheme.typography.labelLarge)
            }
        }
        Box(
            Modifier.offset { IntOffset(offset.value.roundToInt(), 0) }
                .pointerInput(onDone != null, actions.size) {
                    detectHorizontalDragGestures(
                        onDragEnd = {
                            val w = widthPx[0]
                            val v = offset.value
                            when {
                                v > w * 0.35f && onDone != null -> run(onDone, long = true)
                                v < -w * 0.6f -> run(onDelete, long = true)
                                v < -revealPx * 0.5f -> scope.launch { offset.animateTo(-revealPx) }
                                else -> close()
                            }
                        },
                        onDragCancel = { close() },
                    ) { change, drag ->
                        change.consume()
                        val min = -widthPx[0]
                        val max = if (onDone != null) widthPx[0] else 0f
                        scope.launch { offset.snapTo((offset.value + drag).coerceIn(min, max)) }
                    }
                },
        ) {
            content()
            // While the actions are open, a tap on the card closes them instead of opening it.
            if (offset.value != 0f) {
                Box(
                    Modifier.matchParentSize().clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { close() },
                )
            }
        }
    }
}

@Composable
private fun ActionButton(label: String, icon: ImageVector, bg: Color, fg: Color, onClick: () -> Unit) {
    Column(
        Modifier.width(ACTION_W).fillMaxHeight().clip(RoundedCornerShape(16.dp)).background(bg).clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = fg, modifier = Modifier.size(20.dp))
        Text(label, color = fg, style = MaterialTheme.typography.labelMedium, maxLines = 1)
    }
}
