package com.example

import com.example.overlay.MovementCurve
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MovementCurveTest {

    @Test
    fun fineZoneUsesReducedConstantGain() {
        assertEquals(0.35f, MovementCurve.trackpadGain(0f, 1f), 0.001f)
        assertEquals(0.35f, MovementCurve.trackpadGain(0.05f, 1f), 0.001f)
        assertEquals(0.7f, MovementCurve.trackpadGain(0.02f, 2f), 0.001f)
    }

    @Test
    fun rampReachesUnityAtAccelStart() {
        assertEquals(1.0f, MovementCurve.trackpadGain(0.6f, 1f), 0.001f)
        val mid = MovementCurve.trackpadGain(0.34f, 1f)
        assertTrue(mid > 0.35f && mid < 1.0f)
    }

    @Test
    fun boostIsCapped() {
        assertEquals(2.25f, MovementCurve.trackpadGain(10f, 1f), 0.001f)
        assertEquals(6.75f, MovementCurve.trackpadGain(10f, 3f), 0.001f)
    }

    @Test
    fun trackpadGainIsMonotonic() {
        val speeds = listOf(0f, 0.05f, 0.1f, 0.3f, 0.6f, 1f, 2f, 5f)
        val gains = speeds.map { MovementCurve.trackpadGain(it, 1.6f) }
        gains.zipWithNext().forEach { (a, b) -> assertTrue(b >= a) }
    }

    @Test
    fun joystickFactorAnchorsAndFineZone() {
        assertEquals(0f, MovementCurve.joystickSpeedFactor(0f), 0.001f)
        assertEquals(0.0675f, MovementCurve.joystickSpeedFactor(0.15f), 0.001f)
        assertEquals(0.135f, MovementCurve.joystickSpeedFactor(0.3f), 0.001f)
        assertEquals(1f, MovementCurve.joystickSpeedFactor(1f), 0.001f)
        assertEquals(1f, MovementCurve.joystickSpeedFactor(1.5f), 0.001f)
    }

    @Test
    fun joystickFactorIsMonotonicAndBounded() {
        val norms = listOf(0f, 0.1f, 0.29f, 0.3f, 0.5f, 0.8f, 1f)
        val factors = norms.map { MovementCurve.joystickSpeedFactor(it) }
        factors.zipWithNext().forEach { (a, b) -> assertTrue(b >= a) }
        factors.forEach { assertTrue(it in 0f..1f) }
    }
}
