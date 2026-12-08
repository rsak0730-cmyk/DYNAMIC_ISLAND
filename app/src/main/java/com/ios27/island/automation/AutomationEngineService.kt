package com.ios27.island.automation

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.util.Log
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.LocalTime

/** User-started sensor/profile observer. It never runs privileged shell commands on its own. */
class AutomationEngineService : Service(), SensorEventListener {
    private lateinit var connectivity: ConnectivityManager
    private lateinit var sensors: SensorManager
    private var lightSensor: Sensor? = null
    private var registered = false
    private var currentSsid: String? = null
    private var currentLux: Float? = null

    private val callback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = updateNetwork(network)
        override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) = updateNetwork(network)
        override fun onLost(network: Network) {
            currentSsid = null
            publish()
        }
    }

    override fun onCreate() {
        super.onCreate()
        connectivity = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        sensors = getSystemService(Context.SENSOR_SERVICE) as SensorManager
        lightSensor = sensors.getDefaultSensor(Sensor.TYPE_LIGHT)
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopSelf()
            return START_NOT_STICKY
        }
        try {
            val notification = buildNotification()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ServiceCompat.startForeground(
                    this,
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (error: SecurityException) {
            Log.e(TAG, "Unable to start local automation foreground service", error)
            stopSelf(startId)
            return START_NOT_STICKY
        } catch (error: IllegalStateException) {
            Log.e(TAG, "Automation foreground service start was rejected", error)
            stopSelf(startId)
            return START_NOT_STICKY
        }
        if (!registered) {
            registered = true
            runCatching { connectivity.registerDefaultNetworkCallback(callback) }
            lightSensor?.let { sensors.registerListener(this, it, SensorManager.SENSOR_DELAY_NORMAL) }
            updateNetwork(connectivity.activeNetwork)
        }
        return START_STICKY
    }

    private fun updateNetwork(network: Network?) {
        val caps = network?.let { connectivity.getNetworkCapabilities(it) }
        if (caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) != true) {
            currentSsid = null
            publish()
            return
        }
        currentSsid = runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                (caps.transportInfo as? WifiInfo)?.ssid?.trim('"')
            } else {
                @Suppress("DEPRECATION")
                val wifiInfo = (applicationContext.getSystemService(Context.WIFI_SERVICE) as android.net.wifi.WifiManager).connectionInfo
                wifiInfo.ssid?.trim('"')
            }
        }.getOrNull()?.takeUnless { it.isBlank() || it == "<unknown ssid>" }
        publish()
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_LIGHT) {
            currentLux = event.values.firstOrNull()?.coerceAtLeast(0f)
            publish()
        }
    }
    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun publish() {
        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val study = prefs.getString(KEY_STUDY_SSID, "")?.trim().orEmpty()
        val home = prefs.getString(KEY_HOME_SSID, "")?.trim().orEmpty()
        val profile = when {
            study.isNotEmpty() && currentSsid == study -> "STUDY"
            home.isNotEmpty() && currentSsid == home -> "HOME"
            else -> "DEFAULT"
        }
        val night = currentLux?.let { it < 5f && LocalTime.now().hour >= 21 || it < 5f && LocalTime.now().hour < 6 } == true
        _state.value = AutomationSnapshot(currentSsid, profile, currentLux, night)
        sendBroadcast(Intent(ACTION_STATE_CHANGED).setPackage(packageName)
            .putExtra(EXTRA_PROFILE, profile).putExtra(EXTRA_NIGHT_FILTER, night).putExtra(EXTRA_LUX, currentLux ?: -1f))
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Island automation", NotificationManager.IMPORTANCE_LOW))
        }
    }
    private fun buildNotification(): Notification = NotificationCompat.Builder(this, CHANNEL_ID)
        .setSmallIcon(android.R.drawable.ic_menu_compass)
        .setContentTitle("Island automation active")
        .setContentText("Monitoring configured Wi-Fi and ambient-light rules")
        .setOngoing(true).setCategory(Notification.CATEGORY_SERVICE).build()

    override fun onDestroy() {
        if (registered) {
            runCatching { connectivity.unregisterNetworkCallback(callback) }
            sensors.unregisterListener(this)
            registered = false
        }
        _state.value = _state.value.copy(profile = "DEFAULT", nightFilter = false)
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        private const val TAG = "AutomationEngineService"
        const val ACTION_START = "com.ios27.island.automation.START"
        const val ACTION_STOP = "com.ios27.island.automation.STOP"
        const val ACTION_STATE_CHANGED = "com.ios27.island.automation.STATE_CHANGED"
        const val EXTRA_PROFILE = "profile"
        const val EXTRA_NIGHT_FILTER = "night_filter"
        const val EXTRA_LUX = "lux"
        const val PREFS = "island_automation"
        const val KEY_STUDY_SSID = "study_ssid"
        const val KEY_HOME_SSID = "home_ssid"
        private const val CHANNEL_ID = "island_automation"
        private const val NOTIFICATION_ID = 741
        private val _state = MutableStateFlow(AutomationSnapshot(null, "DEFAULT", null, false))
        val state = _state.asStateFlow()
        fun saveWifiProfiles(context: Context, studySsid: String, homeSsid: String) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY_STUDY_SSID, studySsid.trim()).putString(KEY_HOME_SSID, homeSsid.trim()).apply()
        }
    }
}

data class AutomationSnapshot(val ssid: String?, val profile: String, val lux: Float?, val nightFilter: Boolean)
