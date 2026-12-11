package com.ios27.island.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Saved user preferences for a manually positioned, classic floating pill. */
data class IslandConfig(
    val enabled: Boolean = true,
    val offsetX: Float = 0f,
    val offsetY: Float = 8f,
    val idleWidth: Float = 114f,
    val idleHeight: Float = 32f,
    val compactWidth: Float = 212f,
    val expandedWidth: Float = 352f,
    val expandedHeight: Float = 228f,
    val cornerRadius: Float = 28f,
    val splitBubbleGap: Float = 8f,
    val borderThicknessDp: Float = 1f,
    val borderOpacity: Float = 0.20f,
    val theme: IslandTheme = IslandTheme.OLED,
    val springPreset: SpringPhysicsPreset = SpringPhysicsPreset.SOFT,
    val springDampingRatio: Float = SpringPhysicsPreset.SOFT.dampingRatio,
    val springStiffness: Float = SpringPhysicsPreset.SOFT.stiffness,
    val autoCollapseSeconds: Float = 8f,
    val showIdlePill: Boolean = true,
    val enableHaptics: Boolean = true,
    val enableForegroundAppIndicator: Boolean = true,
    val autoHideInLandscape: Boolean = true,
    val autoHideOnBankingApps: Boolean = true,
    val soundEffectsEnabled: Boolean = false,
    val soundOnOpenClose: Boolean = true,
    val soundOnNotifications: Boolean = true,
    val soundOnCharging: Boolean = true,
    val soundOnSystemEvents: Boolean = true,
    val singleTapAction: IslandGestureAction = IslandGestureAction.TOGGLE_EXPANDED,
    val doubleTapAction: IslandGestureAction = IslandGestureAction.TOGGLE_FLASHLIGHT,
    val longPressAction: IslandGestureAction = IslandGestureAction.OPEN_APP,
    val swipeDownAction: IslandGestureAction = IslandGestureAction.COLLAPSE,
    val enableMediaModule: Boolean = true,
    val enableNotificationsModule: Boolean = true,
    val enableCallModule: Boolean = true,
    val enableBatteryModule: Boolean = true,
    val enableBluetoothModule: Boolean = true,
    val enableRingerModule: Boolean = true,
    val enableProgressActivities: Boolean = true
) {
    fun normalized(): IslandConfig = copy(
        offsetX = offsetX.coerceIn(-500f, 500f),
        offsetY = offsetY.coerceIn(0f, 500f),
        idleWidth = idleWidth.coerceIn(72f, 360f),
        idleHeight = idleHeight.coerceIn(24f, 100f),
        compactWidth = compactWidth.coerceIn(140f, 420f),
        expandedWidth = expandedWidth.coerceIn(240f, 600f),
        expandedHeight = expandedHeight.coerceIn(120f, 600f),
        cornerRadius = cornerRadius.coerceIn(8f, 100f),
        splitBubbleGap = splitBubbleGap.coerceIn(0f, 32f),
        borderThicknessDp = borderThicknessDp.coerceIn(0f, 4f),
        borderOpacity = borderOpacity.coerceIn(0f, 1f),
        springDampingRatio = springDampingRatio.coerceIn(0.15f, 1.5f),
        springStiffness = springStiffness.coerceIn(40f, 1200f),
        autoCollapseSeconds = autoCollapseSeconds.coerceIn(0f, 60f)
    )
}

enum class IslandTheme { OLED, GRAPHITE, MIDNIGHT_BLUE }

enum class SpringPhysicsPreset(val dampingRatio: Float, val stiffness: Float) {
    SOFT(0.72f, 300f),
    BOUNCY(0.48f, 420f),
    SNAPPY(0.88f, 650f),
    HEAVY(1f, 220f),
    CUSTOM(0.72f, 300f)
}

enum class IslandGestureAction {
    TOGGLE_EXPANDED,
    COLLAPSE,
    OPEN_APP,
    OPEN_LAUNCHER,
    TOGGLE_FLASHLIGHT,
    NEXT_ACTIVITY,
    PREVIOUS_ACTIVITY
}

/** Small persistence facade; updates are observable by the overlay and service immediately. */
object IslandConfigStore {
    private const val PREFS_NAME = "dynamic_island_config"
    private val mutableConfig = MutableStateFlow(IslandConfig())
    val config: StateFlow<IslandConfig> = mutableConfig.asStateFlow()

    @Synchronized
    fun init(context: Context) {
        val p = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val defaults = IslandConfig()
        mutableConfig.value = IslandConfig(
            enabled = p.getBoolean("enabled", defaults.enabled),
            offsetX = p.getFloat("offsetX", defaults.offsetX),
            offsetY = p.getFloat("offsetY", defaults.offsetY),
            idleWidth = p.getFloat("idleWidth", defaults.idleWidth),
            idleHeight = p.getFloat("idleHeight", defaults.idleHeight),
            compactWidth = p.getFloat("compactWidth", defaults.compactWidth),
            expandedWidth = p.getFloat("expandedWidth", defaults.expandedWidth),
            expandedHeight = p.getFloat("expandedHeight", defaults.expandedHeight),
            cornerRadius = p.getFloat("cornerRadius", defaults.cornerRadius),
            splitBubbleGap = p.getFloat("splitBubbleGap", defaults.splitBubbleGap),
            borderThicknessDp = p.getFloat("borderThicknessDp", defaults.borderThicknessDp),
            borderOpacity = p.getFloat("borderOpacity", defaults.borderOpacity),
            theme = enumValue(p.getString("theme", null), defaults.theme),
            springPreset = enumValue(p.getString("springPreset", null), defaults.springPreset),
            springDampingRatio = p.getFloat("springDampingRatio", defaults.springDampingRatio),
            springStiffness = p.getFloat("springStiffness", defaults.springStiffness),
            autoCollapseSeconds = p.getFloat("autoCollapseSeconds", defaults.autoCollapseSeconds),
            showIdlePill = p.getBoolean("showIdlePill", defaults.showIdlePill),
            enableHaptics = p.getBoolean("enableHaptics", defaults.enableHaptics),
            enableForegroundAppIndicator = p.getBoolean("enableForegroundAppIndicator", defaults.enableForegroundAppIndicator),
            autoHideInLandscape = p.getBoolean("autoHideInLandscape", defaults.autoHideInLandscape),
            autoHideOnBankingApps = p.getBoolean("autoHideOnBankingApps", defaults.autoHideOnBankingApps),
            soundEffectsEnabled = p.getBoolean("soundEffectsEnabled", defaults.soundEffectsEnabled),
            soundOnOpenClose = p.getBoolean("soundOnOpenClose", defaults.soundOnOpenClose),
            soundOnNotifications = p.getBoolean("soundOnNotifications", defaults.soundOnNotifications),
            soundOnCharging = p.getBoolean("soundOnCharging", defaults.soundOnCharging),
            soundOnSystemEvents = p.getBoolean("soundOnSystemEvents", defaults.soundOnSystemEvents),
            singleTapAction = enumValue(p.getString("singleTapAction", null), defaults.singleTapAction),
            doubleTapAction = enumValue(p.getString("doubleTapAction", null), defaults.doubleTapAction),
            longPressAction = enumValue(p.getString("longPressAction", null), defaults.longPressAction),
            swipeDownAction = enumValue(p.getString("swipeDownAction", null), defaults.swipeDownAction),
            enableMediaModule = p.getBoolean("enableMediaModule", defaults.enableMediaModule),
            enableNotificationsModule = p.getBoolean("enableNotificationsModule", defaults.enableNotificationsModule),
            enableCallModule = p.getBoolean("enableCallModule", defaults.enableCallModule),
            enableBatteryModule = p.getBoolean("enableBatteryModule", defaults.enableBatteryModule),
            enableBluetoothModule = p.getBoolean("enableBluetoothModule", defaults.enableBluetoothModule),
            enableRingerModule = p.getBoolean("enableRingerModule", defaults.enableRingerModule),
            enableProgressActivities = p.getBoolean("enableProgressActivities", defaults.enableProgressActivities)
        ).normalized()
    }

    @Synchronized
    fun update(context: Context, transform: (IslandConfig) -> IslandConfig) {
        val updated = transform(mutableConfig.value).normalized()
        mutableConfig.value = updated
        context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean("enabled", updated.enabled)
            .putFloat("offsetX", updated.offsetX)
            .putFloat("offsetY", updated.offsetY)
            .putFloat("idleWidth", updated.idleWidth)
            .putFloat("idleHeight", updated.idleHeight)
            .putFloat("compactWidth", updated.compactWidth)
            .putFloat("expandedWidth", updated.expandedWidth)
            .putFloat("expandedHeight", updated.expandedHeight)
            .putFloat("cornerRadius", updated.cornerRadius)
            .putFloat("splitBubbleGap", updated.splitBubbleGap)
            .putFloat("borderThicknessDp", updated.borderThicknessDp)
            .putFloat("borderOpacity", updated.borderOpacity)
            .putString("theme", updated.theme.name)
            .putString("springPreset", updated.springPreset.name)
            .putFloat("springDampingRatio", updated.springDampingRatio)
            .putFloat("springStiffness", updated.springStiffness)
            .putFloat("autoCollapseSeconds", updated.autoCollapseSeconds)
            .putBoolean("showIdlePill", updated.showIdlePill)
            .putBoolean("enableHaptics", updated.enableHaptics)
            .putBoolean("enableForegroundAppIndicator", updated.enableForegroundAppIndicator)
            .putBoolean("autoHideInLandscape", updated.autoHideInLandscape)
            .putBoolean("autoHideOnBankingApps", updated.autoHideOnBankingApps)
            .putBoolean("soundEffectsEnabled", updated.soundEffectsEnabled)
            .putBoolean("soundOnOpenClose", updated.soundOnOpenClose)
            .putBoolean("soundOnNotifications", updated.soundOnNotifications)
            .putBoolean("soundOnCharging", updated.soundOnCharging)
            .putBoolean("soundOnSystemEvents", updated.soundOnSystemEvents)
            .putString("singleTapAction", updated.singleTapAction.name)
            .putString("doubleTapAction", updated.doubleTapAction.name)
            .putString("longPressAction", updated.longPressAction.name)
            .putString("swipeDownAction", updated.swipeDownAction.name)
            .putBoolean("enableMediaModule", updated.enableMediaModule)
            .putBoolean("enableNotificationsModule", updated.enableNotificationsModule)
            .putBoolean("enableCallModule", updated.enableCallModule)
            .putBoolean("enableBatteryModule", updated.enableBatteryModule)
            .putBoolean("enableBluetoothModule", updated.enableBluetoothModule)
            .putBoolean("enableRingerModule", updated.enableRingerModule)
            .putBoolean("enableProgressActivities", updated.enableProgressActivities)
            .apply()
    }

    fun reset(context: Context) = update(context) { IslandConfig() }

    private inline fun <reified T : Enum<T>> enumValue(value: String?, fallback: T): T =
        value?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: fallback
}
