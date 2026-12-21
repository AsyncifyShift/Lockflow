package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.core.model.LockFlowBackup
import com.example.core.model.LockFlowSettings
import com.example.core.model.defaultPages
import com.example.depth.DepthCutoutCache
import com.squareup.moshi.Moshi
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class LockFlowRobolectricTest {

    @Test
    fun `depth cutout cache saves, reloads, and computes overlap ratio`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val cache = DepthCutoutCache(context)

        val bmp = Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        // Lower half opaque subject, upper half transparent sky
        for (y in 50 until 100) {
            for (x in 0 until 100) {
                bmp.setPixel(x, y, Color.argb(255, 40, 80, 120))
            }
        }
        assertTrue(cache.hasMeaningfulSubject(bmp))

        val key = cache.buildCacheKey("test_portrait")
        cache.saveCutout(key, bmp)
        val loaded = cache.loadCutout(key)
        assertNotNull(loaded)

        val skyOverlap = cache.computeSubjectOverlapRatio(loaded!!, 0f, 0f, 1f, 0.4f)
        val subjectOverlap = cache.computeSubjectOverlapRatio(loaded, 0f, 0.4f, 1f, 0.7f)
        assertEquals(0f, skyOverlap, 0.01f)
        assertTrue("Expected overlap over subject boundary", subjectOverlap > 0.25f)
    }

    @Test
    fun `backup JSON round-trips pages, depth settings, and mask references`() {
        val moshi = Moshi.Builder().addLast(KotlinJsonAdapterFactory()).build()
        val adapter = moshi.adapter(LockFlowBackup::class.java)
        val original = LockFlowBackup(
            version = 1,
            exportedAtMillis = 123456L,
            pages = defaultPages(),
            settings = LockFlowSettings(blurStrength = 0.8f, reduceEffects = false),
            maskFileReferences = listOf("cutout_abc.png")
        )
        val json = adapter.toJson(original)
        val parsed = adapter.fromJson(json)
        assertNotNull(parsed)
        assertEquals(original.pages.size, parsed!!.pages.size)
        assertEquals(original.pages.first().depth.enabled, parsed.pages.first().depth.enabled)
        assertEquals(original.maskFileReferences, parsed.maskFileReferences)
    }
}
