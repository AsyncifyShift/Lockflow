package com.example.depth

import android.graphics.Bitmap
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.layout.boundsInParent
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import com.example.core.model.LockScreenPage
import com.example.wallpaper.WallpaperLayer
import com.example.wallpaper.WallpaperTransform
import kotlin.math.roundToInt

/**
 * The signature 3-layer LockFlow Depth Clock stack (bottom to top):
 *   1. Wallpaper photo (exact crop/scale/offset)
 *   2. Clock, date, and widgets row
 *   3. Subject cutout PNG (exact same Matrix as Layer 1 so it overlaps the clock)
 *
 * Notifications, music player card, and shortcuts are drawn OUTSIDE / ABOVE this stack.
 */
@Composable
fun DepthStack(
    page: LockScreenPage,
    wallpaperBitmap: Bitmap?,
    cutoutBitmap: Bitmap?,
    depthEffective: Boolean,
    showSubjectMaskOverlay: Boolean,
    parallaxTilt: Offset,
    reduceEffects: Boolean,
    onClockBoundsChanged: ((left: Float, top: Float, right: Float, bottom: Float, containerW: Float, containerH: Float) -> Unit)? = null,
    modifier: Modifier = Modifier,
    clockAndWidgetsContent: @Composable (Modifier) -> Unit
) {
    val activeParallax = if (page.depth.parallaxEnabled && !reduceEffects && depthEffective) {
        page.depth.parallaxIntensity
    } else {
        0f
    }

    val clockShiftX = parallaxTilt.x * 16f * activeParallax
    val clockShiftY = parallaxTilt.y * 12f * activeParallax
    val subjectShiftX = -parallaxTilt.x * 24f * activeParallax
    val subjectShiftY = -parallaxTilt.y * 16f * activeParallax

    var lastContainerW by remember { mutableStateOf(0f) }
    var lastContainerH by remember { mutableStateOf(0f) }

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val containerW = constraints.maxWidth.toFloat()
        val containerH = constraints.maxHeight.toFloat()
        lastContainerW = containerW
        lastContainerH = containerH

        // Layer 1: Wallpaper
        WallpaperLayer(
            bitmap = wallpaperBitmap,
            config = page.wallpaper,
            modifier = Modifier.fillMaxSize()
        )

        // Layer 2: Clock, date, and widgets row
        val clockModifier = Modifier
            .align(Alignment.Center)
            .offset {
                IntOffset(
                    x = (page.clock.offsetXFraction * containerW).roundToInt(),
                    y = (page.clock.offsetYFraction * containerH).roundToInt()
                )
            }
            .graphicsLayer {
                translationX = clockShiftX
                translationY = clockShiftY
            }
            .onGloballyPositioned { coords ->
                val b = coords.boundsInParent()
                onClockBoundsChanged?.invoke(b.left, b.top, b.right, b.bottom, lastContainerW, lastContainerH)
            }

        clockAndWidgetsContent(clockModifier)

        // Layer 3: Subject cutout (identical Matrix to Layer 1, never blurred!)
        if ((depthEffective || showSubjectMaskOverlay) && cutoutBitmap != null && !cutoutBitmap.isRecycled && !reduceEffects) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = subjectShiftX
                        translationY = subjectShiftY
                    }
            ) {
                val crop = WallpaperTransform.computeAlignedCrop(
                    srcWidth = cutoutBitmap.width,
                    srcHeight = cutoutBitmap.height,
                    dstWidth = size.width.toInt(),
                    dstHeight = size.height.toInt(),
                    userScale = page.wallpaper.scale,
                    userOffsetX = page.wallpaper.offsetX,
                    userOffsetY = page.wallpaper.offsetY
                )
                val matrix = WallpaperTransform.toAndroidMatrix(crop)
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)

                if (showSubjectMaskOverlay) {
                    // Highlight mask in glowing cyan tint so user can inspect or brush-fix edges
                    paint.colorFilter = ColorMatrixColorFilter(
                        ColorMatrix(
                            floatArrayOf(
                                0.1f, 0f, 0f, 0f, 40f,
                                0f, 0.7f, 0f, 0f, 175f,
                                0f, 0f, 0.9f, 0f, 255f,
                                0f, 0f, 0f, 0.65f, 0f
                            )
                        )
                    )
                }

                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawBitmap(cutoutBitmap, matrix, paint)
                }
            }
        }
    }
}
