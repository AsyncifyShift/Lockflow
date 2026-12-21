package com.example.core.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Centralized design tokens for LockFlow's frosted glass aesthetic.
 * Every radius, blur strength, border tint, and animation spring lives here.
 */
object LockFlowTokens {
    // Palette
    val Obsidian = Color(0xFF070A12)
    val DeepNight = Color(0xFF0E1424)
    val MidnightSlate = Color(0xFF172036)
    val ElectricIce = Color(0xFF7CD4FF)
    val SoftIndigo = Color(0xFF8AA4FF)
    val WarmAmber = Color(0xFFFFC87A)
    val CoralWarn = Color(0xFFFF7B72)
    val MintOk = Color(0xFF6CE5B1)

    // Frosted Glass fills
    val GlassFillDark = Color(0x380F172A)
    val GlassFillStrong = Color(0x58101829)
    val GlassFillLight = Color(0x46FFFFFF)
    val GlassBorderTop = Color(0x70FFFFFF)
    val GlassBorderBottom = Color(0x18FFFFFF)
    val GlassHighlight = Color(0x28FFFFFF)

    // Edit Mode outlines
    val EditOutline = Color(0x99FFFFFF)
    val EditOutlineActive = Color(0xE67CD4FF)
    val SnapGuideColor = Color(0xCCFFE082)

    // Radii (28dp+ signature soft glass geometry)
    val RadiusCard = 28.dp
    val RadiusArtwork = 30.dp
    val RadiusSheet = 32.dp
    val RadiusPill = 999.dp
    val RadiusWidget = 20.dp
    val RadiusShortcut = 999.dp

    // Spacing (8dp grid)
    val SpaceXs = 4.dp
    val SpaceSm = 8.dp
    val SpaceMd = 16.dp
    val SpaceLg = 24.dp
    val SpaceXl = 32.dp

    // Dimensions
    val ShortcutVisualSize = 56.dp
    val TouchTargetMin = 48.dp

    // Blur defaults (dp)
    val MaxBlurDp = 28.dp
    val MinBlurDp = 0.dp

    // Springs
    val ElasticPressSpring = spring<Float>(
        dampingRatio = 0.56f,
        stiffness = Spring.StiffnessMedium
    )
    val PanelSpring = spring<Float>(
        dampingRatio = 0.78f,
        stiffness = Spring.StiffnessMediumLow
    )
}
