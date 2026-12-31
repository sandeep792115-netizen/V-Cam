package com.example.hardware

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import kotlin.math.atan2
import kotlin.math.roundToInt

/**
 * Provides real device roll angle for the horizon level, yaw delta for panorama guidance,
 * and discrete display/device orientation using DisplayManager (API 24-37+ compliant).
 */
class OrientationAndLevelSensor(
    private val context: Context,
    private val onRollAngleChanged: (Float) -> Unit,
    private val onPanoramaYawDelta: (Float) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val gyroscope = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)

    private var smoothedRoll = 0f
    private var accumulatedYawDeg = 0f
    private var lastGyroTimestampNs = 0L
    private var active = false

    val currentDeviceOrientationDegrees: Int
        get() {
            val dm = context.getSystemService(DisplayManager::class.java)
            val rotation = dm?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
            return when (rotation) {
                Surface.ROTATION_90 -> 90
                Surface.ROTATION_180 -> 180
                Surface.ROTATION_270 -> 270
                else -> 0
            }
        }

    fun start() {
        if (active) return
        active = true
        accelerometer?.let {
            sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
        gyroscope?.let {
            sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    fun stop() {
        if (!active) return
        active = false
        sensorManager?.unregisterListener(this)
        lastGyroTimestampNs = 0L
    }

    fun resetPanoramaYaw() {
        accumulatedYawDeg = 0f
        lastGyroTimestampNs = 0L
    }

    override fun onSensorChanged(event: SensorEvent) {
        when (event.sensor.type) {
            Sensor.TYPE_ACCELEROMETER -> {
                val x = event.values[0]
                val y = event.values[1]
                // Compute roll relative to upright portrait orientation
                val rawRoll = Math.toDegrees(atan2(-x.toDouble(), y.toDouble())).toFloat()
                smoothedRoll += (rawRoll - smoothedRoll) * 0.16f
                onRollAngleChanged((smoothedRoll * 10f).roundToInt() / 10f)
            }
            Sensor.TYPE_GYROSCOPE -> {
                if (lastGyroTimestampNs != 0L) {
                    val dt = (event.timestamp - lastGyroTimestampNs) * 1e-9f
                    if (dt in 0f..0.2f) {
                        val yawDeg = Math.toDegrees((event.values[1] * dt).toDouble()).toFloat()
                        accumulatedYawDeg += yawDeg
                        onPanoramaYawDelta(accumulatedYawDeg)
                    }
                }
                lastGyroTimestampNs = event.timestamp
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
