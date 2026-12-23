package com.example.overlay

import kotlin.math.pow

/**
 * Pure movement curves for the touchpad, extracted for unit testing.
 *
 * Trackpad gain is speed-dependent with three zones:
 * - **Fine zone** (very slow): a reduced, constant gain so slow drags map
 *   predictably and precisely instead of being accelerated or swallowed
 *   by a per-event deadzone.
 * - **Ramp zone**: smoothstep from the fine gain up to 1.0x.
 * - **Boost zone** (fast flicks): gain rises above 1.0x up to a cap.
 *
 * Joystick factor is near-linear at small deflections (fine control near
 * centre) and curves up only for large deflections.
 */
object MovementCurve {

    /** Speeds at/below this (dp/ms, ~80dp/s) are treated as fine movement. */
    const val FINE_SPEED_DP_PER_MS = 0.08f

    /** Speed where the ramp reaches 1.0x and boost begins (dp/ms). */
    const val ACCEL_START_DP_PER_MS = 0.6f

    /** Gain factor applied inside the fine zone. */
    const val FINE_GAIN_FACTOR = 0.35f

    /** Maximum total gain factor over the user sensitivity. */
    const val MAX_BOOST_FACTOR = 2.25f

    fun trackpadGain(speedDpPerMs: Float, sensitivity: Float): Float {
        val s = speedDpPerMs.coerceAtLeast(0f)
        val factor = when {
            s <= FINE_SPEED_DP_PER_MS -> FINE_GAIN_FACTOR
            s <= ACCEL_START_DP_PER_MS -> {
                val t = (s - FINE_SPEED_DP_PER_MS) / (ACCEL_START_DP_PER_MS - FINE_SPEED_DP_PER_MS)
                FINE_GAIN_FACTOR + (1f - FINE_GAIN_FACTOR) * smoothstep(t)
            }
            else -> 1f + ((s - ACCEL_START_DP_PER_MS) * 0.9f).coerceAtMost(MAX_BOOST_FACTOR - 1f)
        }
        return sensitivity * factor
    }

    /** [norm] is deflection after deadzone rescaling, 0..1. */
    fun joystickSpeedFactor(norm: Float): Float {
        val n = norm.coerceIn(0f, 1f)
        return if (n < 0.3f) {
            0.45f * n
        } else {
            0.135f + 0.865f * ((n - 0.3f) / 0.7f).pow(1.35f)
        }
    }

    private fun smoothstep(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }
}
