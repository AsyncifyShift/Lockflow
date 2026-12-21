package com.example.core.ui

import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.core.theme.LockFlowTokens

/**
 * Reusable frosted glass surface with thin gradient border, soft shadow,
 * and tinted translucency fallback tailored to blurStrength (0f..1f).
 */
@Composable
fun FrostedGlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(LockFlowTokens.RadiusCard),
    fillColor: Color = LockFlowTokens.GlassFillDark,
    tintOverlay: Color = Color.Transparent,
    blurStrength: Float = 0.72f,
    borderWidth: Dp = 1.dp,
    shadowElevation: Dp = 10.dp,
    contentPadding: PaddingValues = PaddingValues(0.dp),
    content: @Composable BoxScope.() -> Unit
) {
    val effectiveFill = fillColor.copy(
        alpha = (fillColor.alpha + (1f - blurStrength) * 0.18f).coerceIn(0.14f, 0.85f)
    )
    val borderBrush = Brush.verticalGradient(
        colors = listOf(
            LockFlowTokens.GlassBorderTop.copy(alpha = 0.35f + blurStrength * 0.18f),
            LockFlowTokens.GlassBorderBottom
        )
    )

    Box(
        modifier = modifier
            .shadow(
                elevation = shadowElevation,
                shape = shape,
                ambientColor = Color.Black.copy(alpha = 0.35f),
                spotColor = Color.Black.copy(alpha = 0.4f)
            )
            .clip(shape)
            .background(effectiveFill)
            .then(
                if (tintOverlay != Color.Transparent) {
                    Modifier.background(
                        Brush.linearGradient(
                            colors = listOf(
                                tintOverlay.copy(alpha = 0.24f),
                                tintOverlay.copy(alpha = 0.08f)
                            )
                        )
                    )
                } else Modifier
            )
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        LockFlowTokens.GlassHighlight.copy(alpha = 0.14f),
                        Color.Transparent
                    )
                )
            )
            .border(BorderStroke(borderWidth, borderBrush), shape)
            .padding(contentPadding),
        content = content
    )
}

/**
 * Elastic spring-animated press button styled as a frosted pill.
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
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.92f else 1f,
        animationSpec = LockFlowTokens.ElasticPressSpring,
        label = "pill_scale"
    )
    val view = LocalView.current

    Box(
        modifier = modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(RoundedCornerShape(LockFlowTokens.RadiusPill))
            .background(fillColor)
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.12f))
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
            androidx.compose.foundation.layout.Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(6.dp)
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
 * Circular frosted glass shortcut button (flashlight / camera) with elastic spring bounce
 * and active illuminated state.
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
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.86f else if (active) 1.06f else 1f,
        animationSpec = LockFlowTokens.ElasticPressSpring,
        label = "shortcut_scale"
    )
    val view = LocalView.current

    val fill = if (active) Color(0xECFFFFFF) else Color(0x46101726)
    val iconColor = if (active) Color(0xFF0A0F1A) else Color.White

    Box(
        modifier = modifier
            .then(if (testTag != null) Modifier.testTag(testTag) else Modifier)
            .minimumInteractiveComponentSize()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(elevation = if (active) 14.dp else 8.dp, shape = CircleShape)
            .size(LockFlowTokens.ShortcutVisualSize)
            .clip(CircleShape)
            .background(fill)
            .border(
                width = 1.dp,
                brush = Brush.verticalGradient(
                    listOf(Color.White.copy(alpha = 0.45f), Color.White.copy(alpha = 0.12f))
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
