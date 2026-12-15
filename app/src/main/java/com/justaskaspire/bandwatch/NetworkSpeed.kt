package com.justaskaspire.bandwatch

import java.util.Locale
import kotlin.math.roundToLong

/** Independent mobile download (RX) and upload (TX) rates, in bytes per second. */
data class TrafficRates(
    val downloadBytesPerSecond: Long,
    val uploadBytesPerSecond: Long
)

/**
 * Pure Kotlin helpers for mobile traffic-rate calculations and display.
 * TrafficStats counters include mobile-network traffic from all apps.
 */
object NetworkSpeed {
    fun rates(downloadDeltaBytes: Long, uploadDeltaBytes: Long, elapsedMillis: Long): TrafficRates =
        TrafficRates(
            bytesPerSecond(downloadDeltaBytes, elapsedMillis),
            bytesPerSecond(uploadDeltaBytes, elapsedMillis)
        )

    fun bytesPerSecond(deltaBytes: Long, elapsedMillis: Long): Long {
        if (elapsedMillis <= 0L) return 0L
        return (deltaBytes.coerceAtLeast(0L).toDouble() * 1000.0 / elapsedMillis.toDouble())
            .roundToLong().coerceAtLeast(0L)
    }

    /** Retained for compatibility with any existing callers. */
    fun combinedBytesPerSecond(downloadDeltaBytes: Long, uploadDeltaBytes: Long, elapsedMillis: Long): Long {
        if (elapsedMillis <= 0L) return 0L
        val total = downloadDeltaBytes.coerceAtLeast(0L).toDouble() +
            uploadDeltaBytes.coerceAtLeast(0L).toDouble()
        return (total * 1000.0 / elapsedMillis.toDouble()).roundToLong().coerceAtLeast(0L)
    }

    /** Numeric part of the compact status-bar indicator, showing download rate. */
    fun statusBarLabel(bytesPerSecond: Long?): String {
        if (bytesPerSecond == null) return "—"
        if (bytesPerSecond <= 0L) return "0"
        val rate = bytesPerSecond.toDouble()
        return when {
            rate >= 1024.0 * 1024.0 * 1024.0 -> String.format(Locale.US, "%.0f", rate / (1024.0 * 1024.0 * 1024.0))
            rate >= 10.0 * 1024.0 * 1024.0 -> String.format(Locale.US, "%.0f", rate / (1024.0 * 1024.0))
            rate >= 1024.0 * 1024.0 -> String.format(Locale.US, "%.1f", rate / (1024.0 * 1024.0))
            rate >= 1024.0 -> String.format(Locale.US, "%.0f", rate / 1024.0)
            else -> "<1"
        }
    }

    fun statusBarUnit(bytesPerSecond: Long?): String {
        if (bytesPerSecond == null || bytesPerSecond < 1024L * 1024L) return "KB/S"
        if (bytesPerSecond >= 1024L * 1024L * 1024L) return "GB/S"
        return "MB/S"
    }

    fun format(bytesPerSecond: Long): String {
        if (bytesPerSecond < 0L) return "— KB/s"
        if (bytesPerSecond == 0L) return "0 KB/s"
        val mebibytesPerSecond = bytesPerSecond / (1024.0 * 1024.0)
        return if (bytesPerSecond >= 1024L * 1024L) {
            String.format(Locale.US, "%.2f MB/s", mebibytesPerSecond)
        } else {
            val kibibytesPerSecond = bytesPerSecond / 1024.0
            val pattern = if (kibibytesPerSecond < 10.0) "%.1f KB/s" else "%.0f KB/s"
            String.format(Locale.US, pattern, kibibytesPerSecond)
        }
    }
}

object LteBand {
    fun fromEarfcn(earfcn: Int): String = when (earfcn) {
        in 1200..1949 -> "Band 3"
        in 2750..3449 -> "Band 7"
        else -> "LTE band unknown"
    }
    fun shortName(band: String?): String = when (band) {
        "Band 3" -> "B3"
        "Band 7" -> "B7"
        else -> "—"
    }
}
