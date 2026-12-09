package com.tempo.planner.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.tempo.planner.core.WideLayout
import com.tempo.planner.core.WindowKind

/**
 * True on a big screen (Galaxy Z Fold inner screen, tablet): wide and tall enough for two panes.
 * Never true on the Flip6, folded or unfolded, in any orientation (see core/WideLayout), and never
 * when a screen is shown in its cover-style version ([compact]).
 */
@Composable
fun isWideScreen(compact: Boolean = false): Boolean {
    if (compact) return false
    val c = LocalConfiguration.current
    return WideLayout.kind(c.screenWidthDp, c.screenHeightDp, mode = "full") == WindowKind.WIDE
}

/**
 * On a wide screen, keeps [content] to a readable width in the middle of the screen.
 * On a phone it calls [content] directly, so the phone layout is exactly what it was.
 */
@Composable
fun ReadableWidth(wide: Boolean, maxWidth: Dp = WideLayout.READABLE_DP.dp, content: @Composable () -> Unit) {
    if (!wide) {
        content()
    } else {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.widthIn(max = maxWidth)) { content() }
        }
    }
}
