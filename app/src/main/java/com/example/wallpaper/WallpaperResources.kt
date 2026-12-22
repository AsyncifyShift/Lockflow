package com.example.wallpaper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.palette.graphics.Palette
import com.example.R
import com.example.core.model.WallpaperConfig
import com.example.core.model.WallpaperFilter
import com.example.core.model.WallpaperSourceType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.max

data class WallpaperPaletteResult(
    val accentColor: Color,
    val lightAccentColor: Color,
    val darkMutedColor: Color,
    val suggestedScrimAlpha: Float,
    val isTopBright: Boolean
)

object WallpaperResources {

    val bundledWallpapers = listOf(
        "alpine_peak" to "Alpine Peak",
        "dune_hiker" to "Desert Solitude",
        "sea_stack" to "Aurora Monolith"
    )

    fun drawableForBundled(key: String): Int = when (key) {
        "dune_hiker" -> R.drawable.img_wall_dune_hiker
        "sea_stack" -> R.drawable.img_wall_sea_stack
        else -> R.drawable.img_wall_alpine_peak
    }

    /**
     * Decodes a downscaled RGB_565 bitmap (max long side ~2048px) for memory safety.
     */
    suspend fun decodeWallpaperBitmap(
        context: Context,
        config: WallpaperConfig,
        maxDimension: Int = 2048,
        preferredConfig: Bitmap.Config = Bitmap.Config.RGB_565
    ): Bitmap? = withContext(Dispatchers.IO) {
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            if (config.sourceType == WallpaperSourceType.BUNDLED) {
                BitmapFactory.decodeResource(context.resources, drawableForBundled(config.sourceValue), bounds)
            } else {
                val uri = Uri.parse(config.sourceValue)
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, bounds)
                }
            }

            val sampleSize = calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDimension)
            val opts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = preferredConfig
            }

            val raw = if (config.sourceType == WallpaperSourceType.BUNDLED) {
                BitmapFactory.decodeResource(context.resources, drawableForBundled(config.sourceValue), opts)
            } else {
                val uri = Uri.parse(config.sourceValue)
                context.contentResolver.openInputStream(uri)?.use { stream ->
                    BitmapFactory.decodeStream(stream, null, opts)
                }
            } ?: return@runCatching null

            val longSide = max(raw.width, raw.height)
            if (longSide > maxDimension) {
                val scale = maxDimension.toFloat() / longSide.toFloat()
                val scaled = Bitmap.createScaledBitmap(
                    raw,
                    (raw.width * scale).toInt().coerceAtLeast(1),
                    (raw.height * scale).toInt().coerceAtLeast(1),
                    true
                )
                if (scaled !== raw) raw.recycle()
                scaled
            } else {
                raw
            }
        }.getOrNull()
    }

    private fun calculateInSampleSize(width: Int, height: Int, maxDim: Int): Int {
        var sample = 1
        while (width / sample > maxDim * 2 || height / sample > maxDim * 2) {
            sample *= 2
        }
        return sample
    }

    fun colorFilterFor(filter: WallpaperFilter, duotoneTintHex: Long): ColorFilter? {
        return when (filter) {
            WallpaperFilter.NATURAL, WallpaperFilter.BLUR, WallpaperFilter.DIM -> null
            WallpaperFilter.BW -> ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
            WallpaperFilter.DUOTONE -> {
                val tint = Color(duotoneTintHex)
                val r = tint.red
                val g = tint.green
                val b = tint.blue
                ColorFilter.colorMatrix(
                    ColorMatrix(
                        floatArrayOf(
                            0.299f * (0.5f + r * 0.65f), 0.587f * (0.5f + r * 0.65f), 0.114f * (0.5f + r * 0.65f), 0f, 12f,
                            0.299f * (0.5f + g * 0.65f), 0.587f * (0.5f + g * 0.65f), 0.114f * (0.5f + g * 0.65f), 0f, 12f,
                            0.299f * (0.5f + b * 0.65f), 0.587f * (0.5f + b * 0.65f), 0.114f * (0.5f + b * 0.65f), 0f, 20f,
                            0f, 0f, 0f, 1f, 0f
                        )
                    )
                )
            }
        }
    }

    suspend fun extractPalette(bitmap: Bitmap): WallpaperPaletteResult = withContext(Dispatchers.Default) {
        val sample = if (bitmap.config == Bitmap.Config.RGB_565) bitmap else bitmap
        val palette = Palette.from(sample).maximumColorCount(16).generate()
        val accentInt = palette.getLightVibrantColor(
            palette.getVibrantColor(
                palette.getLightMutedColor(0xFFFFFFFF.toInt())
            )
        )
        val lightAccentInt = palette.getLightVibrantColor(0xFFEAF3FF.toInt())
        val darkMutedInt = palette.getDarkMutedColor(0xFF0E1424.toInt())

        // Sample average luminance of upper third for auto scrim readability
        val topH = (bitmap.height * 0.35f).toInt().coerceAtLeast(1)
        var lumSum = 0.0
        var count = 0
        val stepX = (bitmap.width / 16).coerceAtLeast(1)
        val stepY = (topH / 12).coerceAtLeast(1)
        var y = 0
        while (y < topH) {
            var x = 0
            while (x < bitmap.width) {
                val px = bitmap.getPixel(x, y)
                val r = android.graphics.Color.red(px) / 255.0
                val g = android.graphics.Color.green(px) / 255.0
                val b = android.graphics.Color.blue(px) / 255.0
                lumSum += (0.2126 * r + 0.7152 * g + 0.0722 * b)
                count++
                x += stepX
            }
            y += stepY
        }
        val avgLum = if (count > 0) (lumSum / count).toFloat() else 0.3f
        val scrimAlpha = when {
            avgLum > 0.72f -> 0.42f
            avgLum > 0.52f -> 0.28f
            else -> 0.14f
        }

        val contrastChecked = pickReadableClockColor(
            candidate = Color(lightAccentInt),
            backgroundLuminance = avgLum
        )

        WallpaperPaletteResult(
            accentColor = Color(accentInt),
            lightAccentColor = contrastChecked,
            darkMutedColor = Color(darkMutedInt),
            suggestedScrimAlpha = scrimAlpha,
            isTopBright = avgLum > 0.6f
        )
    }

    /**
     * Ensures the Palette-selected clock color stays legible against the wallpaper luminance
     * behind the clock (minimum ~3.2:1 contrast ratio for large display numerals).
     */
    fun pickReadableClockColor(candidate: Color, backgroundLuminance: Float): Color {
        val bgLum = backgroundLuminance.coerceIn(0f, 1f)
        if (contrastRatio(relativeLuminance(candidate), bgLum) >= 3.2f) return candidate

        // Lighten or darken smoothly depending on backdrop brightness
        val target = if (bgLum > 0.56f) Color(0xFF0E1424) else Color(0xF5F7FAFF)
        var t = 0.25f
        while (t <= 1f) {
            val blended = Color(
                red = candidate.red + (target.red - candidate.red) * t,
                green = candidate.green + (target.green - candidate.green) * t,
                blue = candidate.blue + (target.blue - candidate.blue) * t,
                alpha = 0.96f
            )
            if (contrastRatio(relativeLuminance(blended), bgLum) >= 3.2f) return blended
            t += 0.15f
        }
        return target
    }

    fun relativeLuminance(color: Color): Float {
        return (0.2126f * color.red + 0.7152f * color.green + 0.0722f * color.blue).coerceIn(0f, 1f)
    }

    fun contrastRatio(l1: Float, l2: Float): Float {
        val bright = maxOf(l1, l2)
        val dark = minOf(l1, l2)
        return (bright + 0.05f) / (dark + 0.05f)
    }
}
