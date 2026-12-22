package com.example.core.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.theme.LockFlowFonts
import com.example.core.theme.LockFlowTokens
import kotlinx.coroutines.launch

/**
 * Provides device tilt offset (-1..1) down the Compose tree so liquid glass surfaces
 * shift their top-edge specular highlight subtly with phone angle.
 */
val LocalParallaxTilt = compositionLocalOf { Offset.Zero }

/**
 * Global flag letting low-end / "reduce effects" mode disable shadows, tilt speculars,
 * and expensive blur/morph motion uniformly.
 */
val LocalReduceEffects = compositionLocalOf { false }

/**
 * Reusable liquid frosted-glass surface featuring:
 *  - Soft two-layer shadow (ambient + tight spot)
 *  - 1dp gradient-alpha border
 *  - Tilt-reactive top-edge specular highlight
 *  - Tinted translucency scaled to blurStrength (0f..1f) and reduceEffects
 */
@Composable
fun FrostedGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(LockFlowTokens.RadiusCard),
    fillColor: Color = LockFlowTokens.GlassFillDark,
    tintOverlay: Color = Color.Transparent,
    blurStrength: Float = 0.72f,
    borderWidth: Dp = LockFlowTokens.BorderWidthGlass,
    shadowElevation: Dp = LockFlowTokens.ShadowAmbientElevation,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable BoxScope.() -> Unit
) {
    val tilt = LocalParallaxTilt.current
    val reduceEffects = LocalReduceEffects.current
    val effectiveFill = fillColor.copy(
        alpha = (fillColor.alpha + (1f - blurStrength) * 0.20f + if (reduceEffects) 0.14f else 0f)
            .coerceIn(0.16f, 0.90f)
    )
    val borderBrush = Brush.verticalGradient(
        colors = listOf(
            LockFlowTokens.GlassBorderTop.copy(alpha = 0.42f + blurStrength * 0.20f),
            LockFlowTokens.GlassBorderMid,
            LockFlowTokens.GlassBorderBottom
        )
    )
    val specularShiftX = if (reduceEffects) 0f else tilt.x * LockFlowTokens.SpecularTiltRangePx

    Box(
        modifier = modifier
            .then(
                if (reduceEffects) {
                    Modifier.shadow(
                        elevation = LockFlowTokens.ShadowReducedElevation,
                        shape = shape,
                        ambientColor = LockFlowTokens.ShadowAmbientColor,
                        spotColor = LockFlowTokens.ShadowSpotColor
                    )
                } else {
                    Modifier
                        // Layer 1: Wide soft ambient shadow
                        .shadow(
                            elevation = shadowElevation,
                            shape = shape,
                            ambientColor = LockFlowTokens.ShadowAmbientColor,
                            spotColor = Color.Transparent
                        )
                        // Layer 2: Tighter grounding spot shadow
                        .shadow(
                            elevation = (shadowElevation * 0.35f).coerceAtLeast(LockFlowTokens.ShadowSpotElevation),
                            shape = shape,
                            ambientColor = Color.Transparent,
                            spotColor = LockFlowTokens.ShadowSpotColor
                        )
                }
            )
            .clip(shape)
            .background(effectiveFill)
            .then(
                if (tintOverlay != Color.Transparent) {
                    Modifier.background(
                        Brush.linearGradient(
                            colors = listOf(
                                tintOverlay.copy(alpha = 0.26f),
                                tintOverlay.copy(alpha = 0.08f)
                            )
                        )
                    )
                } else Modifier
            )
            .drawWithContent {
                drawContent()
                if (!reduceEffects) {
                    // Tilt-reactive specular gleam along the top edge
                    val centerX = (size.width * 0.5f + specularShiftX).coerceIn(0f, size.width)
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                LockFlowTokens.GlassSpecularPeak.copy(alpha = 0.22f + blurStrength * 0.12f),
                                LockFlowTokens.GlassHighlight.copy(alpha = 0.05f),
                                Color.Transparent
                            ),
                            center = Offset(centerX, 0f),
                            radius = (size.width * 0.65f).coerceAtLeast(120f)
                        ),
                        blendMode = BlendMode.Plus
                    )
                }
            }
            .border(BorderStroke(borderWidth, borderBrush), shape)
            .padding(contentPadding),
        content = content
    )
}

/**
 * Elastic squash-stretch spring press pill styled as liquid frosted glass.
 * Guarantees >= 48dp touch target and tactile haptic feedback.
 */
@Composable
fun FrostedPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    emphasized: Boolean = false,
    leadingIcon: ImageVector? = null,
    contentColor: Color = if (emphasized) LockFlowTokens.Obsidian else Color.White,
    fillColor: Color = if (emphasized) Color(0xEBFFFFFF) else Color(0x4D101726),
    testTag: String? = null
) {
    val reduceEffects = LocalReduceEffects.current
    val tilt = LocalParallaxTilt.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scaleX by animateFloatAsState(
        targetValue = if (pressed) if (reduceEffects) 0.96f else 1.04f else 1f,
        animationSpec = LockFlowTokens.SquashStretchSpring,
        label = "pill_scale_x"
    )
    val scaleY by animateFloatAsState(
        targetValue = if (pressed) if (reduceEffects) 0.96f else 0.89f else 1f,
        animationSpec = LockFlowTokens.SquashStretchSpring,
        label = "pill_scale_y"
    )
    val view = LocalView.current

    Box(
        modifier = modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                this.scaleX = scaleX
                this.scaleY = scaleY
            }
            .then(
                if (!reduceEffects) {
                    Modifier.shadow(
                        elevation = 8.dp,
                        shape = RoundedCornerShape(LockFlowTokens.RadiusPill),
                        ambientColor = LockFlowTokens.ShadowAmbientColor,
                        spotColor = LockFlowTokens.ShadowSpotColor
                    )
                } else Modifier
            )
            .clip(RoundedCornerShape(LockFlowTokens.RadiusPill))
            .background(fillColor)
            .drawWithContent {
                drawContent()
                if (!reduceEffects) {
                    val cx = (size.width * 0.5f + tilt.x * 24f).coerceIn(0f, size.width)
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = if (emphasized) 0.28f else 0.20f), Color.Transparent),
                            center = Offset(cx, 0f),
                            radius = (size.width * 0.65f).coerceAtLeast(80f)
                        ),
                        blendMode = BlendMode.Plus
                    )
                }
            }
            .border(
                width = LockFlowTokens.BorderWidthGlass,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.55f), Color.White.copy(alpha = 0.14f))
                ),
                shape = RoundedCornerShape(LockFlowTokens.RadiusPill)
            )
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(color = Color.White.copy(alpha = 0.35f))
            ) {
                view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                onClick()
            }
            .defaultMinSize(minHeight = 40.dp)
            .padding(horizontal = 18.dp, vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                if (leadingIcon != null) {
                    Icon(
                        imageVector = leadingIcon,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Text(
                    text = text,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                    color = contentColor
                )
            }
        }
    }
}

/**
 * Circular liquid frosted-glass shortcut button (flashlight / camera) with squash-stretch bounce,
 * two-layer shadow, specular rim, and illuminated active state.
 */
@Composable
fun FrostedShortcutCircle(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String? = null
) {
    val reduceEffects = LocalReduceEffects.current
    val tilt = LocalParallaxTilt.current
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scaleX by animateFloatAsState(
        targetValue = if (pressed) if (reduceEffects) 0.92f else 1.07f else if (active) 1.05f else 1f,
        animationSpec = LockFlowTokens.SquashStretchSpring,
        label = "shortcut_scale_x"
    )
    val scaleY by animateFloatAsState(
        targetValue = if (pressed) if (reduceEffects) 0.92f else 0.85f else if (active) 1.05f else 1f,
        animationSpec = LockFlowTokens.SquashStretchSpring,
        label = "shortcut_scale_y"
    )
    val view = LocalView.current

    val fill = if (active) Color(0xECFFFFFF) else Color(0x46101726)
    val iconColor = if (active) Color(0xFF0A0F1A) else Color.White

    Box(
        modifier = modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                this.scaleX = scaleX
                this.scaleY = scaleY
            }
            .then(
                if (!reduceEffects) {
                    Modifier
                        .shadow(
                            elevation = if (active) 18.dp else 12.dp,
                            shape = CircleShape,
                            ambientColor = LockFlowTokens.ShadowAmbientColor,
                            spotColor = Color.Transparent
                        )
                        .shadow(
                            elevation = 5.dp,
                            shape = CircleShape,
                            ambientColor = Color.Transparent,
                            spotColor = LockFlowTokens.ShadowSpotColor
                        )
                } else Modifier
            )
            .size(LockFlowTokens.ShortcutVisualSize)
            .clip(CircleShape)
            .background(fill)
            .drawWithContent {
                drawContent()
                if (!reduceEffects) {
                    val cx = (size.width * 0.5f + tilt.x * 18f).coerceIn(0f, size.width)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(Color.White.copy(alpha = 0.28f), Color.Transparent),
                            center = Offset(cx, size.height * 0.08f),
                            radius = size.width * 0.7f
                        ),
                        blendMode = BlendMode.Plus
                    )
                }
            }
            .border(
                width = LockFlowTokens.BorderWidthGlass,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.58f), Color.White.copy(alpha = 0.14f))
                ),
                shape = CircleShape
            )
            .semantics { this.contentDescription = contentDescription }
            .clickable(
                interactionSource = interactionSource,
                indication = ripple(bounded = true, color = Color.White.copy(alpha = 0.4f))
            ) {
                view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = iconColor,
            modifier = Modifier.size(24.dp)
        )
    }
}

/**
 * Circular liquid glass keypad key with:
 *  - Elastic squash-stretch press bounce on graphicsLayer
 *  - Radial light ripple expanding from exact touch point (Canvas + BlendMode.Plus)
 *  - Tilt-reactive specular edge highlight
 *  - Haptic tick on press
 */
@Composable
fun LiquidGlassKey(
    digit: String,
    letters: String,
    onPress: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = LockFlowTokens.PasscodeKeySize,
    testTag: String? = null
) {
    val reduceEffects = LocalReduceEffects.current
    val tilt = LocalParallaxTilt.current
    val scope = rememberCoroutineScope()
    val view = LocalView.current

    var pressed by remember { mutableStateOf(false) }
    var rippleCenter by remember { mutableStateOf(Offset.Zero) }
    val rippleProgress = remember { Animatable(1f) }

    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.87f else 1f,
        animationSpec = LockFlowTokens.ElasticPressSpring,
        label = "key_scale"
    )
    val fillAlpha by animateFloatAsState(
        targetValue = if (pressed) 0.40f else 0.18f,
        animationSpec = tween(140),
        label = "key_fill"
    )

    Box(
        modifier = modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .size(size)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .then(
                if (!reduceEffects) {
                    Modifier.shadow(
                        elevation = 10.dp,
                        shape = CircleShape,
                        ambientColor = LockFlowTokens.ShadowAmbientColor,
                        spotColor = LockFlowTokens.ShadowSpotColor
                    )
                } else Modifier
            )
            .clip(CircleShape)
            .background(Color.White.copy(alpha = fillAlpha))
            .border(
                width = LockFlowTokens.BorderWidthGlass,
                brush = Brush.verticalGradient(
                    listOf(
                        Color.White.copy(alpha = 0.56f),
                        Color.White.copy(alpha = 0.18f),
                        Color.White.copy(alpha = 0.08f)
                    )
                ),
                shape = CircleShape
            )
            .semantics { contentDescription = "Key $digit" }
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = { offset ->
                        pressed = true
                        rippleCenter = offset
                        view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
                        onPress()
                        if (!reduceEffects) {
                            scope.launch {
                                rippleProgress.snapTo(0f)
                                rippleProgress.animateTo(
                                    targetValue = 1f,
                                    animationSpec = tween(LockFlowTokens.PasscodeKeyRippleDurationMs)
                                )
                            }
                        }
                        tryAwaitRelease()
                        pressed = false
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        if (!reduceEffects) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                // Specular top gleam shifting slightly with device tilt
                val specX = (this.size.width * 0.5f + tilt.x * 20f).coerceIn(0f, this.size.width)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(Color.White.copy(alpha = 0.24f), Color.Transparent),
                        center = Offset(specX, this.size.height * 0.08f),
                        radius = this.size.width * 0.72f
                    ),
                    blendMode = BlendMode.Plus
                )
                // Expanding liquid light ripple from touch point
                val p = rippleProgress.value
                if (p < 1f) {
                    val radius = (this.size.maxDimension * (0.18f + p * 0.95f))
                    val alpha = ((1f - p) * 0.55f).coerceIn(0f, 1f)
                    val center = if (rippleCenter == Offset.Zero) {
                        Offset(this.size.width / 2f, this.size.height / 2f)
                    } else rippleCenter
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                Color.White.copy(alpha = alpha),
                                LockFlowTokens.ElectricIce.copy(alpha = alpha * 0.45f),
                                Color.Transparent
                            ),
                            center = center,
                            radius = radius
                        ),
                        radius = radius,
                        center = center,
                        blendMode = BlendMode.Plus
                    )
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = digit,
                fontFamily = LockFlowFonts.Inter,
                fontSize = 31.sp,
                fontWeight = FontWeight.Light,
                color = Color.White,
                lineHeight = 32.sp
            )
            if (letters.isNotEmpty()) {
                Text(
                    text = letters,
                    fontFamily = LockFlowFonts.Inter,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.6.sp,
                    color = Color.White.copy(alpha = 0.72f)
                )
            }
        }
    }
}
