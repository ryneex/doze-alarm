package com.dozealarm.domain

import kotlin.math.sqrt

/**
 * Orientation-agnostic linear acceleration filter.
 *
 * Uses a low-pass filter to track the current gravity vector at ANY phone angle
 * (flat on bed, tilted 45° in hand, resting on chest) and subtracts it out.
 * Only genuine changes in acceleration above [motionThresholdMps2] register as movement,
 * so gentle chest breathing doesn't falsely reset the sleep timer.
 */
class MotionFilter(
    private val alpha: Float = 0.85f,
    private val motionThresholdMps2: Float = 0.45f
) {
    private var initialized = false
    private var gx = 0f
    private var gy = 0f
    private var gz = 0f

    fun reset() {
        initialized = false
        gx = 0f
        gy = 0f
        gz = 0f
    }

    /**
     * Feeds a raw accelerometer sample (m/s² including gravity).
     * Returns true if linear movement exceeds [motionThresholdMps2].
     */
    fun onSample(x: Float, y: Float, z: Float): Boolean {
        if (!initialized) {
            gx = x
            gy = y
            gz = z
            initialized = true
            return false
        }

        gx = alpha * gx + (1f - alpha) * x
        gy = alpha * gy + (1f - alpha) * y
        gz = alpha * gz + (1f - alpha) * z

        val lx = x - gx
        val ly = y - gy
        val lz = z - gz
        val linearMagnitude = sqrt(lx * lx + ly * ly + lz * lz)

        return linearMagnitude >= motionThresholdMps2
    }
}
