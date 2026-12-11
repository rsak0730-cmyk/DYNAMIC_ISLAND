package com.ios27.island.data

import android.app.PendingIntent
import android.graphics.Bitmap
import android.os.SystemClock
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** Three display states for the main floating capsule. */
enum class IslandMode { IDLE, COMPACT, EXPANDED }

enum class CallActionKind { ACCEPT, DECLINE, OPEN, DISMISS, OTHER }

data class NotificationAction(
    val title: String,
    val pendingIntent: PendingIntent?,
    val kind: CallActionKind = CallActionKind.OTHER
)

sealed interface LiveActivityItem {
    val id: String
    val packageName: String
    val title: String

    data class Media(
        override val id: String,
        override val packageName: String,
        override val title: String,
        val artist: String = "",
        val album: String = "",
        val albumArt: Bitmap? = null,
        val durationMillis: Long = 0L,
        val positionMillis: Long = 0L,
        val isPlaying: Boolean = false,
        val canSeek: Boolean = false,
        val appLabel: String = "",
        val updatedAtMillis: Long = SystemClock.elapsedRealtime()
    ) : LiveActivityItem

    data class AudioFallback(
        override val id: String,
        override val packageName: String,
        override val title: String = "Audio Playing",
        val appLabel: String,
        val appIcon: Bitmap? = null,
        val isPlaying: Boolean = true
    ) : LiveActivityItem

    data class Progress(
        override val id: String,
        override val packageName: String = "",
        override val title: String,
        val detail: String = "",
        val progress: Float? = null,
        val startedAtMillis: Long = SystemClock.elapsedRealtime(),
        val durationMillis: Long? = null
    ) : LiveActivityItem

    data class Countdown(
        override val id: String,
        override val packageName: String = "com.ios27.island",
        override val title: String,
        val durationMillis: Long,
        val remainingMillis: Long,
        val isRunning: Boolean = true,
        val endsAtElapsedMillis: Long? = null
    ) : LiveActivityItem

    data class Call(
        override val id: String,
        override val packageName: String,
        override val title: String,
        val detail: String = "",
        val isOngoing: Boolean = false,
        val actions: List<NotificationAction> = emptyList(),
        val notificationKey: String,
        val contentIntent: PendingIntent? = null
    ) : LiveActivityItem
}

data class TransientIslandAlert(
    val id: String,
    val packageName: String,
    val title: String,
    val message: String,
    val appLabel: String,
    val icon: Bitmap? = null,
    val contentIntent: PendingIntent? = null,
    val expiresAtMillis: Long,
    val isCall: Boolean = false,
    val actions: List<NotificationAction> = emptyList()
)

data class ForegroundAppInfo(
    val packageName: String,
    val label: String,
    val icon: Bitmap? = null,
    val isHome: Boolean = false
)

data class IslandUiState(
    val mode: IslandMode = IslandMode.IDLE,
    val persistentActivities: List<LiveActivityItem> = emptyList(),
    val transientAlerts: List<TransientIslandAlert> = emptyList(),
    val foregroundApp: ForegroundAppInfo? = null,
    val activePackageName: String? = null,
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val chargingPlugType: Int = 0,
    val bluetoothConnected: Boolean = false,
    val bluetoothDeviceName: String? = null,
    val ringerMode: Int = 2,
    val flashlightOn: Boolean = false,
    val smartHidden: Boolean = false,
    val quickLauncherOpen: Boolean = false,
    val expandedAtElapsedMillis: Long = 0L,
    val autoCollapseAtElapsedMillis: Long = 0L,
    val activeActivityIndex: Int = 0,
    val revision: Long = 0L
) {
    val activeMedia: LiveActivityItem.Media?
        get() = persistentActivities.filterIsInstance<LiveActivityItem.Media>().firstOrNull()
    val activeCall: LiveActivityItem.Call?
        get() = persistentActivities.filterIsInstance<LiveActivityItem.Call>().firstOrNull()
    val activeFallbackAudio: LiveActivityItem.AudioFallback?
        get() = persistentActivities.filterIsInstance<LiveActivityItem.AudioFallback>().firstOrNull()
    val primaryActivity: LiveActivityItem?
        get() = persistentActivities.getOrNull(activeActivityIndex.coerceIn(0, (persistentActivities.size - 1).coerceAtLeast(0)))
}

private fun activityPriority(item: LiveActivityItem): Int = when (item) {
    is LiveActivityItem.Call -> 100
    is LiveActivityItem.Media -> 80
    is LiveActivityItem.AudioFallback -> 70
    is LiveActivityItem.Progress -> 50
    is LiveActivityItem.Countdown -> 40
}

/**
 * Process-wide observable event state. Notifications are transient overlays and never replace
 * persistent media/call/progress activities. Timers are monotonic and survive wall-clock changes.
 */
object IslandStateBus {
    private val mutableState = MutableStateFlow(IslandUiState())
    val state: StateFlow<IslandUiState> = mutableState.asStateFlow()

    @Volatile var onMediaCommand: ((packageName: String, command: String, positionMillis: Long?) -> Unit)? = null
    @Volatile var onNotificationAction: ((String, PendingIntent?) -> Unit)? = null
    @Volatile var onToggleFlashlight: (() -> Unit)? = null
    @Volatile var onExecuteGesture: ((IslandGestureAction) -> Unit)? = null
    @Volatile var onLaunchPackage: ((String) -> Unit)? = null
    @Volatile var onOpenLauncher: (() -> Unit)? = null
    @Volatile var onModeChanged: ((IslandMode, IslandMode) -> Unit)? = null

    fun setMode(mode: IslandMode, userInitiated: Boolean = true) {
        val cfg = IslandConfigStore.config.value
        var previous = IslandMode.IDLE
        mutableState.update { old ->
            previous = old.mode
            val now = SystemClock.elapsedRealtime()
            val expandedSince = when {
                mode != IslandMode.EXPANDED -> 0L
                old.mode == IslandMode.EXPANDED && !userInitiated -> old.expandedAtElapsedMillis
                else -> now
            }
            val deadline = if (mode != IslandMode.IDLE && cfg.autoCollapseSeconds > 0f) {
                now + (cfg.autoCollapseSeconds * 1000f).toLong()
            } else 0L
            old.copy(
                mode = mode,
                quickLauncherOpen = if (mode == IslandMode.EXPANDED) old.quickLauncherOpen else false,
                expandedAtElapsedMillis = expandedSince,
                autoCollapseAtElapsedMillis = deadline,
                revision = old.revision + 1
            )
        }
        if (previous != mode) onModeChanged?.invoke(previous, mode)
    }

    fun openQuickLauncher() {
        mutableState.update { it.copy(quickLauncherOpen = true, revision = it.revision + 1) }
        setMode(IslandMode.EXPANDED)
    }

    fun closeQuickLauncher() {
        mutableState.update { it.copy(quickLauncherOpen = false, revision = it.revision + 1) }
    }

    fun refreshAutoCollapseDeadline() {
        val seconds = IslandConfigStore.config.value.autoCollapseSeconds
        mutableState.update { old ->
            old.copy(
                autoCollapseAtElapsedMillis = if (old.mode != IslandMode.IDLE && seconds > 0f) {
                    SystemClock.elapsedRealtime() + (seconds * 1000f).toLong()
                } else 0L,
                revision = old.revision + 1
            )
        }
    }

    fun recordUserInteraction() {
        val cfg = IslandConfigStore.config.value
        mutableState.update { old ->
            val now = SystemClock.elapsedRealtime()
            old.copy(
                expandedAtElapsedMillis = if (old.mode == IslandMode.EXPANDED) now else old.expandedAtElapsedMillis,
                autoCollapseAtElapsedMillis = if (old.mode != IslandMode.IDLE && cfg.autoCollapseSeconds > 0f) {
                    now + (cfg.autoCollapseSeconds * 1000f).toLong()
                } else old.autoCollapseAtElapsedMillis,
                revision = old.revision + 1
            )
        }
    }

    fun putPersistentActivity(item: LiveActivityItem) {
        mutableState.update { old ->
            val updated = (old.persistentActivities.filterNot { existing ->
                existing.id == item.id ||
                    (item is LiveActivityItem.Media && existing is LiveActivityItem.Media && existing.packageName == item.packageName) ||
                    (item is LiveActivityItem.AudioFallback && existing is LiveActivityItem.AudioFallback && existing.packageName == item.packageName)
            } + item).sortedByDescending { activityPriority(it) }
            old.copy(persistentActivities = updated, activeActivityIndex = 0, revision = old.revision + 1)
        }
    }

    fun removePersistentActivity(id: String) {
        mutableState.update { old ->
            val activities = old.persistentActivities.filterNot { it.id == id }
            old.copy(
                persistentActivities = activities,
                mode = if (activities.isEmpty() && old.transientAlerts.isEmpty()) IslandMode.IDLE else old.mode,
                revision = old.revision + 1
            )
        }
    }

    fun removePackageActivities(packageName: String) {
        mutableState.update { old ->
            val activities = old.persistentActivities.filterNot { it.packageName == packageName }
            val alerts = old.transientAlerts.filterNot { it.packageName == packageName }
            old.copy(
                persistentActivities = activities,
                transientAlerts = alerts,
                mode = if (activities.isEmpty() && alerts.isEmpty()) IslandMode.IDLE else old.mode,
                revision = old.revision + 1
            )
        }
    }

    fun addNotification(alert: TransientIslandAlert) {
        val expanded = mutableState.value.mode == IslandMode.EXPANDED
        mutableState.update { old ->
            val updated = (old.transientAlerts.filterNot { it.id == alert.id } + alert).takeLast(12)
            old.copy(
                transientAlerts = updated,
                mode = if (old.mode == IslandMode.EXPANDED) old.mode else IslandMode.COMPACT,
                revision = old.revision + 1
            )
        }
        if (expanded) recordUserInteraction() else setMode(IslandMode.COMPACT, userInitiated = false)
    }

    fun removeNotification(id: String) {
        mutableState.update { old ->
            val alerts = old.transientAlerts.filterNot { it.id == id }
            old.copy(
                transientAlerts = alerts,
                mode = if (alerts.isEmpty() && old.persistentActivities.isEmpty()) IslandMode.IDLE else old.mode,
                revision = old.revision + 1
            )
        }
    }

    fun pruneExpiredAlerts(nowElapsedMillis: Long = SystemClock.elapsedRealtime()) {
        mutableState.update { old ->
            val alerts = old.transientAlerts.filter { it.expiresAtMillis > nowElapsedMillis }
            if (alerts.size == old.transientAlerts.size) old else old.copy(
                transientAlerts = alerts,
                mode = if (alerts.isEmpty() && old.persistentActivities.isEmpty()) IslandMode.IDLE else old.mode,
                revision = old.revision + 1
            )
        }
    }

    fun updateMedia(item: LiveActivityItem.Media?) {
        mutableState.update { old ->
            val nonMedia = old.persistentActivities.filterNot { it is LiveActivityItem.Media }
            val activities = (nonMedia + listOfNotNull(item)).sortedByDescending { activityPriority(it) }
            old.copy(
                persistentActivities = activities,
                activeActivityIndex = old.activeActivityIndex.coerceIn(0, (activities.size - 1).coerceAtLeast(0)),
                mode = if (activities.isEmpty() && old.transientAlerts.isEmpty()) IslandMode.IDLE else old.mode,
                revision = old.revision + 1
            )
        }
    }

    fun cycleActivity(delta: Int) {
        mutableState.update { old ->
            val count = old.persistentActivities.size
            if (count <= 1) old else old.copy(
                activeActivityIndex = Math.floorMod(old.activeActivityIndex + delta, count),
                revision = old.revision + 1
            )
        }
    }

    fun updateForegroundApp(app: ForegroundAppInfo?) {
        mutableState.update { it.copy(foregroundApp = app, activePackageName = app?.packageName, revision = it.revision + 1) }
    }

    fun setSmartHidden(hidden: Boolean) {
        mutableState.update { it.copy(smartHidden = hidden, revision = it.revision + 1) }
    }

    fun setBattery(percent: Int, charging: Boolean, plugType: Int = 0) {
        mutableState.update { it.copy(batteryPercent = percent.coerceIn(0, 100), isCharging = charging, chargingPlugType = plugType, revision = it.revision + 1) }
    }

    fun setBluetooth(connected: Boolean, deviceName: String? = null) {
        mutableState.update { it.copy(bluetoothConnected = connected, bluetoothDeviceName = deviceName, revision = it.revision + 1) }
    }

    fun setRingerMode(mode: Int) {
        mutableState.update { it.copy(ringerMode = mode, revision = it.revision + 1) }
    }

    fun setFlashlight(on: Boolean) {
        mutableState.update { it.copy(flashlightOn = on, revision = it.revision + 1) }
    }

    fun clearAll() {
        val oldMode = mutableState.value.mode
        mutableState.value = IslandUiState()
        if (oldMode != IslandMode.IDLE) onModeChanged?.invoke(oldMode, IslandMode.IDLE)
    }
}
