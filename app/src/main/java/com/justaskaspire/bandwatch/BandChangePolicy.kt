package com.justaskaspire.bandwatch

data class ConfirmedBandChange(val band: String, val previousBand: String?, val shouldAlert: Boolean)

/**
 * Confirms the first registered serving-cell report for a new LTE band.
 * Android 12+ cell-info callbacks are event-driven; polling remains a fallback.
 * Only Band 3 and Band 7 are tracked. Alert cooldown does not suppress history.
 */
class BandChangePolicy(
    private val requiredReadings: Int = 1,
    private val alertCooldownMs: Long = 30_000L
) {
    private var candidateBand: String? = null
    private var candidateCount = 0
    private var confirmedBand: String? = null
    private var lastAlertAt = Long.MIN_VALUE

    fun restore(band: String?) {
        confirmedBand = band?.takeIf { it == "Band 3" || it == "Band 7" }
        candidateBand = null
        candidateCount = 0
    }

    fun resetCandidate() {
        candidateBand = null
        candidateCount = 0
    }

    fun update(observedBand: String, nowMs: Long): ConfirmedBandChange? {
        if (observedBand != "Band 3" && observedBand != "Band 7") {
            candidateBand = null
            candidateCount = 0
            return null
        }
        if (candidateBand == observedBand) {
            candidateCount++
        } else {
            candidateBand = observedBand
            candidateCount = 1
        }
        if (candidateCount < requiredReadings || confirmedBand == observedBand) return null

        val previous = confirmedBand
        confirmedBand = observedBand
        candidateBand = null
        candidateCount = 0
        val alertAllowed = lastAlertAt == Long.MIN_VALUE ||
            nowMs - lastAlertAt >= alertCooldownMs
        if (alertAllowed) lastAlertAt = nowMs
        return ConfirmedBandChange(observedBand, previous, alertAllowed)
    }
}
