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

enum class AtomicIntentKind { TICKET, DELIVERY, CALENDAR, SPORTS }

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
        val lastUpdateTimeMs: Long = SystemClock.elapsedRealtime(),
        val playbackSpeed: Float = 1.0f,
        val isPlaying: Boolean = false,
        val canSeek: Boolean = false,
        val appLabel: String = "",
        val updatedAtMillis: Long = SystemClock.elapsedRealtime()
    ) : LiveActivityItem {
        fun currentPositionMs(nowElapsedMs: Long = SystemClock.elapsedRealtime()): Long {
            if (!isPlaying) return positionMillis.coerceAtLeast(0L)
            val projected = positionMillis + ((nowElapsedMs - lastUpdateTimeMs).coerceAtLeast(0L) * playbackSpeed).toLong()
            return projected.coerceIn(0L, durationMillis.coerceAtLeast(0L))
        }
    }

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

    data class NotificationEvent(
        override val id: String,
        override val packageName: String,
        override val title: String,
        val alert: TransientIslandAlert
    ) : LiveActivityItem

    data class VerificationCode(
        override val id: String,
        override val packageName: String,
        override val title: String = "Verification code",
        val code: String,
        val expiresAtMillis: Long
    ) : LiveActivityItem

    data class Transfer(
        override val id: String,
        override val packageName: String,
        override val title: String,
        val detail: String = "",
        val progress: Float? = null
    ) : LiveActivityItem

    data class PocketItem(
        override val id: String,
        override val packageName: String = "",
        override val title: String,
        val mimeType: String,
        val text: String = "",
        val uri: String? = null,
        val expiresAtMillis: Long
    ) : LiveActivityItem

    data class AtomicIntent(
        override val id: String,
        override val packageName: String,
        override val title: String,
        val detail: String,
        val sideText: String = "",
        val kind: AtomicIntentKind,
        val updatedAtMillis: Long = SystemClock.elapsedRealtime()
    ) : LiveActivityItem

    data class Stopwatch(
        override val id: String = "utility-stopwatch",
        override val packageName: String = "com.ios27.island",
        override val title: String = "Stopwatch",
        val accumulatedMillis: Long = 0L,
        val startedAtElapsedMillis: Long = SystemClock.elapsedRealtime(),
        val isRunning: Boolean = true,
        val lapCount: Int = 0,
        val lastLapMillis: Long = 0L
    ) : LiveActivityItem

    data class RepCounter(
        override val id: String = "utility-rep-counter",
        override val packageName: String = "com.ios27.island",
        override val title: String = "Workout Reps",
        val count: Int = 0
    ) : LiveActivityItem

    data class VoiceRecording(
        override val id: String = "voice-memo-recording",
        override val packageName: String = "com.ios27.island",
        override val title: String = "Voice Memo",
        val elapsedMillis: Long = 0L,
        val amplitude: Int = 0,
        val paused: Boolean = false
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
    val actions: List<NotificationAction> = emptyList(),
    val priorityBoost: Int = 0
)

data class ForegroundAppInfo(
    val packageName: String,
    val label: String,
    val icon: Bitmap? = null,
    val isHome: Boolean = false,
    val appEnteredTimestampMs: Long = System.currentTimeMillis()
)

data class IslandUiState(
    val mode: IslandMode = IslandMode.IDLE,
    val persistentActivities: List<LiveActivityItem> = emptyList(),
    val transientAlerts: List<TransientIslandAlert> = emptyList(),
    val alertOverrideUntilElapsedMillis: Long = 0L,
    val foregroundApp: ForegroundAppInfo? = null,
    val activePackageName: String? = null,
    val networkDownloadBytesPerSecond: Long = 0L,
    val pocketProximityNear: Boolean = false,
    val todaySteps: Int = 0,
    val walkingActive: Boolean = false,
    val ambientContrastBoost: Boolean = false,
    val softLimitPackageName: String? = null,
    val blockedActionCount: Int = 0,
    val batteryTemperatureC: Float? = null,
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val chargingPlugType: Int = 0,
    val bluetoothConnected: Boolean = false,
    val bluetoothDeviceName: String? = null,
    val ringerMode: Int = 2,
    val flashlightOn: Boolean = false,
    val torchStrengthLevel: Int = 3,
    val smartHidden: Boolean = false,
    val quickLauncherOpen: Boolean = false,
    val expandedAtElapsedMillis: Long = 0L,
    val autoCollapseAtElapsedMillis: Long = 0L,
    val activeActivityIndex: Int = 0,
    val selectedActivityId: String? = null,
    val focusLockEndsAtElapsedMillis: Long = 0L,
    val manualSwipeLockEndsAtElapsedMillis: Long = 0L,
    val sleepTimerEndsAtElapsedMillis: Long = 0L,
    val bluetoothBatteryPercent: Int? = null,
    val lowPowerPill: Boolean = false,
    val lowPowerAnimationsPaused: Boolean = false,
    val greetingExpiresAtElapsedMillis: Long = 0L,
    val flipMutedUntilElapsedMillis: Long = 0L,
    val shareTrayOpen: Boolean = false,
    val revision: Long = 0L
) {
    val activeMedia: LiveActivityItem.Media?
        get() = persistentActivities.filterIsInstance<LiveActivityItem.Media>().firstOrNull()
    val activeCall: LiveActivityItem.Call?
        get() = persistentActivities.filterIsInstance<LiveActivityItem.Call>().firstOrNull()
    val activeFallbackAudio: LiveActivityItem.AudioFallback?
        get() = persistentActivities.filterIsInstance<LiveActivityItem.AudioFallback>().firstOrNull()
    val primaryActivity: LiveActivityItem?
        get() = selectedActivityId?.let { id -> persistentActivities.firstOrNull { it.id == id } }
            ?: persistentActivities.getOrNull(activeActivityIndex.coerceIn(0, (persistentActivities.size - 1).coerceAtLeast(0)))
}

private fun activityPriority(item: LiveActivityItem): Int {
    val base = when (item) {
    is LiveActivityItem.Call -> 100
    is LiveActivityItem.AtomicIntent -> if (item.kind == AtomicIntentKind.SPORTS) 82 else 76
    is LiveActivityItem.VoiceRecording -> 88
    is LiveActivityItem.Stopwatch -> 45
    is LiveActivityItem.RepCounter -> 35
    is LiveActivityItem.VerificationCode -> 95
    is LiveActivityItem.NotificationEvent -> 90 + item.alert.priorityBoost
    is LiveActivityItem.Transfer -> 60
    is LiveActivityItem.PocketItem -> 30
    is LiveActivityItem.Media -> 80
    is LiveActivityItem.AudioFallback -> 70
    is LiveActivityItem.Progress -> 50
    is LiveActivityItem.Countdown -> 40
    }
    val cfg = IslandConfigStore.config.value
    val weight = cfg.appDeepProfiles.firstOrNull { it.packageName == item.packageName }?.priorityWeight ?: 50
    val category = when (item) {
        is LiveActivityItem.Call -> MultiplexCategory.CALLS
        is LiveActivityItem.AtomicIntent -> when (item.kind) { AtomicIntentKind.TICKET -> MultiplexCategory.DOWNLOADS_TIMERS; AtomicIntentKind.DELIVERY -> MultiplexCategory.NOTIFICATIONS; AtomicIntentKind.CALENDAR -> MultiplexCategory.DOWNLOADS_TIMERS; AtomicIntentKind.SPORTS -> MultiplexCategory.MEDIA }
        is LiveActivityItem.VoiceRecording -> MultiplexCategory.NOTIFICATIONS
        is LiveActivityItem.Stopwatch, is LiveActivityItem.RepCounter -> MultiplexCategory.DOWNLOADS_TIMERS
        is LiveActivityItem.VerificationCode -> MultiplexCategory.OTP
        is LiveActivityItem.Media, is LiveActivityItem.AudioFallback -> MultiplexCategory.MEDIA
        is LiveActivityItem.Transfer -> MultiplexCategory.DOWNLOADS_TIMERS
        is LiveActivityItem.Countdown -> MultiplexCategory.DOWNLOADS_TIMERS
        is LiveActivityItem.PocketItem -> MultiplexCategory.SHARE_GO
        is LiveActivityItem.NotificationEvent -> MultiplexCategory.NOTIFICATIONS
        is LiveActivityItem.Progress -> MultiplexCategory.DOWNLOADS_TIMERS
    }
    val categoryBonus = (cfg.categoryPriorityOrder.size - cfg.categoryPriorityOrder.indexOf(category)).coerceAtLeast(0) * 100
    return categoryBonus + base + weight - 50
}

/**
 * Process-wide observable event state. Notifications are transient overlays and never replace
 * persistent media/call/progress activities. Timers are monotonic and survive wall-clock changes.
 */
object IslandStateBus {
    private val mutableState = MutableStateFlow(IslandUiState())
    val state: StateFlow<IslandUiState> = mutableState.asStateFlow()

    @Volatile var onMediaCommand: ((packageName: String, command: String, positionMillis: Long?) -> Unit)? = null
    @Volatile var onPauseAllMedia: (() -> Unit)? = null
    @Volatile var onNotificationAction: ((String, PendingIntent?) -> Unit)? = null
    @Volatile var onToggleFlashlight: (() -> Unit)? = null
    @Volatile var onTorchStrengthChange: ((Int) -> Unit)? = null
    @Volatile var onExecuteGesture: ((IslandGestureAction) -> Unit)? = null
    @Volatile var onLaunchPackage: ((String) -> Unit)? = null
    @Volatile var onOpenLauncher: (() -> Unit)? = null
    @Volatile var onCloseLimitedApp: (() -> Unit)? = null
    @Volatile var onContinueLimitedApp: ((String) -> Unit)? = null
    @Volatile var onTemporaryDragToSide: ((Boolean) -> Unit)? = null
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
            val packageName = old.primaryActivity?.packageName ?: old.foregroundApp?.packageName
            val seconds = cfg.appDeepProfiles.firstOrNull { it.packageName == packageName }?.customCollapseSeconds?.takeIf { it >= 0f } ?: cfg.autoCollapseSeconds
            val deadline = if (mode != IslandMode.IDLE && seconds > 0f) now + (seconds * 1000f).toLong() else 0L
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
        mutableState.update { old ->
            val cfg = IslandConfigStore.config.value
            val packageName = old.primaryActivity?.packageName ?: old.foregroundApp?.packageName
            val seconds = cfg.appDeepProfiles.firstOrNull { it.packageName == packageName }?.customCollapseSeconds?.takeIf { it >= 0f } ?: cfg.autoCollapseSeconds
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
            val packageName = old.primaryActivity?.packageName ?: old.foregroundApp?.packageName
            val seconds = cfg.appDeepProfiles.firstOrNull { it.packageName == packageName }?.customCollapseSeconds?.takeIf { it >= 0f } ?: cfg.autoCollapseSeconds
            old.copy(
                expandedAtElapsedMillis = if (old.mode == IslandMode.EXPANDED) now else old.expandedAtElapsedMillis,
                autoCollapseAtElapsedMillis = if (old.mode != IslandMode.IDLE && seconds > 0f) {
                    now + (seconds * 1000f).toLong()
                } else old.autoCollapseAtElapsedMillis,
                revision = old.revision + 1
            )
        }
    }

    fun putPersistentActivity(item: LiveActivityItem) {
        mutableState.update { old ->
            val queueCap = IslandConfigStore.config.value.maxMultiplexQueueSize
            val updated = (old.persistentActivities.filterNot { existing ->
                existing.id == item.id ||
                    (item is LiveActivityItem.Media && existing is LiveActivityItem.Media && existing.packageName == item.packageName) ||
                    (item is LiveActivityItem.AudioFallback && existing is LiveActivityItem.AudioFallback && existing.packageName == item.packageName)
            } + item).sortedByDescending { activityPriority(it) }.take(queueCap)
            val locked = old.manualSwipeLockEndsAtElapsedMillis > SystemClock.elapsedRealtime()
            val selected = if (locked) old.selectedActivityId?.takeIf { id -> updated.any { it.id == id } }
                else old.selectedActivityId?.takeIf { id -> updated.any { it.id == id } } ?: updated.firstOrNull()?.id
            old.copy(persistentActivities = updated, selectedActivityId = selected, activeActivityIndex = updated.indexOfFirst { it.id == selected }.coerceAtLeast(0), revision = old.revision + 1)
        }
    }

    fun removePersistentActivity(id: String) {
        mutableState.update { old ->
            val activities = old.persistentActivities.filterNot { it.id == id }
            val nextSelected = if (old.selectedActivityId == id) activities.getOrNull(old.activeActivityIndex.coerceIn(0, (activities.size - 1).coerceAtLeast(0)))?.id else old.selectedActivityId
            old.copy(
                persistentActivities = activities,
                selectedActivityId = nextSelected,
                activeActivityIndex = activities.indexOfFirst { it.id == nextSelected }.coerceAtLeast(0),
                mode = if (activities.isEmpty() && old.transientAlerts.isEmpty()) IslandMode.IDLE else old.mode,
                revision = old.revision + 1
            )
        }
    }

    fun removePackageActivities(packageName: String) {
        mutableState.update { old ->
            val activities = old.persistentActivities.filterNot { it.packageName == packageName }
            val alerts = old.transientAlerts.filterNot { it.packageName == packageName }
            val nextSelected = old.selectedActivityId?.takeIf { selected -> activities.any { it.id == selected } } ?: activities.getOrNull(old.activeActivityIndex.coerceIn(0, (activities.size - 1).coerceAtLeast(0)))?.id
            old.copy(
                persistentActivities = activities,
                transientAlerts = alerts,
                selectedActivityId = nextSelected,
                activeActivityIndex = activities.indexOfFirst { it.id == nextSelected }.coerceAtLeast(0),
                mode = if (activities.isEmpty() && alerts.isEmpty()) IslandMode.IDLE else old.mode,
                revision = old.revision + 1
            )
        }
    }

    fun addNotification(alert: TransientIslandAlert) {
        val expanded = mutableState.value.mode == IslandMode.EXPANDED
        mutableState.update { old ->
            val updated = (old.transientAlerts.filterNot { it.id == alert.id } + alert).takeLast(12)
            val events = (old.persistentActivities.filterNot { it.id == alert.id } + LiveActivityItem.NotificationEvent(alert.id, alert.packageName, alert.title, alert))
                .sortedByDescending(::activityPriority).take(IslandConfigStore.config.value.maxMultiplexQueueSize)
            old.copy(
                transientAlerts = updated,
                alertOverrideUntilElapsedMillis = SystemClock.elapsedRealtime() + 2_500L,
                persistentActivities = events,
                selectedActivityId = old.selectedActivityId?.takeIf { id -> events.any { it.id == id } } ?: events.firstOrNull()?.id,
                activeActivityIndex = events.indexOfFirst { it.id == old.selectedActivityId }.takeIf { it >= 0 } ?: old.activeActivityIndex,
                mode = if (old.mode == IslandMode.EXPANDED) old.mode else IslandMode.COMPACT,
                revision = old.revision + 1
            )
        }
        if (expanded) recordUserInteraction() else setMode(IslandMode.COMPACT, userInitiated = false)
    }

    fun removeNotification(id: String) {
        mutableState.update { old ->
            val alerts = old.transientAlerts.filterNot { it.id == id }
            val activities = old.persistentActivities.filterNot { it.id == id }
            val selected = old.selectedActivityId?.takeIf { selectedId -> activities.any { it.id == selectedId } } ?: activities.getOrNull(old.activeActivityIndex.coerceIn(0, (activities.size - 1).coerceAtLeast(0)))?.id
            old.copy(
                transientAlerts = alerts,
                persistentActivities = activities,
                selectedActivityId = selected,
                activeActivityIndex = activities.indexOfFirst { it.id == selected }.coerceAtLeast(0),
                mode = if (alerts.isEmpty() && activities.isEmpty()) IslandMode.IDLE else old.mode,
                revision = old.revision + 1
            )
        }
    }

    fun pruneExpiredAlerts(nowElapsedMillis: Long = SystemClock.elapsedRealtime()) {
        mutableState.update { old ->
            val alerts = old.transientAlerts.filter { it.expiresAtMillis > nowElapsedMillis }
            val activities = old.persistentActivities.filterNot { item -> item is LiveActivityItem.NotificationEvent && item.alert.expiresAtMillis <= nowElapsedMillis }
            if (alerts.size == old.transientAlerts.size && activities.size == old.persistentActivities.size) old else {
                val selected = old.selectedActivityId?.takeIf { id -> activities.any { it.id == id } } ?: activities.firstOrNull()?.id
                old.copy(
                    transientAlerts = alerts,
                    persistentActivities = activities,
                    selectedActivityId = selected,
                    activeActivityIndex = activities.indexOfFirst { it.id == selected }.coerceAtLeast(0),
                    mode = if (alerts.isEmpty() && activities.isEmpty()) IslandMode.IDLE else old.mode,
                    revision = old.revision + 1
                )
            }
        }
    }

    fun updateMedia(item: LiveActivityItem.Media?) {
        mutableState.update { old ->
            val nonMedia = old.persistentActivities.filterNot { it is LiveActivityItem.Media }
            val activities = (nonMedia + listOfNotNull(item)).sortedByDescending { activityPriority(it) }.take(IslandConfigStore.config.value.maxMultiplexQueueSize)
            old.copy(
                persistentActivities = activities,
                selectedActivityId = old.selectedActivityId?.takeIf { id -> activities.any { it.id == id } } ?: activities.firstOrNull()?.id,
                activeActivityIndex = activities.indexOfFirst { it.id == old.selectedActivityId }.takeIf { it >= 0 } ?: old.activeActivityIndex.coerceIn(0, (activities.size - 1).coerceAtLeast(0)),
                mode = if (activities.isEmpty() && old.transientAlerts.isEmpty()) IslandMode.IDLE else old.mode,
                revision = old.revision + 1
            )
        }
    }

    fun cycleActivity(delta: Int) {
        val lockMillis = (IslandConfigStore.config.value.manualSwipeLockSeconds * 1_000f).toLong()
        mutableState.update { old ->
            val count = old.persistentActivities.size
            if (count <= 1) old else {
                val index = Math.floorMod(old.activeActivityIndex + delta, count)
                old.copy(activeActivityIndex = index, selectedActivityId = old.persistentActivities[index].id,
                    manualSwipeLockEndsAtElapsedMillis = SystemClock.elapsedRealtime() + lockMillis,
                    revision = old.revision + 1)
            }
        }
    }

    fun selectActivity(id: String) {
        mutableState.update { old ->
            val index = old.persistentActivities.indexOfFirst { it.id == id }
            if (index < 0) old else old.copy(selectedActivityId = id, activeActivityIndex = index, revision = old.revision + 1)
        }
    }

    fun removeActivity(id: String) = removePersistentActivity(id)

    fun toggleStopwatch() {
        val current = mutableState.value.persistentActivities.filterIsInstance<LiveActivityItem.Stopwatch>().firstOrNull()
        val now = SystemClock.elapsedRealtime()
        when {
            current == null -> putPersistentActivity(LiveActivityItem.Stopwatch(startedAtElapsedMillis = now))
            current.isRunning -> putPersistentActivity(current.copy(accumulatedMillis = current.accumulatedMillis + now - current.startedAtElapsedMillis, isRunning = false))
            else -> putPersistentActivity(current.copy(startedAtElapsedMillis = now, isRunning = true))
        }
    }

    fun lapStopwatch() {
        val item = mutableState.value.persistentActivities.filterIsInstance<LiveActivityItem.Stopwatch>().firstOrNull() ?: return
        val now = SystemClock.elapsedRealtime()
        val total = item.accumulatedMillis + if (item.isRunning) now - item.startedAtElapsedMillis else 0L
        putPersistentActivity(item.copy(lapCount = item.lapCount + 1, lastLapMillis = total))
    }

    fun incrementRepCounter() {
        val item = mutableState.value.persistentActivities.filterIsInstance<LiveActivityItem.RepCounter>().firstOrNull()
        putPersistentActivity((item ?: LiveActivityItem.RepCounter()).copy(count = (item?.count ?: 0) + 1))
    }

    fun resetRepCounter() = removePersistentActivity("utility-rep-counter")

    fun startFocusLock(durationMinutes: Int) {
        val deadline = SystemClock.elapsedRealtime() + durationMinutes.coerceIn(1, 180) * 60_000L
        mutableState.update { it.copy(focusLockEndsAtElapsedMillis = deadline, revision = it.revision + 1) }
        putPersistentActivity(LiveActivityItem.Countdown("focus-lock", title = "Focus", durationMillis = durationMinutes * 60_000L, remainingMillis = durationMinutes * 60_000L, endsAtElapsedMillis = deadline))
        setMode(IslandMode.COMPACT, userInitiated = false)
    }

    fun stopFocusLock() {
        mutableState.update { it.copy(focusLockEndsAtElapsedMillis = 0L, revision = it.revision + 1) }
        removePersistentActivity("focus-lock")
    }

    fun setSleepTimer(minutes: Int) {
        val deadline = if (minutes <= 0) 0L else SystemClock.elapsedRealtime() + minutes.coerceAtMost(180) * 60_000L
        mutableState.update { it.copy(sleepTimerEndsAtElapsedMillis = deadline, revision = it.revision + 1) }
    }

    fun updatePowerMode(lowPower: Boolean) {
        mutableState.update { it.copy(lowPowerPill = lowPower, lowPowerAnimationsPaused = if (lowPower) it.lowPowerAnimationsPaused else false, revision = it.revision + 1) }
    }

    fun setLowPowerAnimationsPaused(paused: Boolean) {
        mutableState.update { it.copy(lowPowerAnimationsPaused = paused, revision = it.revision + 1) }
    }

    fun showGreeting(durationMillis: Long = 2_500L) {
        mutableState.update { it.copy(greetingExpiresAtElapsedMillis = SystemClock.elapsedRealtime() + durationMillis, revision = it.revision + 1) }
    }

    fun setFlipMuted(durationMillis: Long = 2_500L) {
        mutableState.update { it.copy(flipMutedUntilElapsedMillis = SystemClock.elapsedRealtime() + durationMillis, revision = it.revision + 1) }
    }

    fun setBluetoothBattery(percent: Int?) {
        mutableState.update { it.copy(bluetoothBatteryPercent = percent?.takeIf { value -> value in 0..100 }, revision = it.revision + 1) }
    }

    fun addPocketItem(item: LiveActivityItem.PocketItem) = putPersistentActivity(item)

    fun setShareTrayOpen(open: Boolean) {
        mutableState.update { it.copy(shareTrayOpen = open, revision = it.revision + 1) }
    }

    fun tickTime() {
        val now = SystemClock.elapsedRealtime()
        val cfg = IslandConfigStore.config.value
        mutableState.update { old ->
            val greeting = old.greetingExpiresAtElapsedMillis.takeIf { it > now } ?: 0L
            val muted = old.flipMutedUntilElapsedMillis.takeIf { it > now } ?: 0L
            val pausedMediaExpired = old.activeMedia?.let { media ->
                !media.isPlaying && cfg.mediaCollapseAfterPauseSeconds >= 0f &&
                    now - media.updatedAtMillis >= cfg.mediaCollapseAfterPauseSeconds * 1_000f
            } == true
            val collapseDue = old.autoCollapseAtElapsedMillis > 0L && now >= old.autoCollapseAtElapsedMillis
            if (old.sleepTimerEndsAtElapsedMillis > 0L || old.focusLockEndsAtElapsedMillis > 0L || greeting != old.greetingExpiresAtElapsedMillis || muted != old.flipMutedUntilElapsedMillis || collapseDue || pausedMediaExpired) {
                old.copy(greetingExpiresAtElapsedMillis = greeting, flipMutedUntilElapsedMillis = muted,
                    mode = if (collapseDue || pausedMediaExpired) IslandMode.IDLE else old.mode,
                    autoCollapseAtElapsedMillis = if (collapseDue || pausedMediaExpired) 0L else old.autoCollapseAtElapsedMillis,
                    revision = old.revision + 1)
            } else old
        }
    }

    fun updateForegroundApp(app: ForegroundAppInfo?) {
        mutableState.update { it.copy(foregroundApp = app, activePackageName = app?.packageName, revision = it.revision + 1) }
    }

    fun setSmartHidden(hidden: Boolean) {
        mutableState.update { it.copy(smartHidden = hidden, revision = it.revision + 1) }
    }

    fun setAmbientContrastBoost(enabled: Boolean) {
        mutableState.update { if (it.ambientContrastBoost == enabled) it else it.copy(ambientContrastBoost = enabled, revision = it.revision + 1) }
    }

    fun setSoftLimit(packageName: String?) {
        mutableState.update { if (it.softLimitPackageName == packageName) it else it.copy(softLimitPackageName = packageName, revision = it.revision + 1) }
    }

    fun updateStepPace(steps: Int, walking: Boolean) {
        mutableState.update { if (it.todaySteps == steps && it.walkingActive == walking) it else it.copy(todaySteps = steps, walkingActive = walking, revision = it.revision + 1) }
    }

    fun signalBlockedAction() {
        mutableState.update { it.copy(blockedActionCount = it.blockedActionCount + 1, revision = it.revision + 1) }
    }

    fun setPocketProximityNear(near: Boolean) {
        mutableState.update { if (it.pocketProximityNear == near) it else it.copy(pocketProximityNear = near, revision = it.revision + 1) }
    }

    fun setNetworkDownloadSpeed(bytesPerSecond: Long) {
        mutableState.update { it.copy(networkDownloadBytesPerSecond = bytesPerSecond.coerceAtLeast(0L), revision = it.revision + 1) }
    }

    fun setBattery(percent: Int, charging: Boolean, plugType: Int = 0, temperatureC: Float? = null) {
        mutableState.update { it.copy(batteryPercent = percent.coerceIn(0, 100), isCharging = charging, chargingPlugType = plugType, batteryTemperatureC = temperatureC, revision = it.revision + 1) }
    }

    fun setBluetooth(connected: Boolean, deviceName: String? = null) {
        mutableState.update { it.copy(bluetoothConnected = connected, bluetoothDeviceName = deviceName, revision = it.revision + 1) }
    }

    fun setRingerMode(mode: Int) {
        mutableState.update { it.copy(ringerMode = mode, revision = it.revision + 1) }
    }

    fun setTorchStrengthLevel(level: Int) {
        mutableState.update { it.copy(torchStrengthLevel = level.coerceIn(1, 5), revision = it.revision + 1) }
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
