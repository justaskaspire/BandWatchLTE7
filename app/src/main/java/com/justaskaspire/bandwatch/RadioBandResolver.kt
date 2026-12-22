package com.justaskaspire.bandwatch

/** Pure channel-to-band helpers for the registered serving cell. */
internal object RadioBandResolver {
    data class Result(
        val name: String,
        val channelType: String,
        val channel: Int,
        val statusCode: String
    )

    private val lteRanges = listOf(
        1 to (0..599), 2 to (600..1199), 3 to (1200..1949), 4 to (1950..2399),
        5 to (2400..2649), 6 to (2650..2749), 7 to (2750..3449), 8 to (3450..3799),
        9 to (3800..4149), 10 to (4150..4749), 11 to (4750..4949), 12 to (5010..5179),
        13 to (5180..5279), 14 to (5280..5379), 17 to (5730..5849), 18 to (5850..5999),
        19 to (6000..6149), 20 to (6150..6449), 21 to (6450..6599), 22 to (6600..7399),
        23 to (7500..7699), 24 to (7700..8039), 25 to (8040..8689), 26 to (8690..9039),
        27 to (9040..9209), 28 to (9210..9659), 29 to (9660..9769), 30 to (9770..9869),
        31 to (9870..9919), 32 to (9920..10359), 33 to (36000..36199), 34 to (36200..36349),
        35 to (36350..36949), 36 to (36950..37549), 37 to (37550..37749),
        38 to (37750..38249), 39 to (38250..38649), 40 to (38650..39649),
        41 to (39650..41589), 42 to (41590..43589), 43 to (43590..45589),
        44 to (45590..46589), 45 to (46590..46789), 46 to (46790..54539),
        47 to (54540..55239), 48 to (55240..56739), 49 to (56740..58239),
        50 to (58240..59089), 51 to (59090..59139), 52 to (59140..60139),
        53 to (60140..60254), 54 to (60255..60304),
        65 to (65536..66435), 66 to (66436..67335), 67 to (67336..67535),
        68 to (67536..67835), 69 to (67836..68335), 70 to (68336..68585),
        71 to (68586..68935), 72 to (68936..68985), 73 to (68986..69035),
        74 to (69036..69465), 75 to (69466..70315), 76 to (70316..70365),
        85 to (70366..70545), 87 to (70546..70595), 88 to (70596..70645),
        103 to (70646..70655), 106 to (70656..70705), 107 to (70706..71105),
        108 to (71106..73385), 111 to (73386..73485), 112 to (73486..74865),
        113 to (74866..75785)
    )

    private val wcdmaRanges = listOf(
        1 to (10562..10838), 2 to (9662..9938), 3 to (1162..1513), 4 to (1537..1738),
        5 to (4357..4458), 6 to (4387..4413), 7 to (2237..2563), 8 to (2937..3088),
        9 to (9237..9387), 10 to (3112..3388), 11 to (3712..3812), 12 to (3842..3903),
        13 to (4017..4043), 14 to (4117..4143), 19 to (712..763), 20 to (4287..4413),
        21 to (862..912), 22 to (4662..5038), 25 to (5112..5413), 26 to (5762..5913),
        32 to (6617..6813)
    )

    private val wcdmaAdditionalChannels = mapOf(
        2 to setOf(412, 437, 462, 487, 512, 537, 562, 587, 612, 637, 662, 687),
        4 to setOf(1887, 1912, 1937, 1962, 1987, 2012, 2037, 2062, 2087),
        5 to setOf(1007, 1012, 1032, 1037, 1062, 1087),
        6 to setOf(1037, 1062),
        7 to setOf(2587, 2612, 2637, 2662, 2687, 2712, 2737, 2762, 2787, 2812, 2837, 2862, 2887, 2912),
        10 to setOf(3412, 3437, 3462, 3487, 3512, 3537, 3562, 3587, 3612, 3637, 3662, 3687)
    )

    fun statusCodeForDisplay(name: String?): String {
        if (name.isNullOrBlank() || name.contains("unknown", ignoreCase = true)) return "?"
        val bandNumber = Regex("Band (\\d+)").find(name)?.groupValues?.getOrNull(1)
        return when {
            name.startsWith("LTE") || name.startsWith("Band ") -> bandNumber ?: "?"
            name.startsWith("3G WCDMA") -> bandNumber?.let { "W$it" } ?: "3G"
            name.startsWith("2G GSM 900") -> "90"
            name.startsWith("2G GSM 850") -> "85"
            name.startsWith("2G GSM 450") -> "45"
            name.startsWith("2G GSM 480") -> "48"
            name == "2G GSM 1800/1900" -> "2G"
            name.contains("1900") -> "19"
            name.contains("1800") -> "18"
            name.startsWith("2G GSM") -> "2G"
            else -> "?"
        }
    }

    fun lte(earfcn: Int?, advertisedBands: IntArray = intArrayOf()): Result? {
        if (earfcn == null || earfcn < 0) return null
        val bands = advertisedBands.filter { it > 0 }.distinct().sorted()
        val bandNumbers = if (bands.isNotEmpty()) bands else lteRanges.filter { earfcn in it.second }.map { it.first }
        val name = when {
            bandNumbers.size == 1 -> "LTE Band ${bandNumbers.single()}"
            bandNumbers.size > 1 -> "LTE Bands ${bandNumbers.joinToString("/")}"
            else -> "LTE band unknown"
        }
        val short = when {
            bandNumbers.size == 1 -> bandNumbers.single().toString()
            bandNumbers.size > 1 -> bandNumbers.first().toString()
            else -> "?"
        }
        return Result(name, "EARFCN", earfcn, short)
    }

    fun wcdma(uarfcn: Int?, mcc: String? = null): Result? {
        if (uarfcn == null || uarfcn < 0) return null
        val mccValue = mcc?.takeIf { it.isNotBlank() }
        val bands = wcdmaRanges.filter { uarfcn in it.second }.map { it.first }.toMutableSet()
        wcdmaAdditionalChannels.forEach { (band, channels) -> if (uarfcn in channels) bands.add(band) }
        // UTRA Bands V and VI share channel numbers; 3GPP uses Japan's MCC to disambiguate.
        if (bands.contains(5) && bands.contains(6)) {
            val selected = if (mccValue == "440" || mccValue == "441") 6 else if (mccValue != null) 5 else null
            if (selected != null) bands.remove(if (selected == 5) 6 else 5)
        }
        val name = when {
            bands.size == 1 -> "3G WCDMA Band ${bands.single()}"
            bands.size > 1 -> "3G WCDMA Bands ${bands.sorted().joinToString("/")}"
            else -> "3G WCDMA band unknown"
        }
        val code = bands.sorted().firstOrNull()?.let { "W$it" } ?: "3G"
        return Result(name, "UARFCN", uarfcn, code)
    }

    fun gsm(arfcn: Int?, mcc: String? = null): Result? {
        if (arfcn == null || arfcn < 0) return null
        val mccNumber = mcc?.toIntOrNull()
        val name: String
        val code: String
        when {
            arfcn in 0..124 || arfcn in 975..1023 -> { name = "2G GSM 900"; code = "90" }
            arfcn in 128..251 -> { name = "2G GSM 850"; code = "85" }
            arfcn in 259..293 -> { name = "2G GSM 450"; code = "45" }
            arfcn in 306..340 -> { name = "2G GSM 480"; code = "48" }
            arfcn in 512..810 && mccNumber == null -> { name = "2G GSM 1800/1900"; code = "2G" }
            arfcn in 512..810 && (mccNumber == 302 || mccNumber in 310..316 || mccNumber == 334) -> {
                name = "2G GSM 1900 (PCS)"; code = "19"
            }
            arfcn in 512..885 -> { name = "2G GSM 1800 (DCS)"; code = "18" }
            else -> { name = "2G GSM band unknown"; code = "2G" }
        }
        return Result(name, "ARFCN", arfcn, code)
    }
}
