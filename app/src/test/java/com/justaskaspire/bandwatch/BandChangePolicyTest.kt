package com.justaskaspire.bandwatch

import org.junit.Assert.*
import org.junit.Test

class BandChangePolicyTest {
    @Test fun confirmsFirstRegisteredServingBandReadingImmediately() {
        val policy = BandChangePolicy()
        val confirmed = policy.update("Band 7", 1_000L)
        assertEquals("Band 7", confirmed!!.band)
        assertNull(confirmed.previousBand)
        assertTrue(confirmed.shouldAlert)
        assertNull(policy.update("Band 7", 1_100L))
    }

    @Test fun restoredBandChangesImmediatelyOnFirstDifferentReading() {
        val policy = BandChangePolicy()
        policy.restore("Band 3")
        val confirmed = policy.update("Band 7", 1_000L)
        assertEquals("Band 7", confirmed!!.band)
        assertEquals("Band 3", confirmed.previousBand)
        assertTrue(confirmed.shouldAlert)
    }

    @Test fun cooldownSuppressesSoundButStillTracksEveryTransition() {
        val policy = BandChangePolicy(alertCooldownMs = 30_000L)
        val initial = policy.update("Band 3", 1_000L)!!
        assertTrue(initial.shouldAlert)

        val suppressed = policy.update("Band 7", 2_000L)!!
        assertFalse(suppressed.shouldAlert)
        assertEquals("Band 3", suppressed.previousBand)

        val afterCooldown = policy.update("Band 3", 31_000L)!!
        assertTrue(afterCooldown.shouldAlert)
        assertEquals("Band 7", afterCooldown.previousBand)
    }

    @Test fun ignoresUnsupportedBandsAndDoesNotRepeatSameBand() {
        val policy = BandChangePolicy()
        assertNull(policy.update("No LTE", 1_000L))
        assertNull(policy.update("No LTE", 1_100L))
        assertNotNull(policy.update("Band 3", 2_000L))
        assertNull(policy.update("Band 3", 2_100L))
    }
}
