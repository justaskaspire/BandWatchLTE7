package com.justaskaspire.bandwatch

import org.junit.Assert.assertEquals
import org.junit.Test

class LteBandResolverTest {
    @Test fun resolvesBand3RangeBoundaries() {
        assertEquals("Band 3", LteBandResolver.bandFor(1200))
        assertEquals("Band 3", LteBandResolver.bandFor(1949))
    }

    @Test fun resolvesBand7RangeBoundaries() {
        assertEquals("Band 7", LteBandResolver.bandFor(2750))
        assertEquals("Band 7", LteBandResolver.bandFor(3449))
    }

    @Test fun keepsUnknownAndOtherBandsExplicit() {
        assertEquals("LTE band unknown", LteBandResolver.bandFor(null))
        assertEquals("Other LTE band", LteBandResolver.bandFor(500))
        assertEquals("Other LTE band", LteBandResolver.bandFor(3450))
    }
}
