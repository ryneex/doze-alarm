package com.dozealarm.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MotionFilterTest {

    @Test
    fun stationaryAtAnyTiltAngle_doesNotTriggerMotion() {
        val filter = MotionFilter()
        // Phone tilted ~45° in hand / on chest (gravity split across x, y, z)
        assertFalse(filter.onSample(4.9f, 4.9f, 6.93f))
        assertFalse(filter.onSample(4.92f, 4.89f, 6.94f))
        assertFalse(filter.onSample(4.91f, 4.90f, 6.92f))
    }

    @Test
    fun gentleBreathingOnChest_staysBelowThreshold() {
        val filter = MotionFilter()
        assertFalse(filter.onSample(0.0f, 6.93f, 6.93f))
        // Slow subtle breathing oscillation (~0.1 m/s²)
        assertFalse(filter.onSample(0.02f, 7.01f, 6.95f))
        assertFalse(filter.onSample(-0.02f, 6.90f, 6.90f))
        assertFalse(filter.onSample(0.01f, 6.98f, 6.94f))
    }

    @Test
    fun pickingUpOrRepositioningPhone_triggersMotion() {
        val filter = MotionFilter()
        assertFalse(filter.onSample(0.0f, 6.93f, 6.93f))
        assertFalse(filter.onSample(0.01f, 6.92f, 6.94f))
        // Sudden shift / repositioning (> 0.45 m/s² linear acceleration)
        assertTrue(filter.onSample(0.9f, 7.6f, 6.1f))
    }
}
