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
    private lateinit var channelValue: TextView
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
        root.addView(label("Cellular band alerts", 25f, Color.WHITE, true).apply {
            setPadding(0, dp(5), 0, dp(4))
        })
        root.addView(label("Monitor LTE, 3G, and 2G band changes with download-speed alerts.", 12f, muted, false)
            .apply { setPadding(0, 0, 0, dp(16)) })

        val bandCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(18), dp(22), dp(18), dp(20))
            background = rounded(panel, 20, Color.rgb(34, 64, 105), 1)
        }
        bandCard.addView(label("CURRENT RADIO BAND", 10f, muted, true))
        bandValue = label("—", 27f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER
            includeFontPadding = false
            setPadding(0, dp(7), 0, dp(4))
        }
        bandCard.addView(bandValue)
        statusValue = label("Waiting for monitoring", 12f, muted, false).apply { gravity = Gravity.CENTER }
        bandCard.addView(statusValue)
        bandCard.addView(View(this), LinearLayout.LayoutParams(1, dp(12)))
        val details = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER }
        val channelBlock = detailBlock("RADIO CHANNEL", "—") { channelValue = it }
        val updatedBlock = detailBlock("LAST UPDATE", "—") { updatedValue = it }
        details.addView(channelBlock, LinearLayout.LayoutParams(0, -2, 1f))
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
        root.addView(spacer(10))
        root.addView(actionButton("OPEN PHONE INFO", Color.rgb(35, 48, 70)) {
            openPhoneInfo()
        }, LinearLayout.LayoutParams(-1, dp(46)))
        root.addView(label("Opens Android's cellular Phone info screen when the device exposes it.",
            10f, muted, false).apply { setPadding(dp(2), dp(5), 0, 0) })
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
        addAlertSwitch(settingsCard, "Radio-band alert sound", "Sound when the connected cellular band changes", "sound_band_change", true)
        addAlertSwitch(settingsCard, "Download-speed alert sound", "Sound when speed rises through an enabled level", "sound_speed", true)
        listOf(100, 200, 300, 500).forEach { threshold ->
            addAlertSwitch(settingsCard, "${threshold} KB/s threshold", "Alert when download speed crosses this level",
                "speed_alert_${threshold}", true, nested = true)
        }
        root.addView(settingsCard)

        root.addView(spacer(12))
        root.addView(label("SOUND PREVIEW", 12f, cyan, true))
        root.addView(label("Tap to hear each alert signature. Band 7 has a dedicated priority sound.", 10f, muted, false)
            .apply { setPadding(0, dp(5), 0, dp(8)) })
        val bandPreviews = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            "B7" to { SoundEffects.playBand(this@MainActivity, "LTE Band 7", preview = true) },
            "B3" to { SoundEffects.playBand(this@MainActivity, "LTE Band 3", preview = true) },
            "B20" to { SoundEffects.playBand(this@MainActivity, "LTE Band 20", preview = true) },
            "3G" to { SoundEffects.playBand(this@MainActivity, "3G WCDMA Band 1", preview = true) },
            "2G" to { SoundEffects.playBand(this@MainActivity, "2G GSM 900", preview = true) }
        ).forEach { (title, action) ->
            bandPreviews.addView(actionButton(title, Color.rgb(35, 48, 70), action),
                LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginEnd = dp(4) })
        }
        root.addView(bandPreviews)
        val speedPreviews = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(6), 0, 0)
        }
        listOf(100, 200, 300, 500).forEach { threshold ->
            speedPreviews.addView(actionButton("${threshold}", Color.rgb(35, 48, 70)) {
                SoundEffects.playSpeed(this@MainActivity, threshold, preview = true)
            }, LinearLayout.LayoutParams(0, dp(42), 1f).apply { marginEnd = dp(4) })
        }
        root.addView(speedPreviews)
        root.addView(spacer(12))
        root.addView(label("Monitoring runs in the background while the persistent notification is active. Android may require Phone and Location permissions, and Location Services must be on for cell readings. The status-bar icon uses a compact band code; the notification shade shows the full band name.",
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
        val known = RadioBandResolver.statusCodeForDisplay(band) != "?"
        bandValue.text = if (known) band.uppercase() else "—"
        bandValue.setTextColor(if (band.contains("Band 7")) green else blue)
        val channelType = prefs.getString("radio_channel_type", "") ?: ""
        val channel = prefs.getInt("radio_channel", -1)
        channelValue.text = if (channelType.isNotBlank() && channel >= 0) "$channelType $channel" else "—"
        updatedValue.text = prefs.getString("updated", "—") ?: "—"
        statusValue.text = when {
            known -> "Band detected • monitoring ${prefs.getString("active_sim_label", "mobile data") ?: "mobile data"}"
            band.isNotBlank() -> band
            else -> "Waiting for registered cellular data"
        }
    }

    private fun openPhoneInfo() {
        // Android/OEM builds expose this hidden system screen under different components.
        val targets = listOf(
            "com.android.settings" to "com.android.settings.RadioInfo",
            "com.android.phone" to "com.android.phone.settings.RadioInfo"
        )
        for ((packageName, className) in targets) {
            try {
                startActivity(Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_DEFAULT)
                    setClassName(packageName, className)
                })
                return
            } catch (_: Exception) {
                // Try the next known system component.
            }
        }
        // Last resort: open the dialer with Android's standard Testing-menu code.
        try {
            startActivity(Intent(Intent.ACTION_DIAL,
                android.net.Uri.parse("tel:%2A%23%2A%234636%23%2A%23%2A")))
            Toast.makeText(this,
                "If Phone info did not open, enter *#*#4636#*#* in the dialer.",
                Toast.LENGTH_LONG).show()
        } catch (_: Exception) {
            Toast.makeText(this,
                "This Android build does not expose the Phone info screen.",
                Toast.LENGTH_LONG).show()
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
                "Allow Phone and Location permissions to read cellular band data.", Toast.LENGTH_LONG).show()
        }
    }

    private fun startMonitor() {
        val intent = Intent(this, LteMonitorService::class.java)
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
        Toast.makeText(this, "Cellular monitoring started", Toast.LENGTH_SHORT).show()
        statusValue.text = "Starting cellular monitor…"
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
