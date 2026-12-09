package com.ios27.island.service

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.AudioRecordingConfiguration
import android.media.audiofx.Visualizer
import android.net.TrafficStats
import android.net.Uri
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import com.ios27.island.data.CallActivity
import com.ios27.island.data.CallPhase
import com.ios27.island.data.DataBurnActivity
import com.ios27.island.data.DetectedCutoutDp
import com.ios27.island.data.IslandConfig
import com.ios27.island.data.IslandGestureAction
import com.ios27.island.data.IslandIdleStyle
import com.ios27.island.data.IslandStateBus
import com.ios27.island.data.SwipeGestureMode
import com.ios27.island.ui.island.DynamicIslandOverlay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.hypot
import kotlin.math.roundToInt

class IslandOverlayService : AccessibilityService(), LifecycleOwner, SavedStateRegistryOwner, SensorEventListener {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowJob: Job? = null
    private var shrinkDelayJob: Job? = null
    private var telemetryJob: Job? = null

    private lateinit var windowManager: WindowManager
    private var composeView: ComposeView? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var audioManager: AudioManager? = null
    private var telephonyManager: TelephonyManager? = null
    private var telephonyCallback: TelephonyCallback? = null
    private var cameraManager: CameraManager? = null
    private var sensorManager: SensorManager? = null
    private var rearTorchCameraId: String? = null
    private var visualizer: Visualizer? = null

    private var isCameraInUseByApp = false
    private var isMicInUseByApp = false
    private var baselineSteps = -1f
    private var baselineMobileBytes = -1L
    private var lastTotalBytes = -1L
    private var lastTrafficCheckMs = 0L
    private var dataAlertTriggeredForSession = false

    private val mainHandler = Handler(Looper.getMainLooper())

    private val torchCallback = object : CameraManager.TorchCallback() {
        override fun onTorchModeChanged(cameraId: String, enabled: Boolean) {
            if (cameraId == rearTorchCameraId) {
                IslandStateBus.setTorchState(enabled)
            }
        }
    }

    private val cameraAvailabilityCallback = object : CameraManager.AvailabilityCallback() {
        override fun onCameraUnavailable(cameraId: String) {
            isCameraInUseByApp = true
            IslandStateBus.updatePrivacyRadar(cameraActive = true, micActive = isMicInUseByApp)
        }

        override fun onCameraAvailable(cameraId: String) {
            isCameraInUseByApp = false
            IslandStateBus.updatePrivacyRadar(cameraActive = false, micActive = isMicInUseByApp)
        }
    }

    private val audioRecordingCallback = object : AudioManager.AudioRecordingCallback() {
        override fun onRecordingConfigChanged(configs: MutableList<AudioRecordingConfiguration>?) {
            isMicInUseByApp = !configs.isNullOrEmpty()
            IslandStateBus.updatePrivacyRadar(cameraActive = isCameraInUseByApp, micActive = isMicInUseByApp)
        }
    }

    private val deviceActivityReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_BATTERY_CHANGED,
                Intent.ACTION_POWER_CONNECTED,
                Intent.ACTION_POWER_DISCONNECTED -> {
                    syncBatteryChargingState(intent)
                }
                AudioManager.RINGER_MODE_CHANGED_ACTION -> {
                    val mode = audioManager?.ringerMode ?: return
                    IslandStateBus.setRingerSilent(mode == AudioManager.RINGER_MODE_SILENT)
                    val (label, color) = when (mode) {
                        AudioManager.RINGER_MODE_SILENT -> "Silent Mode" to Color(0xFFEF4444)
                        AudioManager.RINGER_MODE_VIBRATE -> "Vibrate Mode" to Color(0xFFA855F7)
                        else -> "Ring Mode" to Color(0xFF38BDF8)
                    }
                    IslandStateBus.triggerDeviceEvent(label, "Sound Profile", color)
                }
                BluetoothDevice.ACTION_ACL_CONNECTED,
                "android.bluetooth.device.action.BATTERY_LEVEL_CHANGED" -> {
                    if (!IslandConfig.settings.value.bluetoothBatteryRing) return
                    val device: BluetoothDevice? =
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                        } else {
                            @Suppress("DEPRECATION")
                            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
                        }
                    val batLevel = intent.getIntExtra("android.bluetooth.device.extra.BATTERY_LEVEL", -1)
                    val devName = try {
                        device?.name
                    } catch (_: SecurityException) {
                        null
                    } ?: "Bluetooth Audio"
                    IslandStateBus.triggerBluetoothConnected(deviceName = devName, batteryPercent = batLevel)
                }
            }
        }
    }

    private val audioPlaybackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
            val hasMediaUsage = configs?.any { cfg ->
                val usage = cfg.audioAttributes.usage
                usage == AudioAttributes.USAGE_MEDIA || usage == AudioAttributes.USAGE_GAME
            } == true

            mainHandler.postDelayed({
                val isOutputtingAudio = audioManager?.isMusicActive == true
                updateVisualizerState(isOutputtingAudio)

                if (IslandConfig.settings.value.detectInAppAudioReels) {
                    val currentPkg = IslandStateBus.state.value.foregroundPackage
                    IslandStateBus.updateInAppAudioActive(
                        context = this@IslandOverlayService,
                        activePackage = currentPkg,
                        isPlaying = hasMediaUsage && isOutputtingAudio
                    )
                }
            }, 120L)
        }
    }

    override fun onCreate() {
        super.onCreate()
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        IslandConfig.init(this)

        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        telephonyManager = getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager
        cameraManager = getSystemService(Context.CAMERA_SERVICE) as? CameraManager
        sensorManager = getSystemService(Context.SENSOR_SERVICE) as? SensorManager

        initTorchAndPrivacyWatchers()
        initStepSensor()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        attachOverlayWindow()
        registerDeviceReceiver()
        syncBatteryChargingState(registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)))
        registerAudioWatcher()
        registerCallWatcher()
        observeWindowBounds()
        startTelemetryLoop()
    }

    private fun syncBatteryChargingState(batteryIntent: Intent?) {
        if (batteryIntent == null) {
            val pct = readBatteryPercent()
            val bm = getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            val charging = bm?.isCharging == true
            IslandStateBus.updateCharging(isCharging = charging, batteryPercent = pct, isFastCharging = false)
            return
        }
        val status = batteryIntent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val plugged = batteryIntent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL ||
            plugged > 0
        val level = batteryIntent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = batteryIntent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
        val pct = if (level >= 0) ((level * 100f) / scale).roundToInt() else readBatteryPercent()
        val voltageMv = batteryIntent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
        IslandStateBus.updateCharging(
            isCharging = isCharging,
            batteryPercent = pct,
            isFastCharging = isCharging && voltageMv >= 4350
        )
    }

    private fun initTorchAndPrivacyWatchers() {
        val cm = cameraManager ?: return
        try {
            rearTorchCameraId = cm.cameraIdList.firstOrNull { id ->
                val chars = cm.getCameraCharacteristics(id)
                val hasFlash = chars.get(CameraCharacteristics.FLASH_INFO_AVAILABLE) == true
                val facing = chars.get(CameraCharacteristics.LENS_FACING)
                hasFlash && facing == CameraCharacteristics.LENS_FACING_BACK
            }
            if (rearTorchCameraId != null) {
                cm.registerTorchCallback(torchCallback, mainHandler)
            }
            cm.registerAvailabilityCallback(cameraAvailabilityCallback, mainHandler)
        } catch (_: Exception) {
        }
    }

    private fun initStepSensor() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.ACTIVITY_RECOGNITION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val stepSensor = sensorManager?.getDefaultSensor(Sensor.TYPE_STEP_COUNTER) ?: return
        try {
            sensorManager?.registerListener(this, stepSensor, SensorManager.SENSOR_DELAY_NORMAL)
        } catch (_: Exception) {
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type == Sensor.TYPE_STEP_COUNTER) {
            val total = event.values.firstOrNull() ?: return
            if (baselineSteps < 0f) baselineSteps = total
            val delta = (total - baselineSteps).roundToInt().coerceAtLeast(0)
            IslandStateBus.updateSessionSteps(delta)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit

    private fun updateVisualizerState(active: Boolean) {
        if (!active || !IslandConfig.settings.value.realBeatVisualizer) {
            releaseVisualizer()
            return
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        if (visualizer != null) return

        try {
            visualizer = Visualizer(0).apply {
                captureSize = Visualizer.getCaptureSizeRange()[0]
                setDataCaptureListener(
                    object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(v: Visualizer?, w: ByteArray?, s: Int) = Unit
                        override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, s: Int) {
                            if (fft == null || fft.size < 16) return
                            val bands = FloatArray(5)
                            for (b in 0 until 5) {
                                val idx = (b + 1) * 2
                                if (idx + 1 < fft.size) {
                                    val mag = hypot(fft[idx].toFloat(), fft[idx + 1].toFloat()) / 64f
                                    bands[b] = (0.20f + mag).coerceIn(0.20f, 1.0f)
                                } else {
                                    bands[b] = 0.25f
                                }
                            }
                            IslandStateBus.updateBeatBands(bands.toList())
                        }
                    },
                    Visualizer.getMaxCaptureRate() / 2,
                    false,
                    true
                )
                enabled = true
            }
        } catch (_: Throwable) {
            releaseVisualizer()
        }
    }

    private fun releaseVisualizer() {
        try {
            visualizer?.enabled = false
            visualizer?.release()
        } catch (_: Exception) {
        }
        visualizer = null
    }

    private fun startTelemetryLoop() {
        telemetryJob?.cancel()
        baselineMobileBytes = (TrafficStats.getMobileRxBytes() + TrafficStats.getMobileTxBytes()).coerceAtLeast(0L)
        lastTotalBytes = (TrafficStats.getTotalRxBytes() + TrafficStats.getTotalTxBytes()).coerceAtLeast(0L)
        lastTrafficCheckMs = System.currentTimeMillis()

        telemetryJob = serviceScope.launch {
            val powerManager = getSystemService(Context.POWER_SERVICE) as? PowerManager
            while (isActive) {
                delay(2000L)
                if (powerManager?.isInteractive == false) continue

                val nowMs = System.currentTimeMillis()
                val curTotal = (TrafficStats.getTotalRxBytes() + TrafficStats.getTotalTxBytes()).coerceAtLeast(0L)
                val dtSec = ((nowMs - lastTrafficCheckMs) / 1000f).coerceAtLeast(0.5f)
                val speedKbps = (((curTotal - lastTotalBytes).coerceAtLeast(0L) / 1024f) / dtSec).roundToInt()
                lastTotalBytes = curTotal
                lastTrafficCheckMs = nowMs

                val tempC = readBatteryTempCelsius()
                IslandStateBus.updateLiveTelemetry(netSpeedKbps = speedKbps, tempCelsius = tempC)

                if (IslandConfig.settings.value.dataBurnGuardEnabled && baselineMobileBytes >= 0L) {
                    val curMobile = (TrafficStats.getMobileRxBytes() + TrafficStats.getMobileTxBytes()).coerceAtLeast(0L)
                    val usedMb = ((curMobile - baselineMobileBytes).coerceAtLeast(0L) / (1024L * 1024L)).toInt()
                    val limitMb = IslandConfig.settings.value.dataSessionLimitMb
                    if (usedMb >= limitMb && !dataAlertTriggeredForSession) {
                        dataAlertTriggeredForSession = true
                        IslandStateBus.updateDataAlert(
                            DataBurnActivity(sessionUsedMb = usedMb, speedKbps = speedKbps)
                        )
                    }
                }
            }
        }
    }

    private fun executeConfiguredAction(action: IslandGestureAction) {
        when (action) {
            IslandGestureAction.EXTEND_HUB -> {
                if (!IslandStateBus.state.value.hasActiveContent) {
                    IslandStateBus.setManualExtended(true)
                } else {
                    IslandStateBus.setExpanded(!IslandStateBus.state.value.isExpanded)
                }
            }
            IslandGestureAction.FLIP_CLOCK -> IslandStateBus.triggerFlipClockGlance()
            IslandGestureAction.TOGGLE_TORCH -> toggleTorch()
            IslandGestureAction.SCREENSHOT -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
                }
            }
            IslandGestureAction.SCROLL_TOP -> scrollActiveFeedToTop()
            IslandGestureAction.OPEN_APP -> {
                val pkg = IslandStateBus.state.value.activePackageName
                if (pkg.isNotBlank()) launchPackage(pkg)
            }
            IslandGestureAction.LOCK_SCREEN -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
                }
            }
            IslandGestureAction.NONE -> Unit
        }
    }

    private fun handleConfiguredHorizontalSwipe(deltaFraction: Float) {
        val mode = IslandConfig.settings.value.swipeGestureMode
        if (mode == SwipeGestureMode.NONE) return
        val am = audioManager ?: return

        when (mode) {
            SwipeGestureMode.MEDIA_TRACK -> {
                if (deltaFraction > 0.05f) {
                    IslandStateBus.mediaTransport.onNext()
                } else if (deltaFraction < -0.05f) {
                    IslandStateBus.mediaTransport.onPrevious()
                }
            }
            SwipeGestureMode.VOLUME_ONLY -> adjustVolume(am, deltaFraction)
            SwipeGestureMode.BRIGHTNESS_ONLY -> adjustBrightness(am, deltaFraction)
            SwipeGestureMode.SMART_VOL_BRIGHTNESS -> {
                val isAudioActive = IslandStateBus.state.value.media?.isPlaying == true || am.isMusicActive
                if (isAudioActive) adjustVolume(am, deltaFraction) else adjustBrightness(am, deltaFraction)
            }
            SwipeGestureMode.NONE -> Unit
        }
    }

    private fun adjustVolume(am: AudioManager, deltaFraction: Float) {
        val maxVol = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val curVol = am.getStreamVolume(AudioManager.STREAM_MUSIC)
        val targetVol = ((curVol.toFloat() / maxVol + deltaFraction) * maxVol)
            .roundToInt()
            .coerceIn(0, maxVol)
        if (targetVol != curVol) {
            am.setStreamVolume(AudioManager.STREAM_MUSIC, targetVol, 0)
        }
        IslandStateBus.showSwipeHud(isVolume = true, fraction = targetVol.toFloat() / maxVol)
    }

    private fun adjustBrightness(am: AudioManager, deltaFraction: Float) {
        if (Settings.System.canWrite(this)) {
            val curBright = Settings.System.getInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, 128)
            val nextBright = (curBright + (deltaFraction * 255f).roundToInt()).coerceIn(10, 255)
            Settings.System.putInt(contentResolver, Settings.System.SCREEN_BRIGHTNESS, nextBright)
            IslandStateBus.showSwipeHud(isVolume = false, fraction = nextBright / 255f)
        } else {
            adjustVolume(am, deltaFraction)
        }
    }

    private fun scrollActiveFeedToTop() {
        val root = rootInActiveWindow ?: return
        scrollNodeBackward(root, depth = 0)
    }

    private fun scrollNodeBackward(node: AccessibilityNodeInfo?, depth: Int): Boolean {
        if (node == null || depth > 8) return false
        if (node.isScrollable) {
            repeat(3) {
                node.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
            }
            return true
        }
        for (i in 0 until node.childCount) {
            if (scrollNodeBackward(node.getChild(i), depth + 1)) return true
        }
        return false
    }

    private fun toggleTorch() {
        val cm = cameraManager ?: return
        val id = rearTorchCameraId ?: return
        val next = !IslandStateBus.state.value.isTorchOn
        try {
            cm.setTorchMode(id, next)
            IslandStateBus.setTorchState(next)
        } catch (_: Exception) {
        }
    }

    private fun attachOverlayWindow() {
        if (composeView != null) return

        val params = WindowManager.LayoutParams(
            dpToPx(132f),
            dpToPx(48f),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = 0
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }

        val view = ComposeView(this).apply {
            setViewTreeLifecycleOwner(this@IslandOverlayService)
            setViewTreeSavedStateRegistryOwner(this@IslandOverlayService)
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
            setOnApplyWindowInsetsListener { _, insets ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    val rect = insets.displayCutout?.boundingRects?.firstOrNull()
                    if (rect != null && rect.width() > 0 && rect.height() > 0) {
                        val density = resources.displayMetrics.density
                        val screenCenterPx = resources.displayMetrics.widthPixels / 2f
                        val offsetXDp = (rect.exactCenterX() - screenCenterPx) / density
                        val widthDp = rect.width() / density
                        val heightDp = rect.height() / density
                        IslandStateBus.updateDetectedCutout(
                            DetectedCutoutDp(
                                centerOffsetXDp = offsetXDp,
                                widthDp = widthDp,
                                heightDp = heightDp
                            )
                        )
                    }
                }
                insets
            }
            setContent {
                DynamicIslandOverlay(
                    onExpandMediaApp = { pkg -> launchPackage(pkg) },
                    onLockScreen = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
                        }
                    },
                    onTakeScreenshot = {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                            performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
                        }
                    },
                    onToggleTorch = { toggleTorch() },
                    onOpenUpiScanner = { launchUpiScanner() },
                    onOpenSongSearch = { launchSongSearch() },
                    onOpenDataSettings = {
                        try {
                            startActivity(
                                Intent(Settings.ACTION_WIRELESS_SETTINGS).apply {
                                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                }
                            )
                        } catch (_: Exception) {
                        }
                    },
                    onExecuteGestureAction = { act -> executeConfiguredAction(act) },
                    onSmartHorizontalSwipe = { delta -> handleConfiguredHorizontalSwipe(delta) },
                    onScrollToTop = { scrollActiveFeedToTop() }
                )
            }
        }

        layoutParams = params
        composeView = view
        try {
            windowManager.addView(view, params)
            view.requestApplyInsets()
        } catch (_: Exception) {
        }
    }

    private fun observeWindowBounds() {
        windowJob?.cancel()
        windowJob = serviceScope.launch {
            combine(IslandConfig.settings, IslandStateBus.state) { cfg, st -> cfg to st }
                .collect { (cfg, st) ->
                    val view = composeView ?: return@collect
                    val params = layoutParams ?: return@collect

                    val showGamerBadge = st.isLandscape && cfg.gamerHudInLandscape && !st.isFullscreenImmersive
                    val hiddenByEnv = (st.isLandscape && !cfg.gamerHudInLandscape) ||
                        (cfg.autoHideInFullscreen && st.isFullscreenImmersive && !showGamerBadge)
                    val shouldHide = !cfg.enabled || hiddenByEnv
                    val miniCount = if (!st.isExpanded) st.secondarySlots.size else 0

                    val targetWidthDp: Float
                    val targetHeightDp: Float

                    when {
                        shouldHide -> {
                            targetWidthDp = 1f
                            targetHeightDp = 1f
                        }
                        showGamerBadge -> {
                            targetWidthDp = 176f
                            targetHeightDp = 36f
                        }
                        st.isExpanded -> {
                            targetWidthDp = 356f
                            targetHeightDp = 216f
                        }
                        st.hasActiveContent -> {
                            val shrunkMainDp = when (miniCount) {
                                0 -> cfg.compactPillWidthDp
                                1 -> (cfg.compactPillWidthDp * 0.78f).coerceAtLeast(148f)
                                2 -> (cfg.compactPillWidthDp * 0.64f).coerceAtLeast(124f)
                                3 -> (cfg.compactPillWidthDp * 0.54f).coerceAtLeast(106f)
                                else -> 92f
                            }
                            val miniClusterDp = miniCount * (32f + 4f)
                            targetWidthDp = (shrunkMainDp + miniClusterDp + 24f).coerceAtMost(356f)
                            targetHeightDp = cfg.compactPillHeightDp + cfg.activeTopDropDp + 20f
                        }
                        cfg.idleStyle == IslandIdleStyle.CAMERA_ATTACHED -> {
                            targetWidthDp = cfg.cameraCollarWidthDp + (cfg.earCurveRadiusDp * 2f) + 32f
                            targetHeightDp = cfg.cameraCollarHeightDp + 14f
                        }
                        else -> {
                            targetWidthDp = cfg.cameraCollarWidthDp + 32f
                            targetHeightDp = cfg.cameraCollarHeightDp + 18f
                        }
                    }

                    val newW = dpToPx(targetWidthDp)
                    val newH = dpToPx(targetHeightDp)
                    val newX = dpToPx(cfg.offsetXDp)
                    val newY = dpToPx(cfg.offsetYDp)

                    val isShrinking = newW < params.width || newH < params.height
                    shrinkDelayJob?.cancel()

                    if (isShrinking && !shouldHide) {
                        shrinkDelayJob = serviceScope.launch {
                            delay(340L)
                            applyWindowParams(view, params, newW, newH, newX, newY)
                        }
                    } else {
                        applyWindowParams(view, params, newW, newH, newX, newY)
                    }
                }
        }
    }

    private fun applyWindowParams(
        view: ComposeView,
        params: WindowManager.LayoutParams,
        newW: Int,
        newH: Int,
        newX: Int,
        newY: Int
    ) {
        if (params.width != newW || params.height != newH || params.x != newX || params.y != newY) {
            params.width = newW
            params.height = newH
            params.x = newX
            params.y = newY
            try {
                windowManager.updateViewLayout(view, params)
            } catch (_: Exception) {
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString()
            IslandStateBus.onForegroundAppChanged(this, pkg)
            checkFullscreenWindow()
        }
    }

    private fun checkFullscreenWindow() {
        val screenH = resources.displayMetrics.heightPixels
        val isFullscreen = windows?.any { win ->
            val bounds = android.graphics.Rect()
            win.getBoundsInScreen(bounds)
            win.isFocused && bounds.top == 0 && bounds.bottom >= screenH &&
                win.type == android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION
        } == true

        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        IslandStateBus.updateEnvironment(isLandscape = isLandscape, isFullscreen = isFullscreen)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val isLandscape = newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
        IslandStateBus.updateEnvironment(
            isLandscape = isLandscape,
            isFullscreen = IslandStateBus.state.value.isFullscreenImmersive
        )
    }

    private fun registerDeviceReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction("android.bluetooth.device.action.BATTERY_LEVEL_CHANGED")
        }
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(deviceActivityReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(deviceActivityReceiver, filter)
            }
        } catch (_: Exception) {
        }
    }

    private fun registerAudioWatcher() {
        try {
            audioManager?.registerAudioPlaybackCallback(audioPlaybackCallback, mainHandler)
            audioManager?.registerAudioRecordingCallback(audioRecordingCallback, mainHandler)
        } catch (_: Exception) {
        }
    }

    private fun registerCallWatcher() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_PHONE_STATE)
            != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }

        val cb = object : TelephonyCallback(), TelephonyCallback.CallStateListener {
            override fun onCallStateChanged(state: Int) {
                when (state) {
                    TelephonyManager.CALL_STATE_RINGING -> {
                        IslandStateBus.updateCall(
                            CallActivity(
                                phase = CallPhase.RINGING,
                                callerName = "Incoming Call",
                                packageName = "com.samsung.android.dialer",
                                isVoip = false
                            )
                        )
                    }
                    TelephonyManager.CALL_STATE_OFFHOOK -> {
                        val existing = IslandStateBus.state.value.call
                        IslandStateBus.updateCall(
                            CallActivity(
                                phase = CallPhase.ACTIVE,
                                callerName = existing.callerName.ifEmpty { "On Call" },
                                packageName = "com.samsung.android.dialer",
                                connectedAtElapsedMs = System.currentTimeMillis(),
                                isVoip = false
                            )
                        )
                    }
                    TelephonyManager.CALL_STATE_IDLE -> {
                        if (!IslandStateBus.state.value.call.isVoip) {
                            IslandStateBus.updateCall(CallActivity(phase = CallPhase.NONE))
                        }
                    }
                }
            }
        }
        telephonyCallback = cb
        try {
            telephonyManager?.registerTelephonyCallback(mainExecutor, cb)
        } catch (_: Exception) {
        }
    }

    private fun launchUpiScanner() {
        val upiApps = listOf(
            "com.google.android.apps.nbu.paisa.user",
            "com.phonepe.app",
            "net.one97.paytm",
            "in.org.npci.upiapp"
        )
        for (pkg in upiApps) {
            val intent = packageManager.getLaunchIntentForPackage(pkg)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
                return
            }
        }
        try {
            startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse("upi://pay")).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        } catch (_: Exception) {
        }
    }

    private fun launchSongSearch() {
        val currentMedia = IslandStateBus.state.value.media
        if (currentMedia != null && currentMedia.title.isNotBlank()) {
            IslandConfig.saveTrack(
                title = currentMedia.title,
                artist = currentMedia.artist,
                sourceApp = currentMedia.packageName
            )
            IslandStateBus.triggerDeviceEvent(
                title = "Track Saved",
                subtitle = currentMedia.title.take(18),
                accentColor = Color(0xFFEC4899)
            )
            return
        }
        try {
            startActivity(
                Intent("com.google.android.googlequicksearchbox.MUSIC_SEARCH").apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            )
        } catch (_: Exception) {
            launchPackage("com.google.android.googlequicksearchbox")
        }
    }

    private fun readBatteryPercent(): Int {
        val bm = getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        return bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100) ?: 0
    }

    private fun readBatteryTempCelsius(): Float {
        val batteryIntent = registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val tenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 340) ?: 340
        return tenths / 10f
    }

    private fun launchPackage(pkg: String) {
        if (pkg.isBlank()) return
        try {
            val launchIntent = packageManager.getLaunchIntentForPackage(pkg)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            if (launchIntent != null) {
                startActivity(launchIntent)
            }
        } catch (_: Exception) {
        }
    }

    override fun onInterrupt() {
        IslandStateBus.setExpanded(false)
    }

    override fun onDestroy() {
        windowJob?.cancel()
        shrinkDelayJob?.cancel()
        telemetryJob?.cancel()
        serviceScope.cancel()
        releaseVisualizer()
        try {
            sensorManager?.unregisterListener(this)
            cameraManager?.unregisterTorchCallback(torchCallback)
            cameraManager?.unregisterAvailabilityCallback(cameraAvailabilityCallback)
            unregisterReceiver(deviceActivityReceiver)
            audioManager?.unregisterAudioPlaybackCallback(audioPlaybackCallback)
            audioManager?.unregisterAudioRecordingCallback(audioRecordingCallback)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                telephonyCallback?.let { telephonyManager?.unregisterTelephonyCallback(it) }
            }
            composeView?.let { windowManager.removeView(it) }
        } catch (_: Exception) {
        }
        composeView = null
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        super.onDestroy()
    }

    private fun dpToPx(dp: Float): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, resources.displayMetrics).roundToInt()
}
