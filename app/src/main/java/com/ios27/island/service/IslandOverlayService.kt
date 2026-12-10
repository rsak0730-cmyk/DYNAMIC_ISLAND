package com.ios27.island.service

import android.accessibilityservice.AccessibilityService
import android.bluetooth.BluetoothDevice
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.PixelFormat
import android.graphics.drawable.BitmapDrawable
import com.ios27.island.IslandApplication
import com.ios27.island.hardware.SystemTorchMonitor
import com.ios27.island.stash.IslandDragController
import com.ios27.island.stash.IslandStashRepository
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.BatteryManager
import android.os.SystemClock
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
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
import com.ios27.island.data.IslandConfig
import com.ios27.island.data.IslandConfigStore
import com.ios27.island.data.IslandGestureAction
import com.ios27.island.data.IslandMode
import com.ios27.island.data.IslandStateBus
import com.ios27.island.data.LiveActivityItem
import com.ios27.island.data.ChargingPhase
import com.ios27.island.data.ForegroundAppInfo
import com.ios27.island.ui.island.DynamicIslandOverlay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class IslandOverlayService : AccessibilityService() {

    private lateinit var windowManager: WindowManager
    private var overlayView: ComposeView? = null
    private var overlayAttached = false
    private var serviceConnected = false
    private var dragController: IslandDragController? = null
    private var layoutParams: WindowManager.LayoutParams? = null
    private val lifecycleOwner = OverlayLifecycleOwner()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var torchMonitor: SystemTorchMonitor? = null
    private var torchStateJob: kotlinx.coroutines.Job? = null
    private var lastChargingState: Boolean? = null
    private var lastPersistentChargeKey: String? = null
    @Volatile private var lastForegroundPackage: String? = null
    @Volatile private var lastObservedAppPackage: String? = null
    private var foregroundIconJob: kotlinx.coroutines.Job? = null
    private var audioManager: AudioManager? = null
    private var audioPlaybackDebounceJob: kotlinx.coroutines.Job? = null
    private lateinit var telemetryMonitor: DeviceTelemetryMonitor
    private var telemetryJob: kotlinx.coroutines.Job? = null

    private val audioPlaybackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>) {
            val hasMediaUsage = configs.any { config ->
                val usage = runCatching { config.audioAttributes.usage }.getOrDefault(-1)
                usage == AudioAttributes.USAGE_MEDIA || usage == AudioAttributes.USAGE_GAME
            }
            audioPlaybackDebounceJob?.cancel()
            audioPlaybackDebounceJob = serviceScope.launch {
                delay(120L)
                publishAudioFallback(hasMediaUsage && audioManager?.isMusicActive == true)
            }
        }
    }

    private val systemEventReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val cfg = IslandConfigStore.config.value
            when (intent?.action) {
                Intent.ACTION_BATTERY_CHANGED -> {
                    if (!cfg.enableBatteryModule) return
                    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                    val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                        status == BatteryManager.BATTERY_STATUS_FULL
                    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
                    val pct = if (level >= 0 && scale > 0) (level * 100 / scale) else 0

                    if (lastChargingState != null && isCharging != lastChargingState && isCharging) {
                        if (IslandConfigStore.config.value.soundEffectsEnabled && IslandConfigStore.config.value.soundOnCharging) playIslandSound()
                        IslandStateBus.upsertActivity(
                            LiveActivityItem.SystemAlert(
                                id = "sys_battery",
                                category = "battery",
                                title = if (pct >= 100) "Fully Charged" else "Charging",
                                detail = "$pct%",
                                percent = pct,
                                accentHex = 0xFF34D399,
                                expiresAt = temporaryExpiry(cfg, 3800L)
                            )
                        )
                    } else if (lastChargingState == true && !isCharging) {
                        if (IslandConfigStore.config.value.soundEffectsEnabled && IslandConfigStore.config.value.soundOnCharging) playIslandSound()
                        IslandStateBus.upsertActivity(
                            LiveActivityItem.SystemAlert(
                                id = "sys_battery",
                                category = "battery",
                                title = "Charger Disconnected",
                                detail = "$pct% battery",
                                percent = pct,
                                accentHex = 0xFF60A5FA,
                                expiresAt = temporaryExpiry(cfg, 2600L)
                            )
                        )
                    } else if (!isCharging && pct in 1..15 && lastChargingState == null) {
                        IslandStateBus.upsertActivity(
                            LiveActivityItem.SystemAlert(
                                id = "sys_battery_low",
                                category = "battery",
                                title = "Low Battery",
                                detail = "$pct% remaining",
                                percent = pct,
                                accentHex = 0xFFFB7185,
                                expiresAt = temporaryExpiry(cfg, 4000L)
                            )
                        )
                    }
                    lastChargingState = isCharging
                }

                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    if (!cfg.enableBluetoothModule) return
                    val deviceName = runCatching {
                        @Suppress("DEPRECATION")
                        val dev = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                        dev?.name ?: "Bluetooth Audio"
                    }.getOrDefault("Bluetooth Connected")
                    IslandStateBus.upsertActivity(
                        LiveActivityItem.SystemAlert(
                            id = "sys_bt",
                            category = "bluetooth",
                            title = deviceName,
                            detail = "Connected",
                            accentHex = 0xFF60A5FA,
                            expiresAt = temporaryExpiry(cfg, 3600L)
                        )
                    )
                }

                AudioManager.RINGER_MODE_CHANGED_ACTION -> {
                    if (!cfg.enableRingerModule) return
                    val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                    val (title, color) = when (am.ringerMode) {
                        AudioManager.RINGER_MODE_SILENT -> "Silent Mode" to 0xFFFB7185
                        AudioManager.RINGER_MODE_VIBRATE -> "Vibrate Only" to 0xFFFBBF24
                        else -> "Ring Mode" to 0xFF34D399
                    }
                    IslandStateBus.upsertActivity(
                        LiveActivityItem.SystemAlert(
                            id = "sys_ringer",
                            category = "ringer",
                            title = title,
                            detail = "Sound Profile",
                            accentHex = color,
                            expiresAt = temporaryExpiry(cfg, 2600L)
                        )
                    )
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        if (serviceConnected) {
            attachOverlayWindow()
            return
        }
        try {
            IslandConfigStore.init(applicationContext)
            windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            lifecycleOwner.onCreate()
            lifecycleOwner.onResume()
            wireActionCallbacks()
            serviceConnected = true

            // Attach the core pill before optional sensors and receivers. Optional permission or
            // hardware failures must not prevent the accessibility overlay from appearing.
            attachOverlayWindow()
            runCatching {
                torchMonitor = SystemTorchMonitor(applicationContext)
                torchStateJob = serviceScope.launch {
                    torchMonitor?.enabled?.collect { IslandStateBus.setTorchState(it) }
                }
            }.onFailure { Log.w(TAG, "Torch monitor unavailable", it) }
            runCatching {
                telemetryMonitor = DeviceTelemetryMonitor(applicationContext)
                telemetryMonitor.start()
                telemetryJob = serviceScope.launch {
                    telemetryMonitor.state.collect { telemetry ->
                        IslandStateBus.setDeviceTelemetry(telemetry)
                        val cfg = IslandConfigStore.config.value
                        val chargeKey = if (cfg.enableBatteryModule && cfg.alwaysShowChargingPill && telemetry.isCharging) {
                            "${telemetry.batteryPercent}:${telemetry.chargingPhase}"
                        } else null
                        if (chargeKey != lastPersistentChargeKey) {
                            lastPersistentChargeKey = chargeKey
                            if (chargeKey != null) {
                                IslandStateBus.upsertActivity(
                                    LiveActivityItem.SystemAlert(
                                        id = "sys_charging_persistent",
                                        category = "battery",
                                        title = if (telemetry.chargingPhase == ChargingPhase.FULL) "Fully Charged" else "Charging",
                                        detail = "${telemetry.batteryPercent}%",
                                        percent = telemetry.batteryPercent,
                                        accentHex = 0xFF34D399,
                                        expiresAt = Long.MAX_VALUE
                                    ),
                                    autoShowCompact = true
                                )
                            } else {
                                IslandStateBus.removeActivity("sys_charging_persistent")
                            }
                        }
                    }
                }
            }.onFailure { Log.w(TAG, "Device telemetry unavailable", it) }
            runCatching { registerSystemReceivers() }
                .onFailure { Log.w(TAG, "System event receiver unavailable", it) }
            runCatching { startPlaybackObserver() }
                .onFailure { Log.w(TAG, "Playback observer unavailable", it) }
            observeConfigAndTimers()
        } catch (error: Exception) {
            serviceConnected = false
            IslandApplication.recordFailure(applicationContext, "accessibility-service-init", error)
            Log.e(TAG, "Unable to initialize Dynamic Island accessibility service", error)
        }
    }

    private fun attachOverlayWindow() {
        if (overlayAttached || overlayView?.isAttachedToWindow == true) {
            overlayAttached = true
            return
        }
        var candidate: ComposeView? = null
        try {
            val density = resources.displayMetrics.density
            val cfg = IslandConfigStore.config.value
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                    WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
                x = ((cfg.offsetX + cfg.cameraCutoutOffsetXDp) * density).toInt()
                y = ((cfg.offsetY + cfg.cameraCutoutOffsetYDp) * density).toInt()
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
                } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
            }
            val view = ComposeView(this).apply {
                setBackgroundColor(android.graphics.Color.TRANSPARENT)
                clipChildren = false
                clipToPadding = false
                setViewTreeLifecycleOwner(lifecycleOwner)
                setViewTreeViewModelStoreOwner(lifecycleOwner)
                setViewTreeSavedStateRegistryOwner(lifecycleOwner)
                setContent { DynamicIslandOverlay() }
            }
            candidate = view
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                view.setOnApplyWindowInsetsListener { _, insets ->
                    val current = IslandConfigStore.config.value
                    val cutout = if (current.autoFitCameraCutout) insets.displayCutout?.boundingRects?.firstOrNull() else null
                    if (cutout != null && cutout.width() > 0 && cutout.height() > 0) {
                        val screenWidthDp = resources.displayMetrics.widthPixels / density
                        val cutoutCenterOffsetDp = cutout.exactCenterX() / density - screenWidthDp / 2f
                        // offsetY defaults to 6dp; cancel that base so the cutout collar starts at the display cutout itself.
                        val cutoutTopOffsetDp = cutout.top / density - 6f
                        val cutoutWidthDp = (cutout.width() / density).coerceIn(18f, 72f)
                        val cutoutHeightDp = (cutout.height() / density).coerceIn(6f, 36f)
                        if (kotlin.math.abs(current.cameraCutoutOffsetXDp - cutoutCenterOffsetDp) > 0.5f ||
                            kotlin.math.abs(current.cameraCutoutOffsetYDp - cutoutTopOffsetDp) > 0.5f ||
                            kotlin.math.abs(current.cameraCutoutWidthDp - cutoutWidthDp) > 0.5f ||
                            kotlin.math.abs(current.cameraCutoutHeightDp - cutoutHeightDp) > 0.5f
                        ) {
                            IslandConfigStore.update(applicationContext) {
                                it.copy(
                                    cameraCutoutOffsetXDp = cutoutCenterOffsetDp,
                                    cameraCutoutOffsetYDp = cutoutTopOffsetDp,
                                    cameraCutoutWidthDp = cutoutWidthDp,
                                    cameraCutoutHeightDp = cutoutHeightDp
                                )
                            }
                        }
                        params.x = ((current.offsetX + cutoutCenterOffsetDp) * density).toInt()
                        params.y = ((current.offsetY + cutoutTopOffsetDp) * density).toInt()
                        if (view.isAttachedToWindow) runCatching { windowManager.updateViewLayout(view, params) }
                    }
                    insets
                }
                view.requestApplyInsets()
            }
            val controller = IslandDragController(IslandStashRepository.get(applicationContext), serviceScope)
            controller.attach(view)
            windowManager.addView(view, params)
            layoutParams = params
            dragController = controller
            overlayView = view
            IslandStateBus.onStartStashDrag = { id -> controller.startDragOut(id) }
            overlayAttached = true
        } catch (error: Exception) {
            candidate?.let { view ->
                if (view.isAttachedToWindow) runCatching { windowManager.removeView(view) }
                runCatching { view.disposeComposition() }
            }
            overlayAttached = false
            overlayView = null
            IslandStateBus.onStartStashDrag = null
            dragController = null
            IslandApplication.recordFailure(applicationContext, "accessibility-overlay-attach", error)
            Log.e(TAG, "Unable to attach Dynamic Island accessibility overlay; check that the accessibility service is enabled", error)
        }
    }

    private fun observeConfigAndTimers() {
        serviceScope.launch {
            IslandConfigStore.config.collect { cfg ->
                updateWindowPosition(cfg)
                if (cfg.autoFitCameraCutout) overlayView?.requestApplyInsets()
                updateSmartVisibility(cfg)
                if (!cfg.enableForegroundAppIndicator) {
                    IslandStateBus.setForegroundApp(null)
                    lastForegroundPackage = null
                }
                if (!cfg.enableMediaModule) IslandStateBus.removeActivity("media_fallback")
                else if (audioManager != null) audioPlaybackCallback.onPlaybackConfigChanged(audioManager?.activePlaybackConfigurations?.toMutableList() ?: mutableListOf())
            }
        }
        serviceScope.launch {
            while (isActive) {
                IslandStateBus.pruneExpiredAlerts()
                val cfg = IslandConfigStore.config.value
                val state = IslandStateBus.state.value
                val nowElapsed = SystemClock.elapsedRealtime()
                val autoPopExpired = state.autoCollapseAtElapsedMillis > 0L &&
                    nowElapsed >= state.autoCollapseAtElapsedMillis
                val userExpandExpired = state.autoCollapseAtElapsedMillis == 0L &&
                    cfg.autoCollapseSeconds > 0f && state.expandedAtMillis > 0L &&
                    nowElapsed - state.expandedAtMillis >= (cfg.autoCollapseSeconds * 1000).toLong()
                if (state.mode == IslandMode.EXPANDED && (autoPopExpired || userExpandExpired)) {
                    IslandStateBus.setMode(IslandMode.COMPACT)
                }
                delay(250L)
            }
        }
    }

    private fun updateSmartVisibility(
        cfg: IslandConfig,
        orientation: Int = resources.configuration.orientation
    ) {
        val shouldHide = IslandVisibilityPolicy.shouldHide(
            autoHideOnBankingApps = cfg.autoHideOnBankingApps,
            autoHideInLandscape = cfg.autoHideInLandscape,
            foregroundPackage = lastObservedAppPackage,
            isLandscape = orientation == Configuration.ORIENTATION_LANDSCAPE
        )
        IslandStateBus.setSmartHidden(shouldHide)
    }

    private fun updateWindowPosition(cfg: IslandConfig) {
        val view = overlayView ?: return
        val params = layoutParams ?: return
        val density = resources.displayMetrics.density
        params.x = ((cfg.offsetX + cfg.cameraCutoutOffsetXDp) * density).toInt()
        params.y = ((cfg.offsetY + cfg.cameraCutoutOffsetYDp) * density).toInt()
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun wireActionCallbacks() {
        IslandStateBus.onIslandModeChanged = { oldMode, newMode ->
            val cfg = IslandConfigStore.config.value
            val opened = newMode == IslandMode.EXPANDED && oldMode != IslandMode.EXPANDED
            val closed = oldMode == IslandMode.EXPANDED && newMode != IslandMode.EXPANDED
            if (cfg.soundEffectsEnabled && cfg.soundOnOpenClose && (opened || closed)) playIslandSound()
        }
        IslandStateBus.onExecuteGesture = { action ->
            when (action) {
                IslandGestureAction.EXPAND_ISLAND -> {
                    val cur = IslandStateBus.state.value
                    IslandStateBus.setMode(
                        if (cur.mode == IslandMode.EXPANDED) IslandMode.COMPACT else IslandMode.EXPANDED
                    )
                }
                IslandGestureAction.COLLAPSE_ISLAND -> {
                    val cur = IslandStateBus.state.value
                    IslandStateBus.setMode(if (cur.activities.isEmpty()) IslandMode.IDLE else IslandMode.COMPACT)
                }
                IslandGestureAction.OPEN_APP -> openActiveActivityApp()
                IslandGestureAction.FLIP_CLOCK_GLANCE -> IslandStateBus.toggleClockGlance()
                IslandGestureAction.MEDIA_VOLUME -> runCatching {
                    (getSystemService(Context.AUDIO_SERVICE) as AudioManager)
                        .adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_RAISE, AudioManager.FLAG_SHOW_UI)
                }
                IslandGestureAction.NEXT_PREV_TRACK -> IslandStateBus.onMediaNext?.invoke()
                IslandGestureAction.SCROLL_FEED_TOP -> rootInActiveWindow?.performAction(AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)
                IslandGestureAction.TOGGLE_FLASHLIGHT -> toggleFlashlight()
                IslandGestureAction.TAKE_SCREENSHOT -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        Handler(Looper.getMainLooper()).postDelayed({
                            performGlobalAction(GLOBAL_ACTION_TAKE_SCREENSHOT)
                        }, 180L)
                    }
                }
                IslandGestureAction.LOCK_SCREEN -> {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                        performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN)
                    }
                }
                IslandGestureAction.TOGGLE_PLAY_PAUSE -> IslandStateBus.onMediaPlayPause?.invoke()
                IslandGestureAction.NONE -> Unit
            }
        }

        IslandStateBus.onLaunchPackage = { pkg ->
            runCatching {
                val launch = packageManager.getLaunchIntentForPackage(pkg)?.apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                if (launch != null) {
                    startActivity(launch)
                    IslandStateBus.setMode(IslandMode.COMPACT)
                }
            }
        }
    }

    private fun openActiveActivityApp() {
        val primary = IslandStateBus.state.value.primaryActivity
        val pkg = when (primary) {
            is LiveActivityItem.Media -> primary.packageName
            is LiveActivityItem.NotificationBanner -> primary.packageName
            is LiveActivityItem.ProgressTask -> primary.packageName
            is LiveActivityItem.DeliveryTracker -> primary.packageName
            is LiveActivityItem.OtpCode -> primary.packageName
            is LiveActivityItem.SportsScore -> primary.packageName
            else -> null
        }
        pkg?.let { IslandStateBus.onLaunchPackage?.invoke(it) }
    }

    private fun toggleFlashlight() {
        val monitor = torchMonitor ?: return
        val requestedState = !monitor.enabled.value
        monitor.setEnabled(requestedState).onSuccess {
            IslandStateBus.upsertActivity(
                LiveActivityItem.SystemAlert(
                    id = "sys_torch",
                    category = "flashlight",
                    title = if (requestedState) "Flashlight On" else "Flashlight Off",
                    detail = "Action Notch",
                    accentHex = if (requestedState) 0xFFFBBF24 else 0xFF94A3B8,
                    expiresAt = temporaryExpiry(IslandConfigStore.config.value, 2400L)
                )
            )
        }
    }

    private fun temporaryExpiry(cfg: IslandConfig, fallbackMs: Long): Long {
        val duration = if (cfg.autoCollapseSeconds > 0f) (cfg.autoCollapseSeconds * 1000).toLong() else fallbackMs
        return System.currentTimeMillis() + duration
    }

    private fun startPlaybackObserver() {
        runCatching {
            val manager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            audioManager = manager
            manager.registerAudioPlaybackCallback(audioPlaybackCallback, Handler(Looper.getMainLooper()))
            audioPlaybackCallback.onPlaybackConfigChanged(manager.activePlaybackConfigurations.toMutableList())
        }
    }

    private fun isMusicPlaybackActive(): Boolean = runCatching {
        val manager = audioManager ?: return false
        manager.isMusicActive && manager.activePlaybackConfigurations.isNotEmpty()
    }.getOrDefault(false)

    private fun publishAudioFallback(isPlaying: Boolean) {
        if (!IslandConfigStore.config.value.enableMediaModule || !isPlaying) {
            IslandStateBus.removeActivity("media_fallback")
            return
        }
        serviceScope.launch {
            // Ignore short system/UI sounds; retain only playback that remains active.
            delay(700L)
            val stillPlaying = isMusicPlaybackActive()
            if (!stillPlaying || !IslandConfigStore.config.value.enableMediaModule) return@launch
            val hasMetadataPlayback = IslandStateBus.state.value.activities
                .filterIsInstance<LiveActivityItem.Media>()
                .any { it.isPlaying }
            if (!hasMetadataPlayback) {
                IslandStateBus.upsertActivity(
                    LiveActivityItem.AudioIndicator(packageName = ""),
                    autoShowCompact = true
                )
            }
        }
    }

    private fun playIslandSound() {
        runCatching { (getSystemService(Context.AUDIO_SERVICE) as AudioManager).playSoundEffect(AudioManager.FX_KEY_CLICK) }
    }

    private fun registerSystemReceivers() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(systemEventReceiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            @Suppress("UnspecifiedRegisterReceiverFlag")
            registerReceiver(systemEventReceiver, filter)
        }
    }

    private fun isTransientSystemPackage(pkg: String): Boolean {
        if (pkg == packageName || pkg == "com.android.systemui") return true
        val imePackage = Settings.Secure.getString(contentResolver, Settings.Secure.DEFAULT_INPUT_METHOD)
            ?.substringBefore('/')
        return !imePackage.isNullOrBlank() && pkg == imePackage
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString().orEmpty()
            if (pkg.isNotBlank() && !isTransientSystemPackage(pkg)) {
                lastObservedAppPackage = pkg
            }
            val config = IslandConfigStore.config.value
            if (pkg.isNotBlank() && !isTransientSystemPackage(pkg) && pkg != lastForegroundPackage) {
                lastForegroundPackage = pkg
                if (config.enableForegroundAppIndicator && ::telemetryMonitor.isInitialized) telemetryMonitor.updateForegroundPackage(pkg)
                foregroundIconJob?.cancel()
                foregroundIconJob = serviceScope.launch(Dispatchers.IO) {
                    val app = runCatching {
                        val home = packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
                            ?.activityInfo?.packageName
                        val appInfo = packageManager.getApplicationInfo(pkg, 0)
                        val label = if (pkg == home) "Home" else packageManager.getApplicationLabel(appInfo).toString()
                        val drawable = packageManager.getApplicationIcon(appInfo)
                        val bitmap = if (drawable is BitmapDrawable && drawable.bitmap != null) {
                            drawable.bitmap
                        } else Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).also { bitmap ->
                            val canvas = Canvas(bitmap)
                            drawable.setBounds(0, 0, canvas.width, canvas.height)
                            drawable.draw(canvas)
                        }
                        ForegroundAppInfo(label, pkg, bitmap)
                    }.getOrNull()
                    // PackageManager lookups can finish out of order when users switch apps
                    // rapidly. Never publish an icon that belongs to a stale window event.
                    if (pkg == lastForegroundPackage) {
                        if (IslandConfigStore.config.value.enableForegroundAppIndicator) {
                            IslandStateBus.setForegroundApp(app)
                        }
                        if (app != null) {
                            IslandStateBus.upsertActivity(
                                LiveActivityItem.SystemAlert(
                                    id = "app_spark_${SystemClock.elapsedRealtime()}",
                                    category = "app",
                                    title = app.label,
                                    detail = "Opened",
                                    accentHex = 0xFF38BDF8,
                                    expiresAt = System.currentTimeMillis() + 1_000L
                                ),
                                autoShowCompact = true
                            )
                        }
                        if (app == null) lastForegroundPackage = null // Retry if PackageManager temporarily failed.
                    }
                }
            }
            updateSmartVisibility(IslandConfigStore.config.value)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        updateSmartVisibility(IslandConfigStore.config.value, newConfig.orientation)
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        runCatching { unregisterReceiver(systemEventReceiver) }
        runCatching { audioManager?.unregisterAudioPlaybackCallback(audioPlaybackCallback) }
        audioPlaybackDebounceJob?.cancel()
        audioPlaybackDebounceJob = null
        audioManager = null
        torchStateJob?.cancel()
        torchStateJob = null
        torchMonitor?.close()
        torchMonitor = null
        telemetryJob?.cancel()
        telemetryJob = null
        if (::telemetryMonitor.isInitialized) telemetryMonitor.stop()
        overlayView?.let { runCatching { windowManager.removeView(it) } }
        overlayView = null
        overlayAttached = false
        serviceConnected = false
        lifecycleOwner.onDestroy()
        serviceScope.cancel()
        IslandStateBus.onIslandModeChanged = null
        IslandStateBus.onStartStashDrag = null
        dragController = null
        super.onDestroy()
    }

    private companion object {
        const val TAG = "IslandOverlayService"
    }
}

private class OverlayLifecycleOwner : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    private var storeCleared = false

    fun onCreate() {
        if (lifecycleRegistry.currentState != Lifecycle.State.INITIALIZED) return
        savedStateController.performAttach()
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    fun onResume() {
        if (lifecycleRegistry.currentState == Lifecycle.State.INITIALIZED ||
            lifecycleRegistry.currentState == Lifecycle.State.DESTROYED
        ) return
        if (lifecycleRegistry.currentState == Lifecycle.State.CREATED) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        }
        if (lifecycleRegistry.currentState == Lifecycle.State.STARTED) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
        }
    }

    fun onDestroy() {
        when (lifecycleRegistry.currentState) {
            Lifecycle.State.RESUMED -> lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
            else -> Unit
        }
        if (lifecycleRegistry.currentState == Lifecycle.State.STARTED) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        }
        if (lifecycleRegistry.currentState != Lifecycle.State.DESTROYED &&
            lifecycleRegistry.currentState != Lifecycle.State.INITIALIZED
        ) {
            lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        }
        if (!storeCleared) {
            storeCleared = true
            store.clear()
        }
    }
}
