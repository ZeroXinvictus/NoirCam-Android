package com.noircam.app.data.sensor

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.abs
import kotlin.math.atan2

class HorizonSensorMonitor(
    context: Context,
    private val onRollUpdated: (rollDegrees: Float, isLevel: Boolean) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
    private val accelerometer = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private var smoothedRoll = 0f

    fun start() {
        accelerometer?.let {
            sensorManager?.registerListener(this, it, SensorManager.SENSOR_DELAY_UI)
        }
    }

    fun stop() {
        sensorManager?.unregisterListener(this)
    }

    override fun onSensorChanged(event: SensorEvent) {
        if (event.sensor.type != Sensor.TYPE_ACCELEROMETER) return
        val ax = event.values[0]
        val ay = event.values[1]
        val rawAngle = Math.toDegrees(atan2(ax.toDouble(), ay.toDouble())).toFloat()
        // Low-pass filter for smooth minimalist horizon line
        smoothedRoll = smoothedRoll * 0.82f + rawAngle * 0.18f
        val clamped = smoothedRoll.coerceIn(-45f, 45f)
        val aligned = abs(clamped) <= 1.2f
        onRollUpdated(clamped, aligned)
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
