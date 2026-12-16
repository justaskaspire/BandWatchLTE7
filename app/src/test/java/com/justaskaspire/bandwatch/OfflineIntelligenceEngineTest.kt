package com.justaskaspire.bandwatch

import org.junit.Assert.*
import org.junit.Test

class OfflineIntelligenceEngineTest {
    @Test fun detectsVeryWeakSignal() {
        val insights = OfflineIntelligenceEngine.analyze(
            NetworkIntelligenceInput("Band 7", -118, -10, 12)
        )
        assertTrue(insights.any { it.id == "signal_very_weak" && it.severity == InsightSeverity.WARNING })
    }

    @Test fun detectsPoorRadioQualityAndLowSinrIndependently() {
        val insights = OfflineIntelligenceEngine.analyze(
            NetworkIntelligenceInput("Band 3", -95, -17, -2)
        )
        assertTrue(insights.any { it.id == "radio_quality_poor" })
        assertTrue(insights.any { it.id == "low_sinr" })
    }

    @Test fun reportsInconsistentValidatedCellularSamplesOnlyWithEnoughHistory() {
        val history = (0 until 4).map { index ->
            PerformanceMinute(
                timestamp = index * 60_000L,
                averageDownloadBytesPerSecond = 100L,
                averageUploadBytesPerSecond = 10L,
                peakDownloadBytesPerSecond = 200L,
                peakUploadBytesPerSecond = 20L,
                sampleCount = 10,
                onlineSampleCount = if (index == 0) 10 else 0
            )
        }
        val insights = OfflineIntelligenceEngine.analyze(
            NetworkIntelligenceInput(null, null, null, null, performanceHistory = history)
        )
        assertTrue(insights.any { it.id == "cellular_validation_unstable" })
    }

    @Test fun doesNotCompareBandsUntilEachHasThreeMinutes() {
        val history = listOf(
            BandPerformanceMinute(0L, "Band 3", 500L, 20L, 700L, 30L, 10),
            BandPerformanceMinute(0L, "Band 7", 100L, 10L, 200L, 20L, 10)
        )
        val insights = OfflineIntelligenceEngine.analyze(
            NetworkIntelligenceInput(null, null, null, null, bandPerformanceHistory = history)
        )
        assertFalse(insights.any { it.id == "band_throughput_observation" })
    }

    @Test fun comparesBandsOnlyWhenDifferenceIsMeaningful() {
        val history = buildList {
            repeat(3) { index ->
                add(BandPerformanceMinute(index * 60_000L, "Band 3", 500L, 20L, 700L, 30L, 10))
                add(BandPerformanceMinute(index * 60_000L, "Band 7", 200L, 10L, 300L, 20L, 10))
            }
        }
        val insights = OfflineIntelligenceEngine.analyze(
            NetworkIntelligenceInput(null, null, null, null, bandPerformanceHistory = history)
        )
        assertTrue(insights.any { it.id == "band_throughput_observation" && it.message.contains("Band 3") })
    }

    @Test fun returnsNeutralInsightWhenThereIsNotEnoughEvidence() {
        val insights = OfflineIntelligenceEngine.analyze(
            NetworkIntelligenceInput(null, null, null, null)
        )
        assertEquals("monitoring_normal", insights.single().id)
    }
}
