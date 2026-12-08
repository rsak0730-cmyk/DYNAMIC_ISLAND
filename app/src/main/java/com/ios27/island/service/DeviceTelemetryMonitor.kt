package com.ios27.island.service

import android.app.AppOpsManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import androidx.palette.graphics.Palette
import com.ios27.island.data.ChargingPhase
import com.ios27.island.data.DeviceTelemetry
import com.ios27.island.data.QuickAppShortcut
import java.util.ArrayDeque
import java.util.concurrent.Executor
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Owns the small set of live device signals used by the island; it is stopped with the overlay. */
class DeviceTelemetryMonitor(private val context: Context) : SensorEventListener {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val mainHandler = Handler(Looper.getMainLooper())
    private val sensors = appContext.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val batteryManager = appContext.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    private val audioManager = appContext.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val appOps = appContext.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    private val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as PowerManager
    private val _state = MutableStateFlow(DeviceTelemetry())
    val state: StateFlow<DeviceTelemetry> = _state.asStateFlow()

    private val recent = ArrayDeque<QuickAppShortcut>(4)
    private var receiverRegistered = false
    private var sensorsRegistered = false
    private var appOpsWatching = false
    private var audioWatching = false
    private var batteryStateKnown = false
    private var previousLevel = -1
    private var rotationMatrix = FloatArray(9)
    private var orientation = FloatArray(3)
    private var filteredPitch = 0f
    private var filteredRoll = 0f
    private var filteredTiltX = 0f
    private var chargeStartLevel = 0
    private var chargeStartElapsed = 0L
    private var capAnnouncedForSession = false
    private var lastChargePhaseEvent = 0L

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_BATTERY_CHANGED -> intent?.let(::onBatteryChanged)
                Intent.ACTION_POWER_CONNECTED -> setCharging(true)
                Intent.ACTION_POWER_DISCONNECTED -> setCharging(false)
            }
        }
    }

    private val audioCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>) {
            val active = configs.isNotEmpty() && audioManager.isMusicActive
            _state.value = _state.value.copy(musicActive = active)
        }
    }

    private val appOpListener = object : AppOpsManager.OnOpActiveChangedListener {
        override fun onOpActiveChanged(op: String, uid: Int, packageName: String, active: Boolean) {
            // Third-party UIDs are intentionally not observable without privileged WATCH_APPOPS access.
            if (packageName != appContext.packageName) return
            val old = _state.value
            _state.value = when (op) {
                AppOpsManager.OPSTR_CAMERA -> old.copy(cameraActive = active)
                AppOpsManager.OPSTR_RECORD_AUDIO -> old.copy(microphoneActive = active)
                else -> old
            }
        }
    }

    fun start() {
        if (!receiverRegistered) {
            val filter = IntentFilter().apply {
                addAction(Intent.ACTION_BATTERY_CHANGED)
                addAction(Intent.ACTION_POWER_CONNECTED)
                addAction(Intent.ACTION_POWER_DISCONNECTED)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                @Suppress("UnspecifiedRegisterReceiverFlag")
                appContext.registerReceiver(receiver, filter)
            }
            receiverRegistered = true
        }
        if (!sensorsRegistered) {
            val rotation = sensors.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            val accelerometer = sensors.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
            if (rotation != null) sensors.registerListener(this, rotation, SensorManager.SENSOR_DELAY_UI)
            if (accelerometer != null) sensors.registerListener(this, accelerometer, SensorManager.SENSOR_DELAY_UI)
            sensorsRegistered = true
        }
        if (!audioWatching) {
            runCatching { audioManager.registerAudioPlaybackCallback(audioCallback, mainHandler) }
                .onSuccess { audioWatching = true }
            _state.value = _state.value.copy(musicActive = audioManager.isMusicActive)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !appOpsWatching) {
            runCatching {
                appOps.startWatchingActive(
                    arrayOf(AppOpsManager.OPSTR_CAMERA, AppOpsManager.OPSTR_RECORD_AUDIO),
                    Executor { command -> mainHandler.post(command) },
                    appOpListener
                )
            }.onSuccess { appOpsWatching = true }
        }
    }

    fun updateForegroundPackage(packageName: String) {
        if (packageName.isBlank()) return
        scope.launch(Dispatchers.IO) {
            val shortcut = runCatching { loadShortcut(packageName) }.getOrNull() ?: return@launch
            val current = recent.firstOrNull { it.packageName == packageName }
            if (current != null) recent.remove(current)
            recent.addFirst(shortcut)
            while (recent.size > 4) recent.removeLast()
            val entries = recent.toList()
            val color = shortcut.icon?.let { bitmap ->
                runCatching {
                    val palette = Palette.from(bitmap).generate()
                    (palette.vibrantSwatch?.rgb ?: palette.dominantSwatch?.rgb)?.toLong()
                }.getOrNull()
            } ?: 0xFF38BDF8
            _state.value = _state.value.copy(
                foregroundApp = shortcut,
                recentApps = entries,
                appDominantColor = color or 0xFF000000
            )
        }
    }

    private fun loadShortcut(packageName: String): QuickAppShortcut {
        val homePackage = appContext.packageManager.resolveActivity(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0
        )?.activityInfo?.packageName
        val info = appContext.packageManager.getApplicationInfo(packageName, 0)
        val label = if (packageName == homePackage) "Home" else appContext.packageManager.getApplicationLabel(info).toString()
        val drawable = appContext.packageManager.getApplicationIcon(packageName)
        val bitmap = if (drawable is BitmapDrawable && drawable.bitmap != null) {
            drawable.bitmap
        } else {
            Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).also { bitmap ->
                val canvas = Canvas(bitmap)
                drawable.setBounds(0, 0, canvas.width, canvas.height)
                drawable.draw(canvas)
            }
        }
        return QuickAppShortcut(label, packageName, bitmap)
    }

    private fun onBatteryChanged(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, 0)
            .let { value -> if (value <= 100) value else 100 }.coerceIn(0, 100)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val percent = (level * 100 / scale).coerceIn(0, 100)
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val voltageMv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
        val temperatureC = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10f
        val currentUa = runCatching { batteryManager.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) }.getOrDefault(0)
        val watts = abs(currentUa / 1_000_000f * voltageMv / 1000f)
        val old = _state.value
        updateThermalAndWattage(old.copy(
            batteryPercent = percent,
            isCharging = charging,
            chargeWatts = watts,
            batteryTemperatureC = temperatureC
        ))

        if (!batteryStateKnown) {
            batteryStateKnown = true
            previousLevel = percent
            if (charging) {
                chargeStartLevel = percent
                chargeStartElapsed = SystemClock.elapsedRealtime()
                _state.value = _state.value.copy(
                    chargeStartPercent = percent,
                    chargeStartedAtElapsed = chargeStartElapsed,
                    chargingPhase = if (status == BatteryManager.BATTERY_STATUS_FULL) ChargingPhase.FULL else ChargingPhase.CHARGING
                )
            }
            return
        }
        if (charging != old.isCharging) setCharging(charging)
        val now = _state.value
        if (charging && status == BatteryManager.BATTERY_STATUS_FULL && now.chargingPhase != ChargingPhase.FULL) {
            announcePhase(ChargingPhase.FULL)
        } else if (charging && percent >= 80 && previousLevel in 0 until 80 && !capAnnouncedForSession) {
            capAnnouncedForSession = true
            announcePhase(ChargingPhase.HEALTH_CAP)
        }
        previousLevel = percent
    }

    private fun updateThermalAndWattage(value: DeviceTelemetry) {
        val thermal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching { powerManager.currentThermalStatus }.getOrDefault(0)
        } else 0
        val rim = when {
            value.batteryTemperatureC > 39f -> 0xFFF59E0BL
            value.chargeWatts >= 15f -> 0xFF10B981L
            else -> 0xFF38BDF8L
        }
        _state.value = value.copy(rimColorHex = rim, thermalStatus = thermal)
    }

    private fun setCharging(charging: Boolean) {
        val old = _state.value
        if (charging == old.isCharging) return
        val now = SystemClock.elapsedRealtime()
        if (charging) {
            chargeStartLevel = old.batteryPercent
            chargeStartElapsed = now
            capAnnouncedForSession = false
            val id = old.chargeEventId + 1L
            _state.value = old.copy(
                isCharging = true,
                chargeStartPercent = chargeStartLevel,
                chargeStartedAtElapsed = chargeStartElapsed,
                chargingPhase = ChargingPhase.PLUGGING,
                chargeEventId = id,
                chargeSummary = null
            )
            mainHandler.postDelayed({
                val current = _state.value
                if (current.chargeEventId == id && current.isCharging && current.chargingPhase == ChargingPhase.PLUGGING) {
                    _state.value = current.copy(chargingPhase = ChargingPhase.CHARGING)
                }
            }, 900L)
        } else {
            val gained = (old.batteryPercent - chargeStartLevel).coerceAtLeast(0)
            val minutes = if (chargeStartElapsed > 0L) ((now - chargeStartElapsed) / 60_000L).coerceAtLeast(0L) else 0L
            val id = old.chargeEventId + 1L
            _state.value = old.copy(
                isCharging = false,
                chargingPhase = ChargingPhase.UNPLUGGING,
                chargeEventId = id,
                chargeSummary = "+$gained% gained in ${minutes}m"
            )
            mainHandler.postDelayed({
                val current = _state.value
                if (current.chargeEventId == id && !current.isCharging && current.chargingPhase == ChargingPhase.UNPLUGGING) {
                    _state.value = current.copy(chargingPhase = ChargingPhase.IDLE)
                }
            }, 4000L)
        }
    }

    private fun announcePhase(phase: ChargingPhase) {
        val current = _state.value
        val id = current.chargeEventId + 1L
        _state.value = current.copy(chargingPhase = phase, chargeEventId = id)
        mainHandler.postDelayed({
            val latest = _state.value
            if (latest.chargeEventId == id && latest.isCharging && latest.chargingPhase == phase) {
                _state.value = latest.copy(chargingPhase = ChargingPhase.CHARGING)
            }
        }, 4000L)
    }

    override fun onSensorChanged(event: SensorEvent) {
        val old = _state.value
        val alpha = 0.18f
        when (event.sensor.type) {
            Sensor.TYPE_ROTATION_VECTOR -> {
                SensorManager.getRotationMatrixFromVector(rotationMatrix, event.values)
                SensorManager.getOrientation(rotationMatrix, orientation)
                val pitch = Math.toDegrees(orientation[1].toDouble()).toFloat()
                val roll = Math.toDegrees(orientation[2].toDouble()).toFloat()
                filteredPitch += alpha * (pitch - filteredPitch)
                filteredRoll += alpha * (roll - filteredRoll)
                _state.value = old.copy(pitchDegrees = filteredPitch, rollDegrees = filteredRoll)
            }
            Sensor.TYPE_ACCELEROMETER -> {
                val normalized = (event.values[0] / SensorManager.GRAVITY_EARTH).coerceIn(-1f, 1f)
                filteredTiltX += alpha * (normalized - filteredTiltX)
                _state.value = old.copy(tiltX = filteredTiltX)
            }
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    fun stop() {
        if (receiverRegistered) runCatching { appContext.unregisterReceiver(receiver) }
        receiverRegistered = false
        if (sensorsRegistered) sensors.unregisterListener(this)
        sensorsRegistered = false
        if (audioWatching) runCatching { audioManager.unregisterAudioPlaybackCallback(audioCallback) }
        audioWatching = false
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && appOpsWatching) runCatching { appOps.stopWatchingActive(appOpListener) }
        appOpsWatching = false
        scope.cancel()
    }
}
