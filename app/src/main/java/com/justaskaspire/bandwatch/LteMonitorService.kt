package com.justaskaspire.bandwatch

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.location.LocationManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.drawable.Icon
import android.net.TrafficStats
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.telephony.CellInfo
import android.telephony.CellInfoGsm
import android.telephony.CellInfoLte
import android.telephony.CellInfoWcdma
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import android.telephony.TelephonyCallback
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LteMonitorService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var telephony: TelephonyManager
    private lateinit var subscriptionManager: SubscriptionManager
    private var activeDataSubId: Int = SubscriptionManager.INVALID_SUBSCRIPTION_ID
    private val prefs by lazy { getSharedPreferences("bandwatch", MODE_PRIVATE) }
    private var lastBand: String? = null
    private var currentBand: String? = null
    private var currentStatusCode = "?"
    private var latestBandMessage = "Starting cellular monitor…"
    private var latestSpeedText = "↓ 0 KB/s  ↑ 0 KB/s"
    private var latestDownloadBytesPerSecond: Long? = 0L
    private var previousRxBytes: Long? = null
    private var previousTxBytes: Long? = null
    private var previousSpeedSampleAt = 0L
    private var cellInfoRequestInFlight = false
    private var cellInfoRequestStartedAt = 0L
    private var cellInfoRequestToken = 0L
    private var cellInfoListenerSubId = SubscriptionManager.INVALID_SUBSCRIPTION_ID
    private var registeredCellInfoTelephony: TelephonyManager? = null
    private var cellInfoTelephonyCallback: TelephonyCallback? = null
    private val speedAlertPolicy = SpeedAlertPolicy()
    private val bandChangePolicy = BandChangePolicy()

    private val poller = object : Runnable {
        override fun run() { requestNetworkReading(); handler.postDelayed(this, 5000) }
    }
    private val speedPoller = object : Runnable {
        override fun run() { sampleMobileSpeed(); handler.postDelayed(this, 1000) }
    }

    override fun onCreate() {
        super.onCreate()
        telephony = getSystemService(Context.TELEPHONY_SERVICE) as TelephonyManager
        subscriptionManager = getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as SubscriptionManager
        lastBand = prefs.getString("history_last_band", null)
        bandChangePolicy.restore(lastBand)
        currentBand = prefs.getString("band", null)
        currentStatusCode = RadioBandResolver.statusCodeForDisplay(currentBand)
        createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(1, notification(latestBandMessage))
        handler.removeCallbacks(poller); handler.removeCallbacks(speedPoller)
        handler.post(poller); handler.post(speedPoller)
        return START_STICKY
    }

    @Suppress("DEPRECATION")
    private fun requestNetworkReading() {
        try {
            val selectedSubId = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                SubscriptionManager.getActiveDataSubscriptionId()
            } else {
                SubscriptionManager.getDefaultDataSubscriptionId()
            }
            if (selectedSubId == SubscriptionManager.INVALID_SUBSCRIPTION_ID) {
                unregisterCellInfoListener()
                activeDataSubId = SubscriptionManager.INVALID_SUBSCRIPTION_ID
                cellInfoRequestInFlight = false
                cellInfoRequestToken++
                showUnavailable("Android has not selected an active mobile-data SIM")
                return
            }
            if (activeDataSubId != selectedSubId) {
                cellInfoRequestInFlight = false
                cellInfoRequestToken++
            }
            activeDataSubId = selectedSubId
            val info = subscriptionManager.activeSubscriptionInfoList
                ?.firstOrNull { it.subscriptionId == selectedSubId }
            val slot = info?.simSlotIndex?.let { "SIM ${it + 1}" } ?: "SIM"
            val carrier = info?.carrierName?.toString()?.takeIf { it.isNotBlank() }
            val simLabel = if (carrier != null) "$slot • $carrier" else "$slot • Mobile data"
            prefs.edit().putString("active_sim_label", simLabel)
                .putInt("active_data_sub_id", selectedSubId).apply()

            val dataTelephony = telephony.createForSubscriptionId(selectedSubId)
            registerCellInfoListener(dataTelephony, selectedSubId)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                // Avoid queuing overlapping asynchronous cell-info requests.
                if (cellInfoRequestInFlight &&
                    SystemClock.elapsedRealtime() - cellInfoRequestStartedAt < 15_000L) return

                cellInfoRequestInFlight = true
                cellInfoRequestStartedAt = SystemClock.elapsedRealtime()
                val requestToken = ++cellInfoRequestToken
                dataTelephony.requestCellInfoUpdate(mainExecutor, object : TelephonyManager.CellInfoCallback() {
                    override fun onCellInfo(cellInfo: MutableList<CellInfo>) {
                        if (requestToken != cellInfoRequestToken || !cellInfoRequestInFlight) return
                        cellInfoRequestInFlight = false
                        if (activeDataSubId == selectedSubId) processCellInfo(cellInfo)
                    }
                    override fun onError(errorCode: Int, detail: Throwable?) {
                        if (requestToken != cellInfoRequestToken || !cellInfoRequestInFlight) return
                        cellInfoRequestInFlight = false
                        if (activeDataSubId == selectedSubId) showUnavailable("SIM cell-info request failed ($errorCode)")
                    }
                })
                handler.postDelayed({
                    if (requestToken == cellInfoRequestToken && cellInfoRequestInFlight) {
                        cellInfoRequestInFlight = false
                        showUnavailable("Cell-info request timed out — retrying")
                    }
                }, 15_000L)
            } else if (activeDataSubId == selectedSubId) {
                processCellInfo(dataTelephony.allCellInfo)
            }
        } catch (_: SecurityException) {
            cellInfoRequestInFlight = false
            cellInfoRequestToken++
            showUnavailable("Permission missing — check Phone and Precise Location access")
        } catch (_: Exception) {
            cellInfoRequestInFlight = false
            cellInfoRequestToken++
            showUnavailable("Android could not provide cell information")
        }
    }

    /**
     * Android 12+ can push cell-info changes to the service instead of waiting
     * for the five-second safety poll. Keep the polling/request path as a fallback
     * for devices or modem builds that do not deliver listener events reliably.
     */
    private fun registerCellInfoListener(dataTelephony: TelephonyManager, subId: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || cellInfoListenerSubId == subId) return
        unregisterCellInfoListener()
        val callback = object : TelephonyCallback(), TelephonyCallback.CellInfoListener {
            override fun onCellInfoChanged(cellInfo: MutableList<CellInfo>) {
                if (activeDataSubId == subId) processCellInfo(cellInfo)
            }
        }
        try {
            dataTelephony.registerTelephonyCallback(mainExecutor, callback)
            registeredCellInfoTelephony = dataTelephony
            cellInfoTelephonyCallback = callback
            cellInfoListenerSubId = subId
        } catch (_: Exception) {
            // Keep the existing request/poll fallback if listener registration is unavailable.
        }
    }

    private fun unregisterCellInfoListener() {
        val callback = cellInfoTelephonyCallback
        if (callback != null) {
            try { registeredCellInfoTelephony?.unregisterTelephonyCallback(callback) } catch (_: Exception) { }
        }
        registeredCellInfoTelephony = null
        cellInfoTelephonyCallback = null
        cellInfoListenerSubId = SubscriptionManager.INVALID_SUBSCRIPTION_ID
    }

    private fun processCellInfo(cells: List<CellInfo>?) {
        val serving = cells?.firstOrNull { it.isRegistered }
        if (serving == null) {
            val locationOn = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) getSystemService(LocationManager::class.java).isLocationEnabled else true
            } catch (_: Exception) { true }
            showUnavailable(if (!locationOn) "Location Services are OFF — enable Location"
                else "No registered serving cell returned by Android — retrying")
            return
        }
        val reading = when (serving) {
            is CellInfoLte -> {
                val identity = serving.cellIdentity
                val reportedBands = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) identity.bands else intArrayOf()
                RadioBandResolver.lte(identity.earfcn, reportedBands)
            }
            is CellInfoWcdma -> {
                val identity = serving.cellIdentity
                val mcc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) identity.mccString
                    else identity.mcc.takeIf { it >= 0 }?.toString()
                RadioBandResolver.wcdma(identity.uarfcn, mcc)
            }
            is CellInfoGsm -> {
                val identity = serving.cellIdentity
                val mcc = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) identity.mccString
                    else identity.mcc.takeIf { it >= 0 }?.toString()
                RadioBandResolver.gsm(identity.arfcn, mcc)
            }
            else -> null
        }
        if (reading == null) {
            showUnavailable("Android reports a serving cell but its radio channel is unavailable")
            return
        }
        currentBand = reading.name
        currentStatusCode = reading.statusCode
        save(reading.name, reading.channelType, reading.channel)
        val simLabel = prefs.getString("active_sim_label", "Active data SIM") ?: "Active data SIM"
        updateNotification("$simLabel • ${reading.channelType} ${reading.channel}")
        val confirmedChange = bandChangePolicy.update(reading.name, SystemClock.elapsedRealtime())
        if (confirmedChange != null) {
            recordBandChange(reading.name)
            if (confirmedChange.shouldAlert) {
                sendBandChangeAlert(reading.name, confirmedChange.previousBand, reading.channelType, reading.channel)
            }
            lastBand = reading.name
        }
    }

    private fun sampleMobileSpeed() {
        val rxBytes = TrafficStats.getMobileRxBytes()
        val txBytes = TrafficStats.getMobileTxBytes()
        if (rxBytes < 0L || txBytes < 0L) {
            previousRxBytes = null; previousTxBytes = null; previousSpeedSampleAt = 0L
            setSpeedRates(null, null)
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

        setSpeedRates(rates.downloadBytesPerSecond, rates.uploadBytesPerSecond)
        // Configurable download-only alerts; one alert per upward level with a 60s cooldown.
        val enabledThresholds = listOf(50, 100, 200, 300, 500)
            .filter { prefs.getBoolean("speed_alert_${it}", true) }
            .toSet()
        val crossedThreshold = speedAlertPolicy.update(
            rates.downloadBytesPerSecond, enabledThresholds, now
        )
        if (crossedThreshold != null) SoundEffects.play(this, SoundEffects.Event.SPEED)
    }

    private fun setSpeedRates(downloadBytesPerSecond: Long?, uploadBytesPerSecond: Long?) {
        val oldLevel = speedLevel(latestDownloadBytesPerSecond)
        val newLevel = speedLevel(downloadBytesPerSecond)
        val value = if (downloadBytesPerSecond == null || uploadBytesPerSecond == null) {
            "↓ — KB/s  ↑ — KB/s"
        } else {
            "↓ ${NetworkSpeed.format(downloadBytesPerSecond)}  ↑ ${NetworkSpeed.format(uploadBytesPerSecond)}"
        }
        if (latestSpeedText == value && oldLevel == newLevel) return
        latestSpeedText = value
        latestDownloadBytesPerSecond = downloadBytesPerSecond
        refreshOngoingNotification()
    }

    private fun speedLevel(bytesPerSecond: Long?): Int = when {
        bytesPerSecond == null -> -1
        bytesPerSecond <= 0L -> 0
        bytesPerSecond < 128L * 1024L -> 1
        bytesPerSecond < 1024L * 1024L -> 2
        else -> 3
    }

    private fun recordBandChange(band: String) {
        if (lastBand == band) return
        prefs.edit().putString("history_last_band", band).apply()
    }

    private fun showUnavailable(reason: String) {
        currentBand = null
        bandChangePolicy.resetCandidate()
        // Keep the last confirmed band through temporary cell-info failures to
        // avoid replaying the same band alert when readings recover.
        currentStatusCode = "?"
        save(reason, "", -1)
        updateNotification(reason)
    }

    private fun save(band: String, channelType: String, channel: Int) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        prefs.edit().putString("band", band).putString("radio_channel_type", channelType)
            .putInt("radio_channel", channel)
            .putString("updated", time).apply()
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel("monitor", "Cellular monitoring", NotificationManager.IMPORTANCE_LOW))
            manager.createNotificationChannel(NotificationChannel("band7_sound_v2", "Legacy band alerts", NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(true)
                setSound(null, null)
            })
            manager.createNotificationChannel(NotificationChannel("band_change_v1", "Cellular band changes", NotificationManager.IMPORTANCE_HIGH).apply {
                enableVibration(true)
                setSound(null, null)
            })
        }
    }

    private fun notification(message: String): Notification {
        val bandTitle = currentBand?.let { "BandWatch • $it" } ?: "BandWatch • cellular monitoring"
        val pending = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
        return if (Build.VERSION.SDK_INT >= 26) {
            Notification.Builder(this, "monitor").setContentTitle(bandTitle).setContentText(latestSpeedText)
                .setColor(if (currentBand?.contains("Band 7") == true) Color.rgb(45, 214, 130) else Color.WHITE)
                .setSubText(message)
                .setSmallIcon(statusBarIcon()).setContentIntent(pending).setOngoing(true).build()
        } else {
            @Suppress("DEPRECATION")
            Notification.Builder(this).setContentTitle(bandTitle).setContentText(message)
                .setSmallIcon(android.R.drawable.stat_notify_sync).setContentIntent(pending).setOngoing(true).build()
        }
    }

    /** Compact status-bar icon; the full radio technology and band are in the notification text. */
    private fun statusBarIcon(): Icon {
        val bitmap = Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            textSize = if (currentStatusCode.length > 2) 37f else 50f
        }
        canvas.drawText(currentStatusCode, 32f, 49f, paint)
        return Icon.createWithBitmap(bitmap)
    }

    private fun updateNotification(message: String) { latestBandMessage = message; refreshOngoingNotification() }
    private fun refreshOngoingNotification() { getSystemService(NotificationManager::class.java).notify(1, notification(latestBandMessage)) }

    private fun sendBandChangeAlert(band: String, previousBand: String?, channelType: String, channel: Int) {
        SoundEffects.play(this, SoundEffects.Event.BAND_CHANGE)
        val pending = PendingIntent.getActivity(this, 7, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= 23) PendingIntent.FLAG_IMMUTABLE else 0)
        val alert = Notification.Builder(this, "band_change_v1").setSmallIcon(statusBarIcon())
            .setContentTitle("Cellular band changed")
            .setContentText("${previousBand ?: "Cellular"} → $band • $channelType $channel")
            .setContentIntent(pending).setAutoCancel(true).build()
        getSystemService(NotificationManager::class.java).notify(7, alert)
    }

    override fun onDestroy() {
        handler.removeCallbacks(poller); handler.removeCallbacks(speedPoller)
        unregisterCellInfoListener()
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}
