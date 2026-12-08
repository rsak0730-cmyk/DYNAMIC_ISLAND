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
import com.ios27.island.hardware.SystemTorchMonitor
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.BatteryManager
import android.os.SystemClock
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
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
import com.ios27.island.data.IslandConfig
import com.ios27.island.data.IslandConfigStore
import com.ios27.island.data.IslandGestureAction
import com.ios27.island.data.IslandMode
import com.ios27.island.data.IslandStateBus
import com.ios27.island.data.LiveActivityItem
import com.ios27.island.data.QuickAppShortcut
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
    private var layoutParams: WindowManager.LayoutParams? = null
    private val lifecycleOwner = OverlayLifecycleOwner()
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var torchMonitor: SystemTorchMonitor? = null
    private var torchStateJob: kotlinx.coroutines.Job? = null
    private var lastChargingState: Boolean? = null
    private var lastForegroundPackage: String? = null
    private var audioManager: AudioManager? = null
    private lateinit var telemetryMonitor: DeviceTelemetryMonitor
    private var telemetryJob: kotlinx.coroutines.Job? = null

    private val audioPlaybackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>) {
            publishAudioFallback(configs.isNotEmpty())
        }
    }

    private val bankingPackages = setOf(
        "com.google.android.apps.nbu.paisa.user", // Google Pay
        "com.phonepe.app",                        // PhonePe
        "net.one97.paytm",                        // Paytm
        "com.sbi.lotusintouch",                   // YONO SBI
        "in.org.npci.upiapp",                     // BHIM
        "com.csam.icici.bank.imobile",            // iMobile
        "com.snapwork.hdfc"                       // HDFC Bank
    )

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
        IslandConfigStore.init(applicationContext)
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager

        lifecycleOwner.onCreate()
        lifecycleOwner.onResume()

        wireActionCallbacks()
        torchMonitor = SystemTorchMonitor(applicationContext)
        torchStateJob = serviceScope.launch {
            torchMonitor?.enabled?.collect { IslandStateBus.setTorchState(it) }
        }
        telemetryMonitor = DeviceTelemetryMonitor(applicationContext)
        telemetryMonitor.start()
        telemetryJob = serviceScope.launch {
            telemetryMonitor.state.collect { IslandStateBus.setDeviceTelemetry(it) }
        }
        loadQuickLauncherApps()
        registerSystemReceivers()
        startPlaybackObserver()
        attachOverlayWindow()
        observeConfigAndTimers()
    }

    private fun attachOverlayWindow() {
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
            x = (cfg.offsetX * density).toInt()
            y = (cfg.offsetY * density).toInt()
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        layoutParams = params

        val view = ComposeView(this).apply {
            setBackgroundColor(android.graphics.Color.TRANSPARENT)
            clipChildren = false
            clipToPadding = false
            setViewTreeLifecycleOwner(lifecycleOwner)
            setViewTreeViewModelStoreOwner(lifecycleOwner)
            setViewTreeSavedStateRegistryOwner(lifecycleOwner)
            setContent {
                DynamicIslandOverlay()
            }
        }

        view.setOnDragListener { _, event ->
            when (event.action) {
                android.view.DragEvent.ACTION_DRAG_STARTED -> event.clipDescription != null
                android.view.DragEvent.ACTION_DRAG_LOCATION -> {
                    IslandStateBus.setReceivingDrop(true)
                    true
                }
                android.view.DragEvent.ACTION_DRAG_ENTERED -> {
                    IslandStateBus.setReceivingDrop(true)
                    true
                }
                android.view.DragEvent.ACTION_DRAG_EXITED, android.view.DragEvent.ACTION_DRAG_ENDED -> {
                    IslandStateBus.setReceivingDrop(false)
                    true
                }
                android.view.DragEvent.ACTION_DROP -> {
                    IslandStateBus.setReceivingDrop(false)
                    val clip = event.clipData ?: return@setOnDragListener false
                    val uris = ArrayList<android.net.Uri>()
                    val textParts = ArrayList<String>()
                    for (index in 0 until clip.itemCount) {
                        val item = clip.getItemAt(index)
                        val uri = item.uri ?: item.intent?.data
                        if (uri != null) uris.add(uri)
                        else item.coerceToText(this)?.toString()?.takeIf { it.isNotBlank() }?.let(textParts::add)
                    }
                    if (uris.isEmpty() && textParts.isEmpty()) return@setOnDragListener false

                    val share = when {
                        uris.size > 1 -> Intent(Intent.ACTION_SEND_MULTIPLE)
                        else -> Intent(Intent.ACTION_SEND)
                    }
                    val resolvedMime = uris.firstOrNull()?.let { uri -> runCatching { contentResolver.getType(uri) }.getOrNull() }
                    val describedMime = event.clipDescription?.getMimeType(0)
                        ?.takeIf { it.contains('/') && it != "text/uri-list" }
                    share.type = when {
                        uris.isEmpty() -> "text/plain"
                        resolvedMime != null -> resolvedMime
                        describedMime != null -> describedMime
                        else -> "*/*"
                    }
                    when {
                        uris.size > 1 -> share.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                        uris.size == 1 -> share.putExtra(Intent.EXTRA_STREAM, uris.first())
                    }
                    if (textParts.isNotEmpty()) share.putExtra(Intent.EXTRA_TEXT, textParts.joinToString("\n"))
                    share.clipData = clip
                    share.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                    val chooser = Intent.createChooser(share, "Share dropped content").apply {
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                        clipData = clip
                    }
                    runCatching { startActivity(chooser) }
                        .onSuccess { if (IslandConfigStore.config.value.soundEffectsEnabled && IslandConfigStore.config.value.soundOnSharing) playIslandSound() }
                        .isSuccess
                }
                else -> true
            }
        }
        overlayView = view
        runCatching { windowManager.addView(view, params) }
    }

    private fun observeConfigAndTimers() {
        serviceScope.launch {
            IslandConfigStore.config.collect { cfg ->
                updateWindowPosition(cfg)
                if (!cfg.enableForegroundAppIndicator) {
                    IslandStateBus.setForegroundApp(null)
                    lastForegroundPackage = null
                }
                if (!cfg.enableMediaModule) IslandStateBus.removeActivity("media_fallback")
                else if (audioManager != null) publishAudioFallback(isMusicPlaybackActive())
            }
        }
        serviceScope.launch {
            while (isActive) {
                IslandStateBus.pruneExpiredAlerts()
                val cfg = IslandConfigStore.config.value
                val state = IslandStateBus.state.value
                if (state.mode == IslandMode.EXPANDED && cfg.autoCollapseSeconds > 0f &&
                    state.expandedAtMillis > 0L &&
                    SystemClock.elapsedRealtime() - state.expandedAtMillis >= (cfg.autoCollapseSeconds * 1000).toLong()
                ) {
                    IslandStateBus.setMode(IslandMode.COMPACT)
                }
                delay(250L)
            }
        }
    }

    private fun updateWindowPosition(cfg: IslandConfig) {
        val view = overlayView ?: return
        val params = layoutParams ?: return
        val density = resources.displayMetrics.density
        params.x = (cfg.offsetX * density).toInt()
        params.y = (cfg.offsetY * density).toInt()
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
                IslandGestureAction.OPEN_APP -> openActiveActivityApp()
                IslandGestureAction.QUICK_LAUNCHER -> {
                    val cur = IslandStateBus.state.value
                    IslandStateBus.setMode(
                        if (cur.mode == IslandMode.QUICK_LAUNCHER) IslandMode.COMPACT else IslandMode.QUICK_LAUNCHER
                    )
                }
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
        if (pkg != null) {
            IslandStateBus.onLaunchPackage?.invoke(pkg)
        } else {
            IslandStateBus.setMode(IslandMode.QUICK_LAUNCHER)
        }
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

    private fun loadQuickLauncherApps() {
        serviceScope.launch(Dispatchers.IO) {
            val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
            val resolved = packageManager.queryIntentActivities(intent, 0)
                .filter { it.activityInfo.packageName != packageName }
                .take(8)
                .map { info ->
                    val pkg = info.activityInfo.packageName
                    val label = info.loadLabel(packageManager).toString()
                    val drawable = info.loadIcon(packageManager)
                    val bmp = if (drawable is BitmapDrawable && drawable.bitmap != null) {
                        drawable.bitmap
                    } else {
                        Bitmap.createBitmap(72, 72, Bitmap.Config.ARGB_8888).also { canvasBmp ->
                            val c = Canvas(canvasBmp)
                            drawable.setBounds(0, 0, 72, 72)
                            drawable.draw(c)
                        }
                    }
                    QuickAppShortcut(label = label, packageName = pkg, icon = bmp)
                }
            IslandStateBus.setQuickApps(resolved)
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
            publishAudioFallback(isMusicPlaybackActive())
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

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
            val pkg = event.packageName?.toString().orEmpty()
            if (pkg.isNotBlank() && pkg != lastForegroundPackage && IslandConfigStore.config.value.enableForegroundAppIndicator) {
                lastForegroundPackage = pkg
                if (::telemetryMonitor.isInitialized) telemetryMonitor.updateForegroundPackage(pkg)
                serviceScope.launch(Dispatchers.IO) {
                    val app = runCatching {
                        val home = packageManager.resolveActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
                            ?.activityInfo?.packageName
                        val label = if (pkg == home) "Home" else packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
                        val drawable = packageManager.getApplicationIcon(pkg)
                        val bitmap = if (drawable is BitmapDrawable && drawable.bitmap != null) drawable.bitmap else Bitmap.createBitmap(64, 64, Bitmap.Config.ARGB_8888).also { b ->
                            val canvas = Canvas(b); drawable.setBounds(0, 0, 64, 64); drawable.draw(canvas)
                        }
                        QuickAppShortcut(label, pkg, bitmap)
                    }.getOrNull()
                    IslandStateBus.setForegroundApp(app)
                }
            }
            val cfg = IslandConfigStore.config.value
            val isBanking = cfg.autoHideOnBankingApps && bankingPackages.contains(pkg)
            val isLandscape = cfg.autoHideInLandscape &&
                resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
            IslandStateBus.setSmartHidden(isBanking || isLandscape)
        }
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        val cfg = IslandConfigStore.config.value
        val isLandscape = cfg.autoHideInLandscape &&
            newConfig.orientation == Configuration.ORIENTATION_LANDSCAPE
        IslandStateBus.setSmartHidden(isLandscape)
    }

    override fun onInterrupt() = Unit

    override fun onDestroy() {
        runCatching { unregisterReceiver(systemEventReceiver) }
        runCatching { audioManager?.unregisterAudioPlaybackCallback(audioPlaybackCallback) }
        audioManager = null
        torchStateJob?.cancel()
        torchStateJob = null
        torchMonitor?.close()
        torchMonitor = null
        telemetryJob?.cancel()
        telemetryJob = null
        if (::telemetryMonitor.isInitialized) telemetryMonitor.stop()
        overlayView?.let { runCatching { windowManager.removeView(it) } }
        lifecycleOwner.onDestroy()
        serviceScope.cancel()
        IslandStateBus.onIslandModeChanged = null
        super.onDestroy()
    }
}

private class OverlayLifecycleOwner : LifecycleOwner, ViewModelStoreOwner, SavedStateRegistryOwner {
    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    fun onCreate() {
        savedStateController.performAttach()
        savedStateController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
    }

    fun onResume() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)
    }

    fun onDestroy() {
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
    }
}
