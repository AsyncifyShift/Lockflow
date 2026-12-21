package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.core.model.LockFlowSettings
import com.example.core.model.LockMode
import com.example.core.model.defaultPages
import com.example.core.perf.LockCompositeCache
import com.example.core.perf.LockPerfMetrics
import com.example.core.security.AppLockSecurity
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LockFlowReplacementTest {

    @Test
    fun `PBKDF2 PIN hash verifies correct PIN and rejects wrong PIN`() {
        val record = AppLockSecurity.hashPin("4826")
        assertTrue(AppLockSecurity.verifyPin("4826", record.hashBase64, record.saltBase64))
        assertFalse(AppLockSecurity.verifyPin("1234", record.hashBase64, record.saltBase64))
        assertFalse(AppLockSecurity.verifyPin("4826", null, record.saltBase64))
    }

    @Test
    fun `failed PIN attempts trigger progressive lockout delays`() {
        assertEquals(0L, AppLockSecurity.lockoutDelayMillis(1))
        assertEquals(0L, AppLockSecurity.lockoutDelayMillis(2))
        assertEquals(5_000L, AppLockSecurity.lockoutDelayMillis(3))
        assertEquals(15_000L, AppLockSecurity.lockoutDelayMillis(4))
        assertEquals(30_000L, AppLockSecurity.lockoutDelayMillis(5))
        assertEquals(60_000L, AppLockSecurity.lockoutDelayMillis(6))
        assertEquals(300_000L, AppLockSecurity.lockoutDelayMillis(8))
    }

    @Test
    fun `composite cache stores splash JPEG and pre-renders wallpaper plus clock`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cache = LockCompositeCache(context)
        val wallpaper = Bitmap.createBitmap(200, 360, Bitmap.Config.RGB_565).apply {
            eraseColor(Color.rgb(20, 40, 80))
        }
        cache.putBitmap("wp_test", wallpaper)
        assertNotNull(cache.getBitmap("wp_test"))

        cache.saveSplashJpeg(wallpaper)
        val loadedSplash = cache.loadSplashJpeg()
        assertNotNull(loadedSplash)

        val composite = cache.preRenderComposite(
            page = defaultPages().first(),
            wallpaper = wallpaper,
            cutout = null,
            widthPx = 360,
            heightPx = 720,
            timeMillis = 1_700_000_000_000L,
            reduceEffects = false
        )
        assertNotNull(composite)
        assertEquals(360, composite!!.width)
    }

    @Test
    fun `perf metrics records SCREEN_OFF ready and SCREEN_ON first frame latencies`() {
        val metrics = LockPerfMetrics()
        metrics.markScreenOffStart()
        metrics.markScreenOffReady()
        assertTrue(metrics.lastScreenOffToReadyMs.value >= 0L)

        metrics.markScreenOnStart()
        metrics.markFirstFrameDrawn("accessibility_overlay", preRenderedHit = true)
        assertEquals(1, metrics.samples.value.size)
        assertTrue(metrics.samples.value.first().preRenderedHit)
    }

    @Test
    fun `settings mode switching round-trips via Moshi`() {
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val adapter = moshi.adapter(LockFlowSettings::class.java)
        val settings = LockFlowSettings(
            enabled = true,
            safeMode = false,
            lockMode = LockMode.REPLACE,
            replaceModeConfirmed = true,
            showEmergencyShortcut = true,
            debugMetricsVisible = true
        )
        val parsed = adapter.fromJson(adapter.toJson(settings))
        assertNotNull(parsed)
        assertEquals(LockMode.REPLACE, parsed!!.lockMode)
        assertTrue(parsed.replaceModeConfirmed)
        assertTrue(parsed.debugMetricsVisible)
    }
}
