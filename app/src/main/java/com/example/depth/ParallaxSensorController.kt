package com.example.depth

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.ui.geometry.Offset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Tracks device tilt via SensorManager rotation vector for subtle layered parallax
 * between the clock (Layer 2) and subject cutout (Layer 3).
 */
class ParallaxSensorController(context: Context) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val rotationSensor: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)

    private val _tiltOffset = MutableStateFlow(Offset.Zero)
    val tiltOffset: StateFlow<Offset> = _tiltOffset.asStateFlow()

    private val rotationMatrix = FloatArray(9)
    private val orientation = FloatArray(3)
    private var basePitch: Float? = null
    private var baseRoll: Float? = null
    private var registered = false

    fun start() {
        if (registered || rotationSensor == null) return
        basePitch = null
        baseRoll = null
        sensorManager?.registerListener(this, rotationSensor, SensorManager.SENSOR_DELAY_GAME)
        registered = true
    }

    fun stop() {
        if (!registered) return
        sensorManager?.unregisterListener(this)
        registered = false
        _tiltOffset.value = Offset.Zero
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type != Sensor.TYPE_ROTATION_VECTOR) return
        SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
        SensorManager.getOrientation(rotationMatrix, orientation)

        val pitch = orientation[1]
        val roll = orientation[2]

        if (basePitch == null || baseRoll == null) {
            basePitch = pitch
            baseRoll = roll
            return
        }

        val dx = ((roll - (baseRoll ?: 0f)) * 2.2f).coerceIn(-1f, 1f)
        val dy = ((pitch - (basePitch ?: 0f)) * 2.2f).coerceIn(-1f, 1f)

        val current = _tiltOffset.value
        val smoothX = current.x + (dx - current.x) * 0.14f
        val smoothY = current.y + (dy - current.y) * 0.14f
        _tiltOffset.value = Offset(smoothX, smoothY)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
