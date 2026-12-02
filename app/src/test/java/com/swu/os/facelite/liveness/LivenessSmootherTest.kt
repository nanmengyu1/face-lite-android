package com.swu.os.facelite.liveness

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LivenessSmootherTest {
    @Test
    fun acceptsAfterThreeRealFramesInWindow() {
        val smoother = LivenessSmoother(windowSize = 5, requiredRealFrames = 3)
        assertFalse(smoother.add(true))
        assertFalse(smoother.add(false))
        assertFalse(smoother.add(true))
        assertTrue(smoother.add(true))
    }

    @Test
    fun resetClearsHistory() {
        val smoother = LivenessSmoother()
        smoother.add(true)
        smoother.add(true)
        smoother.reset()
        assertFalse(smoother.add(true))
    }
}
