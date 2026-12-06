package com.tempo.planner.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.max

/**
 * A line of text with one or more buttons at its end, used for permission and status rows.
 *
 * The buttons always keep their natural width, so a label such as "Allow" never wraps letter
 * by letter. The text takes the space that is left; when that would be narrower than
 * [minTextWidth] (large font sizes, the cover screen), the buttons move below the text,
 * aligned to the end.
 */
@Composable
fun ActionRow(
    modifier: Modifier = Modifier,
    minTextWidth: Dp = 100.dp,
    gap: Dp = 8.dp,
    text: @Composable () -> Unit,
    actions: @Composable RowScope.() -> Unit,
) {
    val actionRow: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp), content = actions)
    }
    Layout(
        contents = listOf(text, actionRow),
        modifier = modifier,
    ) { (textParts, actionParts), c ->
        val width = if (c.hasBoundedWidth) c.maxWidth else Constraints.Infinity
        val action = actionParts.firstOrNull()?.measure(Constraints(maxWidth = width))
        val aw = action?.width ?: 0
        val gapPx = if (action != null && aw > 0) gap.roundToPx() else 0
        val sideBySide = width == Constraints.Infinity || width - aw - gapPx >= minTextWidth.roundToPx()
        val textWidth = if (sideBySide && width != Constraints.Infinity) width - aw - gapPx else width
        val texts = textParts.map { it.measure(Constraints(maxWidth = textWidth)) }
        val th = texts.maxOfOrNull { it.height } ?: 0
        val tw = texts.maxOfOrNull { it.width } ?: 0
        val ah = action?.height ?: 0
        val layoutWidth = if (width == Constraints.Infinity) tw + gapPx + aw else width
        if (sideBySide) {
            val h = max(max(th, ah), c.minHeight)
            layout(layoutWidth, h) {
                texts.forEach { it.place(0, (h - it.height) / 2) }
                action?.place(layoutWidth - aw, (h - ah) / 2)
            }
        } else {
            val h = max(th + ah, c.minHeight)
            layout(layoutWidth, h) {
                texts.forEach { it.place(0, 0) }
                action?.place(layoutWidth - aw, th)
            }
        }
    }
}
