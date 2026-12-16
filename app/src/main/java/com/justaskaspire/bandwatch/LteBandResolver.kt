package com.justaskaspire.bandwatch

/** LTE EARFCN ranges used to label the bands supported by the dashboard. */
internal object LteBandResolver {
    fun bandFor(earfcn: Int?): String = when (earfcn) {
        in 1200..1949 -> "Band 3"
        in 2750..3449 -> "Band 7"
        null -> "LTE band unknown"
        else -> "Other LTE band"
    }
}
