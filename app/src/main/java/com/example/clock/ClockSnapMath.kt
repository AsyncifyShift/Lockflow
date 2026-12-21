package com.example.clock

import kotlin.math.abs

data class SnapResult(
    val offsetXFraction: Float,
    val offsetYFraction: Float,
    val snappedVerticalCenter: Boolean,
    val snappedHorizontalThird: Float?
)

enum class ClockPreset(val label: String, val offsetYFraction: Float) {
    TOP("Top", -0.26f),
    CENTER("Center", -0.02f),
    OVER_SUBJECT("Behind subject", -0.13f)
}

object ClockSnapMath {
    private const val SNAP_THRESHOLD = 0.028f
    private val Y_GUIDES = listOf(-0.33f, -0.16f, 0f, 0.16f)

    fun snapOffset(
        rawXFraction: Float,
        rawYFraction: Float
    ): SnapResult {
        var x = rawXFraction.coerceIn(-0.30f, 0.30f)
        var y = rawYFraction.coerceIn(-0.36f, 0.24f)

        var snappedCenterX = false
        if (abs(x) < SNAP_THRESHOLD) {
            x = 0f
            snappedCenterX = true
        }

        var snappedY: Float? = null
        for (guide in Y_GUIDES) {
            if (abs(y - guide) < SNAP_THRESHOLD) {
                y = guide
                snappedY = guide
                break
            }
        }

        return SnapResult(
            offsetXFraction = x,
            offsetYFraction = y,
            snappedVerticalCenter = snappedCenterX,
            snappedHorizontalThird = snappedY
        )
    }
}
