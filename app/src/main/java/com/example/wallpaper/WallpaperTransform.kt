package com.example.wallpaper

import android.graphics.Matrix
import kotlin.math.max

/**
 * Pure Kotlin alignment math guaranteeing the wallpaper photo (Layer 1)
 * and the subject cutout PNG (Layer 3) transform with the exact same Matrix.
 */
data class AlignedCropParams(
    val scale: Float,
    val translateX: Float,
    val translateY: Float
)

object WallpaperTransform {

    fun computeAlignedCrop(
        srcWidth: Int,
        srcHeight: Int,
        dstWidth: Int,
        dstHeight: Int,
        userScale: Float,
        userOffsetX: Float,
        userOffsetY: Float
    ): AlignedCropParams {
        if (srcWidth <= 0 || srcHeight <= 0 || dstWidth <= 0 || dstHeight <= 0) {
            return AlignedCropParams(scale = 1f, translateX = 0f, translateY = 0f)
        }
        val baseScale = max(
            dstWidth.toFloat() / srcWidth.toFloat(),
            dstHeight.toFloat() / srcHeight.toFloat()
        )
        val totalScale = baseScale * userScale.coerceIn(1f, 4f)
        val scaledW = srcWidth * totalScale
        val scaledH = srcHeight * totalScale

        val maxPanX = max(0f, (scaledW - dstWidth) / 2f)
        val maxPanY = max(0f, (scaledH - dstHeight) / 2f)

        val clampedOffsetX = userOffsetX.coerceIn(-maxPanX, maxPanX)
        val clampedOffsetY = userOffsetY.coerceIn(-maxPanY, maxPanY)

        val tx = (dstWidth - scaledW) / 2f + clampedOffsetX
        val ty = (dstHeight - scaledH) / 2f + clampedOffsetY

        return AlignedCropParams(scale = totalScale, translateX = tx, translateY = ty)
    }

    fun toAndroidMatrix(params: AlignedCropParams): Matrix {
        return Matrix().apply {
            setScale(params.scale, params.scale)
            postTranslate(params.translateX, params.translateY)
        }
    }

    /**
     * Maps a destination viewport rect (e.g. the clock bounding box in screen px)
     * back into source bitmap normalized coordinates [0f..1f] for overlap checking.
     */
    fun mapViewportRectToNormalizedSource(
        rectLeft: Float,
        rectTop: Float,
        rectRight: Float,
        rectBottom: Float,
        params: AlignedCropParams,
        srcWidth: Int,
        srcHeight: Int
    ): NormalizedRect {
        if (params.scale <= 0f || srcWidth <= 0 || srcHeight <= 0) {
            return NormalizedRect(0f, 0f, 0f, 0f)
        }
        val l = ((rectLeft - params.translateX) / params.scale / srcWidth).coerceIn(0f, 1f)
        val t = ((rectTop - params.translateY) / params.scale / srcHeight).coerceIn(0f, 1f)
        val r = ((rectRight - params.translateX) / params.scale / srcWidth).coerceIn(0f, 1f)
        val b = ((rectBottom - params.translateY) / params.scale / srcHeight).coerceIn(0f, 1f)
        return NormalizedRect(l, t, r, b)
    }
}

data class NormalizedRect(
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float
) {
    val isValid: Boolean get() = right > left && bottom > top
}
