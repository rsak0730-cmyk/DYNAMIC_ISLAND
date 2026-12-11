package com.ios27.island.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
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
    val enableProgressActivities: Boolean = true,
    val visualStyle: IslandVisualStyle = IslandVisualStyle.CLASSIC,
    val appPillRules: List<AppPillRule> = emptyList(),
    val enableOtpPill: Boolean = true,
    val enableSleepTimer: Boolean = true,
    val enableDownloadProgress: Boolean = true,
    val enableBluetoothBattery: Boolean = true,
    val enableFlipMute: Boolean = false,
    val enableFocusLock: Boolean = true,
    val focusDurationMinutes: Int = 25,
    val enableLowPowerPill: Boolean = true,
    val enableGreetingPulse: Boolean = true,
    val enableShareAndGo: Boolean = true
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
        autoCollapseSeconds = autoCollapseSeconds.coerceIn(0f, 60f),
        focusDurationMinutes = focusDurationMinutes.coerceIn(1, 180),
        appPillRules = appPillRules.distinctBy { it.packageName }.take(300)
    )
}

enum class IslandTheme { OLED, GRAPHITE, MIDNIGHT_BLUE }
enum class IslandVisualStyle { CLASSIC, DOT_MATRIX }
enum class AppPillBehavior { DEFAULT, AUTO_HIDE_MICRO_DOT, FORCE_AUDIO_EQUALIZER, BRIEF_EXPAND_ON_CHANGE }

data class AppPillRule(
    val packageName: String,
    val behavior: AppPillBehavior = AppPillBehavior.DEFAULT,
    val accentColor: Long? = null
)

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
            enableProgressActivities = p.getBoolean("enableProgressActivities", defaults.enableProgressActivities),
            visualStyle = enumValue(p.getString("visualStyle", null), defaults.visualStyle),
            appPillRules = decodeRules(p.getString("appPillRules", null)),
            enableOtpPill = p.getBoolean("enableOtpPill", defaults.enableOtpPill),
            enableSleepTimer = p.getBoolean("enableSleepTimer", defaults.enableSleepTimer),
            enableDownloadProgress = p.getBoolean("enableDownloadProgress", defaults.enableDownloadProgress),
            enableBluetoothBattery = p.getBoolean("enableBluetoothBattery", defaults.enableBluetoothBattery),
            enableFlipMute = p.getBoolean("enableFlipMute", defaults.enableFlipMute),
            enableFocusLock = p.getBoolean("enableFocusLock", defaults.enableFocusLock),
            focusDurationMinutes = p.getInt("focusDurationMinutes", defaults.focusDurationMinutes),
            enableLowPowerPill = p.getBoolean("enableLowPowerPill", defaults.enableLowPowerPill),
            enableGreetingPulse = p.getBoolean("enableGreetingPulse", defaults.enableGreetingPulse),
            enableShareAndGo = p.getBoolean("enableShareAndGo", defaults.enableShareAndGo)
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
            .putString("visualStyle", updated.visualStyle.name)
            .putString("appPillRules", encodeRules(updated.appPillRules))
            .putBoolean("enableOtpPill", updated.enableOtpPill)
            .putBoolean("enableSleepTimer", updated.enableSleepTimer)
            .putBoolean("enableDownloadProgress", updated.enableDownloadProgress)
            .putBoolean("enableBluetoothBattery", updated.enableBluetoothBattery)
            .putBoolean("enableFlipMute", updated.enableFlipMute)
            .putBoolean("enableFocusLock", updated.enableFocusLock)
            .putInt("focusDurationMinutes", updated.focusDurationMinutes)
            .putBoolean("enableLowPowerPill", updated.enableLowPowerPill)
            .putBoolean("enableGreetingPulse", updated.enableGreetingPulse)
            .putBoolean("enableShareAndGo", updated.enableShareAndGo)
            .apply()
    }

    fun reset(context: Context) = update(context) { IslandConfig() }

    fun exportPreset(): String {
        val cfg = mutableConfig.value
        val root = JSONObject()
            .put("v", 1).put("offsetX", cfg.offsetX).put("offsetY", cfg.offsetY)
            .put("idleWidth", cfg.idleWidth).put("idleHeight", cfg.idleHeight)
            .put("compactWidth", cfg.compactWidth).put("expandedWidth", cfg.expandedWidth)
            .put("expandedHeight", cfg.expandedHeight).put("cornerRadius", cfg.cornerRadius)
            .put("springPreset", cfg.springPreset.name).put("autoCollapseSeconds", cfg.autoCollapseSeconds)
            .put("rules", JSONArray(encodeRules(cfg.appPillRules)))
        return root.toString()
    }

    fun importPreset(context: Context, json: String): Boolean = runCatching {
        val root = JSONObject(json)
        require(root.optInt("v", 1) == 1)
        val importedRules = decodeRules(root.optJSONArray("rules")?.toString())
        update(context) { old -> old.copy(
            offsetX = root.optDouble("offsetX", old.offsetX.toDouble()).toFloat(),
            offsetY = root.optDouble("offsetY", old.offsetY.toDouble()).toFloat(),
            idleWidth = root.optDouble("idleWidth", old.idleWidth.toDouble()).toFloat(),
            idleHeight = root.optDouble("idleHeight", old.idleHeight.toDouble()).toFloat(),
            compactWidth = root.optDouble("compactWidth", old.compactWidth.toDouble()).toFloat(),
            expandedWidth = root.optDouble("expandedWidth", old.expandedWidth.toDouble()).toFloat(),
            expandedHeight = root.optDouble("expandedHeight", old.expandedHeight.toDouble()).toFloat(),
            cornerRadius = root.optDouble("cornerRadius", old.cornerRadius.toDouble()).toFloat(),
            springPreset = enumValue(root.optString("springPreset"), old.springPreset),
            autoCollapseSeconds = root.optDouble("autoCollapseSeconds", old.autoCollapseSeconds.toDouble()).toFloat(),
            appPillRules = importedRules
        ) }
        true
    }.getOrDefault(false)

    private fun encodeRules(rules: List<AppPillRule>): String = JSONArray().apply {
        rules.forEach { rule -> put(JSONObject().put("pkg", rule.packageName).put("behavior", rule.behavior.name).put("accent", rule.accentColor ?: JSONObject.NULL)) }
    }.toString()

    private fun decodeRules(raw: String?): List<AppPillRule> = runCatching {
        val array = JSONArray(raw ?: "[]")
        (0 until array.length()).mapNotNull { index ->
            val item = array.optJSONObject(index) ?: return@mapNotNull null
            val pkg = item.optString("pkg").takeIf(String::isNotBlank) ?: return@mapNotNull null
            AppPillRule(pkg, enumValue(item.optString("behavior"), AppPillBehavior.DEFAULT), if (item.isNull("accent")) null else item.optLong("accent"))
        }
    }.getOrDefault(emptyList())

    private inline fun <reified T : Enum<T>> enumValue(value: String?, fallback: T): T =
        value?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: fallback
}
