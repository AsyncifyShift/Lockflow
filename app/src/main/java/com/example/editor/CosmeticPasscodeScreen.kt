package com.example.editor

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.theme.LockFlowFonts
import com.example.core.theme.LockFlowTokens
import com.example.core.ui.LiquidGlassKey
import com.example.core.ui.LocalReduceEffects

private data class KeypadEntry(val digit: String, val letters: String)

private val keypadRows = listOf(
    listOf(KeypadEntry("1", ""), KeypadEntry("2", "ABC"), KeypadEntry("3", "DEF")),
    listOf(KeypadEntry("4", "GHI"), KeypadEntry("5", "JKL"), KeypadEntry("6", "MNO")),
    listOf(KeypadEntry("7", "PQRS"), KeypadEntry("8", "TUV"), KeypadEntry("9", "WXYZ"))
)

/**
 * COSMETIC ONLY passcode transition screen styled with liquid glass keys and 6 spring dots.
 *
 * Security & Performance Guarantees:
 * - Never reads, validates, or stores the real device PIN. Tapping keys only animates cosmetic
 *   dots purely for show before handing off to Android's real KeyguardManager.requestDismissKeyguard.
 * - Uses the pre-blurred cached bitmap from LockCompositeCache (zero decoding at swipe time).
 * - Immediately removes any RenderEffect blur when [suspendBlur] is true during handoff.
 * - Omits any emergency call button here — the real system keyguard retains its own emergency UI.
 */
@Composable
fun CosmeticPasscodeScreen(
    blurredBackdrop: Bitmap?,
    wallpaperFallback: Bitmap?,
    subtitle: String,
    isHandingOff: Boolean,
    suspendBlur: Boolean,
    onKeyTap: () -> Unit,
    onCosmeticComplete: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier
) {
    val reduceEffects = LocalReduceEffects.current
    var filledDots by remember { mutableIntStateOf(0) }

    // Pre-blurred backdrop is preferred (zero GPU blur cost during swipe!).
    // If absent and blur isn't suspended/reduced, apply RenderEffect blur to fallback bitmap.
    val useDynamicBlur = blurredBackdrop == null &&
        wallpaperFallback != null &&
        !suspendBlur &&
        !reduceEffects &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(LockFlowTokens.Obsidian)
            .testTag("cosmetic_passcode_screen")
    ) {
        when {
            blurredBackdrop != null && !blurredBackdrop.isRecycled -> {
                Image(
                    bitmap = blurredBackdrop.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            wallpaperFallback != null && !wallpaperFallback.isRecycled -> {
                Image(
                    bitmap = wallpaperFallback.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxSize()
                        .then(if (useDynamicBlur) Modifier.blur(LockFlowTokens.PasscodeBlurDp) else Modifier)
                )
            }
            else -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color(0xFF0E1629), Color(0xFF060911))
                            )
                        )
                )
            }
        }

        // Cool translucent scrim for crisp dark status bar & key contrast
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color(0xB805070D),
                        0.32f to Color(0x6E070A12),
                        1f to Color(0xA605070D)
                    )
                )
        )

        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 28.dp, vertical = 22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top section: lock glyph, title, subtitle, 6 bouncy progress dots
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(
                    imageVector = Icons.Rounded.Lock,
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.88f),
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.height(14.dp))
                Text(
                    text = "Enter Passcode",
                    fontFamily = LockFlowFonts.Inter,
                    fontSize = 24.sp,
                    fontWeight = FontWeight.Medium,
                    color = LockFlowTokens.SoftPasscodeWhite,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = if (isHandingOff) "Opening device unlock…" else subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.68f),
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(22.dp))

                // 6 cosmetic progress dots with bouncy spring fill
                Row(
                    horizontalArrangement = Arrangement.spacedBy(18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.testTag("cosmetic_passcode_dots")
                ) {
                    repeat(6) { index ->
                        val filled = index < filledDots
                        val dotScale by animateFloatAsState(
                            targetValue = if (filled) 1.18f else 1f,
                            animationSpec = LockFlowTokens.DotBounceSpring,
                            label = "dot_scale_$index"
                        )
                        Box(
                            modifier = Modifier
                                .size(LockFlowTokens.PasscodeDotSize)
                                .graphicsLayer {
                                    scaleX = dotScale
                                    scaleY = dotScale
                                }
                                .clip(CircleShape)
                                .background(
                                    if (filled) Color.White else Color.Transparent
                                )
                                .border(
                                    width = 1.5.dp,
                                    color = Color.White.copy(alpha = if (filled) 0.95f else 0.72f),
                                    shape = CircleShape
                                )
                        )
                    }
                }
            }

            // Liquid glass circular keypad (1-9, 0)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                keypadRows.forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(22.dp)) {
                        row.forEach { entry ->
                            LiquidGlassKey(
                                digit = entry.digit,
                                letters = entry.letters,
                                onPress = {
                                    if (filledDots < 6) {
                                        filledDots++
                                    }
                                    onKeyTap()
                                    if (filledDots >= 6) {
                                        onCosmeticComplete()
                                    }
                                },
                                testTag = "passcode_key_${entry.digit}"
                            )
                        }
                    }
                }

                // Bottom row: spacer | 0 | optional backspace
                Row(
                    horizontalArrangement = Arrangement.spacedBy(22.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Spacer(modifier = Modifier.size(LockFlowTokens.PasscodeKeySize))
                    LiquidGlassKey(
                        digit = "0",
                        letters = "+",
                        onPress = {
                            if (filledDots < 6) filledDots++
                            onKeyTap()
                            if (filledDots >= 6) onCosmeticComplete()
                        },
                        testTag = "passcode_key_0"
                    )
                    Box(
                        modifier = Modifier.size(LockFlowTokens.PasscodeKeySize),
                        contentAlignment = Alignment.Center
                    ) {
                        if (filledDots > 0) {
                            IconButton(
                                onClick = { filledDots = (filledDots - 1).coerceAtLeast(0) },
                                modifier = Modifier.testTag("passcode_backspace")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.Backspace,
                                    contentDescription = "Delete",
                                    tint = Color.White.copy(alpha = 0.85f),
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Bottom action strip: NO emergency call button here (system keyguard keeps its own).
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .clip(RoundedCornerShape(LockFlowTokens.RadiusPill))
                        .clickable {
                            filledDots = 0
                            onCancel()
                        }
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                        .testTag("passcode_cancel_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Cancel",
                        fontFamily = LockFlowFonts.Inter,
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color.White.copy(alpha = 0.90f)
                    )
                }
            }
        }
    }
}
