package com.justaskaspire.bandwatch

import org.junit.Assert.*
import org.junit.Test

class BandPerformanceHistoryTest {
    @Test fun aggregatesEachBandSeparatelyWithinMinute() {
        val accumulator = BandPerformanceAccumulator()
        assertTrue(accumulator.addSample(1_000L, "Band 3", 100L, 20L).isEmpty())
        assertTrue(accumulator.addSample(20_000L, "Band 7", 300L, 40L).isEmpty())
        accumulator.addSample(30_000L, "Band 3", 300L, 40L)
        val completed = accumulator.addSample(61_000L, "Band 7", 500L, 60L)
        assertEquals(2, completed.size)
        val b3 = completed.first { it.band == "Band 3" }
        assertEquals(200L, b3.averageDownloadBytesPerSecond)
        assertEquals(40L, b3.averageUploadBytesPerSecond)
        assertEquals(300L, b3.peakDownloadBytesPerSecond)
        assertEquals(2, b3.sampleCount)
        val b7 = completed.first { it.band == "Band 7" }
        assertEquals(300L, b7.averageDownloadBytesPerSecond)
        assertEquals(1, b7.sampleCount)
    }

    @Test fun ignoresUnknownBandsAndFlushesOnlyKnownBandData() {
        val accumulator = BandPerformanceAccumulator()
        accumulator.addSample(1_000L, "LTE band unknown", 999L, 999L)
        accumulator.addSample(2_000L, "Band 3", 100L, 10L)
        val result = accumulator.finish()
        assertEquals(1, result.size)
        assertEquals("Band 3", result.single().band)
        assertTrue(accumulator.finish().isEmpty())
    }

    @Test fun summaryWeightsMinutesByTheirActualSampleCounts() {
        val result = BandPerformanceStats.summarize(listOf(
            BandPerformanceMinute(0L, "Band 7", 100L, 10L, 200L, 20L, 1),
            BandPerformanceMinute(60_000L, "Band 7", 300L, 30L, 400L, 40L, 3),
            BandPerformanceMinute(0L, "Band 3", 900L, 90L, 900L, 90L, 1)
        ), "Band 7")!!
        assertEquals(2, result.minuteCount)
        assertEquals(4, result.sampleCount)
        assertEquals(250L, result.averageDownloadBytesPerSecond)
        assertEquals(25L, result.averageUploadBytesPerSecond)
        assertEquals(400L, result.peakDownloadBytesPerSecond)
    }
}
