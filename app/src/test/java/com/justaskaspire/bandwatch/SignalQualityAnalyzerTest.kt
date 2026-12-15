package com.justaskaspire.bandwatch

import org.junit.Assert.*
import org.junit.Test

class SignalQualityAnalyzerTest {
    @Test fun recommendsBandWithHigherMeasuredRadioScoreAfterMinimumSamples() {
        val readings = listOf(
            SignalSample("Band 7", -105, -15, 5), SignalSample("Band 7", -103, -14, 6),
            SignalSample("Band 7", -104, -15, 5), SignalSample("Band 3", -90, -10, 12),
            SignalSample("Band 3", -92, -11, 11), SignalSample("Band 3", -91, -10, 12)
        )
        val result = SignalQualityAnalyzer.compare(readings)
        assertNotNull(result.recommendation)
        assertTrue(result.band3!!.radioScore > result.band7!!.radioScore)
        assertTrue(result.recommendation!!.contains("Band 3"))
    }

    @Test fun doesNotRecommendWithTooFewSamplesOnEitherBand() {
        val result = SignalQualityAnalyzer.compare(listOf(
            SignalSample("Band 3", -90, -10, 10), SignalSample("Band 3", -91, -10, 10),
            SignalSample("Band 7", -100, -15, 5)
        ))
        assertNull(result.recommendation)
    }

    @Test fun ignoresInvalidAndUnrelatedReadings() {
        val result = SignalQualityAnalyzer.compare(listOf(
            SignalSample("Band 3", Int.MAX_VALUE, -10, 10),
            SignalSample("Band 7", -100, -15, 5), SignalSample("Band 5", -80, -8, 20)
        ))
        assertNull(result.band3)
        assertEquals(1, result.band7!!.sampleCount)
        assertNull(result.recommendation)
    }

    @Test fun returnsSimilarWhenScoresTie() {
        val a = SignalSample("Band 3", -95, -12, 8)
        val b = SignalSample("Band 7", -95, -12, 8)
        val result = SignalQualityAnalyzer.compare(listOf(a, a, a, b, b, b))
        assertTrue(result.recommendation!!.contains("similar"))
    }
}
