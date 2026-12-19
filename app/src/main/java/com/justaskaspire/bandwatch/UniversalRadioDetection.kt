package com.justaskaspire.bandwatch

import android.os.Build
import android.telephony.CellInfo
import android.telephony.CellInfoCdma
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoNr
import android.telephony.CellInfoWcdma

/**
 * Technology-neutral representation of a cell reported by Android.
 *
 * "registered" means Android marks this cell as registered/serving. It does not
 * mean that every reported unregistered cell is currently usable by the device.
 * Android/modem firmware controls which cells are exposed to third-party apps.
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
    fun fromCellInfo(info: CellInfo): UniversalRadioCell? = when (info) {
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
                physicalCellId = id.bsic.takeIf { it >= 0 && it != Int.MAX_VALUE },
                trackingAreaCode = id.lac.takeIf { it >= 0 && it != Int.MAX_VALUE },
                signalDbm = signal.dbm.validMetric(),
                signalQualityDb = signal.bitErrorRate.takeIf { it >= 0 && it != Int.MAX_VALUE },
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
                physicalCellId = id.psc.takeIf { it >= 0 && it != Int.MAX_VALUE },
                trackingAreaCode = id.lac.takeIf { it >= 0 && it != Int.MAX_VALUE },
                signalDbm = signal.dbm.validMetric(),
                signalQualityDb = signal.ecNo.takeIf { it != Int.MAX_VALUE && it != Int.MIN_VALUE },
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
                physicalCellId = id.pci.takeIf { it >= 0 && it != Int.MAX_VALUE },
                trackingAreaCode = id.tac.takeIf { it >= 0 && it != Int.MAX_VALUE },
                signalDbm = signal.rsrp.validMetric(),
                signalQualityDb = signal.rsrq.validMetric(),
                signalToNoiseDb = signal.rssnr.validMetric()
            )
        }
        is CellInfoNr -> {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
            val id = info.cellIdentity
            val signal = info.cellSignalStrength
            UniversalRadioCell(
                technology = RadioTechnology.NR,
                registered = info.isRegistered,
                channelType = ChannelType.NR_ARFCN,
                channelNumber = id.nrarfcn.validChannel(),
                bandLabel = "NR band unresolved",
                cellId = id.nci.takeIf { it >= 0L && it != Long.MAX_VALUE },
                physicalCellId = id.pci.takeIf { it >= 0 && it != Int.MAX_VALUE },
                trackingAreaCode = id.tac.takeIf { it >= 0 && it != Int.MAX_VALUE },
                signalDbm = signal.dbm.validMetric(),
                signalQualityDb = signal.ssRsrq.validMetric(),
                signalToNoiseDb = signal.ssSinr.validMetric()
            )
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
                cellId = id.basestationId.takeIf { it >= 0 }?.toLong(),
                physicalCellId = id.systemId.takeIf { it >= 0 },
                trackingAreaCode = id.networkId.takeIf { it >= 0 },
                signalDbm = signal.dbm.validMetric(),
                signalQualityDb = signal.ecio.validMetric(),
                signalToNoiseDb = null
            )
        }
        else -> null
    }

    fun fromCellInfoList(cells: List<CellInfo>): List<UniversalRadioCell> =
        cells.mapNotNull(::fromCellInfo)
            .distinctBy { listOf(it.technology, it.channelNumber, it.cellId, it.physicalCellId) }
            .sortedWith(compareByDescending<UniversalRadioCell> { it.registered }
                .thenBy { it.technology.ordinal })
}

private fun Int.validChannel(): Int? = takeIf { it >= 0 && it != Int.MAX_VALUE }
private fun Int.validMetric(): Int? = takeIf { it != Int.MAX_VALUE && it != Int.MIN_VALUE }
private fun Int.validLongId(): Long? = takeIf { it >= 0 && it != Int.MAX_VALUE }?.toLong()
