package com.example.depth

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import androidx.compose.foundation.Canvas as ComposeCanvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material.icons.rounded.Brush
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.model.WallpaperConfig
import com.example.core.theme.LockFlowTokens
import com.example.core.ui.FrostedGlassSurface
import com.example.core.ui.FrostedPillButton
import com.example.wallpaper.WallpaperTransform

/**
 * Interactive manual mask brush editor for adding or erasing subject cutout regions.
 * Supports adjustable brush size, live cyan mask preview, and multi-step undo.
 */
@Composable
fun MaskBrushEditor(
    wallpaperBitmap: Bitmap,
    initialCutout: Bitmap?,
    wallpaperConfig: WallpaperConfig,
    onSaveCutout: (Bitmap) -> Unit,
    onCancel: () -> Unit
) {
    val workingBitmap = remember(initialCutout, wallpaperBitmap) {
        val base = initialCutout?.copy(Bitmap.Config.ARGB_8888, true)
            ?: Bitmap.createBitmap(wallpaperBitmap.width, wallpaperBitmap.height, Bitmap.Config.ARGB_8888)
        base
    }
    val undoStack = remember { mutableStateListOf<Bitmap>() }
    var revision by remember { mutableIntStateOf(0) }
    var isAddMode by remember { mutableStateOf(true) }
    var brushRadiusPx by remember { mutableFloatStateOf(46f) }

    val scaledWallpaper = remember(wallpaperBitmap, workingBitmap) {
        if (wallpaperBitmap.width == workingBitmap.width && wallpaperBitmap.height == workingBitmap.height) {
            wallpaperBitmap
        } else {
            Bitmap.createScaledBitmap(wallpaperBitmap, workingBitmap.width, workingBitmap.height, true)
        }
    }

    fun applyStroke(screenX: Float, screenY: Float, viewW: Float, viewH: Float) {
        val crop = WallpaperTransform.computeAlignedCrop(
            srcWidth = workingBitmap.width,
            srcHeight = workingBitmap.height,
            dstWidth = viewW.toInt(),
            dstHeight = viewH.toInt(),
            userScale = wallpaperConfig.scale,
            userOffsetX = wallpaperConfig.offsetX,
            userOffsetY = wallpaperConfig.offsetY
        )
        if (crop.scale <= 0f) return
        val bx = (screenX - crop.translateX) / crop.scale
        val by = (screenY - crop.translateY) / crop.scale
        val bRadius = brushRadiusPx / crop.scale

        val canvas = Canvas(workingBitmap)
        if (isAddMode) {
            // Paint source wallpaper pixels into mask circle
            val temp = Bitmap.createBitmap(workingBitmap.width, workingBitmap.height, Bitmap.Config.ARGB_8888)
            val tc = Canvas(temp)
            val maskPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            tc.drawCircle(bx, by, bRadius, maskPaint)
            val srcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.SRC_IN)
            }
            tc.drawBitmap(scaledWallpaper, 0f, 0f, srcPaint)
            canvas.drawBitmap(temp, 0f, 0f, null)
            temp.recycle()
        } else {
            val erasePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
            }
            canvas.drawCircle(bx, by, bRadius, erasePaint)
        }
        revision++
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(LockFlowTokens.Obsidian)
    ) {
        ComposeCanvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(isAddMode, brushRadiusPx) {
                    detectDragGestures(
                        onDragStart = { offset ->
                            if (undoStack.size > 12) {
                                undoStack.removeAt(0).recycle()
                            }
                            undoStack.add(workingBitmap.copy(Bitmap.Config.ARGB_8888, true))
                            applyStroke(offset.x, offset.y, size.width.toFloat(), size.height.toFloat())
                        },
                        onDrag = { change, _ ->
                            change.consume()
                            applyStroke(change.position.x, change.position.y, size.width.toFloat(), size.height.toFloat())
                        }
                    )
                }
        ) {
            // Observe revision so strokes re-render immediately
            val rev = revision
            val crop = WallpaperTransform.computeAlignedCrop(
                srcWidth = workingBitmap.width,
                srcHeight = workingBitmap.height,
                dstWidth = size.width.toInt(),
                dstHeight = size.height.toInt(),
                userScale = wallpaperConfig.scale,
                userOffsetX = wallpaperConfig.offsetX,
                userOffsetY = wallpaperConfig.offsetY
            )
            val matrix = WallpaperTransform.toAndroidMatrix(crop)
            drawIntoCanvas { canvas ->
                val bgPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { alpha = 155 }
                canvas.nativeCanvas.drawBitmap(wallpaperBitmap, matrix, bgPaint)

                val maskPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
                    colorFilter = android.graphics.ColorMatrixColorFilter(
                        android.graphics.ColorMatrix(
                            floatArrayOf(
                                0.2f, 0f, 0f, 0f, 20f,
                                0f, 0.85f, 0f, 0f, 180f,
                                0f, 0f, 1f, 0f, 255f,
                                0f, 0f, 0f, 0.72f, 0f
                            )
                        )
                    )
                }
                if (rev >= 0) {
                    canvas.nativeCanvas.drawBitmap(workingBitmap, matrix, maskPaint)
                }
            }
        }

        // Top controls
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FrostedPillButton(text = "Cancel", onClick = onCancel, testTag = "mask_cancel_button")
            Text(
                text = "Refine Subject Mask",
                style = MaterialTheme.typography.titleMedium,
                color = androidx.compose.ui.graphics.Color.White
            )
            FrostedPillButton(
                text = "Save",
                emphasized = true,
                onClick = { onSaveCutout(workingBitmap.copy(Bitmap.Config.ARGB_8888, false)) },
                testTag = "mask_save_button"
            )
        }

        // Bottom brush toolbar
        FrostedGlassSurface(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(16.dp),
            shape = RoundedCornerShape(LockFlowTokens.RadiusCard)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FrostedPillButton(
                        text = "Add",
                        leadingIcon = Icons.Rounded.Brush,
                        emphasized = isAddMode,
                        onClick = { isAddMode = true },
                        modifier = Modifier.weight(1f),
                        testTag = "mask_add_mode"
                    )
                    FrostedPillButton(
                        text = "Erase",
                        leadingIcon = Icons.Rounded.CleaningServices,
                        emphasized = !isAddMode,
                        onClick = { isAddMode = false },
                        modifier = Modifier.weight(1f),
                        testTag = "mask_erase_mode"
                    )
                    IconButton(
                        onClick = {
                            if (undoStack.isNotEmpty()) {
                                val prev = undoStack.removeAt(undoStack.lastIndex)
                                val canvas = Canvas(workingBitmap)
                                canvas.drawColor(Color.TRANSPARENT, PorterDuff.Mode.CLEAR)
                                canvas.drawBitmap(prev, 0f, 0f, null)
                                prev.recycle()
                                revision++
                            }
                        },
                        enabled = undoStack.isNotEmpty(),
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .testTag("mask_undo_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.Undo,
                            contentDescription = "Undo stroke",
                            tint = androidx.compose.ui.graphics.Color.White.copy(
                                alpha = if (undoStack.isNotEmpty()) 1f else 0.4f
                            )
                        )
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "Brush",
                        style = MaterialTheme.typography.labelLarge,
                        color = androidx.compose.ui.graphics.Color.White
                    )
                    Slider(
                        value = brushRadiusPx,
                        onValueChange = { brushRadiusPx = it },
                        valueRange = 18f..120f,
                        colors = SliderDefaults.colors(
                            thumbColor = LockFlowTokens.ElectricIce,
                            activeTrackColor = LockFlowTokens.ElectricIce
                        ),
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }
    }
}
