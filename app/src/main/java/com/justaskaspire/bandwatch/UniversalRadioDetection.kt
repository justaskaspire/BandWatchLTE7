package com.justaskaspire.bandwatch

import android.os.Build
import android.telephony.CellInfo
import android.telephony.CellInfoCdma
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellIdentityNr
import android.telephony.CellSignalStrengthNr
import android.telephony.CellInfoWcdma

/**
 * Technology-neutral representation of a cell reported by Android.
 *
 * "registered" means Android marks this cell as registered/serving. Android and
 * modem firmware control which serving and neighboring cells are exposed.
 */
internal enum class RadioTechnology(val generation: String) {
    GSM("2G"),
    WCDMA("3G"),
    LTE("4G"),
    NR("5G"),
    CDMA("2G/3G"),
    UNKNOWN("Unknown")
}

internal enum class ChannelType {
    ARFCN,
    UARFCN,
    EARFCN,
    NR_ARFCN,
    CDMA_CHANNEL,
    UNKNOWN
}

internal data class UniversalRadioCell(
    val technology: RadioTechnology,
    val registered: Boolean,
    val channelType: ChannelType,
    val channelNumber: Int?,
    val bandLabel: String,
    val cellId: Long?,
    val physicalCellId: Int?,
    val trackingAreaCode: Int?,
    val signalDbm: Int?,
    val signalQualityDb: Int?,
    val signalToNoiseDb: Int?
)

internal object UniversalRadioDetection {
    fun fromCellInfo(info: CellInfo): UniversalRadioCell? {
        return when (info) {
            is CellInfoGsm -> {
                val id = info.cellIdentity
                val signal = info.cellSignalStrength
                UniversalRadioCell(
                    technology = RadioTechnology.GSM,
                    registered = info.isRegistered,
                    channelType = ChannelType.ARFCN,
                    channelNumber = id.arfcn.validChannel(),
                    bandLabel = "GSM band unresolved",
                    cellId = id.cid.validLongId(),
                    physicalCellId = id.bsic.validIdentifier(),
                    trackingAreaCode = id.lac.validIdentifier(),
                    signalDbm = signal.dbm.validMetric(),
                    signalQualityDb = signal.bitErrorRate.validMetric(),
                    signalToNoiseDb = null
                )
            }

            is CellInfoWcdma -> {
                val id = info.cellIdentity
                val signal = info.cellSignalStrength
                UniversalRadioCell(
                    technology = RadioTechnology.WCDMA,
                    registered = info.isRegistered,
                    channelType = ChannelType.UARFCN,
                    channelNumber = id.uarfcn.validChannel(),
                    bandLabel = "UMTS band unresolved",
                    cellId = id.cid.validLongId(),
                    physicalCellId = id.psc.validIdentifier(),
                    trackingAreaCode = id.lac.validIdentifier(),
                    signalDbm = signal.dbm.validMetric(),
                    signalQualityDb = signal.ecNo.validMetric(),
                    signalToNoiseDb = null
                )
            }

            is CellInfoLte -> {
                val id = info.cellIdentity
                val signal = info.cellSignalStrength
                val earfcn = id.earfcn.validChannel()
                UniversalRadioCell(
                    technology = RadioTechnology.LTE,
                    registered = info.isRegistered,
                    channelType = ChannelType.EARFCN,
                    channelNumber = earfcn,
                    bandLabel = LteBandResolver.bandFor(earfcn),
                    cellId = id.ci.validLongId(),
                    physicalCellId = id.pci.validIdentifier(),
                    trackingAreaCode = id.tac.validIdentifier(),
                    signalDbm = signal.rsrp.validMetric(),
                    signalQualityDb = signal.rsrq.validMetric(),
                    signalToNoiseDb = signal.rssnr.validMetric()
                )
            }

            is CellInfoNr -> {
                if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                    null
                } else {
                    // CellInfoNr inherits the base-typed getters on some SDK stubs.
                    // Cast explicitly so Kotlin resolves the API-29 NR-specific methods.
                    val id = info.cellIdentity as CellIdentityNr
                    val signal = info.cellSignalStrength as CellSignalStrengthNr
                    UniversalRadioCell(
                        technology = RadioTechnology.NR,
                        registered = info.isRegistered,
                        channelType = ChannelType.NR_ARFCN,
                        channelNumber = id.getNrarfcn().validChannel(),
                        bandLabel = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            id.bands.takeIf { it.isNotEmpty() }
                                ?.joinToString("/") { "n$it" } ?: "NR band unresolved"
                        } else {
                            "NR band unresolved"
                        },
                        cellId = id.getNci().validLongId(),
                        physicalCellId = id.getPci().validIdentifier(),
                        trackingAreaCode = id.getTac().validIdentifier(),
                        signalDbm = signal.dbm.validMetric(),
                        signalQualityDb = signal.getSsRsrq().validMetric(),
                        signalToNoiseDb = signal.getSsSinr().validMetric()
                    )
                }
            }

            is CellInfoCdma -> {
                val id = info.cellIdentity
                val signal = info.cellSignalStrength
                UniversalRadioCell(
                    technology = RadioTechnology.CDMA,
                    registered = info.isRegistered,
                    channelType = ChannelType.CDMA_CHANNEL,
                    channelNumber = null,
                    bandLabel = "CDMA band unresolved",
                    cellId = id.basestationId.validLongId(),
                    physicalCellId = id.systemId.validIdentifier(),
                    trackingAreaCode = id.networkId.validIdentifier(),
                    signalDbm = signal.dbm.validMetric(),
                    signalQualityDb = signal.cdmaEcio.validMetric(),
                    signalToNoiseDb = signal.evdoSnr.validMetric()
                )
            }

            else -> null
        }
    }

    fun fromCellInfoList(cells: List<CellInfo>): List<UniversalRadioCell> {
        val seen = HashSet<List<Any?>>()
        return cells.mapNotNull(::fromCellInfo)
            .filter { cell ->
                val hasIdentity = cell.channelNumber != null ||
                    cell.cellId != null || cell.physicalCellId != null
                // Keep entries whose identity is entirely unavailable; otherwise
                // distinct modem-reported cells could collapse into one.
                !hasIdentity || seen.add(
                    listOf(cell.technology, cell.channelType, cell.channelNumber,
                        cell.cellId, cell.physicalCellId)
                )
            }
            .sortedWith(
                compareByDescending<UniversalRadioCell> { it.registered }
                    .thenBy { it.technology.ordinal }
            )
    }
}

private fun Int.validChannel(): Int? =
    takeIf { it >= 0 && it != Int.MAX_VALUE }

private fun Int.validIdentifier(): Int? =
    takeIf { it >= 0 && it != Int.MAX_VALUE }

private fun Int.validMetric(): Int? =
    takeIf { it != Int.MAX_VALUE && it != Int.MIN_VALUE }

private fun Int.validLongId(): Long? =
    takeIf { it >= 0 && it != Int.MAX_VALUE }?.toLong()

private fun Long.validLongId(): Long? =
    takeIf { it >= 0L && it != Long.MAX_VALUE }
