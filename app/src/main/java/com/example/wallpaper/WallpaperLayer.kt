package com.example.wallpaper

import android.graphics.Bitmap
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import com.example.core.model.WallpaperConfig
import com.example.core.model.WallpaperFilter

/**
 * Layer 1 of the LockFlow 3-layer stack.
 * Renders the wallpaper bitmap using the exact AlignedCropParams shared with Layer 3 (cutout).
 */
@Composable
fun WallpaperLayer(
    bitmap: Bitmap?,
    config: WallpaperConfig,
    scrimAlpha: Float = 0.2f,
    modifier: Modifier = Modifier
) {
    val colorFilter = WallpaperResources.colorFilterFor(config.filter, config.duotoneTintHex)
    val shouldBlur = config.filter == WallpaperFilter.BLUR && config.blurRadius > 0.5f

    Box(modifier = modifier.fillMaxSize().background(Color(0xFF070A12))) {
        if (bitmap != null && !bitmap.isRecycled) {
            val blurModifier = if (shouldBlur && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                Modifier.blur((config.blurRadius / 2f).dp)
            } else {
                Modifier
            }
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .then(blurModifier)
            ) {
                val crop = WallpaperTransform.computeAlignedCrop(
                    srcWidth = bitmap.width,
                    srcHeight = bitmap.height,
                    dstWidth = size.width.toInt(),
                    dstHeight = size.height.toInt(),
                    userScale = config.scale,
                    userOffsetX = config.offsetX,
                    userOffsetY = config.offsetY
                )
                val matrix = WallpaperTransform.toAndroidMatrix(crop)
                val paint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG or android.graphics.Paint.FILTER_BITMAP_FLAG)
                if (colorFilter != null) {
                    val cm = when (config.filter) {
                        WallpaperFilter.BW -> android.graphics.ColorMatrix().apply { setSaturation(0f) }
                        WallpaperFilter.DUOTONE -> {
                            val tint = Color(config.duotoneTintHex)
                            val r = tint.red
                            val g = tint.green
                            val b = tint.blue
                            android.graphics.ColorMatrix(
                                floatArrayOf(
                                    0.299f * (0.5f + r * 0.65f), 0.587f * (0.5f + r * 0.65f), 0.114f * (0.5f + r * 0.65f), 0f, 12f,
                                    0.299f * (0.5f + g * 0.65f), 0.587f * (0.5f + g * 0.65f), 0.114f * (0.5f + g * 0.65f), 0f, 12f,
                                    0.299f * (0.5f + b * 0.65f), 0.587f * (0.5f + b * 0.65f), 0.114f * (0.5f + b * 0.65f), 0f, 20f,
                                    0f, 0f, 0f, 1f, 0f
                                )
                            )
                        }
                        else -> null
                    }
                    if (cm != null) {
                        paint.colorFilter = android.graphics.ColorMatrixColorFilter(cm)
                    }
                }
                drawIntoCanvas { canvas ->
                    canvas.nativeCanvas.drawBitmap(bitmap, matrix, paint)
                }
            }
        }

        // Dim / Blur fallback overlay
        val extraDim = when (config.filter) {
            WallpaperFilter.DIM -> config.dimAlpha
            WallpaperFilter.BLUR -> if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) 0.28f else 0.08f
            else -> 0f
        }

        // Auto readability scrim at top & bottom edges
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0f to Color.Black.copy(alpha = (scrimAlpha + extraDim).coerceIn(0f, 0.7f)),
                        0.38f to Color.Black.copy(alpha = extraDim * 0.6f),
                        0.72f to Color.Black.copy(alpha = (extraDim * 0.7f + 0.12f).coerceIn(0f, 0.65f)),
                        1f to Color.Black.copy(alpha = (scrimAlpha + extraDim + 0.28f).coerceIn(0f, 0.85f))
                    )
                )
        )
    }
}
