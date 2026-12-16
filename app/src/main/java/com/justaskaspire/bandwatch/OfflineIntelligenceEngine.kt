package com.justaskaspire.bandwatch

enum class InsightSeverity { INFO, WARNING }

data class NetworkInsight(
    val id: String,
    val title: String,
    val message: String,
    val severity: InsightSeverity
)

data class NetworkIntelligenceInput(
    val currentBand: String?,
    val rsrpDbm: Int?,
    val rsrqDb: Int?,
    val sinrDb: Int?,
    val performanceHistory: List<PerformanceMinute> = emptyList(),
    val bandPerformanceHistory: List<BandPerformanceMinute> = emptyList()
)

/**
 * Lightweight, deterministic network analysis.
 *
 * Runs entirely on-device: no network requests, model downloads, analytics, or user data upload.
 * Findings describe measured conditions and never claim to control the modem or force a band.
 */
object OfflineIntelligenceEngine {
    private const val INVALID = Int.MAX_VALUE

    fun analyze(input: NetworkIntelligenceInput): List<NetworkInsight> {
        val insights = mutableListOf<NetworkInsight>()
        val rsrp = input.rsrpDbm?.takeIf { it != INVALID && it in -160..0 }
        val rsrq = input.rsrqDb?.takeIf { it != INVALID && it in -50..0 }
        val sinr = input.sinrDb?.takeIf { it != INVALID && it in -30..60 }

        if (rsrp != null) {
            when {
                rsrp <= -115 -> insights += NetworkInsight(
                    "signal_very_weak", "Very weak LTE signal",
                    "RSRP is $rsrp dBm. Coverage is weak at this moment; moving to a more open location may help.",
                    InsightSeverity.WARNING
                )
                rsrp <= -105 -> insights += NetworkInsight(
                    "signal_weak", "Weak LTE signal",
                    "RSRP is $rsrp dBm. Signal strength is limited, so speed may vary.",
                    InsightSeverity.INFO
                )
            }
        }

        if (rsrq != null && rsrq <= -15) {
            insights += NetworkInsight(
                "radio_quality_poor", "Radio quality is poor",
                "RSRQ is $rsrq dB. Interference or cell load may be affecting radio quality; this reading alone cannot identify the cause.",
                InsightSeverity.WARNING
            )
        }

        if (sinr != null && sinr <= 0) {
            insights += NetworkInsight(
                "low_sinr", "Low signal-to-noise ratio",
                "SINR is $sinr dB. The received signal is close to or below the measured noise level.",
                InsightSeverity.WARNING
            )
        }

        val recent = input.performanceHistory
            .filter { it.sampleCount > 0 }
            .sortedByDescending { it.timestamp }
            .take(5)
        if (recent.size >= 3) {
            val summary = PerformanceHistoryStats.summarize(recent)
            if (summary != null && summary.onlinePercent < 80) {
                insights += NetworkInsight(
                    "cellular_validation_unstable", "Cellular connection has been inconsistent",
                    "Only ${summary.onlinePercent}% of recent monitoring samples had validated mobile internet. This is not a speed-test result.",
                    InsightSeverity.WARNING
                )
            }
        }

        val b3 = BandPerformanceStats.summarize(input.bandPerformanceHistory, "Band 3")
        val b7 = BandPerformanceStats.summarize(input.bandPerformanceHistory, "Band 7")
        if (b3 != null && b7 != null && b3.minuteCount >= 3 && b7.minuteCount >= 3) {
            val faster = when {
                b3.averageDownloadBytesPerSecond > b7.averageDownloadBytesPerSecond -> b3
                b7.averageDownloadBytesPerSecond > b3.averageDownloadBytesPerSecond -> b7
                else -> null
            }
            if (faster != null) {
                val slower = if (faster.band == "Band 3") b7 else b3
                val ratio = faster.averageDownloadBytesPerSecond.toDouble() /
                    slower.averageDownloadBytesPerSecond.coerceAtLeast(1L).toDouble()
                if (ratio >= 1.25) {
                    insights += NetworkInsight(
                        "band_throughput_observation", "Observed band performance differs",
                        "${faster.band} has had a higher average download rate than ${slower.band} in the recorded samples. Background app traffic is included; this is an observation, not a controlled test.",
                        InsightSeverity.INFO
                    )
                }
            }
        }

        if (insights.isEmpty()) {
            insights += NetworkInsight(
                "monitoring_normal", "No clear network issue detected",
                "Keep monitoring. More valid signal and history samples can make offline insights more useful.",
                InsightSeverity.INFO
            )
        }
        return insights
    }
}
