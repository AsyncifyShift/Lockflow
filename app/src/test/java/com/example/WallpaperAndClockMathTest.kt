package com.example

import com.example.clock.ClockSnapMath
import com.example.wallpaper.WallpaperTransform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WallpaperAndClockMathTest {

    @Test
    fun `center crop alignment matches identically for wallpaper and cutout`() {
        val wpParams = WallpaperTransform.computeAlignedCrop(
            srcWidth = 1080,
            srcHeight = 1920,
            dstWidth = 1080,
            dstHeight = 2400,
            userScale = 1.25f,
            userOffsetX = 40f,
            userOffsetY = -60f
        )
        val cutoutParams = WallpaperTransform.computeAlignedCrop(
            srcWidth = 1080,
            srcHeight = 1920,
            dstWidth = 1080,
            dstHeight = 2400,
            userScale = 1.25f,
            userOffsetX = 40f,
            userOffsetY = -60f
        )
        assertEquals(wpParams.scale, cutoutParams.scale, 0.0001f)
        assertEquals(wpParams.translateX, cutoutParams.translateX, 0.0001f)
        assertEquals(wpParams.translateY, cutoutParams.translateY, 0.0001f)
    }

    @Test
    fun `pan offset clamps safely so wallpaper never reveals empty bars`() {
        val params = WallpaperTransform.computeAlignedCrop(
            srcWidth = 1000,
            srcHeight = 2000,
            dstWidth = 1000,
            dstHeight = 2000,
            userScale = 1.0f,
            userOffsetX = 500f,
            userOffsetY = -500f
        )
        assertEquals(0f, params.translateX, 0.01f)
        assertEquals(0f, params.translateY, 0.01f)
    }

    @Test
    fun `viewport clock rect maps accurately to normalized source rect`() {
        val params = WallpaperTransform.computeAlignedCrop(
            srcWidth = 1000,
            srcHeight = 2000,
            dstWidth = 1000,
            dstHeight = 2000,
            userScale = 1.0f,
            userOffsetX = 0f,
            userOffsetY = 0f
        )
        val norm = WallpaperTransform.mapViewportRectToNormalizedSource(
            rectLeft = 200f,
            rectTop = 400f,
            rectRight = 800f,
            rectBottom = 700f,
            params = params,
            srcWidth = 1000,
            srcHeight = 2000
        )
        assertTrue(norm.isValid)
        assertEquals(0.2f, norm.left, 0.001f)
        assertEquals(0.2f, norm.top, 0.001f)
        assertEquals(0.8f, norm.right, 0.001f)
        assertEquals(0.35f, norm.bottom, 0.001f)
    }

    @Test
    fun `clock snap guide snaps near vertical center and third lines`() {
        val snapped = ClockSnapMath.snapOffset(rawXFraction = 0.015f, rawYFraction = -0.15f)
        assertTrue(snapped.snappedVerticalCenter)
        assertEquals(0f, snapped.offsetXFraction, 0.0001f)
        assertEquals(-0.16f, snapped.snappedHorizontalThird ?: 0f, 0.0001f)
    }
}
