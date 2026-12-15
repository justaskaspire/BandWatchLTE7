package com.justaskaspire.bandwatch

/**
 * Emits one alert when download speed rises into a higher enabled threshold.
 * Falling below a threshold rearms that threshold. A global cooldown prevents
 * rapid bursts when speed climbs through several levels in quick succession.
 */
class SpeedAlertPolicy(
    private val thresholdsKibPerSecond: List<Int> = listOf(50, 100, 200, 300, 500),
    private val cooldownMillis: Long = 60_000L
) {
    private var highestAlertedThreshold = 0
    private var lastAlertAt = Long.MIN_VALUE

    fun update(
        downloadBytesPerSecond: Long,
        enabledThresholds: Set<Int>,
        nowMillis: Long
    ): Int? {
        val currentKib = (downloadBytesPerSecond.coerceAtLeast(0L) / 1024L).toInt()
        val currentLevel = thresholdsKibPerSecond
            .filter { it in enabledThresholds && currentKib >= it }
            .maxOrNull() ?: 0

        if (currentLevel < highestAlertedThreshold) {
            highestAlertedThreshold = currentLevel
        }

        if (currentLevel <= highestAlertedThreshold) return null
        if (lastAlertAt != Long.MIN_VALUE && nowMillis - lastAlertAt < cooldownMillis) return null

        highestAlertedThreshold = currentLevel
        lastAlertAt = nowMillis
        return currentLevel
    }
}
