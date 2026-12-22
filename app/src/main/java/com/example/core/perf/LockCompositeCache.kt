package com.example.core.perf

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Trace
import android.util.Log
import android.util.LruCache
import com.example.core.model.LockScreenPage
import com.example.core.theme.LockFlowTokens
import com.example.wallpaper.WallpaperTransform
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class WakeLatencySample(
    val timestampMs: Long,
    val source: String,
    val firstFrameMs: Long,
    val preRenderedHit: Boolean
)

data class SwipeHandoffSample(
    val timestampMs: Long,
    val handoffMs: Long,
    val droppedFrames: Int,
    val source: String
)

/**
 * Tracks SCREEN_OFF -> ready, SCREEN_ON -> first frame, and swipe-up -> real keyguard handoff
 * latency using Trace sections and Choreographer callbacks. Counts dropped frames (> 16ms).
 */
class LockPerfMetrics {
    private val _lastScreenOffToReadyMs = MutableStateFlow(0L)
    val lastScreenOffToReadyMs: StateFlow<Long> = _lastScreenOffToReadyMs.asStateFlow()

    private val _lastScreenOnToFrameMs = MutableStateFlow(0L)
    val lastScreenOnToFrameMs: StateFlow<Long> = _lastScreenOnToFrameMs.asStateFlow()

    private val _lastSwipeHandoffMs = MutableStateFlow(0L)
    val lastSwipeHandoffMs: StateFlow<Long> = _lastSwipeHandoffMs.asStateFlow()

    private val _lastSwipeDroppedFrames = MutableStateFlow(0)
    val lastSwipeDroppedFrames: StateFlow<Int> = _lastSwipeDroppedFrames.asStateFlow()

    private val _samples = MutableStateFlow<List<WakeLatencySample>>(emptyList())
    val samples: StateFlow<List<WakeLatencySample>> = _samples.asStateFlow()

    private val _swipeSamples = MutableStateFlow<List<SwipeHandoffSample>>(emptyList())
    val swipeSamples: StateFlow<List<SwipeHandoffSample>> = _swipeSamples.asStateFlow()

    private var screenOffStartNs: Long = 0L
    private var screenOnStartNs: Long = 0L
    private var swipeStartNs: Long = 0L
    private var lastFrameNs: Long = 0L
    private var swipeDroppedFrameCount: Int = 0

    fun markScreenOffStart() {
        screenOffStartNs = System.nanoTime()
        runCatching { Trace.beginSection("LockFlow_ScreenOffToReady") }
    }

    fun markScreenOffReady() {
        if (screenOffStartNs == 0L) return
        val elapsedMs = ((System.nanoTime() - screenOffStartNs) / 1_000_000L).coerceAtLeast(0L)
        screenOffStartNs = 0L
        _lastScreenOffToReadyMs.value = elapsedMs
        runCatching { Trace.endSection() }
        Log.i(TAG, "SCREEN_OFF -> ready in ${elapsedMs}ms")
    }

    fun markScreenOnStart() {
        screenOnStartNs = System.nanoTime()
        runCatching { Trace.beginSection("LockFlow_ScreenOnToFirstFrame") }
    }

    fun markFirstFrameDrawn(source: String, preRenderedHit: Boolean) {
        if (screenOnStartNs == 0L) return
        val elapsedMs = ((System.nanoTime() - screenOnStartNs) / 1_000_000L).coerceAtLeast(0L)
        screenOnStartNs = 0L
        _lastScreenOnToFrameMs.value = elapsedMs
        runCatching { Trace.endSection() }
        val entry = WakeLatencySample(
            timestampMs = System.currentTimeMillis(),
            source = source,
            firstFrameMs = elapsedMs,
            preRenderedHit = preRenderedHit
        )
        _samples.value = (listOf(entry) + _samples.value).take(12)
        Log.i(TAG, "SCREEN_ON -> first frame ($source) in ${elapsedMs}ms (compositeHit=$preRenderedHit)")
    }

    fun markSwipeStart() {
        val now = System.nanoTime()
        swipeStartNs = now
        lastFrameNs = now
        swipeDroppedFrameCount = 0
        runCatching { Trace.beginSection("LockFlow_SwipeToKeyguard") }
    }

    fun recordSwipeFrame(frameTimeNs: Long) {
        if (swipeStartNs == 0L) return
        val deltaMs = (frameTimeNs - lastFrameNs) / 1_000_000L
        lastFrameNs = frameTimeNs
        if (deltaMs > LockFlowTokens.JankyFrameThresholdMs) {
            swipeDroppedFrameCount += ((deltaMs / LockFlowTokens.JankyFrameThresholdMs) - 1).toInt().coerceAtLeast(1)
        }
    }

    fun markKeyguardHandoffComplete(source: String) {
        if (swipeStartNs == 0L) return
        val elapsedMs = ((System.nanoTime() - swipeStartNs) / 1_000_000L).coerceAtLeast(0L)
        val dropped = swipeDroppedFrameCount
        swipeStartNs = 0L
        lastFrameNs = 0L
        swipeDroppedFrameCount = 0
        _lastSwipeHandoffMs.value = elapsedMs
        _lastSwipeDroppedFrames.value = dropped
        runCatching { Trace.endSection() }
        val entry = SwipeHandoffSample(
            timestampMs = System.currentTimeMillis(),
            handoffMs = elapsedMs,
            droppedFrames = dropped,
            source = source
        )
        _swipeSamples.value = (listOf(entry) + _swipeSamples.value).take(16)
        Log.i(TAG, "SWIPE -> keyguard ($source) in ${elapsedMs}ms (droppedFrames=$dropped)")
    }

    fun cancelSwipeTrace() {
        if (swipeStartNs == 0L) return
        swipeStartNs = 0L
        lastFrameNs = 0L
        swipeDroppedFrameCount = 0
        runCatching { Trace.endSection() }
    }

    val averageFirstFrameMs: Long
        get() {
            val list = _samples.value
            return if (list.isEmpty()) 0L else list.sumOf { it.firstFrameMs } / list.size
        }

    companion object {
        private const val TAG = "LockFlowPerf"
    }
}

/**
 * In-memory LruCache keeping decoded wallpaper, cutout, and pre-blurred passcode backdrop
 * bitmaps warm while the service runs, plus a disk-cached splash JPEG for zero-flash
 * windowBackground startup and an off-main-thread minute composite pre-renderer.
 */
class LockCompositeCache(private val context: Context) {

    private val splashFile = File(context.filesDir, "last_wallpaper_splash.jpg")

    private val memoryCache: LruCache<String, Bitmap> = object : LruCache<String, Bitmap>(maxCacheKb()) {
        override fun sizeOf(key: String, value: Bitmap): Int {
            return (value.byteCount / 1024).coerceAtLeast(1)
        }
    }

    @Volatile
    var latestComposite: Bitmap? = null
        private set

    @Volatile
    var latestBlurredBackdrop: Bitmap? = null
        private set

    @Volatile
    var latestBlurredKey: String? = null
        private set

    @Volatile
    var latestCompositeMinuteKey: String? = null
        private set

    fun putBitmap(key: String, bitmap: Bitmap) {
        if (!bitmap.isRecycled) {
            memoryCache.put(key, bitmap)
        }
    }

    fun getBitmap(key: String): Bitmap? {
        return memoryCache.get(key)?.takeIf { !it.isRecycled }
    }

    fun evictAll() {
        memoryCache.evictAll()
        latestComposite = null
        latestBlurredBackdrop = null
        latestBlurredKey = null
        latestCompositeMinuteKey = null
    }

    suspend fun saveSplashJpeg(bitmap: Bitmap) = withContext(Dispatchers.IO) {
        runCatching {
            val scale = (540f / maxOf(bitmap.width, bitmap.height)).coerceAtMost(1f)
            val w = (bitmap.width * scale).toInt().coerceAtLeast(1)
            val h = (bitmap.height * scale).toInt().coerceAtLeast(1)
            val small = Bitmap.createScaledBitmap(bitmap, w, h, true)
            FileOutputStream(splashFile).use { out ->
                small.compress(Bitmap.CompressFormat.JPEG, 78, out)
            }
            if (small !== bitmap) small.recycle()
        }
    }

    fun loadSplashJpeg(): Bitmap? {
        if (!splashFile.exists()) return null
        return runCatching {
            BitmapFactory.decodeFile(
                splashFile.absolutePath,
                BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
            )
        }.getOrNull()
    }

    /**
     * Generates and caches a silky blurred low-resolution wallpaper backdrop off the main thread.
     * Used by the cosmetic passcode screen so swipe-up performs ZERO decoding or RenderEffect
     * blur churn during the unlock transition.
     */
    suspend fun preRenderBlurredBackdrop(
        key: String,
        source: Bitmap?,
        radius: Int = 14
    ): Bitmap? = withContext(Dispatchers.Default) {
        if (source == null || source.isRecycled) return@withContext null
        if (key == latestBlurredKey && latestBlurredBackdrop?.isRecycled == false) {
            return@withContext latestBlurredBackdrop
        }
        val targetLong = 240f
        val scale = (targetLong / maxOf(source.width, source.height)).coerceAtMost(1f)
        val w = (source.width * scale).toInt().coerceAtLeast(16)
        val h = (source.height * scale).toInt().coerceAtLeast(16)
        val small = Bitmap.createScaledBitmap(source, w, h, true)
        val argb = small.copy(Bitmap.Config.ARGB_8888, true)
        if (small !== source) small.recycle()

        // Fast two-pass box blur on small buffer (~240px max): <4ms off main thread, zero runtime GPU cost
        val pixels = IntArray(w * h)
        argb.getPixels(pixels, 0, w, 0, 0, w, h)
        val blurred = fastBoxBlur(pixels, w, h, radius.coerceIn(2, 24), passes = 3)
        argb.setPixels(blurred, 0, w, 0, 0, w, h)

        // Subtle cool-dark veil for passcode key legibility
        val canvas = Canvas(argb)
        canvas.drawColor(Color.argb(95, 7, 10, 18))

        latestBlurredBackdrop = argb
        latestBlurredKey = key
        argb
    }

    private fun fastBoxBlur(src: IntArray, w: Int, h: Int, radius: Int, passes: Int): IntArray {
        var current = src.copyOf()
        var temp = IntArray(src.size)
        val div = radius * 2 + 1
        repeat(passes) {
            // Horizontal pass
            for (y in 0 until h) {
                val row = y * w
                var rSum = 0
                var gSum = 0
                var bSum = 0
                for (i in -radius..radius) {
                    val c = current[row + i.coerceIn(0, w - 1)]
                    rSum += (c shr 16) and 0xFF
                    gSum += (c shr 8) and 0xFF
                    bSum += c and 0xFF
                }
                for (x in 0 until w) {
                    temp[row + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                    val outIdx = (x - radius).coerceIn(0, w - 1)
                    val inIdx = (x + radius + 1).coerceIn(0, w - 1)
                    val cOut = current[row + outIdx]
                    val cIn = current[row + inIdx]
                    rSum += ((cIn shr 16) and 0xFF) - ((cOut shr 16) and 0xFF)
                    gSum += ((cIn shr 8) and 0xFF) - ((cOut shr 8) and 0xFF)
                    bSum += (cIn and 0xFF) - (cOut and 0xFF)
                }
            }
            // Vertical pass
            for (x in 0 until w) {
                var rSum = 0
                var gSum = 0
                var bSum = 0
                for (i in -radius..radius) {
                    val c = temp[i.coerceIn(0, h - 1) * w + x]
                    rSum += (c shr 16) and 0xFF
                    gSum += (c shr 8) and 0xFF
                    bSum += c and 0xFF
                }
                for (y in 0 until h) {
                    current[y * w + x] = (0xFF shl 24) or ((rSum / div) shl 16) or ((gSum / div) shl 8) or (bSum / div)
                    val outIdx = (y - radius).coerceIn(0, h - 1) * w + x
                    val inIdx = (y + radius + 1).coerceIn(0, h - 1) * w + x
                    val cOut = temp[outIdx]
                    val cIn = temp[inIdx]
                    rSum += ((cIn shr 16) and 0xFF) - ((cOut shr 16) and 0xFF)
                    gSum += ((cIn shr 8) and 0xFF) - ((cOut shr 8) and 0xFF)
                    bSum += (cIn and 0xFF) - (cOut and 0xFF)
                }
            }
        }
        return current
    }

    /**
     * Pre-renders Layer 1 (wallpaper) -> Layer 2 (clock/date) -> Layer 3 (cutout) once per minute
     * or whenever settings change so wake frames paint instantly from a single GPU texture.
     */
    suspend fun preRenderComposite(
        page: LockScreenPage,
        wallpaper: Bitmap?,
        cutout: Bitmap?,
        widthPx: Int,
        heightPx: Int,
        timeMillis: Long,
        reduceEffects: Boolean
    ): Bitmap? = withContext(Dispatchers.Default) {
        if (wallpaper == null || wallpaper.isRecycled || widthPx <= 0 || heightPx <= 0) {
            return@withContext null
        }

        val w = widthPx.coerceAtMost(1080)
        val h = ((w.toFloat() / widthPx.toFloat()) * heightPx).toInt().coerceAtLeast(1)
        val minuteKey = "${page.id}|${page.clock.hashCode()}|${timeMillis / 60_000L}|$w|$h|$reduceEffects"
        if (minuteKey == latestCompositeMinuteKey && latestComposite?.isRecycled == false) {
            return@withContext latestComposite
        }

        val output = Bitmap.createBitmap(w, h, Bitmap.Config.RGB_565)
        val canvas = Canvas(output)
        canvas.drawColor(Color.BLACK)

        val wpCrop = WallpaperTransform.computeAlignedCrop(
            srcWidth = wallpaper.width,
            srcHeight = wallpaper.height,
            dstWidth = w,
            dstHeight = h,
            userScale = page.wallpaper.scale,
            userOffsetX = page.wallpaper.offsetX * (w.toFloat() / widthPx.toFloat()),
            userOffsetY = page.wallpaper.offsetY * (h.toFloat() / heightPx.toFloat())
        )
        val wpPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(wallpaper, WallpaperTransform.toAndroidMatrix(wpCrop), wpPaint)

        val scrimPaint = Paint().apply { color = Color.argb(65, 0, 0, 0) }
        canvas.drawRect(RectF(0f, 0f, w.toFloat(), h * 0.42f), scrimPaint)

        val date = Date(timeMillis)
        val timePattern = if (page.clock.use24Hour) "HH:mm" else "h:mm"
        val timeStr = SimpleDateFormat(timePattern, Locale.getDefault()).format(date)
        val dateStr = runCatching {
            SimpleDateFormat(page.clock.dateFormat, Locale.getDefault()).format(date)
        }.getOrElse { SimpleDateFormat("EEE, MMM d", Locale.getDefault()).format(date) }

        val centerY = h * (0.5f + page.clock.offsetYFraction)
        val centerX = w * (0.5f + page.clock.offsetXFraction)
        val clockPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = (page.clock.solidColorArgb.toInt() and 0x00FFFFFF) or
                (((page.clock.opacity * 255).toInt().coerceIn(50, 255)) shl 24)
            textAlign = Paint.Align.CENTER
            textSize = (page.clock.sizeSp * (w / 412f)).coerceIn(80f, 340f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            setShadowLayer(22f, 0f, 6f, Color.argb(120, 0, 0, 0))
        }
        val datePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(230, 255, 255, 255)
            textAlign = Paint.Align.CENTER
            textSize = (18f * (w / 412f)).coerceIn(28f, 60f)
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.save()
        canvas.scale(page.clock.widthScale, page.clock.heightScale, centerX, centerY)
        canvas.drawText(dateStr, centerX, centerY - clockPaint.textSize * 0.9f, datePaint)
        canvas.drawText(timeStr, centerX, centerY, clockPaint)
        canvas.restore()

        if (page.depth.enabled && !reduceEffects && cutout != null && !cutout.isRecycled && page.depth.hasSubject) {
            val cutCrop = WallpaperTransform.computeAlignedCrop(
                srcWidth = cutout.width,
                srcHeight = cutout.height,
                dstWidth = w,
                dstHeight = h,
                userScale = page.wallpaper.scale,
                userOffsetX = page.wallpaper.offsetX * (w.toFloat() / widthPx.toFloat()),
                userOffsetY = page.wallpaper.offsetY * (h.toFloat() / heightPx.toFloat())
            )
            canvas.drawBitmap(cutout, WallpaperTransform.toAndroidMatrix(cutCrop), wpPaint)
        }

        latestComposite = output
        latestCompositeMinuteKey = minuteKey
        output
    }

    private fun maxCacheKb(): Int {
        val maxMemKb = (Runtime.getRuntime().maxMemory() / 1024L).toInt()
        return (maxMemKb / 8).coerceIn(8_192, 48_000)
    }
}
