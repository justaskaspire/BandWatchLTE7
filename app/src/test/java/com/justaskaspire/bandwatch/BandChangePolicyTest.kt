package com.justaskaspire.bandwatch

import org.junit.Assert.*
import org.junit.Test

class BandChangePolicyTest {
    @Test fun requiresTwoConsecutiveReadingsBeforeConfirmingChange() {
        val policy = BandChangePolicy()
        assertNull(policy.update("Band 7", 1_000L))
        val confirmed = policy.update("Band 7", 6_000L)
        assertEquals("Band 7", confirmed!!.band)
        assertNull(confirmed.previousBand)
        assertTrue(confirmed.shouldAlert)
    }

    @Test fun transientSingleReadingDoesNotCreateFalseChange() {
        val policy = BandChangePolicy()
        policy.restore("Band 3")
        assertNull(policy.update("Band 7", 1_000L))
        assertNull(policy.update("Band 3", 6_000L))
        assertNull(policy.update("Band 7", 11_000L))
        assertNull(policy.update("Band 7", 16_000L).let { it?.takeIf { event -> event.band == "Band 3" } })
        val confirmed = policy.update("Band 7", 21_000L)
        assertEquals("Band 7", confirmed!!.band)
        assertEquals("Band 3", confirmed.previousBand)
    }

    @Test fun suppressesRepeatedAlertsDuringCooldownButKeepsTransitions() {
        val policy = BandChangePolicy(alertCooldownMs = 30_000L)
        policy.update("Band 3", 1_000L)
        policy.update("Band 3", 2_000L)
        assertNull(policy.update("Band 7", 5_000L))
        val firstChange = policy.update("Band 7", 6_000L)!!
        assertTrue(firstChange.shouldAlert)
        assertNull(policy.update("Band 3", 10_000L))
        val suppressed = policy.update("Band 3", 11_000L)!!
        assertFalse(suppressed.shouldAlert)
        assertEquals("Band 7", suppressed.previousBand)
    }

    @Test fun ignoresUnsupportedBandsAndRequiresFreshConfirmation() {
        val policy = BandChangePolicy()
        assertNull(policy.update("No LTE", 1_000L))
        assertNull(policy.update("Band 3", 2_000L))
        assertNotNull(policy.update("Band 3", 3_000L))
    }
}
