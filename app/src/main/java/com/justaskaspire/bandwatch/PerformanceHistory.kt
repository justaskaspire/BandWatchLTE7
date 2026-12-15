package com.justaskaspire.bandwatch

data class PerformanceMinute(
    val timestamp: Long,
    val averageDownloadBytesPerSecond: Long,
    val averageUploadBytesPerSecond: Long,
    val peakDownloadBytesPerSecond: Long,
    val peakUploadBytesPerSecond: Long,
    val sampleCount: Int,
    val onlineSampleCount: Int
) {
    val onlinePercent: Int
        get() = if (sampleCount <= 0) 0 else (onlineSampleCount * 100 / sampleCount).coerceIn(0, 100)
}

data class PerformanceSummary(
    val sampleCount: Int,
    val averageDownloadBytesPerSecond: Long,
    val averageUploadBytesPerSecond: Long,
    val peakDownloadBytesPerSecond: Long,
    val peakUploadBytesPerSecond: Long,
    val onlinePercent: Int
)

/** Aggregates one-second mobile traffic readings into minute records. */
class PerformanceMinuteAccumulator {
    private var minuteStart = Long.MIN_VALUE
    private var downloadSum = 0.0
    private var uploadSum = 0.0
    private var peakDownload = 0L
    private var peakUpload = 0L
    private var sampleCount = 0
    private var onlineCount = 0

    fun addSample(
        timestampMillis: Long,
        downloadBytesPerSecond: Long,
        uploadBytesPerSecond: Long,
        mobileInternetValidated: Boolean
    ): PerformanceMinute? {
        val newMinute = timestampMillis / 60_000L * 60_000L
        val completed = if (minuteStart != Long.MIN_VALUE && newMinute != minuteStart) finish() else null
        if (minuteStart == Long.MIN_VALUE) minuteStart = newMinute
        if (minuteStart != newMinute) reset(newMinute)

        val download = downloadBytesPerSecond.coerceAtLeast(0L)
        val upload = uploadBytesPerSecond.coerceAtLeast(0L)
        downloadSum += download.toDouble()
        uploadSum += upload.toDouble()
        peakDownload = maxOf(peakDownload, download)
        peakUpload = maxOf(peakUpload, upload)
        sampleCount++
        if (mobileInternetValidated) onlineCount++
        return completed
    }

    fun finish(): PerformanceMinute? {
        if (minuteStart == Long.MIN_VALUE || sampleCount == 0) return null
        val result = PerformanceMinute(
            timestamp = minuteStart,
            averageDownloadBytesPerSecond = (downloadSum / sampleCount).toLong(),
            averageUploadBytesPerSecond = (uploadSum / sampleCount).toLong(),
            peakDownloadBytesPerSecond = peakDownload,
            peakUploadBytesPerSecond = peakUpload,
            sampleCount = sampleCount,
            onlineSampleCount = onlineCount
        )
        reset(Long.MIN_VALUE)
        return result
    }

    private fun reset(start: Long) {
        minuteStart = start
        downloadSum = 0.0
        uploadSum = 0.0
        peakDownload = 0L
        peakUpload = 0L
        sampleCount = 0
        onlineCount = 0
    }
}

object PerformanceHistoryStats {
    fun summarize(points: List<PerformanceMinute>): PerformanceSummary? {
        if (points.isEmpty()) return null
        val totalSamples = points.sumOf { it.sampleCount.coerceAtLeast(0) }
        if (totalSamples <= 0) return null
        val downloadTotal = points.sumOf {
            it.averageDownloadBytesPerSecond.toDouble() * it.sampleCount.coerceAtLeast(0)
        }
        val uploadTotal = points.sumOf {
            it.averageUploadBytesPerSecond.toDouble() * it.sampleCount.coerceAtLeast(0)
        }
        val onlineSamples = points.sumOf { it.onlineSampleCount.coerceIn(0, it.sampleCount.coerceAtLeast(0)) }
        return PerformanceSummary(
            sampleCount = totalSamples,
            averageDownloadBytesPerSecond = (downloadTotal / totalSamples).toLong(),
            averageUploadBytesPerSecond = (uploadTotal / totalSamples).toLong(),
            peakDownloadBytesPerSecond = points.maxOf { it.peakDownloadBytesPerSecond },
            peakUploadBytesPerSecond = points.maxOf { it.peakUploadBytesPerSecond },
            onlinePercent = (onlineSamples * 100 / totalSamples).coerceIn(0, 100)
        )
    }
}
