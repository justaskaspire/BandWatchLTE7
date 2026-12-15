package com.justaskaspire.bandwatch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SpeedAlertPolicyTest {
    @Test fun alertsAtHighestEnabledThresholdCrossed() {
        val policy = SpeedAlertPolicy()
        assertEquals(100, policy.update(150L * 1024L, setOf(50, 100, 200, 300, 500), 10_000L))
    }

    @Test fun doesNotRepeatWhileSpeedStaysAboveThreshold() {
        val policy = SpeedAlertPolicy()
        val enabled = setOf(50, 100, 200, 300, 500)
        assertEquals(100, policy.update(120L * 1024L, enabled, 10_000L))
        assertNull(policy.update(130L * 1024L, enabled, 80_000L))
    }

    @Test fun rearmsAfterSpeedFallsBelowLastAlertedLevel() {
        val policy = SpeedAlertPolicy(cooldownMillis = 1_000L)
        val enabled = setOf(50, 100, 200, 300, 500)
        assertEquals(100, policy.update(120L * 1024L, enabled, 10_000L))
        assertNull(policy.update(40L * 1024L, enabled, 10_500L))
        assertEquals(100, policy.update(120L * 1024L, enabled, 11_100L))
    }

    @Test fun appliesGlobalCooldownWhenSpeedClimbsAcrossLevels() {
        val policy = SpeedAlertPolicy(cooldownMillis = 60_000L)
        val enabled = setOf(50, 100, 200, 300, 500)
        assertEquals(100, policy.update(120L * 1024L, enabled, 10_000L))
        assertNull(policy.update(400L * 1024L, enabled, 20_000L))
        assertEquals(300, policy.update(400L * 1024L, enabled, 70_000L))
    }

    @Test fun ignoresDisabledThresholds() {
        val policy = SpeedAlertPolicy()
        assertEquals(200, policy.update(250L * 1024L, setOf(200, 500), 10_000L))
    }

    @Test fun ignoresNegativeSpeed() {
        val policy = SpeedAlertPolicy()
        assertNull(policy.update(-1L, setOf(50, 100, 200, 300, 500), 10_000L))
    }
}
