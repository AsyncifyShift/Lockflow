package com.example.depth

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest

/**
 * Caches subject cutout PNGs in filesDir/cutouts/ keyed by a SHA-256 hash of
 * the wallpaper source + crop parameters, so segmentation never re-runs at lock time.
 */
class DepthCutoutCache(private val context: Context) {

    private val cutoutDir: File = File(context.filesDir, "cutouts").apply { mkdirs() }

    fun buildCacheKey(sourceValue: String, versionTag: String = "v1"): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest("$sourceValue|$versionTag".toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }.take(24)
    }

    fun fileFor(cacheKey: String): File = File(cutoutDir, "cutout_$cacheKey.png")

    suspend fun loadCutout(cacheKey: String): Bitmap? = withContext(Dispatchers.IO) {
        val file = fileFor(cacheKey)
        if (!file.exists()) return@withContext null
        runCatching {
            val opts = BitmapFactory.Options().apply {
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            BitmapFactory.decodeFile(file.absolutePath, opts)
        }.getOrNull()
    }

    suspend fun saveCutout(cacheKey: String, bitmap: Bitmap): File = withContext(Dispatchers.IO) {
        val file = fileFor(cacheKey)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 95, out)
        }
        file
    }

    fun listCachedReferences(): List<String> {
        return cutoutDir.listFiles()
            ?.filter { it.isFile && it.extension == "png" }
            ?.map { it.name }
            .orEmpty()
    }

    /**
     * Checks how much of the clock bounding rect overlaps opaque subject pixels.
     * Returns ratio [0f..1f]; values > 0.03f mean the depth effect is visibly intersecting.
     */
    fun computeSubjectOverlapRatio(
        cutout: Bitmap,
        normLeft: Float,
        normTop: Float,
        normRight: Float,
        normBottom: Float
    ): Float {
        if (cutout.isRecycled || normRight <= normLeft || normBottom <= normTop) return 0f
        val startX = (normLeft * cutout.width).toInt().coerceIn(0, cutout.width - 1)
        val endX = (normRight * cutout.width).toInt().coerceIn(startX + 1, cutout.width)
        val startY = (normTop * cutout.height).toInt().coerceIn(0, cutout.height - 1)
        val endY = (normBottom * cutout.height).toInt().coerceIn(startY + 1, cutout.height)

        val stepX = ((endX - startX) / 24).coerceAtLeast(1)
        val stepY = ((endY - startY) / 16).coerceAtLeast(1)

        var opaqueCount = 0
        var totalSamples = 0
        var y = startY
        while (y < endY) {
            var x = startX
            while (x < endX) {
                val alpha = (cutout.getPixel(x, y) ushr 24) and 0xFF
                if (alpha > 120) opaqueCount++
                totalSamples++
                x += stepX
            }
            y += stepY
        }
        return if (totalSamples == 0) 0f else opaqueCount.toFloat() / totalSamples.toFloat()
    }

    fun hasMeaningfulSubject(cutout: Bitmap): Boolean {
        if (cutout.isRecycled) return false
        val stepX = (cutout.width / 32).coerceAtLeast(1)
        val stepY = (cutout.height / 48).coerceAtLeast(1)
        var opaque = 0
        var total = 0
        var y = 0
        while (y < cutout.height) {
            var x = 0
            while (x < cutout.width) {
                val alpha = (cutout.getPixel(x, y) ushr 24) and 0xFF
                if (alpha > 140) opaque++
                total++
                x += stepX
            }
            y += stepY
        }
        val ratio = if (total == 0) 0f else opaque.toFloat() / total.toFloat()
        return ratio in 0.03f..0.94f
    }
}
