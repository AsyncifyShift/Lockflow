package com.example.core.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val LockFlowDarkScheme = darkColorScheme(
    primary = LockFlowTokens.ElectricIce,
    onPrimary = Color(0xFF041C2C),
    primaryContainer = Color(0xFF10314A),
    onPrimaryContainer = Color(0xFFCDEEFF),
    secondary = LockFlowTokens.SoftIndigo,
    onSecondary = Color(0xFF0C173B),
    secondaryContainer = Color(0xFF1D2948),
    onSecondaryContainer = Color(0xFFDCE4FF),
    tertiary = LockFlowTokens.WarmAmber,
    background = LockFlowTokens.Obsidian,
    onBackground = Color(0xFFF3F6FC),
    surface = LockFlowTokens.DeepNight,
    onSurface = Color(0xFFF3F6FC),
    surfaceVariant = LockFlowTokens.MidnightSlate,
    onSurfaceVariant = Color(0xFFAAB5CC),
    outline = Color(0xFF33415C),
    error = LockFlowTokens.CoralWarn
)

private val LockFlowLightScheme = lightColorScheme(
    primary = Color(0xFF0C68A6),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD6EEFF),
    onPrimaryContainer = Color(0xFF00243C),
    secondary = Color(0xFF3E56A8),
    background = Color(0xFFF3F6FB),
    onBackground = Color(0xFF0E1422),
    surface = Color.White,
    onSurface = Color(0xFF0E1422),
    surfaceVariant = Color(0xFFE7EDF6),
    onSurfaceVariant = Color(0xFF47556F),
    outline = Color(0xFFBBC7DC),
    error = Color(0xFFBA1A1A)
)

private val LockFlowTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = LockFlowFonts.Outfit,
        fontWeight = FontWeight.Bold,
        fontSize = 48.sp,
        lineHeight = 52.sp,
        letterSpacing = (-1.5).sp
    ),
    headlineLarge = TextStyle(
        fontFamily = LockFlowFonts.Outfit,
        fontWeight = FontWeight.SemiBold,
        fontSize = 28.sp,
        lineHeight = 34.sp,
        letterSpacing = (-0.5).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = LockFlowFonts.Inter,
        fontWeight = FontWeight.SemiBold,
        fontSize = 22.sp,
        lineHeight = 28.sp
    ),
    titleLarge = TextStyle(
        fontFamily = LockFlowFonts.Inter,
        fontWeight = FontWeight.SemiBold,
        fontSize = 18.sp,
        lineHeight = 24.sp
    ),
    titleMedium = TextStyle(
        fontFamily = LockFlowFonts.Inter,
        fontWeight = FontWeight.Medium,
        fontSize = 15.sp,
        lineHeight = 20.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = LockFlowFonts.Inter,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = LockFlowFonts.Inter,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelLarge = TextStyle(
        fontFamily = LockFlowFonts.Inter,
        fontWeight = FontWeight.SemiBold,
        fontSize = 14.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = LockFlowFonts.Inter,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    ),
    labelSmall = TextStyle(
        fontFamily = LockFlowFonts.Inter,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        lineHeight = 14.sp,
        letterSpacing = 0.2.sp
    )
)

private val LockFlowShapes = Shapes(
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(24.dp),
    large = RoundedCornerShape(LockFlowTokens.RadiusCard),
    extraLarge = RoundedCornerShape(LockFlowTokens.RadiusSheet)
)

@Composable
fun LockFlowTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) LockFlowDarkScheme else LockFlowLightScheme,
        typography = LockFlowTypography,
        shapes = LockFlowShapes,
        content = content
    )
}
