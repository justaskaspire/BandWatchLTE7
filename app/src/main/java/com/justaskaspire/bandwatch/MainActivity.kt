package com.justaskaspire.bandwatch

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences("bandwatch", MODE_PRIVATE) }
    private lateinit var bandValue: TextView
    private lateinit var statusValue: TextView
    private lateinit var earfcnValue: TextView
    private lateinit var updatedValue: TextView
    private val bg = Color.rgb(7, 12, 25)
    private val panel = Color.rgb(16, 25, 45)
    private val muted = Color.rgb(151, 169, 196)
    private val blue = Color.rgb(45, 139, 255)
    private val cyan = Color.rgb(62, 220, 255)
    private val green = Color.rgb(61, 226, 158)

    private val refreshTask = object : Runnable {
        override fun run() {
            if (::bandValue.isInitialized && !isFinishing) {
                refreshBand()
                bandValue.postDelayed(this, 2000)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        buildScreen()
        refreshBand()
    }

    override fun onResume() {
        super.onResume()
        if (::bandValue.isInitialized) {
            bandValue.removeCallbacks(refreshTask)
            refreshTask.run()
        }
    }

    override fun onPause() {
        if (::bandValue.isInitialized) bandValue.removeCallbacks(refreshTask)
        super.onPause()
    }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(14), dp(18), dp(18))
            setBackgroundColor(bg)
        }
        root.setOnApplyWindowInsetsListener { view, insets ->
            val top: Int
            val bottom: Int
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(android.view.WindowInsets.Type.systemBars())
                top = bars.top
                bottom = bars.bottom
            } else {
                @Suppress("DEPRECATION")
                run { top = insets.systemWindowInsetTop; bottom = insets.systemWindowInsetBottom }
            }
            view.setPadding(dp(18), top + dp(8), dp(18), bottom + dp(8))
            insets
        }
        val scroll = ScrollView(this).apply { isFillViewport = true; setBackgroundColor(bg) }
        scroll.addView(root)
        setContentView(scroll)

        root.addView(label("BANDWATCH", 13f, cyan, true))
        root.addView(label("LTE band alerts", 25f, Color.WHITE, true).apply {
            setPadding(0, dp(5), 0, dp(4))
        })
        root.addView(label("Watch Band 3 / Band 7 changes and get download-speed alerts.", 12f, muted, false)
            .apply { setPadding(0, 0, 0, dp(16)) })

        val bandCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(22), dp(18), dp(20))
            background = rounded(panel, 20, Color.rgb(34, 64, 105), 1)
        }
        bandCard.addView(label("CURRENT LTE BAND", 10f, muted, true))
        bandValue = label("—", 54f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            includeFontPadding = false
            setPadding(0, dp(7), 0, dp(4))
        }
        bandCard.addView(bandValue)
        statusValue = label("Waiting for monitoring", 12f, muted, false).apply { gravity = Gravity.CENTER }
        bandCard.addView(statusValue)
        bandCard.addView(View(this), LinearLayout.LayoutParams(1, dp(12)))
        val details = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        val earfcnBlock = detailBlock("EARFCN", "—") { earfcnValue = it }
        val updatedBlock = detailBlock("LAST UPDATE", "—") { updatedValue = it }
        details.addView(earfcnBlock, LinearLayout.LayoutParams(0, -2, 1f))
        details.addView(updatedBlock, LinearLayout.LayoutParams(0, -2, 1f))
        bandCard.addView(details)
        root.addView(bandCard)

        root.addView(spacer(14))
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        actions.addView(actionButton("START MONITORING", blue) { requestAndStart() },
            LinearLayout.LayoutParams(0, dp(48), 1f))
        actions.addView(spacerHorizontal(8))
        actions.addView(actionButton("STOP", Color.rgb(35, 48, 70)) {
            stopService(Intent(this@MainActivity, LteMonitorService::class.java))
            Toast.makeText(this@MainActivity, "Monitoring stopped", Toast.LENGTH_SHORT).show()
            statusValue.text = "Monitoring stopped"
        }, LinearLayout.LayoutParams(0, dp(48), 0.55f))

        root.addView(actions)
        root.addView(spacer(18))
        root.addView(label("ALERT SETTINGS", 12f, cyan, true))
        root.addView(label("Configure alert sounds. Speed thresholds apply to mobile download speed.",
            10f, muted, false).apply { setPadding(0, dp(5), 0, dp(8)) })

        val settingsCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(8))
            background = rounded(panel, 18)
        }
        addAlertSwitch(settingsCard, "All alert sounds", "Master sound control", "sound_master", true)
        addAlertSwitch(settingsCard, "Band 3 alert sound", "Sound when Band 3 is detected", "sound_band3", true)
        addAlertSwitch(settingsCard, "Band 7 alert sound", "Sound when Band 7 is detected", "sound_band7", true)
        addAlertSwitch(settingsCard, "Download-speed alert sound", "Sound when speed rises through an enabled level", "sound_speed", true)
        listOf(50, 100, 200, 300, 500).forEach { threshold ->
            addAlertSwitch(settingsCard, "${threshold} KB/s threshold", "Alert when download speed crosses this level",
                "speed_alert_${threshold}", true, nested = true)
        }
        root.addView(settingsCard)
        root.addView(spacer(12))
        root.addView(label("Monitoring runs in the background while the persistent notification is active. Android may require Phone and Location permissions, and Location Services must be on for LTE cell readings.",
            10f, muted, false))
    }

    private fun detailBlock(title: String, initial: String, assign: (TextView) -> Unit): LinearLayout {
        val block = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER }
        block.addView(label(title, 9f, muted, true))
        val value = label(initial, 12f, Color.WHITE, true).apply { setPadding(0, dp(4), 0, 0) }
        block.addView(value)
        assign(value)
        return block
    }

    private fun refreshBand() {
        val band = prefs.getString("band", "") ?: ""
        val known = band == "Band 3" || band == "Band 7"
        bandValue.text = when (band) { "Band 3" -> "BAND 3"; "Band 7" -> "BAND 7"; else -> "—" }
        bandValue.setTextColor(if (band == "Band 7") green else blue)
        earfcnValue.text = prefs.getInt("earfcn", -1).takeIf { it >= 0 }?.toString() ?: "—"
        updatedValue.text = prefs.getString("updated", "—") ?: "—"
        statusValue.text = when {
            known -> "LTE band detected • monitoring ${prefs.getString("active_sim_label", "mobile data") ?: "mobile data"}"
            band.isNotBlank() -> band
            else -> "Waiting for LTE data"
        }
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
            if (ok) startMonitor() else Toast.makeText(this,
                "Allow Phone and Location permissions to read LTE band data.", Toast.LENGTH_LONG).show()
        }
    }

    private fun startMonitor() {
        val intent = Intent(this, LteMonitorService::class.java)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
        Toast.makeText(this, "LTE monitoring started", Toast.LENGTH_SHORT).show()
        statusValue.text = "Starting LTE monitor…"
    }

    private fun addAlertSwitch(parent: LinearLayout, title: String, subtitle: String, key: String,
        defaultValue: Boolean, nested: Boolean = false) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(if (nested) dp(12) else 0, dp(7), 0, dp(7))
        }
        val texts = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        texts.addView(label(title, if (nested) 11f else 12f, Color.WHITE, true))
        texts.addView(label(subtitle, 9f, muted, false).apply { setPadding(0, dp(2), 0, 0) })
        row.addView(texts, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(Switch(this).apply {
            isChecked = prefs.getBoolean(key, defaultValue)
            setOnCheckedChangeListener { _, enabled -> prefs.edit().putBoolean(key, enabled).apply() }
        })
        parent.addView(row)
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

    private fun label(text: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        this.text = text
        textSize = size
        setTextColor(color)
        if (bold) typeface = Typeface.DEFAULT_BOLD
    }

    private fun rounded(color: Int, radius: Int, strokeColor: Int? = null, strokeWidth: Int = 1): GradientDrawable =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius).toFloat()
            if (strokeColor != null) setStroke(dp(strokeWidth), strokeColor)
        }

    private fun spacer(height: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, dp(height)) }
    private fun spacerHorizontal(width: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(dp(width), 1) }
    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
