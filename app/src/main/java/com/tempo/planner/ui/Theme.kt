package com.tempo.planner.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.tempo.planner.core.Category

private val Light = lightColorScheme(
    primary = Color(0xFF4F46E5), onPrimary = Color.White,
    primaryContainer = Color(0xFFE0E7FF), onPrimaryContainer = Color(0xFF1E1B4B),
    secondary = Color(0xFF0F766E), onSecondary = Color.White,
    secondaryContainer = Color(0xFFCCFBF1), onSecondaryContainer = Color(0xFF042F2E),
    tertiary = Color(0xFFD97706), onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFEF3C7), onTertiaryContainer = Color(0xFF451A03),
    background = Color(0xFFF6F7FB), onBackground = Color(0xFF111322),
    surface = Color(0xFFF6F7FB), onSurface = Color(0xFF111322),
    surfaceVariant = Color(0xFFE9ECF4), onSurfaceVariant = Color(0xFF545A6E),
    surfaceContainerLowest = Color.White, surfaceContainerLow = Color(0xFFFBFBFE),
    surfaceContainer = Color.White, surfaceContainerHigh = Color(0xFFEFF1F7),
    surfaceContainerHighest = Color(0xFFE6E9F2),
    outline = Color(0xFFC5CAD8), outlineVariant = Color(0xFFE1E4EE),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFA5B4FC), onPrimary = Color(0xFF1E1B4B),
    primaryContainer = Color(0xFF3730A3), onPrimaryContainer = Color(0xFFE0E7FF),
    secondary = Color(0xFF5EEAD4), onSecondary = Color(0xFF042F2E),
    secondaryContainer = Color(0xFF134E4A), onSecondaryContainer = Color(0xFFCCFBF1),
    tertiary = Color(0xFFFBBF24), onTertiary = Color(0xFF451A03),
    tertiaryContainer = Color(0xFF6B3A0A), onTertiaryContainer = Color(0xFFFEF3C7),
    background = Color(0xFF0A0B12), onBackground = Color(0xFFE8EAF2),
    surface = Color(0xFF0A0B12), onSurface = Color(0xFFE8EAF2),
    surfaceVariant = Color(0xFF1C1F2C), onSurfaceVariant = Color(0xFFAEB3C4),
    surfaceContainerLowest = Color(0xFF07080D), surfaceContainerLow = Color(0xFF11131C),
    surfaceContainer = Color(0xFF151824), surfaceContainerHigh = Color(0xFF1C1F2C),
    surfaceContainerHighest = Color(0xFF242838),
    outline = Color(0xFF3A3F55), outlineVariant = Color(0xFF262A3A),
)

private val Type = Typography(
    headlineMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.5).sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.Bold, fontSize = 22.sp, lineHeight = 28.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp, letterSpacing = 0.4.sp),
)

@Composable
fun TempoTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) Dark else Light, typography = Type, content = content)
}

@Composable
fun categoryColor(c: Category): Color =
    if (c == Category.PERSONAL) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.primary
