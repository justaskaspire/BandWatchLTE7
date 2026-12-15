package com.justaskaspire.bandwatch

import kotlin.math.roundToInt

data class SignalSample(val band: String, val rsrp: Int, val rsrq: Int, val sinr: Int)
data class BandSignalSummary(val band: String, val sampleCount: Int, val averageRsrp: Int, val radioScore: Int)
data class BandComparison(val band3: BandSignalSummary?, val band7: BandSignalSummary?, val recommendation: String?)

/** Compares observed radio readings; it does not claim to predict throughput. */
object SignalQualityAnalyzer {
    private const val INVALID = Int.MAX_VALUE

    fun compare(samples: List<SignalSample>, minimumSamples: Int = 3): BandComparison {
        val b3 = summarize("Band 3", samples.filter { it.band == "Band 3" })
        val b7 = summarize("Band 7", samples.filter { it.band == "Band 7" })
        val recommendation = if (b3 != null && b7 != null &&
            b3.sampleCount >= minimumSamples && b7.sampleCount >= minimumSamples) {
            when {
                b3.radioScore > b7.radioScore -> "Band 3 currently has the stronger measured radio signal."
                b7.radioScore > b3.radioScore -> "Band 7 currently has the stronger measured radio signal."
                else -> "Band 3 and Band 7 have similar measured radio-signal scores."
            }
        } else null
        return BandComparison(b3, b7, recommendation)
    }

    private fun summarize(band: String, readings: List<SignalSample>): BandSignalSummary? {
        val valid = readings.filter {
            it.rsrp != INVALID && it.rsrq != INVALID && it.sinr != INVALID &&
                it.rsrp in -160..0 && it.rsrq in -50..0 && it.sinr in -30..60
        }
        if (valid.isEmpty()) return null
        val avgRsrp = valid.map { it.rsrp }.average()
        val avgRsrq = valid.map { it.rsrq }.average()
        val avgSinr = valid.map { it.sinr }.average()
        val rsrpScore = ((avgRsrp + 120.0) * 2.0).coerceIn(0.0, 100.0)
        val rsrqScore = ((avgRsrq + 20.0) * 5.0).coerceIn(0.0, 100.0)
        val sinrScore = ((avgSinr + 5.0) * 4.0).coerceIn(0.0, 100.0)
        val score = ((rsrpScore + rsrqScore + sinrScore) / 3.0).roundToInt()
        return BandSignalSummary(band, valid.size, avgRsrp.roundToInt(), score)
    }
}
