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
        assertEquals("LTE Band 3", confirmed.previousBand)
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

    @Test fun confirmsTransitionsBetweenLteWcdmaAndGsmBands() {
        val policy = BandChangePolicy()
        assertEquals("LTE Band 20", policy.update("LTE Band 20", 1_000L)!!.band)
        val wcdma = policy.update("3G WCDMA Band 1", 2_000L)!!
        assertEquals("LTE Band 20", wcdma.previousBand)
        assertEquals("3G WCDMA Band 1", wcdma.band)
        val gsm = policy.update("2G GSM 900", 3_000L)!!
        assertEquals("3G WCDMA Band 1", gsm.previousBand)
        assertEquals("2G GSM 900", gsm.band)
    }

    @Test fun ignoresUnresolvedRadioBandLabels() {
        val policy = BandChangePolicy()
        assertNull(policy.update("LTE band unknown", 1_000L))
        assertNull(policy.update("3G WCDMA band unknown", 2_000L))
        assertNull(policy.update("2G GSM band unknown", 3_000L))
    }

    @Test fun restoresPreviousLteLabelsWithoutReportingAFalseTransition() {
        val policy = BandChangePolicy()
        policy.restore("Band 7")
        assertNull(policy.update("LTE Band 7", 1_000L))
    }
}
