package com.ios27.island.service

import android.accessibilityservice.AccessibilityService
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.PixelFormat
import android.graphics.drawable.BitmapDrawable
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioManager
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import androidx.compose.ui.platform.ComposeView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.ios27.island.data.ForegroundAppInfo
import com.ios27.island.data.IslandConfig
import com.ios27.island.data.IslandConfigStore
import com.ios27.island.data.IslandGestureAction
import com.ios27.island.data.IslandMode
import com.ios27.island.data.IslandStateBus
import com.ios27.island.data.TransientIslandAlert
import com.ios27.island.sound.IslandSoundEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.collect
import java.util.Locale

/** Accessibility-hosted overlay. Placement is exclusively controlled by offsetX/offsetY. */
class IslandOverlayService : AccessibilityService() {
    companion object {
        private const val TAG = "IslandOverlayService"
        private const val ALERT_DURATION_MS = 4_500L
        private val financeFragments = listOf("bank", "upi", "wallet", "payments", "paytm", "phonepe", "gpay", "googlepay")
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var windowManager: WindowManager
    private var overlayView: ComposeView? = null
    private var overlayLifecycleOwner: OverlayLifecycleOwner? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private var configJob: Job? = null
    private var stateJob: Job? = null
    private var timerJob: Job? = null
    private var receiversRegistered = false
    private var lastChargingState: Boolean? = null
    private var torchCameraId: String? = null
    private var cameraManager: CameraManager? = null
    private var torchMaxStrength = 1
    private var lastForegroundPackage: String? = null
    private var lastHomePackage: String? = null
    private var flipMuteMonitor: FlipMuteSensorMonitor? = null
    private var lastGreetingDayKey: String? = null
    private var lastRxBytes: Long = -1L
    private var lastRxAtMs: Long = 0L
    private var chargingTargetAlerted = false
    private var lastNudgedPackage: String? = null
    private var stepPaceMonitor: StepPaceMonitor? = null
    private var lastStepConfigureAt = 0L
    private var lastLimitCheckAt = 0L
    private var lastLimitPackage: String? = null
    private var recenterRunnable: Runnable? = null
    private var temporarySideActive = false
    private var recenterAnimator: android.animation.ValueAnimator? = null
    private var proximityManager: SensorManager? = null
    private var proximityRegistered = false
    private var ambientManager: SensorManager? = null
    private var ambientListenerRegistered = false
    private val ambientLightListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            if (!IslandConfigStore.config.value.ambientAutoContrastEnabled) return
            IslandStateBus.setAmbientContrastBoost(event.values.firstOrNull()?.let { it > 10_000f } == true)
            ambientManager?.unregisterListener(this)
            ambientListenerRegistered = false
        }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }
    private val proximityListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) {
            val sensor = event.sensor
            val near = event.values.firstOrNull()?.let { it < sensor.maximumRange } == true
            IslandStateBus.setPocketProximityNear(near)
        }
        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == torchCameraId || torchCameraId == null) IslandStateBus.setFlashlight(enabled)
        }

        override fun onTorchModeUnavailable(cameraId: String) {
            if (cameraId == torchCameraId) IslandStateBus.setFlashlight(false)
        }
    }

    private val systemReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_BATTERY_CHANGED -> handleBattery(intent)
                BluetoothDevice.ACTION_ACL_CONNECTED -> handleBluetooth(intent, connected = true)
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> handleBluetooth(intent, connected = false)
                "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED" -> handleBluetoothBattery(intent)
                Intent.ACTION_USER_PRESENT -> { sampleAmbientLight(); maybeShowGreeting() }
                AudioManager.RINGER_MODE_CHANGED_ACTION -> handleRingerMode()
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        IslandConfigStore.init(applicationContext)
        IslandSoundEngine.initialize(applicationContext)
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        installBusCallbacks()
        attachOverlay()
        registerSystemReceivers()
        registerTorchObserver()
        observeConfig()
        observeState()
        startHousekeeping()
        updateSmartVisibility(IslandConfigStore.config.value)
    }

    private fun attachOverlay() {
        if (overlayView?.isAttachedToWindow == true) return
        val cfg = IslandConfigStore.config.value
        val density = resources.displayMetrics.density
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = (cfg.offsetX * density).toInt()
            y = (cfg.offsetY * density).toInt()
            if (!cfg.enabled || IslandStateBus.state.value.smartHidden) flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        val lifecycleOwner = OverlayLifecycleOwner().also { overlayLifecycleOwner = it }
        val view = ComposeView(this).apply {
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            clipChildren = false
            clipToPadding = false
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeViewModelStoreOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            setContent { com.ios27.island.ui.island.DynamicIslandOverlay() }
            setOnDragListener { _, event ->
                if (!IslandConfigStore.config.value.enableShareAndGo) return@setOnDragListener false
                when (event.action) {
                    android.view.DragEvent.ACTION_DRAG_STARTED -> true
                    android.view.DragEvent.ACTION_DRAG_ENTERED -> { IslandStateBus.setShareTrayOpen(true); IslandStateBus.setMode(IslandMode.EXPANDED, userInitiated = false); true }
                    android.view.DragEvent.ACTION_DRAG_EXITED -> { IslandStateBus.setShareTrayOpen(false); true }
                    android.view.DragEvent.ACTION_DROP -> {
                        val clip = event.clipData
                        if (clip != null && clip.itemCount > 0) {
                            val item = clip.getItemAt(0)
                            val uri = item.uri
                            val text = item.coerceToText(this@IslandOverlayService)?.toString().orEmpty()
                            IslandStateBus.addPocketItem(com.ios27.island.data.LiveActivityItem.PocketItem(
                                id = "pocket:${SystemClock.elapsedRealtime()}", title = text.takeIf(String::isNotBlank) ?: uri?.lastPathSegment ?: "Shared item",
                                mimeType = event.clipDescription?.getMimeType(0) ?: "*/*", text = text, uri = uri?.toString(),
                                expiresAtMillis = SystemClock.elapsedRealtime() + 5 * 60_000L
                            ))
                            IslandStateBus.setMode(IslandMode.COMPACT, userInitiated = false)
                        }
                        IslandStateBus.setShareTrayOpen(false)
                        true
                    }
                    android.view.DragEvent.ACTION_DRAG_ENDED -> { IslandStateBus.setShareTrayOpen(false); true }
                    else -> true
                }
            }
        }
        runCatching {
            windowManager.addView(view, params)
            overlayView = view
            layoutParams = params
            applyOverlayVisibility(cfg)
        }.onFailure {
            Log.e(TAG, "Unable to attach accessibility overlay", it)
            runCatching { view.disposeComposition() }
        }
    }

    private fun observeConfig() {
        configJob?.cancel()
        configJob = serviceScope.launch {
            IslandConfigStore.config.collect { cfg ->
                IslandStateBus.refreshAutoCollapseDeadline()
                configureProximityShield(cfg.pocketTouchShieldEnabled)
                if (!cfg.ambientAutoContrastEnabled && ambientListenerRegistered) { ambientManager?.unregisterListener(ambientLightListener); ambientListenerRegistered = false; IslandStateBus.setAmbientContrastBoost(false) }
                updateWindowPosition(cfg)
                updateSmartVisibility(cfg)
                applyOverlayVisibility(cfg)
                if (!cfg.enableFocusLock && IslandStateBus.state.value.focusLockEndsAtElapsedMillis > 0L) IslandStateBus.stopFocusLock()
                if (!cfg.enableFlipMute) flipMuteMonitor?.stop()
                if (!cfg.enableLowPowerPill && IslandStateBus.state.value.lowPowerPill) IslandStateBus.updatePowerMode(false)
                if (!cfg.enableBluetoothBattery && IslandStateBus.state.value.bluetoothBatteryPercent != null) IslandStateBus.setBluetoothBattery(null)
            }
        }
    }

    private fun observeState() {
        stateJob?.cancel()
        stateJob = serviceScope.launch {
            IslandStateBus.state.collect { state ->
                applyOverlayVisibility(IslandConfigStore.config.value)
                val hasAlert = state.transientAlerts.isNotEmpty() || state.persistentActivities.any { it is com.ios27.island.data.LiveActivityItem.Call }
                val cfg = IslandConfigStore.config.value
                if (cfg.enableFlipMute && hasAlert) {
                    if (flipMuteMonitor == null) flipMuteMonitor = FlipMuteSensorMonitor(applicationContext, ::onFlipMuted)
                    flipMuteMonitor?.start()
                } else flipMuteMonitor?.stop()
            }
        }
    }

    private fun startHousekeeping() {
        timerJob?.cancel()
        timerJob = serviceScope.launch {
            while (isActive) {
                IslandStateBus.pruneExpiredAlerts()
                IslandStateBus.tickTime()
                val state = IslandStateBus.state.value
                val now = SystemClock.elapsedRealtime()
                val config = IslandConfigStore.config.value
                val foreground = state.foregroundApp
                val socialVideo = foreground?.packageName?.lowercase(Locale.ROOT)?.let { pkg -> listOf("instagram", "tiktok", "youtube", "snapchat", "facebook").any(pkg::contains) } == true
                if (!socialVideo) lastNudgedPackage = null
                if (socialVideo && foreground != null && lastNudgedPackage != foreground.packageName &&
                    System.currentTimeMillis() - foreground.appEnteredTimestampMs >= config.screenTimeNudgeMinutes * 60_000L) {
                    lastNudgedPackage = foreground.packageName
                    IslandSoundEngine.play(applicationContext, IslandSoundEngine.Effect.SCREEN_TIME_NUDGE)
                    showSystemAlert("screen-time-nudge", "Take a short break", "You have been scrolling for ${config.screenTimeNudgeMinutes} minutes", sound = false)
                }
                val screenOn = (getSystemService(POWER_SERVICE) as? android.os.PowerManager)?.isInteractive == true
                if (now - lastStepConfigureAt >= 1_000L) { configureStepMonitor(config.stepCounterEnabled, screenOn); lastStepConfigureAt = now }
                if (config.showNetworkSpeed && screenOn) {
                    if (lastRxAtMs == 0L) {
                        lastRxBytes = android.net.TrafficStats.getTotalRxBytes()
                        lastRxAtMs = now
                    } else if (now - lastRxAtMs >= 1_000L) {
                        val rx = android.net.TrafficStats.getTotalRxBytes()
                        if (rx >= 0L && lastRxBytes >= 0L) IslandStateBus.setNetworkDownloadSpeed(((rx - lastRxBytes).coerceAtLeast(0L) * 1_000L) / (now - lastRxAtMs).coerceAtLeast(1L))
                        lastRxBytes = rx
                        lastRxAtMs = now
                    }
                } else {
                    lastRxBytes = -1L
                    lastRxAtMs = 0L
                    IslandStateBus.setNetworkDownloadSpeed(0L)
                }
                if (now - lastLimitCheckAt >= 1_000L) {
                    val pkg = if (screenOn) foreground?.packageName else null
                    if (pkg != lastLimitPackage) { lastLimitPackage = pkg; if (IslandStateBus.state.value.softLimitPackageName != null) IslandStateBus.setSoftLimit(null) }
                    val profile = pkg?.let { name -> config.appDeepProfiles.firstOrNull { it.packageName == name } }
                    if (pkg != null && profile != null && profile.dailyLimitMinutes > 0) {
                        val prefs = getSharedPreferences("daily_app_limits", MODE_PRIVATE)
                        val date = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(java.util.Date())
                        val usedKey = "used_${date}_$pkg"
                        val bonusKey = "bonus_${date}_$pkg"
                        val used = prefs.getLong(usedKey, 0L) + (now - lastLimitCheckAt).coerceAtMost(1_500L)
                        prefs.edit().putLong(usedKey, used).apply()
                        val limit = (profile.dailyLimitMinutes + prefs.getInt(bonusKey, 0)) * 60_000L
                        val reached = used >= limit
                        val wasLimited = IslandStateBus.state.value.softLimitPackageName == pkg
                        IslandStateBus.setSoftLimit(if (reached) pkg else null)
                        if (reached && !wasLimited) IslandStateBus.setMode(IslandMode.EXPANDED, userInitiated = false)
                    } else IslandStateBus.setSoftLimit(null)
                    lastLimitCheckAt = now
                }
                state.persistentActivities.filterIsInstance<com.ios27.island.data.LiveActivityItem.VerificationCode>()
                    .filter { it.expiresAtMillis <= now }.forEach { IslandStateBus.removePersistentActivity(it.id) }
                state.persistentActivities.filterIsInstance<com.ios27.island.data.LiveActivityItem.PocketItem>()
                    .filter { it.expiresAtMillis <= now }.forEach { IslandStateBus.removePersistentActivity(it.id) }
                if (state.sleepTimerEndsAtElapsedMillis > 0L && now >= state.sleepTimerEndsAtElapsedMillis) {
                    IslandStateBus.setSleepTimer(0)
                    (getSystemService(AUDIO_SERVICE) as? AudioManager)?.let { audio ->
                        val down = android.view.KeyEvent(android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE)
                        val up = android.view.KeyEvent(android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_MEDIA_PAUSE)
                        runCatching { audio.dispatchMediaKeyEvent(down); audio.dispatchMediaKeyEvent(up) }
                    }
                    IslandStateBus.onPauseAllMedia?.invoke()
                    IslandSoundEngine.play(applicationContext, IslandSoundEngine.Effect.TIMER_COMPLETE)
                }
                if (state.focusLockEndsAtElapsedMillis > 0L && now >= state.focusLockEndsAtElapsedMillis) IslandStateBus.stopFocusLock()
                if (state.mode != IslandMode.IDLE && state.autoCollapseAtElapsedMillis > 0L &&
                    SystemClock.elapsedRealtime() >= state.autoCollapseAtElapsedMillis
                ) IslandStateBus.setMode(
                    if (state.persistentActivities.isEmpty()) IslandMode.IDLE else IslandMode.COMPACT,
                    userInitiated = false
                )
                delay(250L)
            }
        }
    }

    private fun moveTemporaryToSide(left: Boolean) {
        val view = overlayView ?: return
        val params = layoutParams ?: return
        if (!IslandConfigStore.config.value.temporaryDragToSideEnabled) return
        val metrics = resources.displayMetrics
        val half = metrics.widthPixels / 2
        val halfView = view.width / 2
        val margin = (16f * metrics.density).toInt()
        recenterAnimator?.cancel()
        params.x = if (left) -half + halfView + margin else half - halfView - margin
        runCatching { windowManager.updateViewLayout(view, params) }
        temporarySideActive = true
        recenterRunnable?.let(mainHandler::removeCallbacks)
        val reset = Runnable { restoreTemporaryPosition() }
        recenterRunnable = reset
        mainHandler.postDelayed(reset, 10_000L)
    }

    private fun restoreTemporaryPosition() {
        recenterRunnable?.let(mainHandler::removeCallbacks)
        recenterRunnable = null
        if (!temporarySideActive) return
        temporarySideActive = false
        val params = layoutParams ?: return
        val view = overlayView ?: return
        val targetX = (IslandConfigStore.config.value.offsetX * resources.displayMetrics.density).toInt()
        recenterAnimator?.cancel()
        recenterAnimator = android.animation.ValueAnimator.ofInt(params.x, targetX).apply {
            duration = 260L
            interpolator = android.view.animation.OvershootInterpolator(0.45f)
            addUpdateListener { animation ->
                params.x = animation.animatedValue as Int
                runCatching { windowManager.updateViewLayout(view, params) }
            }
            start()
        }
    }

    private fun sampleAmbientLight() {
        if (!IslandConfigStore.config.value.ambientAutoContrastEnabled) return
        val manager = ambientManager ?: (getSystemService(SENSOR_SERVICE) as? SensorManager)?.also { ambientManager = it } ?: return
        val sensor = manager.getDefaultSensor(Sensor.TYPE_LIGHT) ?: return
        if (manager.registerListener(ambientLightListener, sensor, SensorManager.SENSOR_DELAY_NORMAL)) {
            ambientListenerRegistered = true
            mainHandler.postDelayed({
                if (ambientListenerRegistered) { manager.unregisterListener(ambientLightListener); ambientListenerRegistered = false }
            }, 2_000L)
        }
    }

    private fun configureStepMonitor(enabled: Boolean, screenOn: Boolean) {
        val monitor = stepPaceMonitor ?: StepPaceMonitor(applicationContext) { steps, walking, milestone ->
            IslandStateBus.updateStepPace(steps, walking)
            if (milestone != null) showSystemAlert("steps-$milestone", "$milestone Steps Reached", "Daily movement milestone", sound = false)
        }.also { stepPaceMonitor = it }
        if (enabled && screenOn) monitor.start() else monitor.stop()
    }

    private fun configureProximityShield(enabled: Boolean) {
        val manager = proximityManager ?: (getSystemService(SENSOR_SERVICE) as? SensorManager)?.also { proximityManager = it } ?: return
        val sensor = manager.getDefaultSensor(Sensor.TYPE_PROXIMITY)
        if (enabled && sensor != null && !proximityRegistered) {
            proximityRegistered = manager.registerListener(proximityListener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        } else if (!enabled && proximityRegistered) {
            manager.unregisterListener(proximityListener)
            proximityRegistered = false
            IslandStateBus.setPocketProximityNear(false)
        }
    }

    private fun installBusCallbacks() {
        IslandStateBus.onToggleFlashlight = ::toggleFlashlight
        IslandStateBus.onTorchStrengthChange = ::setTorchStrength
        IslandStateBus.onExecuteGesture = ::executeGesture
        IslandStateBus.onLaunchPackage = ::launchPackage
        IslandStateBus.onOpenLauncher = {
            IslandStateBus.recordUserInteraction()
            IslandStateBus.openQuickLauncher()
        }
        IslandStateBus.onCloseLimitedApp = {
            IslandStateBus.setSoftLimit(null)
            performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME)
        }
        IslandStateBus.onTemporaryDragToSide = { left -> moveTemporaryToSide(left) }
        IslandStateBus.onContinueLimitedApp = { appPackage ->
            val prefs = getSharedPreferences("daily_app_limits", Context.MODE_PRIVATE)
            val date = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(java.util.Date())
            val key = "bonus_${date}_$appPackage"
            prefs.edit().putInt(key, prefs.getInt(key, 0) + 5).apply()
            IslandStateBus.setSoftLimit(null)
            IslandStateBus.setMode(IslandMode.COMPACT, userInitiated = false)
        }
        IslandStateBus.onModeChanged = { old, new ->
            val effect = when {
                old != IslandMode.EXPANDED && new == IslandMode.EXPANDED -> IslandSoundEngine.Effect.OPEN
                old == IslandMode.EXPANDED && new != IslandMode.EXPANDED -> IslandSoundEngine.Effect.CLOSE
                else -> null
            }
            effect?.let { IslandSoundEngine.play(applicationContext, it) }
        }
    }

    private fun executeGesture(action: IslandGestureAction) {
        IslandStateBus.recordUserInteraction()
        when (action) {
            IslandGestureAction.TOGGLE_EXPANDED -> {
                val current = IslandStateBus.state.value.mode
                IslandStateBus.setMode(if (current == IslandMode.EXPANDED) IslandMode.COMPACT else IslandMode.EXPANDED)
            }
            IslandGestureAction.COLLAPSE -> {
                val state = IslandStateBus.state.value
                IslandStateBus.setMode(if (state.persistentActivities.isEmpty() && state.transientAlerts.isEmpty()) IslandMode.IDLE else IslandMode.COMPACT)
            }
            IslandGestureAction.OPEN_APP -> IslandStateBus.state.value.foregroundApp?.packageName?.let(::launchPackage)
            IslandGestureAction.OPEN_LAUNCHER -> IslandStateBus.onOpenLauncher?.invoke()
            IslandGestureAction.TOGGLE_FLASHLIGHT -> toggleFlashlight()
            IslandGestureAction.NEXT_ACTIVITY, IslandGestureAction.PREVIOUS_ACTIVITY -> IslandStateBus.cycleActivity(if (action == IslandGestureAction.NEXT_ACTIVITY) 1 else -1)
            IslandGestureAction.TOGGLE_STOPWATCH -> IslandStateBus.toggleStopwatch()
            IslandGestureAction.INCREMENT_REP_COUNTER -> IslandStateBus.incrementRepCounter()
        }
    }

    private fun launchPackage(packageName: String) {
        runCatching {
            val intent = packageManager.getLaunchIntentForPackage(packageName) ?: return
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        }.onFailure { Log.w(TAG, "Could not launch $packageName", it) }
    }

    @Suppress("DEPRECATION")
    private fun registerSystemReceivers() {
        if (receiversRegistered) return
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
            addAction("android.bluetooth.device.action.BATTERY_LEVEL_CHANGED")
            addAction(Intent.ACTION_USER_PRESENT)
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) registerReceiver(systemReceiver, filter, Context.RECEIVER_EXPORTED)
            else registerReceiver(systemReceiver, filter)
            receiversRegistered = true
        }.onFailure { Log.w(TAG, "Could not register system-event receiver", it) }
    }

    private fun handleBattery(intent: Intent) {
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val percent = if (level >= 0) (level * 100 / scale).coerceIn(0, 100) else IslandStateBus.state.value.batteryPercent
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val charging = plugged != 0
        val temperature = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE).takeIf { it != Int.MIN_VALUE }?.div(10f)
        IslandStateBus.setBattery(percent, charging, plugged, temperature)
        val target = IslandConfigStore.config.value.chargingTargetPercent
        if (!charging || target == 0 || percent < target) chargingTargetAlerted = false
        if (charging && target > 0 && percent >= target && !chargingTargetAlerted) {
            chargingTargetAlerted = true
            IslandSoundEngine.play(applicationContext, IslandSoundEngine.Effect.TIMER_COMPLETE)
            showSystemAlert("charging-target", "Charge target reached", "$percent% · target $target%", sound = false)
        }
        IslandStateBus.state.value.let { current ->
            if (IslandConfigStore.config.value.enableLowPowerPill) {
                val low = percent <= 15 && !charging
                IslandStateBus.updatePowerMode(low)
                if (low && !current.lowPowerPill) showSystemAlert("low-power", "Low Power Pill", "Tap to pause non-essential effects", sound = false)
            }
        }
        val previous = lastChargingState
        lastChargingState = charging
        if (previous != null && previous != charging && IslandConfigStore.config.value.enableBatteryModule) {
            val connected = charging
            val cfg = IslandConfigStore.config.value
            if (cfg.soundEffectsEnabled && cfg.soundOnCharging) {
                IslandSoundEngine.play(applicationContext, if (connected) IslandSoundEngine.Effect.CHARGE_CONNECT else IslandSoundEngine.Effect.CHARGE_DISCONNECT)
            }
            showSystemAlert(
                id = "battery-event",
                title = if (connected) "Charging" else "Charger disconnected",
                message = if (connected) "Battery $percent% · ${if (plugged == BatteryManager.BATTERY_PLUGGED_USB) "Fast charge" else "Charging"}${temperature?.let { " · ${it.toInt()}°C" }.orEmpty()}" else "Battery $percent% · unplugged",
                sound = false
            )
        }
    }

    private fun handleBluetooth(intent: Intent, connected: Boolean) {
        if (!IslandConfigStore.config.value.enableBluetoothModule) return
        val device = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION") intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }
        val name = runCatching { device?.name }.getOrNull()?.takeIf(String::isNotBlank) ?: "Bluetooth device"
        IslandStateBus.setBluetooth(connected, if (connected) name else null)
        if (!connected) IslandStateBus.setBluetoothBattery(null)
        showSystemAlert(
            id = "bluetooth-event",
            title = if (connected) "Bluetooth connected" else "Bluetooth disconnected",
            message = name,
            sound = false
        )
        IslandSoundEngine.play(applicationContext, if (connected) IslandSoundEngine.Effect.BLUETOOTH_DOCK else IslandSoundEngine.Effect.SYSTEM_EVENT)
    }

    private fun handleBluetoothBattery(intent: Intent) {
        if (!IslandConfigStore.config.value.enableBluetoothBattery) return
        val level = intent.getIntExtra("android.bluetooth.device.extra.BATTERY_LEVEL", -1)
        IslandStateBus.setBluetoothBattery(level.takeIf { it in 0..100 })
    }

    private fun maybeShowGreeting() {
        if (!IslandConfigStore.config.value.enableGreetingPulse) return
        val prefs = getSharedPreferences("dynamic_island_runtime", Context.MODE_PRIVATE)
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(java.util.Date())
        if (prefs.getString("lastGreetingDayKey", null) == today) return
        prefs.edit().putString("lastGreetingDayKey", today).apply()
        IslandStateBus.showGreeting()
    }

    private fun onFlipMuted() {
        val audio = getSystemService(AUDIO_SERVICE) as? AudioManager
        runCatching { audio?.adjustStreamVolume(AudioManager.STREAM_RING, AudioManager.ADJUST_MUTE, AudioManager.FLAG_REMOVE_SOUND_AND_VIBRATE) }
        IslandStateBus.setFlipMuted()
        IslandStateBus.addNotification(TransientIslandAlert(
            id = "system:flip-muted", packageName = packageName, title = "Muted", message = "Ringer silenced",
            appLabel = getString(com.ios27.island.R.string.app_name), expiresAtMillis = SystemClock.elapsedRealtime() + 2_500L
        ))
    }

    private fun handleRingerMode() {
        val manager = getSystemService(AUDIO_SERVICE) as? AudioManager ?: return
        val mode = manager.ringerMode
        IslandStateBus.setRingerMode(mode)
        if (!IslandConfigStore.config.value.enableRingerModule) return
        val label = when (mode) {
            AudioManager.RINGER_MODE_SILENT -> "Silent mode"
            AudioManager.RINGER_MODE_VIBRATE -> "Vibrate mode"
            else -> "Ring mode"
        }
        showSystemAlert("ringer-event", label, "Sound profile changed", sound = false)
        IslandSoundEngine.play(applicationContext, IslandSoundEngine.Effect.RINGER_WOODBLOCK)
    }

    private fun showSystemAlert(id: String, title: String, message: String, sound: Boolean) {
        IslandStateBus.addNotification(
            TransientIslandAlert(
                id = "system:$id",
                packageName = packageName,
                title = title,
                message = message,
                appLabel = getString(com.ios27.island.R.string.app_name),
                expiresAtMillis = SystemClock.elapsedRealtime() + ALERT_DURATION_MS
            )
        )
        if (sound && IslandConfigStore.config.value.soundEffectsEnabled && IslandConfigStore.config.value.soundOnSystemEvents) {
            IslandSoundEngine.play(applicationContext, IslandSoundEngine.Effect.SYSTEM_EVENT)
        }
    }

    private fun registerTorchObserver() {
        cameraManager = getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        val manager = cameraManager ?: return
        torchCameraId = runCatching {
            manager.cameraIdList.firstOrNull { id ->
                manager.getCameraCharacteristics(id).get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
            }
        }.getOrNull()
        if (Build.VERSION.SDK_INT >= 33 && torchCameraId != null) {
            torchMaxStrength = runCatching { manager.getCameraCharacteristics(torchCameraId!!).get(CameraCharacteristics.FLASH_INFO_STRENGTH_MAXIMUM_LEVEL) ?: 1 }.getOrDefault(1).coerceAtLeast(1)
        }
        runCatching { manager.registerTorchCallback(torchCallback, mainHandler) }
            .onFailure { Log.i(TAG, "Torch callback unavailable until camera permission is granted", it) }
    }

    private fun toggleFlashlight() {
        val manager = cameraManager ?: return
        val cameraId = torchCameraId ?: return
        val next = !IslandStateBus.state.value.flashlightOn
        runCatching {
            if (next && Build.VERSION.SDK_INT >= 33 && torchMaxStrength > 1 && IslandConfigStore.config.value.torchStrengthEnabled) {
                manager.turnOnTorchWithStrengthLevel(cameraId, (torchMaxStrength * IslandStateBus.state.value.torchStrengthLevel / 5f).toInt().coerceIn(1, torchMaxStrength))
            } else manager.setTorchMode(cameraId, next)
        }.onFailure { Log.w(TAG, "Flashlight toggle failed; check camera permission", it) }
        if (next) IslandStateBus.setMode(IslandMode.COMPACT, userInitiated = false)
        else if (IslandStateBus.state.value.persistentActivities.isEmpty()) IslandStateBus.setMode(IslandMode.IDLE, userInitiated = false)
    }

    private fun setTorchStrength(level: Int) {
        IslandStateBus.setTorchStrengthLevel(level)
        if (Build.VERSION.SDK_INT < 33 || torchMaxStrength <= 1 || !IslandConfigStore.config.value.torchStrengthEnabled) return
        val manager = cameraManager ?: return
        val cameraId = torchCameraId ?: return
        runCatching { manager.turnOnTorchWithStrengthLevel(cameraId, (torchMaxStrength * level / 5f).toInt().coerceIn(1, torchMaxStrength)) }
            .onFailure { Log.i(TAG, "Torch strength adjustment is unavailable on this device", it) }
    }

    private fun updateWindowPosition(cfg: IslandConfig) {
        val view = overlayView ?: return
        val params = layoutParams ?: return
        val density = resources.displayMetrics.density
        params.x = (cfg.offsetX * density).toInt()
        params.y = (cfg.offsetY * density).toInt()
        runCatching { windowManager.updateViewLayout(view, params) }
            .onFailure { Log.w(TAG, "Overlay position update failed", it) }
    }

    private fun applyOverlayVisibility(cfg: IslandConfig) {
        val view = overlayView ?: return
        val params = layoutParams ?: return
        val state = IslandStateBus.state.value
        val shouldShow = cfg.enabled && !state.smartHidden &&
            (cfg.showIdlePill || state.mode != IslandMode.IDLE || state.quickLauncherOpen || state.persistentActivities.isNotEmpty() || state.transientAlerts.isNotEmpty())
        view.visibility = if (shouldShow) View.VISIBLE else View.GONE
        overlayLifecycleOwner?.setVisible(shouldShow)
        params.flags = if (shouldShow) params.flags and WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE.inv()
        else params.flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString()?.takeIf(String::isNotBlank) ?: return
        if (IslandConfigStore.config.value.ignoreTransientSystemOverlays && pkg in setOf("com.android.systemui", "com.samsung.android.honeyboard", "com.google.android.inputmethod.latin", "android")) return
        if (pkg == packageName || pkg == lastForegroundPackage) return
        restoreTemporaryPosition()
        lastForegroundPackage = pkg
        val home = resolveHomePackage()
        val isHome = pkg == home
        val appInfo = if (IslandConfigStore.config.value.enableForegroundAppIndicator) createForegroundInfo(pkg, isHome) else null
        IslandStateBus.updateForegroundApp(appInfo)
        updateSmartVisibility(IslandConfigStore.config.value, pkg)
    }

    private fun resolveHomePackage(): String? {
        if (lastHomePackage != null) return lastHomePackage
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        lastHomePackage = runCatching { packageManager.resolveActivity(intent, PackageManager.MATCH_DEFAULT_ONLY)?.activityInfo?.packageName }.getOrNull()
        return lastHomePackage
    }

    private fun createForegroundInfo(pkg: String, isHome: Boolean): ForegroundAppInfo {
        val label = runCatching { packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString() }
            .getOrDefault(pkg.substringAfterLast('.'))
        val icon = runCatching {
            val drawable = packageManager.getApplicationIcon(pkg)
            if (drawable is BitmapDrawable) drawable.bitmap else {
                val w = drawable.intrinsicWidth.coerceAtLeast(1).coerceAtMost(256)
                val h = drawable.intrinsicHeight.coerceAtLeast(1).coerceAtMost(256)
                Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { bitmap ->
                    Canvas(bitmap).apply { drawable.setBounds(0, 0, w, h); drawable.draw(this) }
                }
            }
        }.getOrNull()
        return ForegroundAppInfo(pkg, label, icon, isHome)
    }

    private fun updateSmartVisibility(cfg: IslandConfig, foregroundPackage: String? = lastForegroundPackage) {
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val banking = cfg.autoHideOnBankingApps && foregroundPackage?.lowercase(Locale.ROOT)?.let { name ->
            financeFragments.any(name::contains)
        } == true
        IslandStateBus.setSmartHidden((cfg.autoHideInLandscape && landscape) || banking)
        overlayView?.let { applyOverlayVisibility(cfg) }
    }

    override fun onInterrupt() = Unit

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateSmartVisibility(IslandConfigStore.config.value)
    }

    override fun onDestroy() {
        configJob?.cancel()
        stateJob?.cancel()
        timerJob?.cancel()
        serviceScope.cancel()
        if (receiversRegistered) runCatching { unregisterReceiver(systemReceiver) }
        receiversRegistered = false
        runCatching { cameraManager?.unregisterTorchCallback(torchCallback) }
        runCatching { proximityManager?.unregisterListener(proximityListener) }
        proximityRegistered = false
        stepPaceMonitor?.stop()
        stepPaceMonitor = null
        ambientManager?.unregisterListener(ambientLightListener)
        ambientListenerRegistered = false
        overlayView?.let { view ->
            runCatching { if (view.isAttachedToWindow) windowManager.removeView(view) }
            runCatching { view.disposeComposition() }
        }
        overlayView = null
        overlayLifecycleOwner?.destroy()
        overlayLifecycleOwner = null
        IslandStateBus.onToggleFlashlight = null
        IslandStateBus.onTorchStrengthChange = null
        IslandStateBus.onExecuteGesture = null
        IslandStateBus.onLaunchPackage = null
        IslandStateBus.onOpenLauncher = null
        IslandStateBus.onCloseLimitedApp = null
        IslandStateBus.onContinueLimitedApp = null
        IslandStateBus.onTemporaryDragToSide = null
        IslandStateBus.onModeChanged = null
        recenterRunnable?.let(mainHandler::removeCallbacks)
        recenterAnimator?.cancel()
        super.onDestroy()
    }
}

private class OverlayLifecycleOwner : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
    private val registry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)
    private val viewModels = ViewModelStore()
    private var visible = true
    private var destroyed = false

    override val lifecycle: Lifecycle get() = registry
    override val viewModelStore: ViewModelStore get() = viewModels
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    init {
        savedStateController.performAttach()
        savedStateController.performRestore(null)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun setVisible(isVisible: Boolean) {
        if (destroyed || visible == isVisible) return
        visible = isVisible
        if (isVisible) registry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        else registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
    }

    fun destroy() {
        if (destroyed) return
        destroyed = true
        if (visible) registry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        registry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        viewModels.clear()
    }
}
