package com.justaskaspire.bandwatch

data class BandPerformanceMinute(
    val timestamp: Long,
    val band: String,
    val averageDownloadBytesPerSecond: Long,
    val averageUploadBytesPerSecond: Long,
    val peakDownloadBytesPerSecond: Long,
    val peakUploadBytesPerSecond: Long,
    val sampleCount: Int
)

/** Aggregates validated mobile traffic samples separately for each observed LTE band. */
class BandPerformanceAccumulator {
    private data class Totals(
        var downloadSum: Double = 0.0,
        var uploadSum: Double = 0.0,
        var peakDownload: Long = 0L,
        var peakUpload: Long = 0L,
        var count: Int = 0
    )

    private var minuteStart = Long.MIN_VALUE
    private val totals = linkedMapOf<String, Totals>()

    fun addSample(
        timestampMillis: Long,
        band: String?,
        downloadBytesPerSecond: Long,
        uploadBytesPerSecond: Long
    ): List<BandPerformanceMinute> {
        val newMinute = timestampMillis / 60_000L * 60_000L
        val completed = if (minuteStart != Long.MIN_VALUE && newMinute != minuteStart) finish() else emptyList()
        if (minuteStart == Long.MIN_VALUE) minuteStart = newMinute
        if (band == "Band 3" || band == "Band 7") {
            val item = totals.getOrPut(band) { Totals() }
            val download = downloadBytesPerSecond.coerceAtLeast(0L)
            val upload = uploadBytesPerSecond.coerceAtLeast(0L)
            item.downloadSum += download.toDouble()
            item.uploadSum += upload.toDouble()
            item.peakDownload = maxOf(item.peakDownload, download)
            item.peakUpload = maxOf(item.peakUpload, upload)
            item.count++
        }
        return completed
    }

    fun finish(): List<BandPerformanceMinute> {
        if (minuteStart == Long.MIN_VALUE || totals.isEmpty()) {
            reset(Long.MIN_VALUE)
            return emptyList()
        }
        val result = totals.map { (band, item) ->
            BandPerformanceMinute(
                timestamp = minuteStart,
                band = band,
                averageDownloadBytesPerSecond = (item.downloadSum / item.count).toLong(),
                averageUploadBytesPerSecond = (item.uploadSum / item.count).toLong(),
                peakDownloadBytesPerSecond = item.peakDownload,
                peakUploadBytesPerSecond = item.peakUpload,
                sampleCount = item.count
            )
        }
        reset(Long.MIN_VALUE)
        return result
    }

    private fun reset(start: Long) {
        minuteStart = start
        totals.clear()
    }
}

data class BandThroughputSummary(
    val band: String,
    val minuteCount: Int,
    val sampleCount: Int,
    val averageDownloadBytesPerSecond: Long,
    val averageUploadBytesPerSecond: Long,
    val peakDownloadBytesPerSecond: Long,
    val peakUploadBytesPerSecond: Long
)

object BandPerformanceStats {
    fun summarize(points: List<BandPerformanceMinute>, band: String): BandThroughputSummary? {
        val selected = points.filter { it.band == band && it.sampleCount > 0 }
        val totalSamples = selected.sumOf { it.sampleCount }
        if (totalSamples <= 0) return null
        val download = selected.sumOf { it.averageDownloadBytesPerSecond.toDouble() * it.sampleCount }
        val upload = selected.sumOf { it.averageUploadBytesPerSecond.toDouble() * it.sampleCount }
        return BandThroughputSummary(
            band = band,
            minuteCount = selected.size,
            sampleCount = totalSamples,
            averageDownloadBytesPerSecond = (download / totalSamples).toLong(),
            averageUploadBytesPerSecond = (upload / totalSamples).toLong(),
            peakDownloadBytesPerSecond = selected.maxOf { it.peakDownloadBytesPerSecond },
            peakUploadBytesPerSecond = selected.maxOf { it.peakUploadBytesPerSecond }
        )
    }
}
