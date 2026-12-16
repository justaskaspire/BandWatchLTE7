package com.justaskaspire.bandwatch

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.telephony.CellInfo
import android.telephony.CellInfoLte
import android.telephony.CellIdentityLte
import android.telephony.TelephonyManager
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Foreground-only LTE discovery. Android and the modem decide which neighbor
 * cells are exposed; this screen does not force scans or change network bands.
 */
class NetworkDiscoveryActivity : Activity() {
    private val blue = Color.rgb(65, 145, 255)
    private val green = Color.rgb(61, 226, 158)
    private val cyan = Color.rgb(62, 220, 255)
    private val muted = Color.rgb(151, 169, 196)
    private val panel = Color.rgb(16, 25, 45)
    private val background = Color.rgb(7, 12, 25)

    private lateinit var summary: TextView
    private lateinit var timestamp: TextView
    private lateinit var results: LinearLayout
    private lateinit var scanButton: Button
    private var scanning = false
    private val handler = android.os.Handler(android.os.Looper.getMainLooper())
    private val scanTimeout = Runnable {
        if (scanning && !isFinishing) {
            showScanError("The cell scan timed out. Android may be rate-limiting modem updates; try again shortly.")
        }
    }
    private val refreshTask = object : Runnable {
        override fun run() {
            if (!isFinishing && hasPermissions()) scanCells()
            if (!isFinishing) handler.postDelayed(this, REFRESH_INTERVAL_MS)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildUi()
        if (hasPermissions()) scanCells() else requestPermissions(
            arrayOf(Manifest.permission.READ_PHONE_STATE, Manifest.permission.ACCESS_FINE_LOCATION),
            REQUEST_PERMISSIONS
        )
    }

    override fun onResume() {
        super.onResume()
        handler.removeCallbacks(refreshTask)
        handler.postDelayed(refreshTask, REFRESH_INTERVAL_MS)
    }

    override fun onPause() {
        handler.removeCallbacks(refreshTask)
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    private fun buildUi() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(16), dp(18), dp(18))
            setBackgroundColor(background)
        }
        root.addView(TextView(this).apply {
            text = "BANDWATCH  /  NETWORK DISCOVERY"
            textSize = 11f
            setTextColor(cyan)
            typeface = Typeface.DEFAULT_BOLD
        })
        root.addView(TextView(this).apply {
            text = "Nearby LTE cells"
            textSize = 25f
            setTextColor(Color.WHITE)
            typeface = Typeface.DEFAULT_BOLD
            setPadding(0, dp(6), 0, dp(5))
        })
        root.addView(TextView(this).apply {
            text = "A snapshot of LTE cells currently exposed by Android. The modem and carrier control which neighbor cells are visible."
            textSize = 11f
            setTextColor(muted)
            setLineSpacing(dp(2).toFloat(), 1f)
        })
        val summaryCard = card()
        summary = text("Waiting for scan…", 15f, Color.WHITE, true)
        timestamp = text("No scan yet", 10f, muted, false)
        summaryCard.addView(summary)
        summaryCard.addView(timestamp.apply { setPadding(0, dp(5), 0, 0) })
        root.addView(summaryCard)
        scanButton = Button(this).apply {
            text = "SCAN NOW"
            isAllCaps = false
            textSize = 12f
            setTextColor(Color.WHITE)
            background = rounded(blue, 12)
            setOnClickListener { scanCells(force = true) }
        }
        root.addView(scanButton, LinearLayout.LayoutParams(-1, dp(44)).apply {
            topMargin = dp(10)
        })
        root.addView(text("DISCOVERED CELLS", 10f, cyan, true).apply {
            setPadding(0, dp(18), 0, dp(8))
        })
        results = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(results)
        val scroll = ScrollView(this).apply { isFillViewport = true; setBackgroundColor(background) }
        scroll.addView(root)
        setContentView(scroll)
    }

    private fun scanCells(force: Boolean = false) {
        if (scanning || isFinishing) return
        if (!hasPermissions()) {
            summary.text = "Permission required"
            return
        }
        scanning = true
        handler.removeCallbacks(scanTimeout)
        handler.postDelayed(scanTimeout, SCAN_TIMEOUT_MS)
        scanButton.isEnabled = false
        scanButton.text = "SCANNING…"
        val manager = getSystemService(TELEPHONY_SERVICE) as TelephonyManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            try {
                manager.requestCellInfoUpdate(mainExecutor, object : TelephonyManager.CellInfoCallback() {
                    override fun onCellInfo(cellInfo: MutableList<CellInfo>) {
                        showCells(cellInfo)
                    }

                    override fun onError(errorCode: Int, detail: Throwable?) {
                        showScanError(errorMessage(errorCode))
                    }
                })
            } catch (_: SecurityException) {
                showScanError("Android denied access. Check Phone and Location permissions.")
            } catch (_: Exception) {
                showCachedCells(manager)
            }
        } else {
            showCachedCells(manager)
        }
    }

    @Suppress("DEPRECATION")
    private fun showCachedCells(manager: TelephonyManager) {
        try {
            showCells(manager.allCellInfo ?: emptyList())
        } catch (_: SecurityException) {
            showScanError("Android denied access. Check Phone and Location permissions.")
        } catch (error: Exception) {
            showScanError(error.message ?: "Cell information is unavailable.")
        }
    }

    private fun showCells(cellInfo: List<CellInfo>) {
        if (isFinishing) return
        val lteCells = cellInfo.filterIsInstance<CellInfoLte>()
            .mapNotNull { info -> toDiscoveredCell(info) }
            .distinctBy { listOf(it.ci, it.pci, it.earfcn, it.tac).joinToString(":") }
            .sortedWith(compareByDescending<DiscoveredCell> { it.registered }.thenByDescending { it.rsrp ?: Int.MIN_VALUE })

        results.removeAllViews()
        summary.text = when (lteCells.size) {
            0 -> "No LTE cells exposed by Android"
            1 -> "1 LTE cell found"
            else -> "${lteCells.size} LTE cells found"
        }
        timestamp.text = "Last updated ${SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())}"
        if (lteCells.isEmpty()) {
            results.addView(infoCard(
                "No neighbor data available",
                "This is not proof that no nearby towers exist. Android, the modem, SIM state, and carrier determine which cells are reported. Try again while LTE service is active."
            ))
        } else {
            lteCells.forEachIndexed { index, cell ->
                results.addView(cellCard(cell, index + 1))
                results.addView(View(this).apply {
                    layoutParams = LinearLayout.LayoutParams(1, dp(8))
                })
            }
        }
        finishScanUi()
    }

    private fun toDiscoveredCell(info: CellInfoLte): DiscoveredCell? {
        val id: CellIdentityLte = info.cellIdentity
        val ci = id.ci.takeIf { it >= 0 && it != Int.MAX_VALUE }
        val pci = id.pci.takeIf { it >= 0 && it != Int.MAX_VALUE }
        val tac = id.tac.takeIf { it >= 0 && it != Int.MAX_VALUE }
        val earfcn = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            id.earfcn.takeIf { it >= 0 && it != Int.MAX_VALUE }
        } else null
        val signal = info.cellSignalStrength
        val rsrp = signal.rsrp.takeIf { it != Int.MAX_VALUE && it != Int.MIN_VALUE }
        val rsrq = signal.rsrq.takeIf { it != Int.MAX_VALUE && it != Int.MIN_VALUE }
        val sinr = signal.rssnr.takeIf { it != Int.MAX_VALUE && it != Int.MIN_VALUE }
        return DiscoveredCell(
            registered = info.isRegistered,
            band = LteBandResolver.bandFor(earfcn),
            ci = ci,
            pci = pci,
            tac = tac,
            earfcn = earfcn,
            rsrp = rsrp,
            rsrq = rsrq,
            sinr = sinr
        )
    }

    private fun cellCard(cell: DiscoveredCell, number: Int): View {
        val box = card()
        val heading = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        heading.addView(text("CELL $number  •  ${cell.band.uppercase(Locale.getDefault())}", 12f,
            if (cell.band == "Band 7") green else blue, true), LinearLayout.LayoutParams(0, -2, 1f))
        if (cell.registered) heading.addView(text("SERVING", 9f, green, true).apply {
            background = rounded(Color.rgb(20, 49, 55), 20)
            setPadding(dp(8), dp(5), dp(8), dp(5))
        })
        box.addView(heading)
        box.addView(text("PCI ${cell.pci?.toString() ?: "—"}   •   EARFCN ${cell.earfcn?.toString() ?: "—"}",
            11f, Color.WHITE, true).apply { setPadding(0, dp(9), 0, dp(4)) })
        box.addView(text("Cell ID ${cell.ci?.toString() ?: "—"}   •   TAC ${cell.tac?.toString() ?: "—"}",
            10f, muted, false))
        box.addView(text(
            "RSRP ${cell.rsrp?.let { "$it dBm" } ?: "—"}   •   RSRQ ${cell.rsrq?.let { "$it dB" } ?: "—"}   •   SINR ${cell.sinr?.let { "$it dB" } ?: "—"}",
            10f, cyan, true
        ).apply { setPadding(0, dp(7), 0, 0) })
        return box
    }

    private fun showScanError(message: String) {
        if (isFinishing) return
        summary.text = "Scan unavailable"
        timestamp.text = message
        results.removeAllViews()
        results.addView(infoCard("Android did not return cell data", message))
        finishScanUi()
    }

    private fun errorMessage(code: Int): String = when (code) {
        TelephonyManager.CellInfoCallback.ERROR_TIMEOUT -> "The modem did not respond before the scan timed out."
        TelephonyManager.CellInfoCallback.ERROR_MODEM_ERROR -> "The modem could not provide a cell update."
        else -> "Cell update failed (code $code). Try again."
    }

    private fun finishScanUi() {
        handler.removeCallbacks(scanTimeout)
        scanning = false
        if (::scanButton.isInitialized) {
            scanButton.isEnabled = true
            scanButton.text = "SCAN NOW"
        }
    }

    private fun hasPermissions(): Boolean =
        checkSelfPermission(Manifest.permission.READ_PHONE_STATE) == PackageManager.PERMISSION_GRANTED &&
            checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQUEST_PERMISSIONS) {
            if (hasPermissions()) scanCells()
            else Toast.makeText(this, "Allow Phone and Location permissions to discover LTE cells.", Toast.LENGTH_LONG).show()
        }
    }

    private fun card() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(dp(14), dp(13), dp(14), dp(13))
        background = rounded(panel, 15)
    }

    private fun infoCard(title: String, body: String) = card().apply {
        addView(text(title, 13f, Color.WHITE, true))
        addView(text(body, 10f, muted, false).apply {
            setPadding(0, dp(6), 0, 0)
            setLineSpacing(dp(2).toFloat(), 1f)
        })
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()

    private data class DiscoveredCell(
        val registered: Boolean,
        val band: String,
        val ci: Int?,
        val pci: Int?,
        val tac: Int?,
        val earfcn: Int?,
        val rsrp: Int?,
        val rsrq: Int?,
        val sinr: Int?
    )

    companion object {
        private const val REQUEST_PERMISSIONS = 73
        private const val REFRESH_INTERVAL_MS = 30_000L
        private const val SCAN_TIMEOUT_MS = 20_000L
    }
}
