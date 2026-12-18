package com.dozealarm.service

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import com.dozealarm.domain.MotionFilter

/**
 * Lightweight, orientation-independent motion detector.
 * Only active while the screen is ON during the night window in TOUCH_AND_MOTION mode.
 */
class MotionMonitor(
    context: Context,
    private val onSignificantMotion: (Long) -> Unit
) : SensorEventListener {

    private val sensorManager = context.getSystemService(SensorManager::class.java)
    private val accelerometer: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val filter = MotionFilter()
    private var isListening = false
    private var lastNotifyMs = 0L

    fun start() {
        if (isListening || accelerometer == null) return
        filter.reset()
        isListening = sensorManager.registerListener(
            this,
            accelerometer,
            SensorManager.SENSOR_DELAY_NORMAL
        )
    }

    fun stop() {
        if (!isListening) return
        sensorManager.unregisterListener(this)
        isListening = false
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null || event.values.size < 3) return
        val moved = filter.onSample(event.values[0], event.values[1], event.values[2])
        if (moved) {
            val now = System.currentTimeMillis()
            // Throttle callbacks to at most once every 2 seconds
            if (now - lastNotifyMs >= 2_000L) {
                lastNotifyMs = now
                onSignificantMotion(now)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
