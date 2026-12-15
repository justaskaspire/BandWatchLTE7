package com.justaskaspire.bandwatch

import org.junit.Assert.*
import org.junit.Test

class PerformanceHistoryTest {
    @Test fun aggregatesSamplesIntoMinuteAverageAndPeak() {
        val accumulator = PerformanceMinuteAccumulator()
        assertNull(accumulator.addSample(1_000L, 100L, 20L, true))
        assertNull(accumulator.addSample(20_000L, 300L, 40L, false))
        val completed = accumulator.addSample(61_000L, 500L, 60L, true)!!
        assertEquals(0L, completed.timestamp)
        assertEquals(200L, completed.averageDownloadBytesPerSecond)
        assertEquals(30L, completed.averageUploadBytesPerSecond)
        assertEquals(300L, completed.peakDownloadBytesPerSecond)
        assertEquals(40L, completed.peakUploadBytesPerSecond)
        assertEquals(2, completed.sampleCount)
        assertEquals(50, completed.onlinePercent)
    }

    @Test fun finishFlushesPartialMinuteOnlyOnce() {
        val accumulator = PerformanceMinuteAccumulator()
        accumulator.addSample(125_000L, 700L, 100L, true)
        val partial = accumulator.finish()!!
        assertEquals(120_000L, partial.timestamp)
        assertEquals(700L, partial.averageDownloadBytesPerSecond)
        assertNull(accumulator.finish())
    }

    @Test fun summaryWeightsMinuteAveragesByActualSampleCount() {
        val result = PerformanceHistoryStats.summarize(listOf(
            PerformanceMinute(0L, 100L, 10L, 200L, 20L, 1, 1),
            PerformanceMinute(60_000L, 300L, 30L, 400L, 40L, 3, 2)
        ))!!
        assertEquals(250L, result.averageDownloadBytesPerSecond)
        assertEquals(25L, result.averageUploadBytesPerSecond)
        assertEquals(400L, result.peakDownloadBytesPerSecond)
        assertEquals(75, result.onlinePercent)
    }

    @Test fun emptyHistoryHasNoSummary() {
        assertNull(PerformanceHistoryStats.summarize(emptyList()))
    }
}
