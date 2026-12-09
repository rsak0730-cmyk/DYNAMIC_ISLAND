package com.ios27.island.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.roundToInt

enum class IslandIdleStyle(val key: String) {
    /** Fuses flush to top bezel hugging the Galaxy A14 5G teardrop camera cutout */
    CAMERA_ATTACHED("camera_attached"),
    /** Classic floating rounded capsule below the status bar */
    FLOATING_PILL("floating_pill");

    companion object {
        fun fromKey(key: String?): IslandIdleStyle =
            entries.firstOrNull { it.key == key } ?: CAMERA_ATTACHED
    }
}

data class IslandSettings(
    val enabled: Boolean = true,
    val idleStyle: IslandIdleStyle = IslandIdleStyle.CAMERA_ATTACHED,
    // Position offsets in dp
    val offsetXDp: Float = 0f,
    val offsetYDp: Float = 0f,
    // Idle Camera Collar dimensions (calibrated for Samsung Galaxy A14 5G V-notch)
    val cameraCollarWidthDp: Float = 78f,
    val cameraCollarHeightDp: Float = 34f,
    val earCurveRadiusDp: Float = 14f,
    // Active Extended Pill dimensions
    val compactPillWidthDp: Float = 204f,
    val compactPillHeightDp: Float = 38f,
    val pillCornerRadiusDp: Float = 22f,
    val activeTopDropDp: Float = 4f,
    // Pixel animation & visual behavior
    val pixelMatrixEnabled: Boolean = true,
    val pixelGlowStrength: Float = 0.85f,
    val detectInAppAudioReels: Boolean = true,
    val showAppOpenSpark: Boolean = true,
    val appOpenSparkDurationMs: Long = 850L,
    val quickHubAutoCollapseMs: Long = 6500L,
    val notificationBannerMs: Long = 4500L,
    // Page protection rules
    val autoHideInLandscape: Boolean = true,
    val autoHideInFullscreen: Boolean = true,
    val showActiveAppIcon: Boolean = true
)

object IslandConfig {
    private const val PREFS_NAME = "ios27_island_a14_prefs"

    private const val KEY_ENABLED = "enabled"
    private const val KEY_IDLE_STYLE = "idle_style"
    private const val KEY_OFFSET_X = "offset_x_dp"
    private const val KEY_OFFSET_Y = "offset_y_dp"
    private const val KEY_COLLAR_W = "collar_w_dp"
    private const val KEY_COLLAR_H = "collar_h_dp"
    private const val KEY_EAR_RADIUS = "ear_radius_dp"
    private const val KEY_PILL_W = "pill_w_dp"
    private const val KEY_PILL_H = "pill_h_dp"
    private const val KEY_PILL_CORNER = "pill_corner_dp"
    private const val KEY_ACTIVE_DROP = "active_top_drop_dp"
    private const val KEY_PIXEL_MATRIX = "pixel_matrix"
    private const val KEY_PIXEL_GLOW = "pixel_glow"
    private const val KEY_IN_APP_AUDIO = "detect_in_app_audio"
    private const val KEY_APP_SPARK = "show_app_spark"
    private const val KEY_APP_SPARK_MS = "app_spark_ms"
    private const val KEY_HUB_COLLAPSE_MS = "hub_collapse_ms"
    private const val KEY_NOTIF_BANNER_MS = "notif_banner_ms"
    private const val KEY_HIDE_LANDSCAPE = "hide_landscape"
    private const val KEY_HIDE_FULLSCREEN = "hide_fullscreen"
    private const val KEY_SHOW_APP_ICON = "show_app_icon"

    private var prefs: SharedPreferences? = null

    private val _settings = MutableStateFlow(IslandSettings())
    val settings: StateFlow<IslandSettings> = _settings.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        _settings.value = IslandSettings(
            enabled = sp.getBoolean(KEY_ENABLED, true),
            idleStyle = IslandIdleStyle.fromKey(sp.getString(KEY_IDLE_STYLE, null)),
            offsetXDp = sp.getFloat(KEY_OFFSET_X, 0f),
            offsetYDp = sp.getFloat(KEY_OFFSET_Y, 0f),
            cameraCollarWidthDp = sp.getFloat(KEY_COLLAR_W, 78f),
            cameraCollarHeightDp = sp.getFloat(KEY_COLLAR_H, 34f),
            earCurveRadiusDp = sp.getFloat(KEY_EAR_RADIUS, 14f),
            compactPillWidthDp = sp.getFloat(KEY_PILL_W, 204f),
            compactPillHeightDp = sp.getFloat(KEY_PILL_H, 38f),
            pillCornerRadiusDp = sp.getFloat(KEY_PILL_CORNER, 22f),
            activeTopDropDp = sp.getFloat(KEY_ACTIVE_DROP, 4f),
            pixelMatrixEnabled = sp.getBoolean(KEY_PIXEL_MATRIX, true),
            pixelGlowStrength = sp.getFloat(KEY_PIXEL_GLOW, 0.85f),
            detectInAppAudioReels = sp.getBoolean(KEY_IN_APP_AUDIO, true),
            showAppOpenSpark = sp.getBoolean(KEY_APP_SPARK, true),
            appOpenSparkDurationMs = sp.getLong(KEY_APP_SPARK_MS, 850L),
            quickHubAutoCollapseMs = sp.getLong(KEY_HUB_COLLAPSE_MS, 6500L),
            notificationBannerMs = sp.getLong(KEY_NOTIF_BANNER_MS, 4500L),
            autoHideInLandscape = sp.getBoolean(KEY_HIDE_LANDSCAPE, true),
            autoHideInFullscreen = sp.getBoolean(KEY_HIDE_FULLSCREEN, true),
            showActiveAppIcon = sp.getBoolean(KEY_SHOW_APP_ICON, true)
        )
    }

    fun update(transform: (IslandSettings) -> IslandSettings) {
        _settings.update { current ->
            val updated = transform(current)
            persist(updated)
            updated
        }
    }

    fun applyGalaxyA14CameraPreset() {
        update {
            it.copy(
                idleStyle = IslandIdleStyle.CAMERA_ATTACHED,
                offsetXDp = 0f,
                offsetYDp = 0f,
                cameraCollarWidthDp = 78f,
                cameraCollarHeightDp = 34f,
                earCurveRadiusDp = 14f,
                compactPillWidthDp = 204f,
                compactPillHeightDp = 38f,
                pillCornerRadiusDp = 22f,
                activeTopDropDp = 4f
            )
        }
    }

    fun applyDetectedCutoutDp(centerOffsetXDp: Float, widthDp: Float, heightDp: Float) {
        update {
            it.copy(
                idleStyle = IslandIdleStyle.CAMERA_ATTACHED,
                offsetXDp = centerOffsetXDp.roundToInt().toFloat().coerceIn(-40f, 40f),
                offsetYDp = 0f,
                cameraCollarWidthDp = (widthDp + 14f).roundToInt().toFloat().coerceIn(56f, 120f),
                cameraCollarHeightDp = (heightDp + 6f).roundToInt().toFloat().coerceIn(26f, 52f)
            )
        }
    }

    private fun persist(s: IslandSettings) {
        prefs?.edit()?.apply {
            putBoolean(KEY_ENABLED, s.enabled)
            putString(KEY_IDLE_STYLE, s.idleStyle.key)
            putFloat(KEY_OFFSET_X, s.offsetXDp)
            putFloat(KEY_OFFSET_Y, s.offsetYDp)
            putFloat(KEY_COLLAR_W, s.cameraCollarWidthDp)
            putFloat(KEY_COLLAR_H, s.cameraCollarHeightDp)
            putFloat(KEY_EAR_RADIUS, s.earCurveRadiusDp)
            putFloat(KEY_PILL_W, s.compactPillWidthDp)
            putFloat(KEY_PILL_H, s.compactPillHeightDp)
            putFloat(KEY_PILL_CORNER, s.pillCornerRadiusDp)
            putFloat(KEY_ACTIVE_DROP, s.activeTopDropDp)
            putBoolean(KEY_PIXEL_MATRIX, s.pixelMatrixEnabled)
            putFloat(KEY_PIXEL_GLOW, s.pixelGlowStrength)
            putBoolean(KEY_IN_APP_AUDIO, s.detectInAppAudioReels)
            putBoolean(KEY_APP_SPARK, s.showAppOpenSpark)
            putLong(KEY_APP_SPARK_MS, s.appOpenSparkDurationMs)
            putLong(KEY_HUB_COLLAPSE_MS, s.quickHubAutoCollapseMs)
            putLong(KEY_NOTIF_BANNER_MS, s.notificationBannerMs)
            putBoolean(KEY_HIDE_LANDSCAPE, s.autoHideInLandscape)
            putBoolean(KEY_HIDE_FULLSCREEN, s.autoHideInFullscreen)
            putBoolean(KEY_SHOW_APP_ICON, s.showActiveAppIcon)
            apply()
        }
    }
}
