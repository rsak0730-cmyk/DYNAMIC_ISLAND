package com.ios27.island.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.roundToInt

enum class IslandIdleStyle(val key: String, val label: String) {
    CAMERA_ATTACHED("camera_attached", "Camera Collar"),
    FLOATING_PILL("floating_pill", "Floating Pill");

    companion object {
        fun fromKey(key: String?): IslandIdleStyle =
            entries.firstOrNull { it.key == key } ?: CAMERA_ATTACHED
    }
}

enum class AuraTheme(val key: String, val label: String) {
    LIQUID_GLASS("liquid_glass", "Liquid Glass"),
    CYBER_PIXEL("cyber_pixel", "Cyber Pixel"),
    NEON_RGB("neon_rgb", "Neon RGB"),
    STEALTH_AMOLED("stealth_amoled", "Stealth AMOLED");

    companion object {
        fun fromKey(key: String?): AuraTheme =
            entries.firstOrNull { it.key == key } ?: CYBER_PIXEL
    }
}

enum class NotchPetStyle(val key: String, val label: String) {
    NONE("none", "Off"),
    CYBER_CAT("cyber_cat", "Cyber Cat"),
    GHOST("ghost", "Pixel Ghost"),
    ORB("orb", "Pulse Orb");

    companion object {
        fun fromKey(key: String?): NotchPetStyle =
            entries.firstOrNull { it.key == key } ?: CYBER_CAT
    }
}

enum class IslandGestureAction(val key: String, val label: String) {
    EXTEND_HUB("extend_hub", "Extend Pill Hub"),
    FLIP_CLOCK("flip_clock", "Flip Clock Glance"),
    TOGGLE_TORCH("toggle_torch", "Toggle Flashlight"),
    SCREENSHOT("screenshot", "Take Screenshot"),
    SCROLL_TOP("scroll_top", "Scroll Feed Top"),
    OPEN_APP("open_app", "Open Active App"),
    LOCK_SCREEN("lock_screen", "Lock Screen"),
    NONE("none", "Disabled");

    companion object {
        fun fromKey(key: String?, fallback: IslandGestureAction): IslandGestureAction =
            entries.firstOrNull { it.key == key } ?: fallback
    }
}

enum class SwipeGestureMode(val key: String, val label: String) {
    SMART_VOL_BRIGHTNESS("smart_vol_brt", "Auto Vol / Brightness"),
    VOLUME_ONLY("volume_only", "Media Volume"),
    BRIGHTNESS_ONLY("brightness_only", "Screen Brightness"),
    MEDIA_TRACK("media_track", "Next / Prev Track"),
    NONE("none", "Disabled");

    companion object {
        fun fromKey(key: String?): SwipeGestureMode =
            entries.firstOrNull { it.key == key } ?: SMART_VOL_BRIGHTNESS
    }
}

data class SavedTrackItem(
    val title: String,
    val artist: String,
    val sourceApp: String,
    val savedAtMs: Long = System.currentTimeMillis()
)

data class IslandSettings(
    val enabled: Boolean = true,
    val autoFitCameraCutout: Boolean = true,
    val idleStyle: IslandIdleStyle = IslandIdleStyle.CAMERA_ATTACHED,
    val auraTheme: AuraTheme = AuraTheme.CYBER_PIXEL,
    val autoChromaTint: Boolean = true,
    val notchPetStyle: NotchPetStyle = NotchPetStyle.CYBER_CAT,
    // Gesture & Action Settings
    val singleTapAction: IslandGestureAction = IslandGestureAction.EXTEND_HUB,
    val doubleTapAction: IslandGestureAction = IslandGestureAction.FLIP_CLOCK,
    val longPressAction: IslandGestureAction = IslandGestureAction.TOGGLE_TORCH,
    val swipeGestureMode: SwipeGestureMode = SwipeGestureMode.SMART_VOL_BRIGHTNESS,
    // Main Pill RGB 1px Shimmer Border & Mini Pill Loop
    val rgbCircularBorderEnabled: Boolean = true,
    val miniPillPulseLoopEnabled: Boolean = true,
    val alwaysShowChargingPill: Boolean = true,
    // Geometry & Position
    val offsetXDp: Float = 0f,
    val offsetYDp: Float = 0f,
    val cameraCollarWidthDp: Float = 76f,
    val cameraCollarHeightDp: Float = 33f,
    val earCurveRadiusDp: Float = 13f,
    val compactPillWidthDp: Float = 196f,
    val compactPillHeightDp: Float = 36f,
    val pillCornerRadiusDp: Float = 22f,
    val activeTopDropDp: Float = 4f,
    // Feature Toggles
    val pixelMatrixEnabled: Boolean = true,
    val pixelGlowStrength: Float = 0.85f,
    val realBeatVisualizer: Boolean = true,
    val detectInAppAudioReels: Boolean = true,
    val mapsNavigationPill: Boolean = true,
    val smartOtpGrabber: Boolean = true,
    val privacyRadarEnabled: Boolean = true,
    val bluetoothBatteryRing: Boolean = true,
    val gamerHudInLandscape: Boolean = true,
    val dataBurnGuardEnabled: Boolean = true,
    val dataSessionLimitMb: Int = 500,
    val dailyStepGoal: Int = 6000,
    val upiId: String = "",
    val mutedPackages: Set<String> = emptySet(),
    val showAppOpenSpark: Boolean = true,
    val appOpenSparkDurationMs: Long = 850L,
    val quickHubAutoCollapseMs: Long = 7000L,
    val notificationBannerMs: Long = 4500L,
    val autoHideInFullscreen: Boolean = true,
    val showActiveAppIcon: Boolean = true
)

object IslandConfig {
    private const val PREFS_NAME = "ios27_island_a14_v6"

    private const val KEY_ENABLED = "enabled"
    private const val KEY_AUTO_FIT_CUTOUT = "auto_fit_cutout"
    private const val KEY_IDLE_STYLE = "idle_style"
    private const val KEY_AURA_THEME = "aura_theme"
    private const val KEY_AUTO_CHROMA = "auto_chroma"
    private const val KEY_NOTCH_PET = "notch_pet"
    private const val KEY_SINGLE_TAP = "gesture_single_tap"
    private const val KEY_DOUBLE_TAP = "gesture_double_tap"
    private const val KEY_LONG_PRESS = "gesture_long_press"
    private const val KEY_SWIPE_MODE = "gesture_swipe_mode"
    private const val KEY_RGB_BORDER = "rgb_circular_border"
    private const val KEY_MINI_LOOP = "mini_pill_pulse_loop"
    private const val KEY_ALWAYS_CHARGING = "always_show_charging"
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
    private const val KEY_BEAT_VIZ = "beat_viz"
    private const val KEY_IN_APP_AUDIO = "detect_in_app_audio"
    private const val KEY_MAPS_PILL = "maps_pill"
    private const val KEY_SMART_OTP = "smart_otp"
    private const val KEY_PRIVACY_RADAR = "privacy_radar"
    private const val KEY_BT_RING = "bt_ring"
    private const val KEY_GAMER_HUD = "gamer_hud"
    private const val KEY_DATA_GUARD = "data_guard"
    private const val KEY_DATA_LIMIT_MB = "data_limit_mb"
    private const val KEY_STEP_GOAL = "step_goal"
    private const val KEY_UPI_ID = "upi_id"
    private const val KEY_MUTED_PKGS = "muted_pkgs"
    private const val KEY_APP_SPARK = "show_app_spark"
    private const val KEY_APP_SPARK_MS = "app_spark_ms"
    private const val KEY_HUB_COLLAPSE_MS = "hub_collapse_ms"
    private const val KEY_NOTIF_BANNER_MS = "notif_banner_ms"
    private const val KEY_HIDE_FULLSCREEN = "hide_fullscreen"
    private const val KEY_SHOW_APP_ICON = "show_app_icon"
    private const val KEY_SAVED_TRACKS = "saved_tracks_blob"

    private var prefs: SharedPreferences? = null

    private val _settings = MutableStateFlow(IslandSettings())
    val settings: StateFlow<IslandSettings> = _settings.asStateFlow()

    private val _savedTracks = MutableStateFlow<List<SavedTrackItem>>(emptyList())
    val savedTracks: StateFlow<List<SavedTrackItem>> = _savedTracks.asStateFlow()

    fun init(context: Context) {
        if (prefs != null) return
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        prefs = sp
        _settings.value = IslandSettings(
            enabled = sp.getBoolean(KEY_ENABLED, true),
            autoFitCameraCutout = sp.getBoolean(KEY_AUTO_FIT_CUTOUT, true),
            idleStyle = IslandIdleStyle.fromKey(sp.getString(KEY_IDLE_STYLE, null)),
            auraTheme = AuraTheme.fromKey(sp.getString(KEY_AURA_THEME, null)),
            autoChromaTint = sp.getBoolean(KEY_AUTO_CHROMA, true),
            notchPetStyle = NotchPetStyle.fromKey(sp.getString(KEY_NOTCH_PET, null)),
            singleTapAction = IslandGestureAction.fromKey(
                sp.getString(KEY_SINGLE_TAP, null),
                IslandGestureAction.EXTEND_HUB
            ),
            doubleTapAction = IslandGestureAction.fromKey(
                sp.getString(KEY_DOUBLE_TAP, null),
                IslandGestureAction.FLIP_CLOCK
            ),
            longPressAction = IslandGestureAction.fromKey(
                sp.getString(KEY_LONG_PRESS, null),
                IslandGestureAction.TOGGLE_TORCH
            ),
            swipeGestureMode = SwipeGestureMode.fromKey(sp.getString(KEY_SWIPE_MODE, null)),
            rgbCircularBorderEnabled = sp.getBoolean(KEY_RGB_BORDER, true),
            miniPillPulseLoopEnabled = sp.getBoolean(KEY_MINI_LOOP, true),
            alwaysShowChargingPill = sp.getBoolean(KEY_ALWAYS_CHARGING, true),
            offsetXDp = sp.getFloat(KEY_OFFSET_X, 0f),
            offsetYDp = sp.getFloat(KEY_OFFSET_Y, 0f),
            cameraCollarWidthDp = sp.getFloat(KEY_COLLAR_W, 76f),
            cameraCollarHeightDp = sp.getFloat(KEY_COLLAR_H, 33f),
            earCurveRadiusDp = sp.getFloat(KEY_EAR_RADIUS, 13f),
            compactPillWidthDp = sp.getFloat(KEY_PILL_W, 196f),
            compactPillHeightDp = sp.getFloat(KEY_PILL_H, 36f),
            pillCornerRadiusDp = sp.getFloat(KEY_PILL_CORNER, 22f),
            activeTopDropDp = sp.getFloat(KEY_ACTIVE_DROP, 4f),
            pixelMatrixEnabled = sp.getBoolean(KEY_PIXEL_MATRIX, true),
            pixelGlowStrength = sp.getFloat(KEY_PIXEL_GLOW, 0.85f),
            realBeatVisualizer = sp.getBoolean(KEY_BEAT_VIZ, true),
            detectInAppAudioReels = sp.getBoolean(KEY_IN_APP_AUDIO, true),
            mapsNavigationPill = sp.getBoolean(KEY_MAPS_PILL, true),
            smartOtpGrabber = sp.getBoolean(KEY_SMART_OTP, true),
            privacyRadarEnabled = sp.getBoolean(KEY_PRIVACY_RADAR, true),
            bluetoothBatteryRing = sp.getBoolean(KEY_BT_RING, true),
            gamerHudInLandscape = sp.getBoolean(KEY_GAMER_HUD, true),
            dataBurnGuardEnabled = sp.getBoolean(KEY_DATA_GUARD, true),
            dataSessionLimitMb = sp.getInt(KEY_DATA_LIMIT_MB, 500),
            dailyStepGoal = sp.getInt(KEY_STEP_GOAL, 6000),
            upiId = sp.getString(KEY_UPI_ID, "").orEmpty(),
            mutedPackages = sp.getStringSet(KEY_MUTED_PKGS, emptySet())?.toSet() ?: emptySet(),
            showAppOpenSpark = sp.getBoolean(KEY_APP_SPARK, true),
            appOpenSparkDurationMs = sp.getLong(KEY_APP_SPARK_MS, 850L),
            quickHubAutoCollapseMs = sp.getLong(KEY_HUB_COLLAPSE_MS, 7000L),
            notificationBannerMs = sp.getLong(KEY_NOTIF_BANNER_MS, 4500L),
            autoHideInFullscreen = sp.getBoolean(KEY_HIDE_FULLSCREEN, true),
            showActiveAppIcon = sp.getBoolean(KEY_SHOW_APP_ICON, true)
        )
        _savedTracks.value = loadTracks(sp.getString(KEY_SAVED_TRACKS, null))
    }

    fun update(transform: (IslandSettings) -> IslandSettings) {
        _settings.update { current ->
            val updated = transform(current)
            persist(updated)
            updated
        }
    }

    fun mutePackage(pkg: String) {
        if (pkg.isBlank()) return
        update { it.copy(mutedPackages = it.mutedPackages + pkg) }
    }

    fun clearMutedPackages() {
        update { it.copy(mutedPackages = emptySet()) }
    }

    fun saveTrack(title: String, artist: String, sourceApp: String) {
        if (title.isBlank()) return
        _savedTracks.update { list ->
            val deduped = list.filterNot { it.title.equals(title, ignoreCase = true) }
            val updated = (listOf(SavedTrackItem(title.trim(), artist.trim(), sourceApp)) + deduped).take(25)
            persistTracks(updated)
            updated
        }
    }

    fun clearSavedTracks() {
        _savedTracks.value = emptyList()
        prefs?.edit()?.remove(KEY_SAVED_TRACKS)?.apply()
    }

    fun applyGalaxyA14CameraPreset() {
        update {
            it.copy(
                idleStyle = IslandIdleStyle.CAMERA_ATTACHED,
                offsetXDp = 0f,
                offsetYDp = 0f,
                cameraCollarWidthDp = 76f,
                cameraCollarHeightDp = 33f,
                earCurveRadiusDp = 13f,
                compactPillWidthDp = 196f,
                compactPillHeightDp = 36f,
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
                cameraCollarWidthDp = (widthDp + 10f).roundToInt().toFloat().coerceIn(54f, 116f),
                cameraCollarHeightDp = (heightDp + 4f).roundToInt().toFloat().coerceIn(26f, 50f)
            )
        }
    }

    private fun persist(s: IslandSettings) {
        prefs?.edit()?.apply {
            putBoolean(KEY_ENABLED, s.enabled)
            putBoolean(KEY_AUTO_FIT_CUTOUT, s.autoFitCameraCutout)
            putString(KEY_IDLE_STYLE, s.idleStyle.key)
            putString(KEY_AURA_THEME, s.auraTheme.key)
            putBoolean(KEY_AUTO_CHROMA, s.autoChromaTint)
            putString(KEY_NOTCH_PET, s.notchPetStyle.key)
            putString(KEY_SINGLE_TAP, s.singleTapAction.key)
            putString(KEY_DOUBLE_TAP, s.doubleTapAction.key)
            putString(KEY_LONG_PRESS, s.longPressAction.key)
            putString(KEY_SWIPE_MODE, s.swipeGestureMode.key)
            putBoolean(KEY_RGB_BORDER, s.rgbCircularBorderEnabled)
            putBoolean(KEY_MINI_LOOP, s.miniPillPulseLoopEnabled)
            putBoolean(KEY_ALWAYS_CHARGING, s.alwaysShowChargingPill)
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
            putBoolean(KEY_BEAT_VIZ, s.realBeatVisualizer)
            putBoolean(KEY_IN_APP_AUDIO, s.detectInAppAudioReels)
            putBoolean(KEY_MAPS_PILL, s.mapsNavigationPill)
            putBoolean(KEY_SMART_OTP, s.smartOtpGrabber)
            putBoolean(KEY_PRIVACY_RADAR, s.privacyRadarEnabled)
            putBoolean(KEY_BT_RING, s.bluetoothBatteryRing)
            putBoolean(KEY_GAMER_HUD, s.gamerHudInLandscape)
            putBoolean(KEY_DATA_GUARD, s.dataBurnGuardEnabled)
            putInt(KEY_DATA_LIMIT_MB, s.dataSessionLimitMb)
            putInt(KEY_STEP_GOAL, s.dailyStepGoal)
            putString(KEY_UPI_ID, s.upiId)
            putStringSet(KEY_MUTED_PKGS, s.mutedPackages)
            putBoolean(KEY_APP_SPARK, s.showAppOpenSpark)
            putLong(KEY_APP_SPARK_MS, s.appOpenSparkDurationMs)
            putLong(KEY_HUB_COLLAPSE_MS, s.quickHubAutoCollapseMs)
            putLong(KEY_NOTIF_BANNER_MS, s.notificationBannerMs)
            putBoolean(KEY_HIDE_FULLSCREEN, s.autoHideInFullscreen)
            putBoolean(KEY_SHOW_APP_ICON, s.showActiveAppIcon)
            apply()
        }
    }

    private fun persistTracks(tracks: List<SavedTrackItem>) {
        val serialized = tracks.joinToString("\n") {
            "${it.title.replace("|", " ")}|${it.artist.replace("|", " ")}|${it.sourceApp}|${it.savedAtMs}"
        }
        prefs?.edit()?.putString(KEY_SAVED_TRACKS, serialized)?.apply()
    }

    private fun loadTracks(raw: String?): List<SavedTrackItem> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lines().mapNotNull { line ->
            val parts = line.split('|')
            if (parts.size >= 3) {
                SavedTrackItem(
                    title = parts[0],
                    artist = parts[1],
                    sourceApp = parts[2],
                    savedAtMs = parts.getOrNull(3)?.toLongOrNull() ?: System.currentTimeMillis()
                )
            } else {
                null
            }
        }
    }
}
