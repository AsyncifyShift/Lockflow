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

/**
 * Tracks SCREEN_OFF -> ready and SCREEN_ON -> first drawn frame latency (target < 100 ms).
 */
class LockPerfMetrics {
    private val _lastScreenOffToReadyMs = MutableStateFlow(0L)
    val lastScreenOffToReadyMs: StateFlow<Long> = _lastScreenOffToReadyMs.asStateFlow()

    private val _lastScreenOnToFrameMs = MutableStateFlow(0L)
    val lastScreenOnToFrameMs: StateFlow<Long> = _lastScreenOnToFrameMs.asStateFlow()

    private val _samples = MutableStateFlow<List<WakeLatencySample>>(emptyList())
    val samples: StateFlow<List<WakeLatencySample>> = _samples.asStateFlow()

    private var screenOffStartNs: Long = 0L
    private var screenOnStartNs: Long = 0L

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
 * In-memory LruCache keeping decoded wallpaper + cutout bitmaps warm while the service runs,
 * plus a small disk-cached splash JPEG for zero-flash windowBackground startup, and a fast
 * off-main-thread composite pre-renderer (wallpaper + clock + depth cutout).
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

        // Subtle readability scrim
        val scrimPaint = Paint().apply {
            color = Color.argb(65, 0, 0, 0)
        }
        canvas.drawRect(RectF(0f, 0f, w.toFloat(), h * 0.42f), scrimPaint)

        // Layer 2: Pre-rendered clock & date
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
                (((page.clock.opacity * 255).toInt().coerceIn(80, 255)) shl 24)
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
        canvas.drawText(dateStr, centerX, centerY - clockPaint.textSize * 0.9f, datePaint)
        canvas.drawText(timeStr, centerX, centerY, clockPaint)

        // Layer 3: Subject cutout overlay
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
