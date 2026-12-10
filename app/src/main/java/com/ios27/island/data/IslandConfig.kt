package com.ios27.island.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class IslandThemeStyle(val label: String) {
    LIQUID_GLASS("iOS 27 Liquid Glass"),
    PITCH_BLACK("OLED Pitch Black"),
    NEON_AURORA("Neon Liquid Rim"),
    FROSTED_CRYSTAL("Frosted Crystal")
}

enum class SpringPhysicsPreset(
    val label: String,
    val dampingRatio: Float,
    val stiffness: Float
) {
    LIQUID_SOFT("iOS 27 Liquid", 0.58f, 340f),
    BALANCED("Balanced Bounce", 0.68f, 440f),
    SNAPPY("Ultra Snappy", 0.80f, 620f)
}

enum class IslandGestureAction(val label: String) {
    EXPAND_ISLAND("Expand / Toggle Island"),
    COLLAPSE_ISLAND("Collapse Island"),
    OPEN_APP("Open Active App"),
    FLIP_CLOCK_GLANCE("Flip Clock Glance"),
    MEDIA_VOLUME("Media Volume"),
    NEXT_PREV_TRACK("Next / Previous Track"),
    SCROLL_FEED_TOP("Scroll Feed to Top"),
    TOGGLE_FLASHLIGHT("Toggle Flashlight"),
    TAKE_SCREENSHOT("Take Screenshot"),
    LOCK_SCREEN("Lock Screen"),
    TOGGLE_PLAY_PAUSE("Play / Pause Media"),
    NONE("Do Nothing")
}

data class IslandConfig(
    val enabled: Boolean = true,
    // Cutout & Position Calibration (dp)
    val offsetX: Float = 0f,
    val offsetY: Float = 6f,
    val autoFitCameraCutout: Boolean = true,
    val cameraCutoutWidthDp: Float = 32f,
    val cameraCutoutHeightDp: Float = 14f,
    val cameraCutoutOffsetXDp: Float = 0f,
    val cameraCutoutOffsetYDp: Float = 0f,
    val alwaysShowChargingPill: Boolean = true,
    val rgbBorderEnabled: Boolean = true,
    // Size & Shape Calibration (dp)
    val idleWidth: Float = 170f,
    val idleHeight: Float = 52f,
    val compactWidth: Float = 212f,
    val expandedWidth: Float = 352f,
    val cornerRadius: Float = 28f,
    val splitBubbleGap: Float = 8f,
    // Liquid Glass & Physics
    val themeStyle: IslandThemeStyle = IslandThemeStyle.LIQUID_GLASS,
    val springPreset: SpringPhysicsPreset = SpringPhysicsPreset.LIQUID_SOFT,
    val borderGlowIntensity: Float = 0.72f,
    val accentColorHex: Long = 0xFF38BDF8,
    val enableHaptics: Boolean = true,
    val showIdlePill: Boolean = true,
    val autoCollapseSeconds: Float = 6f,
    val enableForegroundAppIndicator: Boolean = true,
    val soundEffectsEnabled: Boolean = false,
    val soundOnOpenClose: Boolean = true,
    val soundOnNotifications: Boolean = true,
    val soundOnCharging: Boolean = true,
    val soundOnSharing: Boolean = true,
    // Action Notch / Gesture Controls
    val singleTapAction: IslandGestureAction = IslandGestureAction.EXPAND_ISLAND,
    val doubleTapAction: IslandGestureAction = IslandGestureAction.TOGGLE_FLASHLIGHT,
    val longPressAction: IslandGestureAction = IslandGestureAction.EXPAND_ISLAND,
    val swipeUpAction: IslandGestureAction = IslandGestureAction.EXPAND_ISLAND,
    val swipeDownAction: IslandGestureAction = IslandGestureAction.COLLAPSE_ISLAND,
    // Live Activity Modules
    val enableMediaModule: Boolean = true,
    val enableNotificationsModule: Boolean = true,
    val enableBatteryModule: Boolean = true,
    val enableBluetoothModule: Boolean = true,
    val enableRingerModule: Boolean = true,
    val enableProgressActivities: Boolean = true,
    // Smart Auto-Hide Rules
    val autoHideInLandscape: Boolean = true,
    val autoHideOnBankingApps: Boolean = true,
    val reducedMotion: Boolean = false,
    val largeTouchTargets: Boolean = false,
    val highContrastControls: Boolean = false,
    val quietHoursEnabled: Boolean = false,
    val respectSystemBatterySaver: Boolean = true
)

object IslandConfigStore {
    private const val PREFS_NAME = "ios27_island_config"
    private val _config = MutableStateFlow(IslandConfig())
    val config: StateFlow<IslandConfig> = _config.asStateFlow()

    fun init(context: Context) {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val storedIdleWidth = prefs.getFloat("idleWidth", 170f)
        val storedIdleHeight = prefs.getFloat("idleHeight", 52f)
        // 132 x 38 dp was briefly shipped as the default. Migrate that exact default back
        // to the restored pill dimensions, while leaving other user-selected sizes intact.
        val restorePillDefault = storedIdleWidth == 132f && storedIdleHeight == 38f
        val idleWidth = if (restorePillDefault) 170f else storedIdleWidth
        val idleHeight = if (restorePillDefault) 52f else storedIdleHeight
        if (restorePillDefault) prefs.edit().putFloat("idleWidth", idleWidth).putFloat("idleHeight", idleHeight).apply()
        _config.value = IslandConfig(
            enabled = prefs.getBoolean("enabled", true),
            offsetX = prefs.getFloat("offsetX", 0f),
            offsetY = prefs.getFloat("offsetY", 6f),
            autoFitCameraCutout = prefs.getBoolean("autoFitCameraCutout", true),
            cameraCutoutWidthDp = prefs.getFloat("cameraCutoutWidthDp", 32f).coerceIn(18f, 72f),
            cameraCutoutHeightDp = prefs.getFloat("cameraCutoutHeightDp", 14f).coerceIn(6f, 36f),
            cameraCutoutOffsetXDp = prefs.getFloat("cameraCutoutOffsetXDp", 0f).coerceIn(-100f, 100f),
            cameraCutoutOffsetYDp = prefs.getFloat("cameraCutoutOffsetYDp", 0f).coerceIn(-100f, 100f),
            alwaysShowChargingPill = prefs.getBoolean("alwaysShowChargingPill", true),
            rgbBorderEnabled = prefs.getBoolean("rgbBorderEnabled", true),
            idleWidth = idleWidth,
            idleHeight = idleHeight,
            compactWidth = prefs.getFloat("compactWidth", 212f),
            expandedWidth = prefs.getFloat("expandedWidth", 352f),
            cornerRadius = prefs.getFloat("cornerRadius", 28f),
            splitBubbleGap = prefs.getFloat("splitBubbleGap", 8f),
            themeStyle = runCatching {
                IslandThemeStyle.valueOf(prefs.getString("themeStyle", IslandThemeStyle.LIQUID_GLASS.name)!!)
            }.getOrDefault(IslandThemeStyle.LIQUID_GLASS),
            springPreset = runCatching {
                SpringPhysicsPreset.valueOf(prefs.getString("springPreset", SpringPhysicsPreset.LIQUID_SOFT.name)!!)
            }.getOrDefault(SpringPhysicsPreset.LIQUID_SOFT),
            borderGlowIntensity = prefs.getFloat("borderGlowIntensity", 0.72f),
            accentColorHex = prefs.getLong("accentColorHex", 0xFF38BDF8),
            enableHaptics = prefs.getBoolean("enableHaptics", true),
            showIdlePill = prefs.getBoolean("showIdlePill", true),
            autoCollapseSeconds = prefs.getFloat("autoCollapseSeconds", 6f).coerceIn(0f, 30f),
            enableForegroundAppIndicator = prefs.getBoolean("enableForegroundAppIndicator", true),
            soundEffectsEnabled = prefs.getBoolean("soundEffectsEnabled", false),
            soundOnOpenClose = prefs.getBoolean("soundOnOpenClose", true),
            soundOnNotifications = prefs.getBoolean("soundOnNotifications", true),
            soundOnCharging = prefs.getBoolean("soundOnCharging", true),
            soundOnSharing = prefs.getBoolean("soundOnSharing", true),
            singleTapAction = runCatching {
                IslandGestureAction.valueOf(prefs.getString("singleTapAction", IslandGestureAction.EXPAND_ISLAND.name)!!)
            }.getOrDefault(IslandGestureAction.OPEN_APP),
            doubleTapAction = runCatching {
                IslandGestureAction.valueOf(prefs.getString("doubleTapAction", IslandGestureAction.TOGGLE_FLASHLIGHT.name)!!)
            }.getOrDefault(IslandGestureAction.TOGGLE_FLASHLIGHT),
            longPressAction = runCatching {
                IslandGestureAction.valueOf(prefs.getString("longPressAction", IslandGestureAction.EXPAND_ISLAND.name)!!)
            }.getOrDefault(IslandGestureAction.EXPAND_ISLAND),
            swipeUpAction = runCatching {
                IslandGestureAction.valueOf(prefs.getString("swipeUpAction", IslandGestureAction.EXPAND_ISLAND.name)!!)
            }.getOrDefault(IslandGestureAction.EXPAND_ISLAND),
            swipeDownAction = runCatching {
                IslandGestureAction.valueOf(prefs.getString("swipeDownAction", IslandGestureAction.COLLAPSE_ISLAND.name)!!)
            }.getOrDefault(IslandGestureAction.COLLAPSE_ISLAND),
            enableMediaModule = prefs.getBoolean("enableMediaModule", true),
            enableNotificationsModule = prefs.getBoolean("enableNotificationsModule", true),
            enableBatteryModule = prefs.getBoolean("enableBatteryModule", true),
            enableBluetoothModule = prefs.getBoolean("enableBluetoothModule", true),
            enableRingerModule = prefs.getBoolean("enableRingerModule", true),
            enableProgressActivities = prefs.getBoolean("enableProgressActivities", true),
            autoHideInLandscape = prefs.getBoolean("autoHideInLandscape", true),
            autoHideOnBankingApps = prefs.getBoolean("autoHideOnBankingApps", true),
            reducedMotion = prefs.getBoolean("reducedMotion", false),
            largeTouchTargets = prefs.getBoolean("largeTouchTargets", false),
            highContrastControls = prefs.getBoolean("highContrastControls", false),
            quietHoursEnabled = prefs.getBoolean("quietHoursEnabled", false),
            respectSystemBatterySaver = prefs.getBoolean("respectSystemBatterySaver", true)
        )
    }

    fun update(context: Context, transform: (IslandConfig) -> IslandConfig) {
        val updated = transform(_config.value)
        _config.value = updated
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().apply {
            putBoolean("enabled", updated.enabled)
            putFloat("offsetX", updated.offsetX)
            putFloat("offsetY", updated.offsetY)
            putBoolean("autoFitCameraCutout", updated.autoFitCameraCutout)
            putFloat("cameraCutoutWidthDp", updated.cameraCutoutWidthDp)
            putFloat("cameraCutoutHeightDp", updated.cameraCutoutHeightDp)
            putFloat("cameraCutoutOffsetXDp", updated.cameraCutoutOffsetXDp)
            putFloat("cameraCutoutOffsetYDp", updated.cameraCutoutOffsetYDp)
            putBoolean("alwaysShowChargingPill", updated.alwaysShowChargingPill)
            putBoolean("rgbBorderEnabled", updated.rgbBorderEnabled)
            putFloat("idleWidth", updated.idleWidth)
            putFloat("idleHeight", updated.idleHeight)
            putFloat("compactWidth", updated.compactWidth)
            putFloat("expandedWidth", updated.expandedWidth)
            putFloat("cornerRadius", updated.cornerRadius)
            putFloat("splitBubbleGap", updated.splitBubbleGap)
            putString("themeStyle", updated.themeStyle.name)
            putString("springPreset", updated.springPreset.name)
            putFloat("borderGlowIntensity", updated.borderGlowIntensity)
            putLong("accentColorHex", updated.accentColorHex)
            putBoolean("enableHaptics", updated.enableHaptics)
            putBoolean("showIdlePill", updated.showIdlePill)
            putFloat("autoCollapseSeconds", updated.autoCollapseSeconds)
            putBoolean("enableForegroundAppIndicator", updated.enableForegroundAppIndicator)
            putBoolean("soundEffectsEnabled", updated.soundEffectsEnabled)
            putBoolean("soundOnOpenClose", updated.soundOnOpenClose)
            putBoolean("soundOnNotifications", updated.soundOnNotifications)
            putBoolean("soundOnCharging", updated.soundOnCharging)
            putBoolean("soundOnSharing", updated.soundOnSharing)
            putString("singleTapAction", updated.singleTapAction.name)
            putString("doubleTapAction", updated.doubleTapAction.name)
            putString("longPressAction", updated.longPressAction.name)
            putString("swipeUpAction", updated.swipeUpAction.name)
            putString("swipeDownAction", updated.swipeDownAction.name)
            putBoolean("enableMediaModule", updated.enableMediaModule)
            putBoolean("enableNotificationsModule", updated.enableNotificationsModule)
            putBoolean("enableBatteryModule", updated.enableBatteryModule)
            putBoolean("enableBluetoothModule", updated.enableBluetoothModule)
            putBoolean("enableRingerModule", updated.enableRingerModule)
            putBoolean("enableProgressActivities", updated.enableProgressActivities)
            putBoolean("autoHideInLandscape", updated.autoHideInLandscape)
            putBoolean("autoHideOnBankingApps", updated.autoHideOnBankingApps)
            putBoolean("reducedMotion", updated.reducedMotion)
            putBoolean("largeTouchTargets", updated.largeTouchTargets)
            putBoolean("highContrastControls", updated.highContrastControls)
            putBoolean("quietHoursEnabled", updated.quietHoursEnabled)
            putBoolean("respectSystemBatterySaver", updated.respectSystemBatterySaver)
            apply()
        }
    }
}
