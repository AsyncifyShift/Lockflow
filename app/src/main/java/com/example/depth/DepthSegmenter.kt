package com.example.depth

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.util.Log
import com.google.android.gms.common.moduleinstall.ModuleInstall
import com.google.android.gms.common.moduleinstall.ModuleInstallRequest
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.segmentation.subject.SubjectSegmentation
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenter
import com.google.mlkit.vision.segmentation.subject.SubjectSegmenterOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import java.nio.FloatBuffer
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.max

data class SegmentationResult(
    val cutoutBitmap: Bitmap?,
    val cacheKey: String,
    val hasSubject: Boolean,
    val usedFallbackHeuristic: Boolean = false
)

/**
 * Generates transparent ARGB_8888 subject cutout bitmaps once when a wallpaper is selected.
 * Runs ML Kit Subject Segmentation on Dispatchers.Default when the optional Play Services
 * module is installed (requesting a background download otherwise), feathers alpha edges 1-2px,
 * and caches to filesDir. Falls back seamlessly to a sky-contrast silhouette matte when the
 * module is downloading or unavailable.
 */
class DepthSegmenter(
    private val context: Context,
    private val cache: DepthCutoutCache
) {

    private val downloadRequested = AtomicBoolean(false)

    suspend fun getOrGenerateCutout(
        sourceKey: String,
        wallpaperBitmap: Bitmap,
        forceRegenerate: Boolean = false
    ): SegmentationResult = withContext(Dispatchers.Default) {
        val cacheKey = cache.buildCacheKey(sourceKey)

        if (!forceRegenerate) {
            val cached = cache.loadCutout(cacheKey)
            if (cached != null) {
                return@withContext SegmentationResult(
                    cutoutBitmap = cached,
                    cacheKey = cacheKey,
                    hasSubject = cache.hasMeaningfulSubject(cached)
                )
            }
        }

        // Downscale copy for fast segmentation (max long side ~1280 for ML Kit speed, keeps aspect ratio)
        val segBitmap = downscaleIfNeeded(wallpaperBitmap, 1280)

        val mlResult = runMlKitSegmentation(segBitmap)
        var cutout: Bitmap? = null
        var usedFallback = false

        if (mlResult != null && cache.hasMeaningfulSubject(mlResult)) {
            cutout = featherAlphaEdges(mlResult)
            if (cutout !== mlResult) mlResult.recycle()
        } else {
            mlResult?.recycle()
            // Graceful horizon/sky matte fallback for bundled landscape peaks/monoliths or emulator
            val fallback = generateSkyContrastSilhouetteFallback(segBitmap)
            if (fallback != null && cache.hasMeaningfulSubject(fallback)) {
                cutout = featherAlphaEdges(fallback)
                if (cutout !== fallback) fallback.recycle()
                usedFallback = true
            } else {
                fallback?.recycle()
            }
        }

        if (segBitmap !== wallpaperBitmap) {
            segBitmap.recycle()
        }

        if (cutout != null) {
            cache.saveCutout(cacheKey, cutout)
            SegmentationResult(
                cutoutBitmap = cutout,
                cacheKey = cacheKey,
                hasSubject = true,
                usedFallbackHeuristic = usedFallback
            )
        } else {
            SegmentationResult(
                cutoutBitmap = null,
                cacheKey = cacheKey,
                hasSubject = false
            )
        }
    }

    private suspend fun isMlKitModuleAvailable(segmenter: SubjectSegmenter): Boolean {
        return runCatching {
            val moduleInstallClient = ModuleInstall.getClient(context)
            suspendCancellableCoroutine<Boolean> { continuation ->
                moduleInstallClient.areModulesAvailable(segmenter)
                    .addOnSuccessListener { response ->
                        val available = response.areModulesAvailable()
                        if (!available && downloadRequested.compareAndSet(false, true)) {
                            val request = ModuleInstallRequest.newBuilder()
                                .addApi(segmenter)
                                .build()
                            moduleInstallClient.installModules(request)
                                .addOnFailureListener {
                                    // Allow a future retry if the user taps "Re-detect subject"
                                    downloadRequested.set(false)
                                }
                        }
                        if (continuation.isActive) continuation.resume(available)
                    }
                    .addOnFailureListener {
                        if (continuation.isActive) continuation.resume(false)
                    }
            }
        }.getOrDefault(false)
    }

    private suspend fun runMlKitSegmentation(bitmap: Bitmap): Bitmap? = runCatching {
        val options = SubjectSegmenterOptions.Builder()
            .enableForegroundConfidenceMask()
            .enableForegroundBitmap()
            .build()
        val segmenter = SubjectSegmentation.getClient(options)

        val ready = isMlKitModuleAvailable(segmenter)
        if (!ready) {
            Log.i("DepthSegmenter", "ML Kit subject segmentation module not yet downloaded; using local silhouette fallback.")
            segmenter.close()
            return@runCatching null
        }

        val argbBitmap = if (bitmap.config == Bitmap.Config.ARGB_8888) {
            bitmap
        } else {
            bitmap.copy(Bitmap.Config.ARGB_8888, false)
        }
        val inputImage = InputImage.fromBitmap(argbBitmap, 0)

        val result = suspendCancellableCoroutine<Bitmap?> { continuation ->
            segmenter.process(inputImage)
                .addOnSuccessListener { segResult ->
                    val maskBuffer = segResult.foregroundConfidenceMask
                    val output = if (maskBuffer != null) {
                        applyConfidenceMask(argbBitmap, maskBuffer)
                    } else {
                        segResult.foregroundBitmap?.copy(Bitmap.Config.ARGB_8888, false)
                    }
                    segmenter.close()
                    if (continuation.isActive) continuation.resume(output)
                }
                .addOnFailureListener { error ->
                    Log.w("DepthSegmenter", "ML Kit segmentation unavailable: ${error.message}")
                    segmenter.close()
                    if (continuation.isActive) continuation.resume(null)
                }
        }
        if (argbBitmap !== bitmap) argbBitmap.recycle()
        result
    }.getOrNull()

    private fun applyConfidenceMask(src: Bitmap, mask: FloatBuffer): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        mask.rewind()
        for (i in pixels.indices) {
            val confidence = if (mask.hasRemaining()) mask.get() else 0f
            val alpha = when {
                confidence > 0.65f -> 255
                confidence < 0.25f -> 0
                else -> (((confidence - 0.25f) / 0.40f) * 255f).toInt().coerceIn(0, 255)
            }
            pixels[i] = (pixels[i] and 0x00FFFFFF) or (alpha shl 24)
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, w, 0, 0, w, h)
        }
    }

    /**
     * Secondary on-device matte generator for dramatic sky-backed subjects (peaks, silhouettes, monoliths)
     * when ML Kit Play Services module is not yet downloaded or unavailable offline.
     */
    private fun generateSkyContrastSilhouetteFallback(src: Bitmap): Bitmap? {
        val w = src.width
        val h = src.height
        val argb = if (src.config == Bitmap.Config.ARGB_8888) src else src.copy(Bitmap.Config.ARGB_8888, false)
        val pixels = IntArray(w * h)
        argb.getPixels(pixels, 0, w, 0, 0, w, h)
        if (argb !== src) argb.recycle()

        // Estimate sky color gradient row-by-row from outer left/right sky edges in upper 68%
        val alphaMask = ByteArray(w * h)
        val edgeSamples = (w * 0.08f).toInt().coerceAtLeast(3)

        var refR = 0
        var refG = 0
        var refB = 0
        var refCount = 0
        for (y in 0 until (h * 0.14f).toInt().coerceAtLeast(1)) {
            for (x in 0 until w step 8) {
                val px = pixels[y * w + x]
                refR += Color.red(px)
                refG += Color.green(px)
                refB += Color.blue(px)
                refCount++
            }
        }
        if (refCount == 0) return null
        val skyTopR = refR / refCount
        val skyTopG = refG / refCount
        val skyTopB = refB / refCount

        // Flood-fill sky downwards from top border using per-row smooth tolerance
        val visited = BooleanArray(w * h)
        val queue = IntArray(w * h)
        var head = 0
        var tail = 0

        for (x in 0 until w) {
            queue[tail++] = x
            visited[x] = true
        }

        while (head < tail) {
            val idx = queue[head++]
            val x = idx % w
            val y = idx / w
            if (y > (h * 0.78f).toInt()) continue

            val px = pixels[idx]
            val r = Color.red(px)
            val g = Color.green(px)
            val b = Color.blue(px)

            // Reference blends top sky with local edge sky to handle sunset/twilight gradients
            val leftEdge = pixels[y * w + (x.coerceAtMost(edgeSamples - 1))]
            val rightEdge = pixels[y * w + (w - 1 - ((w - 1 - x).coerceAtMost(edgeSamples - 1)))]
            val edgeR = (Color.red(leftEdge) + Color.red(rightEdge)) / 2
            val edgeG = (Color.green(leftEdge) + Color.green(rightEdge)) / 2
            val edgeB = (Color.blue(leftEdge) + Color.blue(rightEdge)) / 2

            val dTop = abs(r - skyTopR) + abs(g - skyTopG) + abs(b - skyTopB)
            val dEdge = abs(r - edgeR) + abs(g - edgeG) + abs(b - edgeB)
            val rowLum = (r * 0.299f + g * 0.587f + b * 0.114f)
            val edgeLum = (edgeR * 0.299f + edgeG * 0.587f + edgeB * 0.114f)

            val isSky = dTop < 115 || (dEdge < 62 && abs(rowLum - edgeLum) < 28f)
            if (isSky) {
                alphaMask[idx] = 1 // mark as background/sky
                val n1 = idx - 1
                val n2 = idx + 1
                val n3 = idx + w
                if (x > 0 && !visited[n1]) { visited[n1] = true; queue[tail++] = n1 }
                if (x < w - 1 && !visited[n2]) { visited[n2] = true; queue[tail++] = n2 }
                if (y < h - 1 && !visited[n3]) { visited[n3] = true; queue[tail++] = n3 }
            }
        }

        // Keep only pixels NOT marked as sky
        var foregroundCount = 0
        for (i in pixels.indices) {
            if (alphaMask[i].toInt() == 1) {
                pixels[i] = pixels[i] and 0x00FFFFFF
            } else {
                foregroundCount++
                pixels[i] = pixels[i] or (0xFF shl 24)
            }
        }
        val fgRatio = foregroundCount.toFloat() / pixels.size.toFloat()
        if (fgRatio < 0.04f || fgRatio > 0.90f) return null

        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, w, 0, 0, w, h)
        }
    }

    /**
     * Feathers the alpha channel 1-2px with a lightweight 3x3 box blur for crisp anti-aliased edges.
     */
    private fun featherAlphaEdges(src: Bitmap): Bitmap {
        val w = src.width
        val h = src.height
        val pixels = IntArray(w * h)
        src.getPixels(pixels, 0, w, 0, 0, w, h)
        val out = pixels.copyOf()

        for (y in 1 until h - 1) {
            val row = y * w
            for (x in 1 until w - 1) {
                val idx = row + x
                val aCenter = (pixels[idx] ushr 24) and 0xFF
                val aUp = (pixels[idx - w] ushr 24) and 0xFF
                val aDown = (pixels[idx + w] ushr 24) and 0xFF
                val aLeft = (pixels[idx - 1] ushr 24) and 0xFF
                val aRight = (pixels[idx + 1] ushr 24) and 0xFF
                // Smooth only along silhouette boundary
                if (aCenter != aUp || aCenter != aDown || aCenter != aLeft || aCenter != aRight) {
                    val avg = (aCenter * 2 + aUp + aDown + aLeft + aRight) / 6
                    out[idx] = (pixels[idx] and 0x00FFFFFF) or (avg shl 24)
                }
            }
        }
        return Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply {
            setPixels(out, 0, w, 0, 0, w, h)
        }
    }

    private fun downscaleIfNeeded(bitmap: Bitmap, maxLongSide: Int): Bitmap {
        val longSide = max(bitmap.width, bitmap.height)
        if (longSide <= maxLongSide) return bitmap
        val ratio = maxLongSide.toFloat() / longSide.toFloat()
        return Bitmap.createScaledBitmap(
            bitmap,
            (bitmap.width * ratio).toInt().coerceAtLeast(1),
            (bitmap.height * ratio).toInt().coerceAtLeast(1),
            true
        )
    }
}
