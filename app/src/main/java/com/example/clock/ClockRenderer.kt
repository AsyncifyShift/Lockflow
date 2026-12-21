package com.example.clock

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.model.ClockBlendMode
import com.example.core.model.ClockColorMode
import com.example.core.model.ClockConfig
import com.example.core.model.ClockEffect
import com.example.core.model.ClockLayoutMode
import com.example.core.model.ClockStyleId
import com.example.core.theme.LockFlowFonts
import com.example.core.theme.LockFlowTokens
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ClockRenderer(
    config: ClockConfig,
    currentTimeMillis: Long,
    autoPaletteColor: Color?,
    weatherSummary: String?,
    isEditMode: Boolean = false,
    isSelected: Boolean = false,
    modifier: Modifier = Modifier,
    widgetsContent: (@Composable () -> Unit)? = null
) {
    val fontFamily = remember(config.style) { LockFlowFonts.forClockStyle(config.style) }
    val date = remember(currentTimeMillis) { Date(currentTimeMillis) }

    val hourText = remember(currentTimeMillis, config.use24Hour) {
        val pattern = if (config.use24Hour) "HH" else "h"
        SimpleDateFormat(pattern, Locale.getDefault()).format(date)
    }
    val minuteText = remember(currentTimeMillis) {
        SimpleDateFormat("mm", Locale.getDefault()).format(date)
    }
    val secondText = remember(currentTimeMillis) {
        SimpleDateFormat("ss", Locale.getDefault()).format(date)
    }
    val formattedDate = remember(currentTimeMillis, config.dateFormat) {
        runCatching {
            SimpleDateFormat(config.dateFormat, Locale.getDefault()).format(date)
        }.getOrElse {
            SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(date)
        }
    }

    val effectiveWeight = remember(config.style, config.weight) {
        when (config.style) {
            ClockStyleId.THIN -> FontWeight.Thin
            ClockStyleId.BOLD_SANS -> FontWeight(config.weight.coerceIn(600, 900))
            ClockStyleId.EDITORIAL_ITALIC -> FontWeight.Normal
            else -> FontWeight(config.weight.coerceIn(300, 800))
        }
    }

    val fontStyle = if (config.style == ClockStyleId.EDITORIAL_ITALIC) FontStyle.Italic else FontStyle.Normal

    val primaryColor = when (config.colorMode) {
        ClockColorMode.AUTO_WALLPAPER -> (autoPaletteColor ?: Color(config.solidColorArgb)).copy(alpha = config.opacity)
        ClockColorMode.SOLID, ClockColorMode.GRADIENT -> Color(config.solidColorArgb).copy(alpha = config.opacity)
    }

    val clockBrush = when {
        config.style == ClockStyleId.GRADIENT || config.colorMode == ClockColorMode.GRADIENT -> {
            Brush.verticalGradient(
                colors = listOf(
                    Color(config.gradientStartArgb).copy(alpha = config.opacity),
                    Color(config.gradientEndArgb).copy(alpha = config.opacity)
                )
            )
        }
        else -> null
    }

    val shadow = when (config.effect) {
        ClockEffect.SOFT_SHADOW -> Shadow(
            color = Color.Black.copy(alpha = 0.45f),
            offset = Offset(0f, 8f),
            blurRadius = 26f
        )
        ClockEffect.GLOW -> Shadow(
            color = primaryColor.copy(alpha = 0.65f),
            offset = Offset.Zero,
            blurRadius = 42f
        )
        else -> null
    }

    val blendMode = when (config.blendMode) {
        ClockBlendMode.NORMAL -> BlendMode.SrcOver
        ClockBlendMode.OVERLAY -> BlendMode.Overlay
        ClockBlendMode.SOFT_LIGHT -> BlendMode.Softlight
        ClockBlendMode.PLUS -> BlendMode.Plus
    }

    val baseStyle = TextStyle(
        fontFamily = fontFamily,
        fontWeight = effectiveWeight,
        fontStyle = fontStyle,
        fontSize = config.sizeSp.sp,
        letterSpacing = config.letterSpacing.sp,
        lineHeight = (config.sizeSp * config.lineHeightMultiplier).sp,
        textAlign = TextAlign.Center,
        shadow = shadow
    )

    val outlineActive = config.style == ClockStyleId.OUTLINED || config.effect == ClockEffect.OUTLINE

    Column(
        modifier = modifier
            .then(
                if (isEditMode) {
                    Modifier
                        .border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) LockFlowTokens.EditOutlineActive else LockFlowTokens.EditOutline,
                            shape = RoundedCornerShape(24.dp)
                        )
                        .padding(horizontal = 18.dp, vertical = 10.dp)
                } else {
                    Modifier.padding(horizontal = 12.dp)
                }
            ),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        // Date + optional weather top line
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = formattedDate,
                style = TextStyle(
                    fontFamily = LockFlowFonts.Inter,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 18.sp,
                    letterSpacing = 0.1.sp,
                    color = primaryColor.copy(alpha = (config.opacity * 0.94f).coerceIn(0.6f, 1f)),
                    shadow = Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 3f), 10f)
                )
            )
            if (config.showWeatherLine && !weatherSummary.isNullOrBlank()) {
                Text(
                    text = "• $weatherSummary",
                    style = TextStyle(
                        fontFamily = LockFlowFonts.Inter,
                        fontWeight = FontWeight.Medium,
                        fontSize = 16.sp,
                        color = primaryColor.copy(alpha = (config.opacity * 0.88f).coerceIn(0.55f, 1f)),
                        shadow = Shadow(Color.Black.copy(alpha = 0.35f), Offset(0f, 3f), 10f)
                    )
                )
            }
        }

        // Main time display
        when (config.layout) {
            ClockLayoutMode.SINGLE_LINE -> {
                val timeStr = if (config.showSeconds) "$hourText:$minuteText:$secondText" else "$hourText:$minuteText"
                ClockNumeral(
                    text = timeStr,
                    baseStyle = baseStyle,
                    primaryColor = primaryColor,
                    brush = clockBrush,
                    outlineOnly = outlineActive,
                    blendMode = blendMode
                )
            }
            ClockLayoutMode.STACKED -> {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ClockNumeral(
                        text = hourText.padStart(2, '0'),
                        baseStyle = baseStyle,
                        primaryColor = primaryColor,
                        brush = clockBrush,
                        outlineOnly = outlineActive,
                        blendMode = blendMode
                    )
                    ClockNumeral(
                        text = minuteText,
                        baseStyle = baseStyle,
                        primaryColor = primaryColor,
                        brush = clockBrush,
                        outlineOnly = outlineActive,
                        blendMode = blendMode
                    )
                    if (config.showSeconds) {
                        Text(
                            text = secondText,
                            style = baseStyle.copy(
                                fontSize = (config.sizeSp * 0.3f).sp,
                                lineHeight = (config.sizeSp * 0.34f).sp,
                                color = primaryColor.copy(alpha = 0.78f)
                            )
                        )
                    }
                }
            }
            ClockLayoutMode.VERTICAL -> {
                val chars = buildString {
                    append(hourText)
                    append(minuteText)
                }
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    chars.chunked(2).forEach { pair ->
                        ClockNumeral(
                            text = pair,
                            baseStyle = baseStyle.copy(
                                fontSize = (config.sizeSp * 0.78f).sp,
                                lineHeight = (config.sizeSp * 0.72f).sp
                            ),
                            primaryColor = primaryColor,
                            brush = clockBrush,
                            outlineOnly = outlineActive,
                            blendMode = blendMode
                        )
                    }
                }
            }
        }

        if (widgetsContent != null) {
            Box(modifier = Modifier.padding(top = 6.dp)) {
                widgetsContent()
            }
        }
    }
}

@Composable
private fun ClockNumeral(
    text: String,
    baseStyle: TextStyle,
    primaryColor: Color,
    brush: Brush?,
    outlineOnly: Boolean,
    blendMode: BlendMode
) {
    Box(contentAlignment = Alignment.Center) {
        if (outlineOnly) {
            Text(
                text = text,
                style = baseStyle.copy(
                    color = primaryColor,
                    drawStyle = Stroke(width = 6f, join = StrokeJoin.Round)
                )
            )
            Text(
                text = text,
                style = baseStyle.copy(
                    color = primaryColor.copy(alpha = 0.14f)
                )
            )
        } else if (brush != null) {
            Text(
                text = text,
                style = baseStyle.copy(
                    brush = brush,
                    shadow = baseStyle.shadow
                )
            )
        } else {
            Text(
                text = text,
                style = baseStyle.copy(
                    color = primaryColor
                )
            )
        }
    }
}
