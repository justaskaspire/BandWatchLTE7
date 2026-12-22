package com.justaskaspire.bandwatch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RadioBandResolverTest {
    @Test fun resolvesLteBand20AndUsesAdvertisedBandWhenAvailable() {
        assertEquals("LTE Band 20", RadioBandResolver.lte(6150)?.name)
        assertEquals("LTE Band 20", RadioBandResolver.lte(6449)?.name)
        assertEquals("LTE Band 28", RadioBandResolver.lte(6150, intArrayOf(28))?.name)
        assertEquals("20", RadioBandResolver.lte(6200)?.statusCode)
        assertEquals("LTE Band 31", RadioBandResolver.lte(9870)?.name)
        assertEquals("LTE Band 45", RadioBandResolver.lte(46590)?.name)
        assertEquals("LTE Band 85", RadioBandResolver.lte(70366)?.name)
    }

    @Test fun resolvesCommonWcdmaBandsAndMarksOverlapWithoutMcc() {
        assertEquals("3G WCDMA Band 1", RadioBandResolver.wcdma(10562)?.name)
        assertEquals("3G WCDMA Band 8", RadioBandResolver.wcdma(2937)?.name)
        assertEquals("3G WCDMA Bands 5/6", RadioBandResolver.wcdma(4400)?.name)
        assertEquals("3G WCDMA Band 6", RadioBandResolver.wcdma(4400, "440")?.name)
        assertEquals("3G WCDMA Band 20", RadioBandResolver.wcdma(4512)?.name)
        assertEquals("W1", RadioBandResolver.wcdma(10562)?.statusCode)
    }

    @Test fun resolvesGsmBandsAndMakesPcsDcsOverlapExplicit() {
        assertEquals("2G GSM 900", RadioBandResolver.gsm(0)?.name)
        assertEquals("2G GSM 850", RadioBandResolver.gsm(128)?.name)
        assertEquals("2G GSM 1800/1900", RadioBandResolver.gsm(700)?.name)
        assertEquals("2G GSM 1900 (PCS)", RadioBandResolver.gsm(700, "310")?.name)
        assertEquals("2G GSM 1800 (DCS)", RadioBandResolver.gsm(850)?.name)
    }

    @Test fun rejectsUnavailableChannelValuesAndReconstructsStoredIconCodes() {
        assertNull(RadioBandResolver.lte(null))
        assertNull(RadioBandResolver.wcdma(-1))
        assertNull(RadioBandResolver.gsm(-1))
        assertEquals("20", RadioBandResolver.statusCodeForDisplay("LTE Band 20"))
        assertEquals("W8", RadioBandResolver.statusCodeForDisplay("3G WCDMA Band 8"))
        assertEquals("90", RadioBandResolver.statusCodeForDisplay("2G GSM 900"))
        assertEquals("?", RadioBandResolver.statusCodeForDisplay("LTE band unknown"))
    }
}
