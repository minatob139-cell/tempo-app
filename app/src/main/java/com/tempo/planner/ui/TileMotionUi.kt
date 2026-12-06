package com.tempo.planner.ui

import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.setValue
import androidx.compose.material3.Text
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.currentStateAsState
import com.tempo.planner.core.TileMotion
import com.tempo.planner.core.WeatherScene
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin

// =====================================================================
// Tile motion: one quiet animation per Deck tile (see core/TileMotion)
// =====================================================================

/**
 * Seconds since the Deck appeared, for the tile scenes. Null = still (Animated tiles off in Settings,
 * Android's "Remove animations" on, or the app not in front). Read it only inside draw code, so a new
 * frame redraws the scenes without recomposing the tiles.
 */
val LocalTileClock = staticCompositionLocalOf<State<Float>?> { null }

/** Android's "Remove animations" (Settings → Accessibility) sets the animator scale to 0. */
fun systemAnimationsOff(ctx: android.content.Context): Boolean =
    runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)

/**
 * Runs the tile clock while [enabled], the system allows animation and the app is resumed, at
 * [TileMotion.FPS] frames a second. It stops entirely in the background or with the screen off.
 */
@Composable
fun ProvideTileClock(enabled: Boolean, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    val lifecycle by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val running = enabled && lifecycle.isAtLeast(Lifecycle.State.RESUMED) && !systemAnimationsOff(ctx)
    val clock = remember { mutableFloatStateOf(0f) }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        val start = System.nanoTime() - (clock.floatValue * 1e9).toLong()
        while (true) {
            clock.floatValue = (System.nanoTime() - start) / 1e9f
            delay(1000L / TileMotion.FPS)
        }
    }
    CompositionLocalProvider(LocalTileClock provides if (enabled && !systemAnimationsOff(ctx)) clock else null) { content() }
}

private val Paper = Tempo.Paper
private fun paper(a: Float) = Paper.copy(alpha = a.coerceIn(0f, 1f))
private fun orange(a: Float) = Tempo.Orange.copy(alpha = a.coerceIn(0f, 1f))

/** Stable pseudo-random 0–1 for particle [i] (same on every frame, so drops keep their lanes). */
private fun rnd(i: Int, seed: Int): Float {
    val x = sin(i * 127.1 + seed * 311.7) * 43758.5453
    return (x - floor(x)).toFloat()
}

private fun frac(v: Float) = v - floor(v)

// ---------- weather ----------
/** The weather scene in the top-right corner of the tile, behind the text. [t] = seconds (0 when still). */
fun DrawScope.weatherScene(scene: WeatherScene, t: Float, compact: Boolean) {
    val u = (if (compact) 0.85f else 1f) * density
    val cx = size.width - 34 * u
    val cy = 30 * u
    val c = Offset(cx, cy)
    when (scene) {
        WeatherScene.SUN -> {
            rotate(degrees = t / 20f * 360f, pivot = c) {
                for (i in 0 until 8) {
                    rotate(degrees = i * 45f, pivot = c) {
                        drawLine(Tempo.Orange, Offset(cx, cy + 15 * u), Offset(cx, cy + (20 + 2 * sin(t * 2 + i)) * u), 2 * u, StrokeCap.Round)
                    }
                }
            }
            drawCircle(orange(0.15f + 0.05f * sin(t * 1.5f)), 16 * u, c)
            drawCircle(Tempo.Orange, 10 * u, c)
        }
        WeatherScene.NIGHT -> {
            // Crescent: a full moon with a disc cut out of it.
            drawContext.canvas.saveLayer(androidx.compose.ui.geometry.Rect(Offset.Zero, size), androidx.compose.ui.graphics.Paint())
            drawCircle(paper(0.85f), 10 * u, c)
            drawCircle(Color.Black, 9 * u, Offset(cx + 5 * u, cy - 4 * u), blendMode = BlendMode.DstOut)
            drawContext.canvas.restore()
            listOf(-26f to -8f, -14f to 16f, 12f to 20f, -36f to 12f).forEachIndexed { i, (dx, dy) ->
                val a = 0.25f + 0.6f * max(0f, sin(t * 1.3f + i * 1.7f))
                drawRect(paper(if (t == 0f) 0.6f else a), Offset(cx + dx * u, cy + dy * u), Size(2 * u, 2 * u))
            }
        }
        WeatherScene.CLOUD -> {
            cloud(cx - 22 * u + 4 * u * sin(t * 0.5f), cy + 2 * u, 1.1f * u, 0.55f)
            cloud(cx - 48 * u + 6 * u * sin(t * 0.4f + 2), cy + 20 * u, 0.8f * u, 0.25f)
        }
        WeatherScene.RAIN, WeatherScene.STORM -> {
            cloud(cx - 22 * u + 4 * u * sin(t * 0.5f), cy + 2 * u, 1.1f * u, 0.55f)
            for (i in 0 until 9) {
                val p = frac(t * 1.4f + rnd(i, 1))
                val x = cx - 24 * u + rnd(i, 2) * 34 * u - p * 6 * u
                val y = cy + 10 * u + p * (size.height - cy - 10 * u)
                drawLine(paper(0.55f), Offset(x, y), Offset(x - 2 * u, y + 7 * u), 1.4f * u)
            }
            if (scene == WeatherScene.STORM) {
                val f = t % 4.5f
                if (t == 0f || f < 0.12f || (f > 0.22f && f < 0.3f)) {
                    if (t != 0f) drawRect(orange(0.18f))
                    val bolt = Path().apply {
                        moveTo(cx, cy + 8 * u); lineTo(cx - 6 * u, cy + 22 * u); lineTo(cx - 1 * u, cy + 22 * u)
                        lineTo(cx - 5 * u, cy + 34 * u); lineTo(cx + 5 * u, cy + 18 * u); lineTo(cx, cy + 18 * u); close()
                    }
                    drawPath(bolt, Tempo.Orange)
                }
            }
        }
        WeatherScene.SNOW -> {
            cloud(cx - 22 * u + 4 * u * sin(t * 0.5f), cy + 2 * u, 1.1f * u, 0.45f)
            for (i in 0 until 12) {
                val p = frac(t * 0.25f + rnd(i, 3))
                val x = cx - 30 * u + rnd(i, 4) * 50 * u + 5 * u * sin(t + i)
                val y = cy + 10 * u + p * (size.height - cy - 10 * u)
                drawCircle(paper(0.8f), (1.2f + rnd(i, 5)) * u, Offset(x, y))
            }
        }
        WeatherScene.WIND -> {
            for (i in 0 until 4) {
                val p = frac(t * 0.45f + i / 4f)
                val x = size.width * 0.35f + p * size.width * 0.75f
                val y = (18 + i * 14) * u
                val a = if (t == 0f) 0.45f else 0.45f * sin(p * PI.toFloat())
                val path = Path().apply {
                    moveTo(x - 34 * u, y)
                    quadraticTo(x - 12 * u, y - 6 * u, x, y)
                    arcTo(androidx.compose.ui.geometry.Rect(Offset(x - 5 * u, y - 10 * u), Size(10 * u, 10 * u)), 90f, -250f, false)
                }
                drawPath(path, paper(a), style = Stroke(1.6f * u, cap = StrokeCap.Round))
            }
        }
        WeatherScene.FOG -> {
            for (i in 0 until 4) {
                val dx = 10 * u * sin(t * 0.5f + i * 1.3f)
                val y = (18 + i * 11) * u
                drawLine(paper(0.3f), Offset(size.width * 0.5f + dx + i * 6 * u, y), Offset(size.width - 14 * u + dx - i * 4 * u, y), 3 * u, StrokeCap.Round)
            }
        }
    }
}

/** A three-bump cloud; [s] = scale in px per design unit. */
private fun DrawScope.cloud(x: Float, y: Float, s: Float, alpha: Float) {
    val col = paper(alpha)
    drawCircle(col, 9 * s, Offset(x, y))
    drawCircle(col, 11 * s, Offset(x + 10 * s, y - 7 * s))
    drawCircle(col, 8 * s, Offset(x + 22 * s, y - 2 * s))
    drawRect(col, Offset(x, y - 2 * s), Size(22 * s, 11 * s))
}

// ---------- next up ----------
/** Countdown line along the bottom of the Next tile: [left] of the last hour, with a soft glowing head. */
fun DrawScope.nextLine(left: Float, t: Float) {
    val pad = 14.dp.toPx()
    val y = size.height - 4.dp.toPx()
    val w = size.width - 2 * pad
    drawRect(orange(0.18f), Offset(pad, y), Size(w, 2.dp.toPx()))
    drawRect(Tempo.Orange, Offset(pad, y), Size(w * left, 2.dp.toPx()))
    drawCircle(orange(0.35f + 0.25f * sin(t * 3)), 4.dp.toPx(), Offset(pad + w * left, y + 1.dp.toPx()))
}

// ---------- timer ----------
/** Ring in the label row (top right) that drains with the timer, plus a dot going round once a minute. */
fun DrawScope.timerRing(left: Float, nowMillis: Long, compact: Boolean) {
    val r = (if (compact) 9.dp else 10.dp).toPx()
    val c = badgeCenter(r)
    val stroke = 2.5f.dp.toPx()
    drawCircle(orange(0.18f), r, c, style = Stroke(stroke))
    drawArc(
        Tempo.Orange, -90f, left * 360f, false, Offset(c.x - r, c.y - r), Size(2 * r, 2 * r),
        style = Stroke(stroke, cap = StrokeCap.Round),
    )
    val a = -PI / 2 + (nowMillis % 60_000L) / 60_000.0 * 2 * PI
    drawCircle(Tempo.Orange, 1.5f.dp.toPx(), Offset(c.x + cos(a).toFloat() * (r - 5.dp.toPx()), c.y + sin(a).toFloat() * (r - 5.dp.toPx())))
}

/** Centre of a small badge in the label row, top right, inside the tile's padding. */
private fun DrawScope.badgeCenter(r: Float) = Offset(size.width - 14.dp.toPx() - r, 13.dp.toPx() + 8.dp.toPx())

// ---------- idle motion: small badges in the label row ----------
/** Next up, when it's further off: a soft light sweeps across the tile every few seconds. */
fun DrawScope.nextSheen(t: Float) {
    val period = 7f
    val p = (t % period) / 1.8f
    if (t == 0f || p > 1f) return
    val w = size.width
    val x = -0.3f * w + p * 1.6f * w
    val band = 0.22f * w
    drawRect(
        Brush.horizontalGradient(
            listOf(Color.Transparent, Tempo.Orange.copy(alpha = 0.10f), Color.Transparent),
            startX = x - band, endX = x + band,
        ),
    )
}

/** Timer, none running: a small stopwatch whose hand goes round every 4 seconds. */
fun DrawScope.stopwatch(t: Float) {
    val r = 9.dp.toPx()
    val c = badgeCenter(r)
    drawCircle(paper(0.45f), r, c, style = Stroke(1.5f.dp.toPx()))
    drawLine(paper(0.45f), Offset(c.x, c.y - r), Offset(c.x, c.y - r - 3.dp.toPx()), 2.dp.toPx(), StrokeCap.Round)
    val a = -PI / 2 + (t % 4f) / 4f * 2 * PI
    drawLine(Tempo.Orange, c, Offset(c.x + cos(a).toFloat() * (r - 3.dp.toPx()), c.y + sin(a).toFloat() * (r - 3.dp.toPx())), 1.6f.dp.toPx(), StrokeCap.Round)
    drawCircle(Tempo.Orange, 1.6f.dp.toPx(), c)
}

/** Shopping: a little basket that bobs gently, with an orange item peeking out. */
fun DrawScope.basket(t: Float) {
    val r = 10.dp.toPx()
    val c = badgeCenter(r) + Offset(0f, 1.5f.dp.toPx() * sin(t * 1.6f))
    val u = density
    // Item peeking out (bobs a little more than the basket)
    drawCircle(Tempo.Orange, 3.2f * u, Offset(c.x + 3 * u, c.y - 2 * u + 1.2f * u * sin(t * 1.6f + 0.8f)))
    // Basket body
    val body = Path().apply {
        moveTo(c.x - 10 * u, c.y); lineTo(c.x + 10 * u, c.y); lineTo(c.x + 7 * u, c.y + 9 * u); lineTo(c.x - 7 * u, c.y + 9 * u); close()
    }
    drawPath(body, paper(0.55f))
    // Handle
    drawArc(paper(0.55f), 180f, 180f, false, Offset(c.x - 7 * u, c.y - 8 * u), Size(14 * u, 16 * u), style = Stroke(1.6f * u))
}

/**
 * Promises: a small ring. None open: an orange tick draws itself in now and then (all kept). Some open:
 * a dot goes round the ring (in progress).
 */
fun DrawScope.promiseRing(t: Float, anyOpen: Boolean) {
    val r = 9.dp.toPx()
    val c = badgeCenter(r)
    val u = density
    drawCircle(paper(0.35f), r, c, style = Stroke(1.5f.dp.toPx()))
    if (anyOpen) {
        val a = -PI / 2 + (t % 3f) / 3f * 2 * PI
        drawCircle(Tempo.Orange, 2.2f * u, Offset(c.x + cos(a).toFloat() * r, c.y + sin(a).toFloat() * r))
    } else {
        val cyc = t % 6f
        val p = if (t == 0f) 1f else (cyc / 0.9f).coerceIn(0f, 1f)
        val fade = if (t == 0f || cyc < 4.5f) 1f else (1f - (cyc - 4.5f) / 1.5f).coerceIn(0f, 1f)
        val a = Offset(c.x - 4 * u, c.y)
        val b = Offset(c.x - 1 * u, c.y + 3 * u)
        val e = Offset(c.x + 4.5f * u, c.y - 3.5f * u)
        val col = orange(fade)
        val first = (p * 2).coerceAtMost(1f)
        drawLine(col, a, a + (b - a) * first, 2 * u, StrokeCap.Round)
        if (p > 0.5f) drawLine(col, b, b + (e - b) * ((p - 0.5f) * 2), 2 * u, StrokeCap.Round)
    }
}

/** Birthday more than a week off: a small gift whose lid gives a little hop every few seconds. */
fun DrawScope.gift(t: Float) {
    val u = density
    val r = 10.dp.toPx()
    val c = badgeCenter(r) + Offset(0f, 2 * u)
    val cyc = t % 3.2f
    val hop = if (cyc < 0.5f) sin(cyc / 0.5f * PI.toFloat()) * 3 * u else 0f
    // Box
    drawRoundRect(paper(0.8f), Offset(c.x - 8 * u, c.y - 3 * u), Size(16 * u, 11 * u), CornerRadius(1.5f * u))
    drawRect(Tempo.Orange, Offset(c.x - 1.3f * u, c.y - 3 * u), Size(2.6f * u, 11 * u))
    // Lid with bow
    val ly = c.y - 7 * u - hop
    drawRoundRect(Paper, Offset(c.x - 9.5f * u, ly), Size(19 * u, 4 * u), CornerRadius(1.5f * u))
    drawRect(Tempo.Orange, Offset(c.x - 1.3f * u, ly), Size(2.6f * u, 4 * u))
    drawOval(Tempo.Orange, Offset(c.x - 6 * u, ly - 4 * u), Size(5.5f * u, 4 * u))
    drawOval(Tempo.Orange, Offset(c.x + 0.5f * u, ly - 4 * u), Size(5.5f * u, 4 * u))
}

// ---------- today ----------
/** A soft glow under the "now" marker of the day strip. */
fun DrawScope.nowGlow(x: Float, t: Float) {
    val y = size.height / 2
    drawCircle(orange(0.2f + 0.15f * sin(t * 2)), (8 + 2 * sin(t * 2)) * density, Offset(x, y))
}

// ---------- birthday ----------
/** A small two-tier cake in the top-right corner, with one candle whose flame flickers. */
fun DrawScope.cake(t: Float) {
    val u = density
    val cx = size.width - 30 * u
    val base = 50 * u
    // Plate
    drawLine(paper(0.35f), Offset(cx - 18 * u, base), Offset(cx + 18 * u, base), 2 * u, StrokeCap.Round)
    // Bottom tier with an orange band, top tier in orange with white icing drips
    drawRoundRect(Paper, Offset(cx - 14 * u, base - 13 * u), Size(28 * u, 12 * u), CornerRadius(3 * u))
    drawRect(orange(0.9f), Offset(cx - 14 * u, base - 8 * u), Size(28 * u, 2 * u))
    drawRoundRect(Tempo.Orange, Offset(cx - 9 * u, base - 22 * u), Size(18 * u, 9 * u), CornerRadius(3 * u))
    drawRoundRect(Paper, Offset(cx - 9 * u, base - 22 * u), Size(18 * u, 3 * u), CornerRadius(2 * u))
    listOf(-6f, -1f, 4f).forEach { dx -> drawCircle(Paper, 1.4f * u, Offset(cx + dx * u, base - 19 * u)) }
    // Candle and flame
    drawRect(paper(0.9f), Offset(cx - 1.2f * u, base - 29 * u), Size(2.4f * u, 7 * u))
    val fl = 1f + 0.12f * sin(t * 9) + 0.08f * sin(t * 13.7f)
    val fx = cx + sin(t * 5) * 0.6f * u
    drawOval(orange(0.25f + 0.1f * sin(t * 3)), Offset(fx - 4.5f * u, base - 41 * u), Size(9 * u, 12 * u))
    drawOval(Tempo.Orange, Offset(fx - 2f * fl * u, base - 30 * u - 9 * fl * u), Size(4 * fl * u, 9 * fl * u))
    drawOval(Color(0xE6FFB45A), Offset(cx - 1f * u, base - 34 * u), Size(2f * u, 4f * u))
}

/** Confetti falling slowly through the tile, on the day itself. */
fun DrawScope.confetti(t: Float) {
    val u = density
    val colors = listOf(Tempo.Orange, Paper, Tempo.OrangeSoft, Tempo.Amber)
    for (i in 0 until 14) {
        val p = frac(t * (0.12f + rnd(i, 7) * 0.1f) + rnd(i, 8))
        val x = size.width * (0.35f + 0.62f * rnd(i, 9)) + 4 * u * sin(t * 1.5f + i)
        val y = -6 * u + p * (size.height + 12 * u)
        withTransform({ rotate(t * 90f + i * 40f, Offset(x, y)) }) {
            drawRect(colors[i % colors.size].copy(alpha = 0.8f), Offset(x - 2 * u, y - 1 * u), Size(4 * u, 2.4f * u))
        }
    }
}

// ---------- small pieces used inside tile text ----------
/** Orange dot that breathes slowly (promises due today, Next in its last 15 minutes). */
@Composable
fun BreathingDot(size: Dp = 7.dp, modifier: Modifier = Modifier) {
    val clock = LocalTileClock.current
    Canvas(modifier.size(size)) {
        val t = clock?.value ?: 0f
        val k = if (clock == null) 1f else 0.5f + 0.5f * abs(cos(t * PI.toFloat() / 2.4f))
        drawCircle(orange(0.25f + 0.75f * k), this.size.minDimension / 2 * (0.7f + 0.3f * k))
    }
}

/**
 * The latest note types itself in once (when it appears or changes), the cursor blinks a moment and
 * then goes, so the tile never looks stuck. Still when tile motion is off.
 */
@Composable
fun TypedText(text: String, color: Color, style: TextStyle, maxLines: Int, modifier: Modifier = Modifier) {
    val clock = LocalTileClock.current
    if (clock == null) {
        Text(text, color = color, style = style, maxLines = maxLines, overflow = TextOverflow.Ellipsis, modifier = modifier)
        return
    }
    var elapsed by remember(text) { mutableLongStateOf(0L) }
    LaunchedEffect(text) {
        val start = System.currentTimeMillis()
        val end = text.length * TileMotion.TYPE_MS_PER_CHAR + TileMotion.CARET_AFTER_MS
        while (elapsed < end) {
            delay(TileMotion.TYPE_MS_PER_CHAR)
            elapsed = System.currentTimeMillis() - start
        }
    }
    val n = TileMotion.typed(text.length, elapsed)
    val caret = TileMotion.caretOn(text.length, elapsed)
    val shown = buildAnnotatedString {
        append(text.take(n))
        if (caret) withStyle(SpanStyle(color = Tempo.Orange, fontWeight = FontWeight.Bold)) { append("|") }
        // The rest is laid out but invisible, so the tile keeps its height while typing.
        if (n < text.length) withStyle(SpanStyle(color = Color.Transparent)) { append(text.drop(n)) }
    }
    Text(shown, color = color, style = style, maxLines = maxLines, overflow = TextOverflow.Ellipsis, modifier = modifier)
}
