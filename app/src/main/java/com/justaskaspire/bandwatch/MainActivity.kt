package com.justaskaspire.bandwatch

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.TrafficStats
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("bandwatch", MODE_PRIVATE) }
    private lateinit var pageHost: FrameLayout
    private lateinit var navItems: List<LinearLayout>
    private lateinit var bandValue: TextView
    private lateinit var simValue: TextView
    private lateinit var cellIdValue: TextView
    private lateinit var earfcnValue: TextView
    private lateinit var rsrpValue: TextView
    private lateinit var rsrqValue: TextView
    private lateinit var sinrValue: TextView
    private lateinit var speedValue: TextView
    private lateinit var downloadResultValue: TextView
    private lateinit var uploadResultValue: TextView
    private lateinit var speedTestStatus: TextView
    private lateinit var intelligenceText: TextView
    private lateinit var speedTestButton: Button
    @Volatile private var speedTestRunning = false
    private var selectedTab = 0
    private var previousRxBytes: Long? = null
    private var previousTxBytes: Long? = null
    private var previousSpeedSampleAt = 0L

    private val bg = Color.rgb(7, 12, 25)
    private val panel = Color.rgb(16, 25, 45)
    private val muted = Color.rgb(151, 169, 196)
    private val blue = Color.rgb(45, 139, 255)
    private val cyan = Color.rgb(62, 220, 255)
    private val green = Color.rgb(61, 226, 158)
    private val band7Green = Color.rgb(45, 214, 130)
    private val band3Blue = Color.rgb(65, 145, 255)

    private val dashboardRefresh = object : Runnable {
        override fun run() {
            if (::bandValue.isInitialized && selectedTab == 0 && !isFinishing) {
                refresh()
                bandValue.postDelayed(this, 2500)
            }
        }
    }
    private val speedRefresh = object : Runnable {
        override fun run() {
            if (::speedValue.isInitialized && selectedTab == 0 && !isFinishing) {
                refreshSpeed()
                speedValue.postDelayed(this, 1000)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildShell()
        showTab(0)
    }

    override fun onResume() {
        super.onResume()
        if (selectedTab == 0 && ::bandValue.isInitialized) {
            bandValue.removeCallbacks(dashboardRefresh)
            dashboardRefresh.run()
        }
        if (selectedTab == 0 && ::speedValue.isInitialized) {
            speedValue.removeCallbacks(speedRefresh)
            speedRefresh.run()
        }
    }

    override fun onPause() {
        if (::bandValue.isInitialized) bandValue.removeCallbacks(dashboardRefresh)
        if (::speedValue.isInitialized) speedValue.removeCallbacks(speedRefresh)
        super.onPause()
    }

    private fun buildShell() {
        val shell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(bg)
        }
        // Android 15 enforces edge-to-edge for target SDK 35. Apply system-bar
        // insets to the shell so the header and bottom navigation stay visible.
        shell.setOnApplyWindowInsetsListener { view, insets ->
            val topInset: Int
            val bottomInset: Int
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(android.view.WindowInsets.Type.systemBars())
                topInset = bars.top
                bottomInset = bars.bottom
            } else {
                @Suppress("DEPRECATION")
                run {
                    topInset = insets.systemWindowInsetTop
                    bottomInset = insets.systemWindowInsetBottom
                }
            }
            view.setPadding(0, topInset, 0, bottomInset)
            insets
        }
        pageHost = FrameLayout(this)
        shell.addView(pageHost, LinearLayout.LayoutParams(-1, 0, 1f))
        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(5), dp(12), dp(5))
            setBackgroundColor(Color.rgb(11, 19, 36))
            elevation = dp(14).toFloat()
        }
        val items = mutableListOf<LinearLayout>()
        listOf("Dashboard", "History", "Settings").forEachIndexed { index, title ->
            val item = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                // Give the icon and label enough vertical room so the selected
                // tab title cannot be clipped on smaller Android screens.
                setPadding(0, dp(4), 0, dp(4))
                isClickable = true
                isFocusable = true
                setOnClickListener { showTab(index) }
            }
            val symbols = listOf("▦", "◷", "⚙")
            item.addView(label(symbols[index], 22f, muted, true).apply {
                gravity = Gravity.CENTER
                includeFontPadding = false
            })
            item.addView(label(title, 11f, muted, true).apply {
                gravity = Gravity.CENTER
                includeFontPadding = false
                setPadding(0, dp(2), 0, 0)
            })
            nav.addView(item, LinearLayout.LayoutParams(0, -1, 1f))
            items.add(item)
        }
        navItems = items
        val versionName = if (Build.VERSION.SDK_INT >= 33) {
            packageManager.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0)).versionName
        } else {
            @Suppress("DEPRECATION")
            packageManager.getPackageInfo(packageName, 0).versionName
        }
        shell.addView(label("v${versionName ?: "0.0.0"}", 9f, muted, false).apply {
            gravity = Gravity.CENTER
            setPadding(0, dp(3), 0, dp(3))
            contentDescription = "BandWatch version ${versionName ?: "unknown"}"
        }, LinearLayout.LayoutParams(-1, dp(19)))
        shell.addView(nav, LinearLayout.LayoutParams(-1, dp(78)))
        setContentView(shell)
    }

    private fun showTab(tab: Int) {
        if (::bandValue.isInitialized) bandValue.removeCallbacks(dashboardRefresh)
        if (::speedValue.isInitialized) speedValue.removeCallbacks(speedRefresh)
        selectedTab = tab
        pageHost.removeAllViews()
        pageHost.addView(when (tab) {
            0 -> buildDashboardPage()
            1 -> buildHistoryPage()
            else -> buildSettingsPage()
        })
        updateNavigation()
        if (tab == 0) {
            refresh()
            dashboardRefresh.run()
            speedRefresh.run()
        }
    }

    private fun updateNavigation() {
        navItems.forEachIndexed { index, item ->
            val active = index == selectedTab
            item.background = rounded(
                if (active) Color.rgb(19, 47, 68) else Color.TRANSPARENT,
                17,
                if (active) Color.rgb(35, 91, 126) else null,
                1
            )
            (item.getChildAt(0) as TextView).apply {
                setTextColor(if (active) cyan else Color.rgb(139, 157, 184))
                textSize = if (active) 22f else 21f
            }
            (item.getChildAt(1) as TextView).apply {
                setTextColor(if (active) Color.WHITE else Color.rgb(139, 157, 184))
                textSize = if (active) 11f else 10.5f
            }
        }
    }

    private fun buildDashboardPage(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(9), dp(16), dp(6))
            setBackgroundColor(bg)
        }
        val top = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        top.addView(label("BANDWATCH", 13f, cyan, true), LinearLayout.LayoutParams(0, -2, 1f))
        simValue = label("SIM: detecting…", 10f, muted, true)
        top.addView(simValue)
        root.addView(top)

        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(15), dp(9), dp(15), dp(9))
            background = rounded(panel, 17, Color.rgb(34, 64, 105), 1)
        }
        val bandColumn = column()
        bandColumn.addView(label("LTE BAND", 9f, muted, true))
        bandValue = label("—", 37f, Color.WHITE, true).apply {
            includeFontPadding = false
        }
        bandColumn.addView(bandValue)
        hero.addView(bandColumn, LinearLayout.LayoutParams(0, -2, 1f))
        val earfcnColumn = column().apply { gravity = Gravity.END or Gravity.CENTER_VERTICAL }
        earfcnColumn.addView(label("EARFCN", 9f, muted, true).apply { gravity = Gravity.END })
        earfcnValue = label("—", 15f, Color.WHITE, true).apply { gravity = Gravity.END; setPadding(0, dp(3), 0, 0) }
        earfcnColumn.addView(earfcnValue)
        hero.addView(earfcnColumn)
        root.addView(hero)

        root.addView(space(7))
        val discoveryCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(17), dp(15), dp(17), dp(15))
            background = rounded(panel, 18)
        }
        discoveryCard.addView(label("NETWORK DISCOVERY MODE", 13f, cyan, true))
        discoveryCard.addView(label(
            "Scan LTE cells currently reported by your phone, including serving and visible neighbor cells.",
            10f, muted, false
        ).apply { setPadding(0, dp(5), 0, dp(10)) })
        discoveryCard.addView(actionButton("OPEN NETWORK DISCOVERY", blue) {
            startActivity(Intent(this, NetworkDiscoveryActivity::class.java))
        }, LinearLayout.LayoutParams(-1, dp(42)))
        root.addView(discoveryCard)
        root.addView(space(10))

        val speedCard = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(14), dp(8), dp(14), dp(8))
            background = rounded(panel, 14)
        }
        val speedLabels = column()
        speedLabels.addView(label("NETWORK SPEED", 9f, muted, true))
        speedValue = label("0 KB/s", 20f, cyan, true).apply {
            setPadding(0, dp(1), 0, 0)
            includeFontPadding = false
        }
        speedLabels.addView(speedValue)
        speedCard.addView(speedLabels)
        root.addView(speedCard)

        root.addView(label("SIGNAL", 9f, muted, true).apply { setPadding(0, dp(8), 0, dp(4)) })
        val metrics = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        metrics.addView(metricCard("RSRP", "—", "dBm", blue), metricWeight())
        metrics.addView(spaceHorizontal(5))
        metrics.addView(metricCard("RSRQ", "—", "dB", cyan), metricWeight())
        metrics.addView(spaceHorizontal(5))
        metrics.addView(metricCard("SINR", "—", "dB", green), metricWeight())
        metrics.addView(spaceHorizontal(5))
        metrics.addView(metricCard("CELL ID", "—", "", band3Blue), metricWeight())
        root.addView(metrics)

        root.addView(space(9))
        root.addView(buildIntelligenceCard())

        root.addView(space(9))
        val testCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = rounded(panel, 15)
        }
        testCard.addView(label("INTERNET SPEED TEST", 10f, muted, true))
        val resultsRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(9), 0, dp(8))
        }
        val downloadColumn = column()
        downloadColumn.addView(label("↓ DOWNLOAD", 9f, muted, true))
        downloadResultValue = label("— Mbps", 20f, cyan, true).apply { setPadding(0, dp(3), 0, 0) }
        downloadColumn.addView(downloadResultValue)
        resultsRow.addView(downloadColumn, LinearLayout.LayoutParams(0, -2, 1f))
        val uploadColumn = column()
        uploadColumn.addView(label("↑ UPLOAD", 9f, muted, true))
        uploadResultValue = label("— Mbps", 20f, green, true).apply { setPadding(0, dp(3), 0, 0) }
        uploadColumn.addView(uploadResultValue)
        resultsRow.addView(uploadColumn, LinearLayout.LayoutParams(0, -2, 1f))
        testCard.addView(resultsRow)
        val testActions = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        speedTestButton = actionButton("START TEST", blue) { startSpeedTest() }
        testActions.addView(speedTestButton, LinearLayout.LayoutParams(0, dp(39), 1f))
        testCard.addView(testActions)
        speedTestStatus = label("Uses about 7 MB per test • Current internet connection", 9f, muted, false)
        speedTestStatus.setPadding(0, dp(7), 0, 0)
        testCard.addView(speedTestStatus)
        root.addView(testCard)

        root.addView(space(8))
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(actionButton("START", blue) { requestAndStart() }, LinearLayout.LayoutParams(0, dp(40), 1.4f))
        actions.addView(spaceHorizontal(8))
        actions.addView(actionButton("STOP", Color.rgb(35, 48, 70)) {
            stopService(Intent(this@MainActivity, LteMonitorService::class.java))
            SoundEffects.play(this@MainActivity, SoundEffects.Event.STOP)
            Toast.makeText(this@MainActivity, "Monitoring stopped", Toast.LENGTH_SHORT).show()
        }, LinearLayout.LayoutParams(0, dp(40), 0.8f))
        root.addView(actions)

        val scroll = ScrollView(this).apply { setBackgroundColor(bg); isFillViewport = true }
        scroll.addView(root)
        return scroll
    }

    private fun buildHistoryPage(): View {
        val scroll = ScrollView(this).apply { setBackgroundColor(bg); isFillViewport = true }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
        }
        scroll.addView(root)
        root.addView(label("BANDWATCH", 12f, cyan, true))
        root.addView(label("Connection history", 24f, Color.WHITE, true).apply { setPadding(0, dp(5), 0, dp(4)) })
        root.addView(label("Detected switches between LTE Band 3 and Band 7.", 11f, muted, false).apply { setPadding(0, 0, 0, dp(14)) })
        val samples = try { JSONArray(prefs.getString("signal_samples", "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
        val bandSamples = (0 until samples.length()).mapNotNull { index ->
            val item = samples.optJSONObject(index) ?: return@mapNotNull null
            val band = item.optString("band", "")
            if (band != "Band 3" && band != "Band 7") return@mapNotNull null
            SignalSample(band, item.optInt("rsrp", Int.MAX_VALUE),
                item.optInt("rsrq", Int.MAX_VALUE), item.optInt("sinr", Int.MAX_VALUE))
        }
        val comparison = SignalQualityAnalyzer.compare(bandSamples)
        val bandPerformanceJson = try {
            JSONArray(prefs.getString("band_performance_history_json", "[]") ?: "[]")
        } catch (_: Exception) { JSONArray() }
        val bandPerformancePoints = (0 until bandPerformanceJson.length()).mapNotNull { index ->
            val item = bandPerformanceJson.optJSONObject(index) ?: return@mapNotNull null
            val band = item.optString("band", "")
            val sampleCount = item.optInt("samples", 0).coerceAtLeast(0)
            if ((band != "Band 3" && band != "Band 7") || sampleCount == 0) return@mapNotNull null
            BandPerformanceMinute(
                timestamp = item.optLong("timestamp", 0L),
                band = band,
                averageDownloadBytesPerSecond = item.optLong("download_avg", 0L).coerceAtLeast(0L),
                averageUploadBytesPerSecond = item.optLong("upload_avg", 0L).coerceAtLeast(0L),
                peakDownloadBytesPerSecond = item.optLong("download_peak", 0L).coerceAtLeast(0L),
                peakUploadBytesPerSecond = item.optLong("upload_peak", 0L).coerceAtLeast(0L),
                sampleCount = sampleCount
            )
        }.filter { it.timestamp >= System.currentTimeMillis() - 24L * 60L * 60L * 1000L }
        val band3Throughput = BandPerformanceStats.summarize(bandPerformancePoints, "Band 3")
        val band7Throughput = BandPerformanceStats.summarize(bandPerformancePoints, "Band 7")
        val performanceJson = try {
            JSONArray(prefs.getString("performance_history_json", "[]") ?: "[]")
        } catch (_: Exception) { JSONArray() }
        val performancePoints = (0 until performanceJson.length()).mapNotNull { index ->
            val item = performanceJson.optJSONObject(index) ?: return@mapNotNull null
            val sampleCount = item.optInt("samples", 0).coerceAtLeast(0)
            if (sampleCount == 0) return@mapNotNull null
            PerformanceMinute(
                timestamp = item.optLong("timestamp", 0L),
                averageDownloadBytesPerSecond = item.optLong("download_avg", 0L).coerceAtLeast(0L),
                averageUploadBytesPerSecond = item.optLong("upload_avg", 0L).coerceAtLeast(0L),
                peakDownloadBytesPerSecond = item.optLong("download_peak", 0L).coerceAtLeast(0L),
                peakUploadBytesPerSecond = item.optLong("upload_peak", 0L).coerceAtLeast(0L),
                sampleCount = sampleCount,
                onlineSampleCount = item.optInt("online_samples", 0).coerceIn(0, sampleCount)
            )
        }.sortedBy { it.timestamp }
        val dayAgo = System.currentTimeMillis() - 24L * 60L * 60L * 1000L
        val lastDayPerformance = performancePoints.filter { it.timestamp >= dayAgo }
        val performanceSummary = PerformanceHistoryStats.summarize(lastDayPerformance)
        val performanceChartPoints = lastDayPerformance.takeLast(60).map {
            PerformanceChartPoint(it.timestamp, it.averageDownloadBytesPerSecond, it.averageUploadBytesPerSecond)
        }
        val chartPoints = (0 until samples.length()).mapNotNull { index ->
            val item = samples.optJSONObject(index) ?: return@mapNotNull null
            val band = item.optString("band", "")
            val rsrp = item.optInt("rsrp", Int.MAX_VALUE)
            if ((band != "Band 3" && band != "Band 7") || rsrp !in -160..0) return@mapNotNull null
            SignalHistoryPoint(item.optLong("time", 0L), band, rsrp)
        }
        val performanceCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = rounded(panel, 17)
        }
        performanceCard.addView(label("MOBILE PERFORMANCE • LAST 24 HOURS", 12f, cyan, true))
        if (performanceSummary == null) {
            performanceCard.addView(label(
                "No performance history yet. Keep LTE monitoring running to collect minute-by-minute mobile speed and connectivity samples.",
                10f, muted, false
            ).apply { setPadding(0, dp(8), 0, dp(6)) })
        } else {
            performanceCard.addView(label(
                "Average  ↓ ${NetworkSpeed.format(performanceSummary.averageDownloadBytesPerSecond)}   ↑ ${NetworkSpeed.format(performanceSummary.averageUploadBytesPerSecond)}",
                11f, Color.WHITE, true
            ).apply { setPadding(0, dp(9), 0, dp(5)) })
            performanceCard.addView(label(
                "Peak  ↓ ${NetworkSpeed.format(performanceSummary.peakDownloadBytesPerSecond)}   ↑ ${NetworkSpeed.format(performanceSummary.peakUploadBytesPerSecond)}",
                10f, muted, false
            ).apply { setPadding(0, dp(3), 0, dp(5)) })
            performanceCard.addView(label(
                "Validated mobile internet: ${performanceSummary.onlinePercent}% of recorded samples • ${performanceSummary.sampleCount} one-second samples",
                9f, muted, false
            ).apply { setPadding(0, dp(3), 0, dp(6)) })
        }
        performanceCard.addView(label("THROUGHPUT TREND • LAST 60 MINUTES", 10f, muted, true)
            .apply { setPadding(0, dp(8), 0, dp(4)) })
        performanceCard.addView(label("Download cyan • Upload green • minute averages", 9f, muted, false)
            .apply { setPadding(0, 0, 0, dp(4)) })
        performanceCard.addView(PerformanceHistoryChart(this).apply {
            points = performanceChartPoints
            layoutParams = LinearLayout.LayoutParams(-1, dp(175))
            contentDescription = "Mobile download and upload speed history for the last 60 minutes"
        })
        root.addView(performanceCard)
        root.addView(space(10))
        val comparisonCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = rounded(panel, 17)
        }
        comparisonCard.addView(label("BAND SIGNAL COMPARISON", 12f, cyan, true))
        comparisonCard.addView(label(
            comparison.recommendation ?: "Collect at least 3 valid samples on both B3 and B7 to compare them.",
            11f, Color.WHITE, true
        ).apply { setPadding(0, dp(7), 0, dp(10)) })
        listOf(comparison.band3, comparison.band7).forEachIndexed { index, result ->
            val bandName = if (index == 0) "Band 3" else "Band 7"
            val summary = if (result == null) "$bandName: not enough valid samples" else
                "${result.band} • ${result.sampleCount} samples • Avg RSRP ${result.averageRsrp} dBm • Radio score ${result.radioScore}/100"
            comparisonCard.addView(label(summary, 10f, muted, false).apply { setPadding(0, dp(3), 0, dp(3)) })
        }
        comparisonCard.addView(label(
            "Radio-signal estimate only; it does not measure real download speed or prove which band gives better internet performance.",
            9f, muted, false
        ).apply { setPadding(0, dp(8), 0, 0) })
        root.addView(comparisonCard)
        root.addView(space(10))
        val throughputCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = rounded(panel, 17)
        }
        throughputCard.addView(label("B3 / B7 INTERNET PERFORMANCE", 12f, cyan, true))
        val enoughThroughputData = (band3Throughput?.minuteCount ?: 0) >= 3 &&
            (band7Throughput?.minuteCount ?: 0) >= 3
        val throughputRecommendation = if (!enoughThroughputData) {
            "Keep monitoring on both bands. At least 3 recorded minutes per band are needed for a useful comparison."
        } else {
            when {
                band3Throughput!!.averageDownloadBytesPerSecond > band7Throughput!!.averageDownloadBytesPerSecond ->
                    "Band 3 has the higher observed average download rate."
                band7Throughput.averageDownloadBytesPerSecond > band3Throughput.averageDownloadBytesPerSecond ->
                    "Band 7 has the higher observed average download rate."
                else -> "Both bands have similar observed average download rates."
            }
        }
        throughputCard.addView(label(throughputRecommendation, 11f, Color.WHITE, true)
            .apply { setPadding(0, dp(7), 0, dp(9)) })
        listOf(band3Throughput, band7Throughput).forEachIndexed { index, result ->
            val bandName = if (index == 0) "Band 3" else "Band 7"
            val summary = if (result == null) {
                "$bandName: collecting validated mobile-speed data"
            } else {
                "$bandName • ${result.minuteCount} min • Avg ↓ ${NetworkSpeed.format(result.averageDownloadBytesPerSecond)}  ↑ ${NetworkSpeed.format(result.averageUploadBytesPerSecond)} • Peak ↓ ${NetworkSpeed.format(result.peakDownloadBytesPerSecond)}"
            }
            throughputCard.addView(label(summary, 10f, muted, false)
                .apply { setPadding(0, dp(3), 0, dp(3)) })
        }
        throughputCard.addView(label(
            "Uses mobile TrafficStats while Android reports validated cellular internet. Background app traffic is included; results are observations, not a controlled speed test.",
            9f, muted, false
        ).apply { setPadding(0, dp(8), 0, 0) })
        root.addView(throughputCard)
        root.addView(space(10))
        val graphCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(12))
            background = rounded(panel, 17)
        }
        graphCard.addView(label("SIGNAL HISTORY • RSRP", 12f, cyan, true))
        graphCard.addView(label("Recent LTE samples • dBm • B3 blue / B7 green", 9f, muted, false)
            .apply { setPadding(0, dp(4), 0, dp(6)) })
        graphCard.addView(SignalHistoryChart(this).apply {
            points = chartPoints
            layoutParams = LinearLayout.LayoutParams(-1, dp(175))
            contentDescription = "Recent LTE RSRP history chart, Band 3 in blue and Band 7 in green"
        })
        root.addView(graphCard)
        root.addView(space(10))
        val entries = try { JSONArray(prefs.getString("history_json", "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
        if (entries.length() == 0) {
            root.addView(infoCard("No band switches recorded yet",
                "Start LTE monitoring. BandWatch records each detected change between Band 3 and Band 7."))
        } else {
            val dateFormat = SimpleDateFormat("dd MMM yyyy • HH:mm:ss", Locale.getDefault())
            val now = System.currentTimeMillis()
            for (i in entries.length() - 1 downTo 0) {
                val item = entries.optJSONObject(i) ?: continue
                val band = item.optString("band", "LTE")
                val timestamp = item.optLong("timestamp", now).coerceIn(0L, now)
                val nextItem = if (i < entries.length() - 1) entries.optJSONObject(i + 1) else null
                val nextTimestamp = nextItem?.optLong("timestamp", timestamp) ?: now
                val duration = formatDuration((nextTimestamp - timestamp).coerceAtLeast(0L))
                val isBand7 = band == "Band 7"
                val card = LinearLayout(this).apply {
                    orientation = LinearLayout.VERTICAL
                    setPadding(dp(16), dp(14), dp(16), dp(14))
                    background = rounded(panel, 17)
                }
                val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
                row.addView(label(if (isBand7) "BAND 7" else if (band == "Band 3") "BAND 3" else band.uppercase(Locale.getDefault()),
                    17f, if (isBand7) cyan else blue, true), LinearLayout.LayoutParams(0, -2, 1f))
                row.addView(label(duration, 11f, green, true))
                card.addView(row)
                card.addView(label(dateFormat.format(Date(timestamp)), 11f, muted, false).apply { setPadding(0, dp(6), 0, dp(8)) })
                card.addView(label("EARFCN ${item.optInt("earfcn", -1)}  •  RSRP ${historyMetric(item, "rsrp")} dBm", 11f, Color.WHITE, false))
                card.addView(label("RSRQ ${historyMetric(item, "rsrq")} dB  •  SINR ${historyMetric(item, "sinr")} dB", 11f, muted, false).apply { setPadding(0, dp(4), 0, 0) })
                root.addView(card)
                root.addView(space(8))
            }
        }
        return scroll
    }

    private fun buildSettingsPage(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(18), dp(18), dp(18))
            setBackgroundColor(bg)
        }
        root.addView(label("BANDWATCH", 12f, cyan, true))
        root.addView(label("Settings", 25f, Color.WHITE, true).apply { setPadding(0, dp(5), 0, dp(15)) })

        val speedCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(17), dp(16), dp(17), dp(16))
            background = rounded(panel, 18)
        }
        val settingRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val settingText = column()
        settingText.addView(label("Status-bar speed indicator", 14f, Color.WHITE, true))
        settingText.addView(label("Show live mobile download + upload speed.", 10f, muted, false).apply { setPadding(0, dp(4), 0, 0) })
        settingRow.addView(settingText, LinearLayout.LayoutParams(0, -2, 1f))
        settingRow.addView(Switch(this).apply {
            isChecked = prefs.getBoolean("speed_indicator_enabled", true)
            setOnCheckedChangeListener { _, enabled ->
                prefs.edit().putBoolean("speed_indicator_enabled", enabled).apply()
                previousRxBytes = null; previousTxBytes = null; previousSpeedSampleAt = 0L
            }
        })
        speedCard.addView(settingRow)
        root.addView(speedCard)

        root.addView(space(10))
        val soundCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(17), dp(16), dp(17), dp(16))
            background = rounded(panel, 18)
        }
        soundCard.addView(label("SOUND EFFECTS", 12f, cyan, true))
        soundCard.addView(label("Modern tech alerts • Respects Silent Mode", 10f, muted, false).apply { setPadding(0, dp(4), 0, dp(12)) })
        addSoundSwitch(soundCard, "Sound effects", "Enable or disable all BandWatch sounds.", "sound_master", true)
        addSoundSwitch(soundCard, "Band 7 detected", "Radar pulse", "sound_band7", true, SoundEffects.Event.BAND7)
        addSoundSwitch(soundCard, "Band 3 detected", "Low digital tone", "sound_band3", true, SoundEffects.Event.BAND3)
        addSoundSwitch(soundCard, "Speed threshold alerts", "Download speed thresholds • 60-second cooldown", "sound_speed", true, SoundEffects.Event.SPEED)
        listOf(50, 100, 200, 300, 500).forEach { threshold ->
            addSoundSwitch(
                soundCard, "At or above ${threshold} KB/s", "Alert when download speed rises through this level",
                "speed_alert_${threshold}", true
            )
        }
        addSoundSwitch(soundCard, "Monitoring started", "Power-up sound", "sound_start", true, SoundEffects.Event.START)
        addSoundSwitch(soundCard, "Monitoring stopped", "Power-down sound", "sound_stop", true, SoundEffects.Event.STOP)
        soundCard.addView(space(8))
        soundCard.addView(label("VOLUME", 10f, muted, true))
        val volumeLabel = label("${prefs.getInt("sound_volume", 70)}%", 11f, Color.WHITE, true)
        soundCard.addView(volumeLabel.apply { setPadding(0, dp(5), 0, 0) })
        soundCard.addView(SeekBar(this).apply {
            max = 100
            progress = prefs.getInt("sound_volume", 70)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                    volumeLabel.text = "${progress}%"
                    if (fromUser) prefs.edit().putInt("sound_volume", progress).apply()
                }
                override fun onStartTrackingTouch(seekBar: SeekBar?) {}
                override fun onStopTrackingTouch(seekBar: SeekBar?) {}
            })
        })
        root.addView(soundCard)
        root.addView(space(10))
        root.addView(infoCard("About the speed reading",
            "BandWatch shows mobile download (RX) and upload (TX) rates separately. It refreshes about once per second and does not include Wi-Fi traffic."))
        root.addView(space(10))
        root.addView(infoCard("LTE monitoring",
            "Band 3 / Band 7 detection and Band 7 alerts run in the background. Keep Phone permission and Location Services enabled."))
        val scroll = ScrollView(this).apply { setBackgroundColor(bg); isFillViewport = true }
        scroll.addView(root)
        return scroll
    }

    private fun addSoundSwitch(
        parent: LinearLayout, title: String, subtitle: String, key: String,
        defaultValue: Boolean, previewEvent: SoundEffects.Event? = null
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(7), 0, dp(7))
        }
        val texts = column()
        texts.addView(label(title, 12f, Color.WHITE, true))
        texts.addView(label(subtitle, 9f, muted, false).apply { setPadding(0, dp(2), 0, 0) })
        row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        if (previewEvent != null) {
            row.addView(Button(this).apply {
                text = "Preview"; isAllCaps = false; textSize = 9f
                setTextColor(cyan); background = rounded(Color.rgb(25, 42, 65), 10)
                setOnClickListener { SoundEffects.play(this@MainActivity, previewEvent, true) }
            }, LinearLayout.LayoutParams(dp(76), dp(34)))
        }
        row.addView(Switch(this).apply {
            isChecked = prefs.getBoolean(key, defaultValue)
            setOnCheckedChangeListener { _, enabled -> prefs.edit().putBoolean(key, enabled).apply() }
        })
        parent.addView(row)
    }

    private fun startSpeedTest() {
        if (speedTestRunning) return
        speedTestRunning = true
        speedTestButton.isEnabled = false
        speedTestButton.text = "TESTING…"
        speedTestStatus.text = "Measuring download speed…"
        Thread {
            try {
                val result = SpeedTestRunner.run { stage ->
                    runOnUiThread {
                        if (!isFinishing && ::speedTestStatus.isInitialized) {
                            speedTestStatus.text = when (stage) {
                                SpeedTestRunner.Stage.DOWNLOAD -> "Measuring download speed…"
                                SpeedTestRunner.Stage.UPLOAD -> "Measuring upload speed…"
                            }
                        }
                    }
                }
                runOnUiThread {
                    if (!isFinishing && ::downloadResultValue.isInitialized) {
                        downloadResultValue.text = String.format(Locale.US, "%.1f Mbps", result.downloadMbps)
                        uploadResultValue.text = String.format(Locale.US, "%.1f Mbps", result.uploadMbps)
                        speedTestStatus.text = "Test complete • Approx. 7 MB used"
                    }
                }
            } catch (error: Exception) {
                runOnUiThread {
                    if (!isFinishing && ::speedTestStatus.isInitialized) {
                        speedTestStatus.text = "Test failed: ${error.message ?: "Check your connection"}"
                    }
                }
            } finally {
                runOnUiThread {
                    speedTestRunning = false
                    if (!isFinishing && ::speedTestButton.isInitialized) {
                        speedTestButton.isEnabled = true
                        speedTestButton.text = "TEST AGAIN"
                    }
                }
            }
        }.start()
    }

    private fun refreshSpeed() {
        if (!prefs.getBoolean("speed_indicator_enabled", true)) {
            speedValue.text = "Speed indicator disabled"
            previousRxBytes = null; previousTxBytes = null; previousSpeedSampleAt = 0L
            return
        }
        val rxBytes = TrafficStats.getMobileRxBytes()
        val txBytes = TrafficStats.getMobileTxBytes()
        if (rxBytes < 0L || txBytes < 0L) {
            previousRxBytes = null; previousTxBytes = null; previousSpeedSampleAt = 0L
            speedValue.text = "↓ — KB/s   ↑ — KB/s"
            return
        }
        val now = SystemClock.elapsedRealtime()
        val oldRx = previousRxBytes
        val oldTx = previousTxBytes
        val elapsed = now - previousSpeedSampleAt
        val rates = if (oldRx == null || oldTx == null || previousSpeedSampleAt == 0L) {
            TrafficRates(0L, 0L)
        } else {
            NetworkSpeed.rates((rxBytes - oldRx).coerceAtLeast(0L),
                (txBytes - oldTx).coerceAtLeast(0L), elapsed)
        }
        previousRxBytes = rxBytes; previousTxBytes = txBytes; previousSpeedSampleAt = now
        speedValue.text = "↓ ${NetworkSpeed.format(rates.downloadBytesPerSecond)}   ↑ ${NetworkSpeed.format(rates.uploadBytesPerSecond)}"
    }

    private fun refresh() {
        val band = prefs.getString("band", "Waiting for LTE data") ?: "Waiting for LTE data"
        val earfcn = prefs.getInt("earfcn", -1)
        val rsrp = prefs.getInt("rsrp", Int.MAX_VALUE)
        val rsrq = prefs.getInt("rsrq", Int.MAX_VALUE)
        val sinr = prefs.getInt("sinr", Int.MAX_VALUE)
        val active = band == "Band 3" || band == "Band 7"
        val accent = if (band == "Band 7") band7Green else band3Blue
        bandValue.text = when (band) { "Band 3" -> "B3"; "Band 7" -> "B7"; else -> "—" }
        bandValue.setTextColor(accent)
        simValue.text = prefs.getString("active_sim_label", "SIM not identified") ?: "SIM not identified"
        earfcnValue.text = if (earfcn >= 0) earfcn.toString() else "—"
        val ci = prefs.getInt("tower_ci", Int.MAX_VALUE)
        cellIdValue.text = metric(ci)
        rsrpValue.text = metric(rsrp); rsrqValue.text = metric(rsrq); sinrValue.text = metric(sinr)
        if (::intelligenceText.isInitialized) refreshIntelligence(band, rsrp, rsrq, sinr)
    }

    private fun buildIntelligenceCard(): View {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = rounded(panel, 15, Color.rgb(40, 83, 112), 1)
        }
        val heading = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        heading.addView(label("OFFLINE INTELLIGENCE", 10f, cyan, true),
            LinearLayout.LayoutParams(0, -2, 1f))
        heading.addView(pill("ON-DEVICE", green))
        card.addView(heading)
        intelligenceText = label("Collecting network readings…", 11f, Color.WHITE, false).apply {
            setPadding(0, dp(8), 0, 0)
            setLineSpacing(dp(2).toFloat(), 1f)
        }
        card.addView(intelligenceText)
        card.addView(label("Based on signal readings and recorded mobile history. No cloud AI.",
            9f, muted, false).apply { setPadding(0, dp(7), 0, 0) })
        card.addView(actionButton("OPEN AI NETWORK ASSISTANT", blue) {
            startActivity(Intent(this, AiAssistantActivity::class.java))
        }, LinearLayout.LayoutParams(-1, dp(38)).apply { topMargin = dp(10) })
        return card
    }

    private fun refreshIntelligence(band: String, rsrp: Int, rsrq: Int, sinr: Int) {
        val now = System.currentTimeMillis()
        val performanceJson = try {
            JSONArray(prefs.getString("performance_history_json", "[]") ?: "[]")
        } catch (_: Exception) { JSONArray() }
        val performance = (0 until performanceJson.length()).mapNotNull { index ->
            val item = performanceJson.optJSONObject(index) ?: return@mapNotNull null
            val count = item.optInt("samples", 0).coerceAtLeast(0)
            val timestamp = item.optLong("timestamp", 0L)
            if (count <= 0 || timestamp < now - 24L * 60L * 60L * 1000L) return@mapNotNull null
            PerformanceMinute(
                timestamp = timestamp,
                averageDownloadBytesPerSecond = item.optLong("download_avg", 0L).coerceAtLeast(0L),
                averageUploadBytesPerSecond = item.optLong("upload_avg", 0L).coerceAtLeast(0L),
                peakDownloadBytesPerSecond = item.optLong("download_peak", 0L).coerceAtLeast(0L),
                peakUploadBytesPerSecond = item.optLong("upload_peak", 0L).coerceAtLeast(0L),
                sampleCount = count,
                onlineSampleCount = item.optInt("online_samples", 0).coerceIn(0, count)
            )
        }
        val bandJson = try {
            JSONArray(prefs.getString("band_performance_history_json", "[]") ?: "[]")
        } catch (_: Exception) { JSONArray() }
        val bandHistory = (0 until bandJson.length()).mapNotNull { index ->
            val item = bandJson.optJSONObject(index) ?: return@mapNotNull null
            val observedBand = item.optString("band", "")
            val count = item.optInt("samples", 0).coerceAtLeast(0)
            val timestamp = item.optLong("timestamp", 0L)
            if ((observedBand != "Band 3" && observedBand != "Band 7") ||
                count <= 0 || timestamp < now - 24L * 60L * 60L * 1000L) return@mapNotNull null
            BandPerformanceMinute(
                timestamp = timestamp,
                band = observedBand,
                averageDownloadBytesPerSecond = item.optLong("download_avg", 0L).coerceAtLeast(0L),
                averageUploadBytesPerSecond = item.optLong("upload_avg", 0L).coerceAtLeast(0L),
                peakDownloadBytesPerSecond = item.optLong("download_peak", 0L).coerceAtLeast(0L),
                peakUploadBytesPerSecond = item.optLong("upload_peak", 0L).coerceAtLeast(0L),
                sampleCount = count
            )
        }
        val input = NetworkIntelligenceInput(
            currentBand = band.takeIf { it == "Band 3" || it == "Band 7" },
            rsrpDbm = rsrp,
            rsrqDb = rsrq,
            sinrDb = sinr,
            performanceHistory = performance,
            bandPerformanceHistory = bandHistory
        )
        val insights = OfflineIntelligenceEngine.analyze(input)
        intelligenceText.text = insights.joinToString("\n\n") { insight ->
            val marker = if (insight.severity == InsightSeverity.WARNING) "⚠ " else "• "
            "$marker${insight.title}\n${insight.message}"
        }
        intelligenceText.setTextColor(
            if (insights.any { it.severity == InsightSeverity.WARNING }) Color.rgb(255, 211, 137)
            else Color.WHITE
        )
    }

    private fun requestAndStart() {
        val required = mutableListOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.ACCESS_FINE_LOCATION)
        if (Build.VERSION.SDK_INT >= 33) required.add(Manifest.permission.POST_NOTIFICATIONS)
        val missing = required.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) startMonitor() else requestPermissions(missing.toTypedArray(), 41)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 41) {
            val ok = checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED &&
                checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
            if (ok) startMonitor() else Toast.makeText(this, "Allow Location and Phone permissions to read LTE data.", Toast.LENGTH_LONG).show()
        }
    }

    private fun startMonitor() {
        SoundEffects.play(this, SoundEffects.Event.START)
        val intent = Intent(this, LteMonitorService::class.java)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
        Toast.makeText(this, "LTE monitoring started", Toast.LENGTH_SHORT).show()
    }

    private fun metricCard(title: String, initial: String, unit: String, accent: Int): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), dp(11), dp(7), dp(10))
            background = rounded(panel, 15)
        }
        card.addView(label(title, 9f, muted, true))
        val valueSize = if (title == "CELL ID") 12f else 16f
        val value = label(initial, valueSize, Color.WHITE, true).apply { setPadding(0, dp(5), 0, 0); includeFontPadding = false }
        card.addView(value)
        if (unit.isNotBlank()) card.addView(label(unit, 8f, accent, true).apply { setPadding(0, dp(2), 0, 0) })
        when (title) {
            "RSRP" -> rsrpValue = value
            "RSRQ" -> rsrqValue = value
            "SINR" -> sinrValue = value
            "CELL ID" -> cellIdValue = value
        }
        return card
    }

    private fun infoCard(title: String, body: String) = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(16), dp(15), dp(16), dp(15))
        background = rounded(panel, 17)
        addView(label(title, 14f, Color.WHITE, true))
        addView(label(body, 11f, muted, false).apply { setPadding(0, dp(7), 0, 0) })
    }

    private fun actionButton(text: String, color: Int, action: () -> Unit) = Button(this).apply {
        this.text = text
        isAllCaps = false
        textSize = 11f
        setTextColor(if (color == blue) Color.WHITE else muted)
        typeface = Typeface.DEFAULT_BOLD
        background = rounded(color, 14)
        setOnClickListener { action() }
    }

    private fun column() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
    private fun label(text: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        this.text = text; textSize = size; setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }
    private fun pill(text: String, color: Int) = TextView(this).apply {
        this.text = text; textSize = 9f; typeface = Typeface.DEFAULT_BOLD
        setTextColor(color); setPadding(dp(9), dp(6), dp(9), dp(6))
        background = rounded(Color.rgb(20, 49, 55), 30)
    }
    private fun rounded(color: Int, radius: Int, strokeColor: Int? = null, strokeWidth: Int = 1): GradientDrawable =
        GradientDrawable().apply {
            setColor(color); cornerRadius = dp(radius).toFloat()
            if (strokeColor != null) setStroke(dp(strokeWidth), strokeColor)
        }
    private fun space(height: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(height)) }
    private fun spaceHorizontal(width: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(dp(width), 1) }
    private fun metricWeight() = LinearLayout.LayoutParams(0, dp(62), 1f)
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
    private fun sp(value: Float) = value * resources.displayMetrics.scaledDensity
    private fun metric(value: Int) = if (value == Int.MAX_VALUE) "—" else value.toString()
    private fun historyMetric(item: JSONObject, key: String): String {
        val value = item.optInt(key, Int.MAX_VALUE)
        return if (value == Int.MAX_VALUE) "—" else value.toString()
    }
    private fun formatDuration(milliseconds: Long): String {
        val seconds = milliseconds / 1000
        val days = seconds / 86400
        val hours = (seconds % 86400) / 3600
        val minutes = (seconds % 3600) / 60
        val secs = seconds % 60
        return when {
            days > 0 -> "${days}d ${hours}h"
            hours > 0 -> "${hours}h ${minutes}m"
            minutes > 0 -> "${minutes}m ${secs}s"
            else -> "${secs}s"
        }
    }
}
