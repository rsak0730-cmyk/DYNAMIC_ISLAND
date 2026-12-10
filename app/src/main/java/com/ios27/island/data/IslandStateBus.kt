package com.ios27.island.data

import android.app.PendingIntent
import android.graphics.Bitmap
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class IslandMode {
    IDLE,
    COMPACT,
    EXPANDED
}

sealed class LiveActivityItem(open val id: String, open val priority: Int) {
    data class Media(
        override val id: String = "media",
        val packageName: String,
        val title: String,
        val artist: String,
        val isPlaying: Boolean,
        val positionMs: Long,
        val durationMs: Long,
        val lastPositionUpdateTimeMs: Long = 0L,
        val playbackSpeed: Float = 1f,
        val albumArt: Bitmap? = null,
        val dominantColor: Long = 0xFF38BDF8,
        val contentIntent: PendingIntent? = null
    ) : LiveActivityItem(id, priority = 30)

    data class AudioIndicator(
        override val id: String = "media_fallback",
        val packageName: String,
        val isPlaying: Boolean = true
    ) : LiveActivityItem(id, priority = 40)

    data class NotificationBanner(
        override val id: String,
        val packageName: String,
        val appName: String,
        val title: String,
        val message: String,
        val timestamp: Long = System.currentTimeMillis(),
        val icon: Bitmap? = null,
        val contentIntent: PendingIntent? = null,
        val isCall: Boolean = false,
        val callOngoing: Boolean = false,
        val callStartedAtElapsed: Long = 0L,
        val actionLabels: List<String> = emptyList(),
        val actionIntents: List<PendingIntent> = emptyList(),
        val expiresAt: Long = System.currentTimeMillis() + 5000L
    ) : LiveActivityItem(id, priority = if (isCall) 100 else 75)

    data class DeliveryTracker(
        override val id: String,
        val packageName: String,
        val provider: String,
        val status: String,
        val etaText: String? = null,
        val progress: Float = 0.35f
    ) : LiveActivityItem(id, priority = 60)

    data class OtpCode(
        override val id: String,
        val packageName: String,
        val appName: String,
        val code: String,
        val expiresAt: Long
    ) : LiveActivityItem(id, priority = 78)

    data class SportsScore(
        override val id: String,
        val packageName: String,
        val update: String,
        val expiresAt: Long = System.currentTimeMillis() + 12_000L
    ) : LiveActivityItem(id, priority = 55)

    data class ProgressTask(
        override val id: String,
        val packageName: String,
        val title: String,
        val subtitle: String,
        val progress: Float, // 0f..1f
        val contentIntent: PendingIntent? = null,
        val silenceExpiresAtMillis: Long? = null,
        val isIndeterminate: Boolean = false
    ) : LiveActivityItem(id, priority = 50)

    data class SystemAlert(
        override val id: String,
        val category: String, // "battery", "bluetooth", "ringer", "flashlight"
        val title: String,
        val detail: String,
        val percent: Int? = null,
        val accentHex: Long = 0xFF34D399,
        val expiresAt: Long = System.currentTimeMillis() + 3600L
    ) : LiveActivityItem(id, priority = 90)
}

data class ForegroundAppInfo(
    val label: String,
    val packageName: String,
    val icon: Bitmap?
)

enum class ChargingPhase { IDLE, PLUGGING, CHARGING, HEALTH_CAP, FULL, UNPLUGGING }

data class DeviceTelemetry(
    val foregroundApp: ForegroundAppInfo? = null,
    val appDominantColor: Long = 0xFF38BDF8,
    val pitchDegrees: Float = 0f,
    val rollDegrees: Float = 0f,
    val tiltX: Float = 0f,
    val cameraActive: Boolean = false,
    val microphoneActive: Boolean = false,
    val musicActive: Boolean = false,
    val isCharging: Boolean = false,
    val batteryPercent: Int = 0,
    val chargeWatts: Float = 0f,
    val batteryTemperatureC: Float = 0f,
    val chargingPhase: ChargingPhase = ChargingPhase.IDLE,
    val chargeEventId: Long = 0L,
    val chargeStartedAtElapsed: Long = 0L,
    val chargeStartPercent: Int = 0,
    val chargeSummary: String? = null,
    val rimColorHex: Long = 0xFF38BDF8,
    val thermalStatus: Int = 0
)

data class IslandUiState(
    val mode: IslandMode = IslandMode.IDLE,
    val activities: List<LiveActivityItem> = emptyList(),
    val tuckedMiniPillIds: Set<String> = emptySet(),
    val activeIndex: Int = 0,
    val isHiddenBySmartRule: Boolean = false,
    val isTorchOn: Boolean = false,
    val isClockGlanceFlipped: Boolean = false,
    val foregroundApp: ForegroundAppInfo? = null,
    val isReceivingDrop: Boolean = false,
    val dropPreviewLabel: String? = null,
    val activityRevision: Long = 0L,
    val expandedAtMillis: Long = 0L,
    val autoCollapseAtElapsedMillis: Long = 0L,
    val deviceTelemetry: DeviceTelemetry = DeviceTelemetry()
) {
    val primaryActivity: LiveActivityItem?
        get() = activities.getOrNull(activeIndex.coerceIn(0, (activities.size - 1).coerceAtLeast(0)))

    val secondaryActivity: LiveActivityItem?
        get() = if (activities.size >= 2) {
            activities.filterIndexed { idx, _ -> idx != activeIndex.coerceIn(0, activities.lastIndex) }.firstOrNull()
        } else null
}

object IslandStateBus {
    private val _state = MutableStateFlow(IslandUiState())
    val state: StateFlow<IslandUiState> = _state.asStateFlow()

    // Callbacks wired by IslandNotificationService & IslandOverlayService
    var onMediaPlayPause: (() -> Unit)? = null
    var onMediaNext: (() -> Unit)? = null
    var onMediaPrev: (() -> Unit)? = null
    var onMediaSeek: ((Long) -> Unit)? = null
    var onExecuteGesture: ((IslandGestureAction) -> Unit)? = null
    var onLaunchPackage: ((String) -> Unit)? = null
    var onStartStashDrag: ((String) -> Unit)? = null
    var onIslandModeChanged: ((IslandMode, IslandMode) -> Unit)? = null

    fun upsertActivity(item: LiveActivityItem, autoShowCompact: Boolean = true) {
        _state.update { current ->
            val selectedId = current.primaryActivity?.id
            val isNewActivity = current.activities.none { it.id == item.id }
            val isBigActivity = item is LiveActivityItem.NotificationBanner ||
                item is LiveActivityItem.SystemAlert || item is LiveActivityItem.OtpCode ||
                item is LiveActivityItem.DeliveryTracker || item is LiveActivityItem.SportsScore ||
                item is LiveActivityItem.ProgressTask
            val autoPop = isNewActivity && autoShowCompact && isBigActivity && current.mode != IslandMode.EXPANDED
            val filtered = current.activities.filterNot { it.id == item.id }
            val sorted = (filtered + item).sortedWith(
                compareByDescending<LiveActivityItem> { activity ->
                    if (activity is LiveActivityItem.Media && activity.isPlaying) 85 else activity.priority
                }.thenByDescending { activity ->
                    if (activity is LiveActivityItem.NotificationBanner) activity.timestamp else 0L
                }
            )
            val nextMode = when {
                current.mode == IslandMode.EXPANDED -> current.mode
                autoPop -> IslandMode.EXPANDED
                autoShowCompact -> IslandMode.COMPACT
                else -> current.mode
            }
            val nowElapsed = SystemClock.elapsedRealtime()
            current.copy(
                activities = sorted,
                activeIndex = sorted.indexOfFirst { it.id == selectedId }.takeIf { it >= 0 } ?: 0,
                mode = nextMode,
                activityRevision = current.activityRevision + 1,
                expandedAtMillis = if (autoPop || current.mode == IslandMode.EXPANDED) nowElapsed else current.expandedAtMillis,
                autoCollapseAtElapsedMillis = when {
                    autoPop -> nowElapsed + 1_000L
                    current.mode == IslandMode.EXPANDED -> current.autoCollapseAtElapsedMillis
                    else -> 0L
                }
            )
        }
    }

    fun removeActivity(id: String) {
        _state.update { current ->
            val selectedId = current.primaryActivity?.id
            val remaining = current.activities.filterNot { it.id == id }
            val nextMode = if (remaining.isEmpty()) IslandMode.IDLE else current.mode
            current.copy(
                activities = remaining,
                tuckedMiniPillIds = current.tuckedMiniPillIds - id,
                activeIndex = remaining.indexOfFirst { it.id == selectedId }.takeIf { it >= 0 } ?: 0,
                mode = nextMode,
                activityRevision = current.activityRevision + 1,
                expandedAtMillis = if (nextMode == IslandMode.EXPANDED) current.expandedAtMillis else 0L,
                autoCollapseAtElapsedMillis = if (nextMode == IslandMode.EXPANDED) current.autoCollapseAtElapsedMillis else 0L
            )
        }
    }

    fun pruneExpiredAlerts() {
        val now = System.currentTimeMillis()
        _state.update { current ->
            val selectedId = current.primaryActivity?.id
            val remaining = current.activities.filterNot {
                (it is LiveActivityItem.SystemAlert && now >= it.expiresAt) ||
                    (it is LiveActivityItem.NotificationBanner && !it.isCall && now >= it.expiresAt) ||
                    (it is LiveActivityItem.OtpCode && now >= it.expiresAt) ||
                    (it is LiveActivityItem.SportsScore && now >= it.expiresAt) ||
                    (it is LiveActivityItem.ProgressTask && it.silenceExpiresAtMillis?.let { expiry -> now >= expiry } == true)
            }
            if (remaining.size == current.activities.size) return@update current
            current.copy(
                activities = remaining,
                activeIndex = remaining.indexOfFirst { it.id == selectedId }.takeIf { it >= 0 } ?: 0,
                mode = if (remaining.isEmpty()) IslandMode.IDLE else current.mode,
                activityRevision = current.activityRevision + 1,
                expandedAtMillis = if (remaining.isEmpty()) 0L else current.expandedAtMillis
            )
        }
    }

    fun setMode(mode: IslandMode) {
        val previous = _state.value.mode
        _state.update { current ->
            val resolved = if (mode == IslandMode.COMPACT && current.activities.isEmpty()) {
                IslandMode.IDLE
            } else mode
            current.copy(
                mode = resolved,
                autoCollapseAtElapsedMillis = 0L,
                expandedAtMillis = when {
                    resolved != IslandMode.EXPANDED -> 0L
                    current.mode != IslandMode.EXPANDED -> SystemClock.elapsedRealtime()
                    else -> current.expandedAtMillis
                }
            )
        }
        val currentMode = _state.value.mode
        if (previous != currentMode) onIslandModeChanged?.invoke(previous, currentMode)
    }

    fun cycleActivity(delta: Int) {
        _state.update { current ->
            if (current.activities.size <= 1) return@update current
            val next = (current.activeIndex + delta).mod(current.activities.size)
            current.copy(activeIndex = next)
        }
    }

    fun selectActivity(id: String) {
        _state.update { current ->
            val index = current.activities.indexOfFirst { it.id == id }
            if (index < 0) current else current.copy(activeIndex = index)
        }
        setMode(IslandMode.EXPANDED)
    }

    fun tuckMiniPill(id: String) {
        _state.update { current ->
            if (current.activities.none { it.id == id }) current
            else current.copy(tuckedMiniPillIds = current.tuckedMiniPillIds + id)
        }
    }

    fun setSmartHidden(hidden: Boolean) {
        _state.update { it.copy(isHiddenBySmartRule = hidden) }
    }

    fun setTorchState(on: Boolean) {
        _state.update { it.copy(isTorchOn = on) }
    }

    fun toggleClockGlance() {
        _state.update { it.copy(isClockGlanceFlipped = !it.isClockGlanceFlipped) }
    }

    fun setForegroundApp(app: ForegroundAppInfo?) {
        _state.update { it.copy(foregroundApp = app) }
    }

    fun setDeviceTelemetry(telemetry: DeviceTelemetry) {
        _state.update {
            it.copy(
                deviceTelemetry = telemetry,
                foregroundApp = telemetry.foregroundApp ?: it.foregroundApp
            )
        }
    }

    fun setReceivingDrop(receiving: Boolean) {
        _state.update { it.copy(isReceivingDrop = receiving, dropPreviewLabel = if (receiving) it.dropPreviewLabel else null) }
    }

    fun setDropPreview(label: String?) {
        _state.update { it.copy(dropPreviewLabel = label) }
    }

    // Live Preview / Test Simulators for the Customization Panel
    fun triggerDemoMusic() {
        upsertActivity(
            LiveActivityItem.Media(
                packageName = "com.spotify.music",
                title = "Midnight Liquid Glass",
                artist = "iOS 27 Spatial Audio",
                isPlaying = true,
                positionMs = 74_000L,
                durationMs = 218_000L,
                dominantColor = 0xFF38BDF8
            )
        )
    }

    fun triggerDemoTimer() {
        upsertActivity(
            LiveActivityItem.ProgressTask(
                id = "demo_timer",
                packageName = "com.sec.android.app.clockpackage",
                title = "Workout Timer",
                subtitle = "04:32 remaining",
                progress = 0.68f
            )
        )
    }

    fun triggerDemoCall() {
        upsertActivity(
            LiveActivityItem.NotificationBanner(
                id = "demo_call",
                packageName = "com.samsung.android.dialer",
                appName = "Phone",
                title = "Alex Rivera",
                message = "Incoming Voice Call...",
                isCall = true,
                actionLabels = listOf("Decline", "Accept")
            )
        )
    }

    fun triggerDemoCharging() {
        upsertActivity(
            LiveActivityItem.SystemAlert(
                id = "sys_battery",
                category = "battery",
                title = "Super Fast Charging",
                detail = "86% Charged",
                percent = 86,
                accentHex = 0xFF34D399,
                expiresAt = System.currentTimeMillis() + 5000L
            )
        )
    }

    fun clearDemos() {
        _state.update { it.copy(activities = emptyList(), mode = IslandMode.IDLE, activeIndex = 0) }
    }
}
