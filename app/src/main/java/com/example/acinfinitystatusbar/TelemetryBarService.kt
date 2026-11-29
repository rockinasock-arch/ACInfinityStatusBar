package com.example.acinfinitystatusbar

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*
import java.util.Locale

class TelemetryBarService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private lateinit var notificationManager: NotificationManager
    companion object {
        const val CHANNEL_ID = "ac_infinity_telemetry_channel"
        const val ID_TEMP = 101
        const val ID_VPD = 102
        const val ID_HUMIDITY = 103
    }

    override fun onCreate() {
        super.onCreate()
        notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val initialNotification = buildMetricNotification("Temp", "--°", "Connecting to AC Infinity...")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(ID_TEMP, initialNotification, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(ID_TEMP, initialNotification)
        }

        startPollingLoop()
        return START_STICKY
    }
    private fun startPollingLoop() {
        serviceScope.launch {
            val prefs = getSharedPreferences("aci_bar_prefs", Context.MODE_PRIVATE)

            while (isActive) {
                var token = prefs.getString("token", null)
                val email = prefs.getString("email", null)
                val pass = prefs.getString("pass", null)
                val useFahrenheit = prefs.getBoolean("use_fahrenheit", true)
                val selectedDevId = prefs.getString("selected_dev_id", null)

                if (token == null && email != null && pass != null) {
                    AcInfinityApi.login(email, pass).onSuccess { newToken ->
                        token = newToken
                        prefs.edit().putString("token", newToken).apply()
                    }
                }
                if (token != null) {
                    var result = AcInfinityApi.fetchControllers(token!!)
                    if (result.isFailure && email != null && pass != null) {
                        AcInfinityApi.login(email, pass).onSuccess { newToken ->
                            token = newToken
                            prefs.edit().putString("token", newToken).apply()
                            result = AcInfinityApi.fetchControllers(newToken)
                        }
                    }

                    result.onSuccess { controllers ->
                        val target = controllers.find { it.id == selectedDevId }
                            ?: controllers.sortedByDescending { it.type == 20 }.firstOrNull()

                        if (target != null) {
                            val displayTemp = if (useFahrenheit) (target.tempC * 9.0 / 5.0) + 32.0 else target.tempC
                            val tempStr = "${displayTemp.toInt()}°"
                            val vpdStr = String.format(Locale.US, "%.2f", target.vpd)
                            val humStr = "${target.rh.toInt()}%"
                            notificationManager.notify(
                                ID_TEMP,
                                buildMetricNotification("${target.name} • Temp", tempStr, "Temperature: $tempStr")
                            )
                            notificationManager.notify(
                                ID_VPD,
                                buildMetricNotification("${target.name} • VPD", vpdStr, "VPD: $vpdStr kPa")
                            )
                            notificationManager.notify(
                                ID_HUMIDITY,
                                buildMetricNotification("${target.name} • Humidity", humStr, "Humidity: $humStr")
                            )
                        }
                    }
                }
                delay(30_000L)
            }
        }
    }
    private fun buildMetricNotification(title: String, iconText: String, fullSummary: String): Notification {
        val dynamicIcon = StatusIconGenerator.createTextIcon(iconText)

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(dynamicIcon)
            .setContentTitle(title)
            .setContentText(fullSummary)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_STATUS)
            .build()
    }
    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Live AC Infinity Telemetry",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows live Temperature, VPD, and Humidity in the status bar"
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        notificationManager.cancel(ID_VPD)
        notificationManager.cancel(ID_HUMIDITY)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
