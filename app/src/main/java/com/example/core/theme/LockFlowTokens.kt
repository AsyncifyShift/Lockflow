package com.example.core.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp

/**
 * Centralized design tokens for LockFlow's liquid frosted-glass aesthetic.
 * Every blur radius, opacity, border alpha, shadow layer, specular shift,
 * and motion spring lives here so "reduce effects" scales cleanly across the app.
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
    val SoftPasscodeWhite = Color(0xF0F5F9FF)

    // Frosted Glass fills
    val GlassFillDark = Color(0x380F172A)
    val GlassFillStrong = Color(0x5A101829)
    val GlassFillLight = Color(0x46FFFFFF)
    val GlassKeyFill = Color(0x36FFFFFF)
    val GlassKeyFillPressed = Color(0x66FFFFFF)
    val GlassBorderTop = Color(0x88FFFFFF)
    val GlassBorderMid = Color(0x30FFFFFF)
    val GlassBorderBottom = Color(0x14FFFFFF)
    val GlassHighlight = Color(0x40FFFFFF)
    val GlassSpecularPeak = Color(0x66FFFFFF)

    // Shadows (two-layer soft glass depth)
    val ShadowAmbientColor = Color(0x52000000)
    val ShadowSpotColor = Color(0x66000000)
    val ShadowAmbientElevation = 18.dp
    val ShadowSpotElevation = 6.dp
    val ShadowReducedElevation = 2.dp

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
    val BorderWidthGlass = 1.dp

    // Spacing (8dp grid)
    val SpaceXs = 4.dp
    val SpaceSm = 8.dp
    val SpaceMd = 16.dp
    val SpaceLg = 24.dp
    val SpaceXl = 32.dp

    // Dimensions
    val ShortcutVisualSize = 56.dp
    val TouchTargetMin = 48.dp
    val PasscodeKeySize = 78.dp
    val PasscodeDotSize = 13.dp

    // Blur defaults (dp)
    val MaxBlurDp = 28.dp
    val PasscodeBlurDp = 34.dp
    val MinBlurDp = 0.dp
    val MusicAutoCollapseMs = 12_000L

    // Glass specular tilt shift (px multiplier)
    val SpecularTiltRangePx = 38f

    // Clock idle breathing
    val ClockBreathingMinScale = 1.0f
    val ClockBreathingMaxScale = 1.016f
    val ClockBreathingDurationMs = 4200

    // Springs & Liquid Motion
    val ElasticPressSpring = spring<Float>(
        dampingRatio = 0.52f,
        stiffness = Spring.StiffnessMedium
    )
    val SquashStretchSpring = spring<Float>(
        dampingRatio = 0.46f,
        stiffness = Spring.StiffnessMediumLow
    )
    val DotBounceSpring = spring<Float>(
        dampingRatio = 0.42f,
        stiffness = Spring.StiffnessMedium
    )
    val PanelSpring = spring<Float>(
        dampingRatio = 0.78f,
        stiffness = Spring.StiffnessMediumLow
    )
    val MorphSizeSpring = spring<IntSize>(
        dampingRatio = 0.76f,
        stiffness = Spring.StiffnessMediumLow
    )
    val PasscodeKeyRippleDurationMs = 420

    // Preset color swatches for clock customization (soft translucent white first)
    val ClockColorPresets = listOf(
        0xF0F5F9FF,
        0xFFFFFFFF,
        0xFF8EC5FF,
        0xFFFFD699,
        0xFFB8F2D6,
        0xFFFFB3C1,
        0xFFD0C4FF,
        0xFF9EE7F5
    )

    // Frame budget threshold (60Hz = 16.67ms)
    const val FrameBudgetMs = 16.67f
    const val JankyFrameThresholdMs = 16L
}
