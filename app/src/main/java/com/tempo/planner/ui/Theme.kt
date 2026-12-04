package com.tempo.planner.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.tempo.planner.core.Category

/**
 * "Ceramic Night": matte black hardware, warm off-white text and one safety-orange signal.
 * Orange is kept for what matters now: the mic, today, the next event and selections.
 *
 * The old colour names (Violet, Cyan, ...) are kept as aliases so every screen picks up the
 * new look without being rewritten.
 */
object Tempo {
    val Orange = Color(0xFFFF5A1F)
    val OrangeSoft = Color(0xFFFF8A5C)
    /** Text and icons drawn on top of orange. */
    val OnAccent = Color(0xFF151513)
    val Paper = Color(0xFFEDEBE6)

    // Legacy names, now mapped onto the new palette.
    val Indigo = Orange
    val Violet = Orange
    val Pink = Orange
    val Cyan = Orange
    val Amber = Color(0xFFE8B04A)
    val Green = Color(0xFF7BC99A)
    val Red = Color(0xFFF2775F)
    val Ink = Color(0xFF121211)
    val Card = Color(0xFF1C1B19)
    val CardHigh = Color(0xFF262422)
    val Line = Color(0xFF2E2C29)
    val Muted = Color(0xFFA39E94)
    /** Background glow behind screens. Ceramic Night is flat and matte, so it is off. */
    val Glow = Color.Transparent

    /** Solid orange (a Brush so existing call sites keep working). */
    val brand: Brush get() = SolidColor(Orange)
    /** Raised surface for cards that used to carry a purple wash. */
    val brandSoft: Brush get() = SolidColor(CardHigh)
    val edge: Brush get() = SolidColor(Line)
}

private val Scheme = darkColorScheme(
    primary = Tempo.Orange, onPrimary = Tempo.OnAccent,
    primaryContainer = Color(0xFF3A2318), onPrimaryContainer = Color(0xFFFFDBCC),
    secondary = Tempo.OrangeSoft, onSecondary = Tempo.OnAccent,
    secondaryContainer = Tempo.CardHigh, onSecondaryContainer = Tempo.Paper,
    tertiary = Tempo.Amber, onTertiary = Color(0xFF2E2000),
    tertiaryContainer = Color(0xFF3D2F12), onTertiaryContainer = Color(0xFFFFEFC7),
    error = Tempo.Red, onError = Color(0xFF2A0A05),
    background = Tempo.Ink, onBackground = Tempo.Paper,
    surface = Tempo.Ink, onSurface = Tempo.Paper,
    surfaceVariant = Tempo.CardHigh, onSurfaceVariant = Tempo.Muted,
    surfaceContainerLowest = Color(0xFF0A0A09), surfaceContainerLow = Color(0xFF171715),
    surfaceContainer = Tempo.Card, surfaceContainerHigh = Tempo.CardHigh,
    surfaceContainerHighest = Color(0xFF2E2C29),
    outline = Color(0xFF4A4741), outlineVariant = Tempo.Line,
    inverseSurface = Tempo.Paper, inverseOnSurface = Tempo.OnAccent, inversePrimary = Color(0xFFB83A0A),
)

private val Type = Typography(
    displaySmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 34.sp, lineHeight = 40.sp, letterSpacing = (-0.8).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.6).sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp, letterSpacing = (-0.2).sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 23.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.3.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 11.sp, lineHeight = 14.sp, letterSpacing = 1.2.sp),
)

@Composable
fun TempoTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = Scheme, typography = Type) {
        // Text drawn straight on the black background (not inside a card) defaults to black in
        // Material 3, which made some titles invisible. Make warm off-white the default.
        androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides Tempo.Paper, content = content)
    }
}

fun categoryColor(c: Category): Color = if (c == Category.PERSONAL) Tempo.Amber else Tempo.Paper
