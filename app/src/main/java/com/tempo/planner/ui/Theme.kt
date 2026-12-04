package com.tempo.planner.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.tempo.planner.core.Category

/** Dark & premium: near-black surfaces, violet/indigo glow, cyan and amber accents. */
object Tempo {
    val Indigo = Color(0xFF6366F1)
    val Violet = Color(0xFFA855F7)
    val Pink = Color(0xFFEC4899)
    val Cyan = Color(0xFF22D3EE)
    val Amber = Color(0xFFFBBF24)
    val Green = Color(0xFF34D399)
    val Red = Color(0xFFF87171)
    val Ink = Color(0xFF050508)
    val Card = Color(0xFF101018)
    val CardHigh = Color(0xFF171722)
    val Line = Color(0xFF262636)
    val Muted = Color(0xFF9A98AE)

    val brand: Brush get() = Brush.linearGradient(listOf(Indigo, Violet, Pink))
    val brandSoft: Brush get() = Brush.linearGradient(listOf(Color(0xFF1E1A4A), Color(0xFF2A1545), Color(0xFF14101F)))
    val edge: Brush get() = Brush.linearGradient(listOf(Violet.copy(alpha = 0.55f), Indigo.copy(alpha = 0.15f), Cyan.copy(alpha = 0.35f)))
}

private val Scheme = darkColorScheme(
    primary = Color(0xFFB9A6FF), onPrimary = Color(0xFF160B33),
    primaryContainer = Color(0xFF2E1F5E), onPrimaryContainer = Color(0xFFE9E3FF),
    secondary = Tempo.Cyan, onSecondary = Color(0xFF032830),
    secondaryContainer = Color(0xFF0E3A44), onSecondaryContainer = Color(0xFFCFF7FF),
    tertiary = Tempo.Amber, onTertiary = Color(0xFF3B2600),
    tertiaryContainer = Color(0xFF4A3410), onTertiaryContainer = Color(0xFFFFEFC7),
    error = Tempo.Red, onError = Color(0xFF3A0A0A),
    background = Tempo.Ink, onBackground = Color(0xFFF1F0F7),
    surface = Tempo.Ink, onSurface = Color(0xFFF1F0F7),
    surfaceVariant = Color(0xFF1A1A26), onSurfaceVariant = Tempo.Muted,
    surfaceContainerLowest = Color.Black, surfaceContainerLow = Color(0xFF0C0C13),
    surfaceContainer = Tempo.Card, surfaceContainerHigh = Tempo.CardHigh,
    surfaceContainerHighest = Color(0xFF1F1F2C),
    outline = Color(0xFF34344A), outlineVariant = Tempo.Line,
    inverseSurface = Color(0xFFEDEBFA), inverseOnSurface = Color(0xFF15131F), inversePrimary = Color(0xFF5B45C9),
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
    MaterialTheme(colorScheme = Scheme, typography = Type, content = content)
}

fun categoryColor(c: Category): Color = if (c == Category.PERSONAL) Tempo.Amber else Color(0xFFB9A6FF)
