package com.ios27.island.service

import android.Manifest
import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.os.BatteryManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.telephony.TelephonyCallback
import android.telephony.TelephonyManager
import android.util.TypedValue
import android.view.Gravity
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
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
import com.ios27.island.data.IslandConfig
import com.ios27.island.data.IslandIdleStyle
import com.ios27.island.data.IslandStateBus
import com.ios27.island.ui.island.DynamicIslandOverlay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class IslandOverlayService : AccessibilityService(), LifecycleOwner, SavedStateRegistryOwner {

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val savedStateRegistry: SavedStateRegistry get() = savedStateController.savedStateRegistry

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var windowJob: Job? = null

    private lateinit var windowManager: WindowManager
    private var composeView: ComposeView? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private var audioManager: AudioManager? = null
    private var telephonyManager: TelephonyManager? = null
    private var telephonyCallback: TelephonyCallback? = null
    private val mainHandler = Handler(Looper.getMainLooper())

    private val deviceActivityReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_POWER_CONNECTED -> {
                    val pct = readBatteryPercent()
                    IslandStateBus.triggerDeviceEvent(
                        title = "Charging",
                        subtitle = "$pct% Battery",
                        accentColor = Color(0xFF22C55E)
                    )
                }
                Intent.ACTION_POWER_DISCONNECTED -> {
                    val pct = readBatteryPercent()
                    IslandStateBus.triggerDeviceEvent(
                        title = "Unplugged",
                        subtitle = "$pct% Remaining",
                        accentColor = Color(0xFFF59E0B)
                    )
                }
                AudioManager.RINGER_MODE_CHANGED_ACTION -> {
                    val mode = audioManager?.ringerMode ?: return
                    val (label, color) = when (mode) {
                        AudioManager.RINGER_MODE_SILENT -> "Silent Mode" to Color(0xFFEF4444)
                        AudioManager.RINGER_MODE_VIBRATE -> "Vibrate Mode" to Color(0xFFA855F7)
                        else -> "Ring Mode" to Color(0xFF38BDF8)
                    }
                    IslandStateBus.triggerDeviceEvent(
                        title = label,
                        subtitle = "Sound Profile",
                        accentColor = color
                    )
                }
            }
        }
    }

    private val audioPlaybackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: MutableList<AudioPlaybackConfiguration>?) {
            if (!IslandConfig.settings.value.detectInAppAudioReels) return

            val hasMediaUsage = configs?.any { cfg ->
                val usage = cfg.audioAttributes.usage
                usage == AudioAttributes.USAGE_MEDIA || usage == AudioAttributes.USAGE_GAME
            } == true

            mainHandler.postDelayed({
                val isOutputtingAudio = hasMediaUsage && (audioManager?.isMusicActive == true)
                val currentPkg = IslandStateBus.state.value.foregroundPackage
                IslandStateBus.updateInAppAudioActive(
                    context = this@IslandOverlayService,
                    activePackage = currentPkg,
                    isPlaying = isOutputtingAudio
                )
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
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        attachOverlayWindow()
        registerDeviceReceiver()
        registerAudioWatcher()
        registerCallWatcher()
        observeWindowBounds()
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
                    }
                )
            }
        }

        layoutParams = params
        composeView = view
        try {
            windowManager.addView(view, params)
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

                    val hiddenByEnv = (cfg.autoHideInLandscape && st.isLandscape) ||
                        (cfg.autoHideInFullscreen && st.isFullscreenImmersive)
                    val shouldHide = !cfg.enabled || hiddenByEnv

                    val targetWidthDp: Float
                    val targetHeightDp: Float

                    when {
                        shouldHide -> {
                            targetWidthDp = 1f
                            targetHeightDp = 1f
                        }
                        st.isExpanded -> {
                            targetWidthDp = 356f
                            targetHeightDp = 168f
                        }
                        st.hasActiveContent -> {
                            targetWidthDp = cfg.compactPillWidthDp + 34f
                            targetHeightDp = cfg.compactPillHeightDp + cfg.activeTopDropDp + 24f
                        }
                        cfg.idleStyle == IslandIdleStyle.CAMERA_ATTACHED -> {
                            // Includes invisible tap zones on the left/right sides of the camera ring
                            targetWidthDp = cfg.cameraCollarWidthDp + (cfg.earCurveRadiusDp * 2f) + 36f
                            targetHeightDp = cfg.cameraCollarHeightDp + 16f
                        }
                        else -> {
                            targetWidthDp = cfg.cameraCollarWidthDp + 36f
                            targetHeightDp = cfg.cameraCollarHeightDp + 20f
                        }
                    }

                    val newW = dpToPx(targetWidthDp)
                    val newH = dpToPx(targetHeightDp)
                    val newX = dpToPx(cfg.offsetXDp)
                    val newY = dpToPx(cfg.offsetYDp)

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
            addAction(Intent.ACTION_POWER_CONNECTED)
            addAction(Intent.ACTION_POWER_DISCONNECTED)
            addAction(AudioManager.RINGER_MODE_CHANGED_ACTION)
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

    private fun readBatteryPercent(): Int {
        val bm = getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        return bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100) ?: 0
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
        serviceScope.cancel()
        try {
            unregisterReceiver(deviceActivityReceiver)
            audioManager?.unregisterAudioPlaybackCallback(audioPlaybackCallback)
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
