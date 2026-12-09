package com.ios27.island.data

import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.LruCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class CachedAppVisual(
    val packageName: String,
    val appLabel: String,
    val icon: ImageBitmap?,
    val accentColor: Color
)

enum class CallPhase {
    NONE,
    RINGING,
    DIALING,
    ACTIVE
}

enum class IslandSlotType {
    CALL,
    TIMER,
    TRANSFER,
    NOTIFICATION,
    MEDIA,
    DEVICE_EVENT,
    APP_SPARK,
    MANUAL_HUB
}

data class MediaTransportCallbacks(
    val onPlayPause: () -> Unit = {},
    val onNext: () -> Unit = {},
    val onPrevious: () -> Unit = {},
    val onSeekTo: (Long) -> Unit = {}
)

data class MediaActivity(
    val packageName: String,
    val title: String = "",
    val artist: String = "",
    val isPlaying: Boolean = false,
    val isInAppAudioOnly: Boolean = false,
    val albumArt: ImageBitmap? = null,
    val durationMs: Long = 0L,
    val positionMs: Long = 0L,
    val updatedAtElapsedMs: Long = android.os.SystemClock.elapsedRealtime()
)

data class CallActivity(
    val phase: CallPhase = CallPhase.NONE,
    val callerName: String = "",
    val packageName: String = "com.samsung.android.dialer",
    val connectedAtElapsedMs: Long = 0L,
    val isVoip: Boolean = false
)

data class TimerActivity(
    val key: String,
    val packageName: String,
    val label: String,
    val baseWhenEpochMs: Long,
    val isCountdown: Boolean = false
)

data class TransferActivity(
    val key: String,
    val packageName: String,
    val title: String,
    val progress: Int,
    val maxProgress: Int,
    val indeterminate: Boolean = false,
    val completed: Boolean = false
)

data class NotificationActionChip(
    val label: String,
    val pendingIntent: PendingIntent
)

data class NotificationBanner(
    val key: String,
    val packageName: String,
    val title: String,
    val body: String,
    val actions: List<NotificationActionChip> = emptyList(),
    val contentIntent: PendingIntent? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

data class AppSparkEvent(
    val packageName: String,
    val appLabel: String,
    val triggeredAtMs: Long = System.currentTimeMillis()
)

data class DeviceActivityEvent(
    val title: String,
    val subtitle: String,
    val accentColor: Color,
    val triggeredAtMs: Long = System.currentTimeMillis()
)

data class DetectedCutoutDp(
    val centerOffsetXDp: Float,
    val widthDp: Float,
    val heightDp: Float
)

data class IslandRuntimeState(
    val foregroundPackage: String = "",
    val isLandscape: Boolean = false,
    val isFullscreenImmersive: Boolean = false,
    val isExpanded: Boolean = false,
    val isManualExtended: Boolean = false,
    val manualExtendedAtMs: Long = 0L,
    val isTorchOn: Boolean = false,
    val swapPrimarySecondary: Boolean = false,
    val detectedCutout: DetectedCutoutDp? = null,
    val media: MediaActivity? = null,
    val call: CallActivity = CallActivity(),
    val timer: TimerActivity? = null,
    val transfer: TransferActivity? = null,
    val notification: NotificationBanner? = null,
    val appSpark: AppSparkEvent? = null,
    val deviceEvent: DeviceActivityEvent? = null
) {
    /** Ordered list of active concurrent slots so primary + companion mini pill can run fluidly */
    val activeSlots: List<IslandSlotType>
        get() = buildList {
            if (call.phase != CallPhase.NONE) add(IslandSlotType.CALL)
            if (notification != null) add(IslandSlotType.NOTIFICATION)
            if (transfer != null) add(IslandSlotType.TRANSFER)
            if (timer != null) add(IslandSlotType.TIMER)
            if (media != null && media.isPlaying) add(IslandSlotType.MEDIA)
            if (deviceEvent != null) add(IslandSlotType.DEVICE_EVENT)
            if (appSpark != null) add(IslandSlotType.APP_SPARK)
            if (isEmpty() && (isManualExtended || isExpanded)) add(IslandSlotType.MANUAL_HUB)
        }

    val primarySlot: IslandSlotType?
        get() {
            val slots = activeSlots
            if (slots.isEmpty()) return null
            return if (swapPrimarySecondary && slots.size >= 2) slots[1] else slots[0]
        }

    val secondarySlot: IslandSlotType?
        get() {
            val slots = activeSlots
            if (slots.size < 2) return null
            return if (swapPrimarySecondary) slots[0] else slots[1]
        }

    val hasActiveContent: Boolean
        get() = activeSlots.isNotEmpty() || isExpanded

    val activePackageName: String
        get() = packageForSlot(primarySlot) ?: foregroundPackage

    fun packageForSlot(slot: IslandSlotType?): String? = when (slot) {
        IslandSlotType.CALL -> call.packageName
        IslandSlotType.NOTIFICATION -> notification?.packageName
        IslandSlotType.TRANSFER -> transfer?.packageName
        IslandSlotType.TIMER -> timer?.packageName
        IslandSlotType.MEDIA -> media?.packageName
        IslandSlotType.APP_SPARK -> appSpark?.packageName
        else -> foregroundPackage.takeIf { it.isNotBlank() }
    }
}

object IslandStateBus {
    private val ignoredSystemPackages = setOf(
        "com.ios27.island",
        "com.android.systemui",
        "com.sec.android.app.launcher",
        "com.samsung.android.honeyboard",
        "com.google.android.inputmethod.latin",
        "com.android.permissioncontroller",
        "com.google.android.permissioncontroller",
        "android"
    )

    private val visualCache = LruCache<String, CachedAppVisual>(48)

    private val _state = MutableStateFlow(IslandRuntimeState())
    val state: StateFlow<IslandRuntimeState> = _state.asStateFlow()

    @Volatile
    var mediaTransport: MediaTransportCallbacks = MediaTransportCallbacks()

    fun onForegroundAppChanged(context: Context, rawPackageName: String?) {
        val pkg = rawPackageName?.trim().orEmpty()
        if (pkg.isEmpty() || pkg in ignoredSystemPackages) return

        val previous = _state.value.foregroundPackage
        if (pkg == previous) return

        val visual = getOrLoadAppVisual(context, pkg)
        val spark = if (IslandConfig.settings.value.showAppOpenSpark) {
            AppSparkEvent(packageName = pkg, appLabel = visual.appLabel)
        } else {
            null
        }

        _state.update {
            it.copy(
                foregroundPackage = pkg,
                appSpark = spark
            )
        }
    }

    fun clearAppSpark(triggeredAtMs: Long) {
        _state.update { current ->
            if (current.appSpark?.triggeredAtMs == triggeredAtMs) {
                current.copy(appSpark = null)
            } else {
                current
            }
        }
    }

    fun triggerDeviceEvent(title: String, subtitle: String, accentColor: Color) {
        _state.update {
            it.copy(
                deviceEvent = DeviceActivityEvent(
                    title = title,
                    subtitle = subtitle,
                    accentColor = accentColor
                )
            )
        }
    }

    fun clearDeviceEvent(triggeredAtMs: Long) {
        _state.update { current ->
            if (current.deviceEvent?.triggeredAtMs == triggeredAtMs) {
                current.copy(deviceEvent = null)
            } else {
                current
            }
        }
    }

    fun setManualExtended(extended: Boolean) {
        _state.update {
            it.copy(
                isManualExtended = extended,
                manualExtendedAtMs = if (extended) System.currentTimeMillis() else 0L,
                isExpanded = if (!extended) false else it.isExpanded
            )
        }
    }

    fun toggleSwapSlots() {
        _state.update {
            if (it.activeSlots.size >= 2) {
                it.copy(swapPrimarySecondary = !it.swapPrimarySecondary)
            } else {
                it.copy(swapPrimarySecondary = false)
            }
        }
    }

    fun setTorchState(on: Boolean) {
        _state.update { it.copy(isTorchOn = on) }
    }

    fun updateDetectedCutout(cutout: DetectedCutoutDp?) {
        _state.update { it.copy(detectedCutout = cutout) }
    }

    fun updateMedia(media: MediaActivity?) {
        _state.update {
            val next = it.copy(media = media)
            if (next.activeSlots.size < 2) next.copy(swapPrimarySecondary = false) else next
        }
    }

    fun updateInAppAudioActive(context: Context, activePackage: String?, isPlaying: Boolean) {
        val currentMedia = _state.value.media
        if (currentMedia != null && !currentMedia.isInAppAudioOnly && currentMedia.isPlaying) {
            return
        }

        if (!isPlaying) {
            if (currentMedia?.isInAppAudioOnly == true) {
                _state.update { it.copy(media = null) }
            }
            return
        }

        val targetPkg = activePackage?.takeIf { it !in ignoredSystemPackages }
            ?: _state.value.foregroundPackage
        if (targetPkg.isEmpty()) return

        val label = getOrLoadAppVisual(context, targetPkg).appLabel
        _state.update {
            it.copy(
                media = MediaActivity(
                    packageName = targetPkg,
                    title = label,
                    artist = "Playing audio",
                    isPlaying = true,
                    isInAppAudioOnly = true
                )
            )
        }
    }

    fun updateCall(call: CallActivity) {
        _state.update {
            val next = it.copy(call = call)
            if (next.activeSlots.size < 2) next.copy(swapPrimarySecondary = false) else next
        }
    }

    fun updateTimer(timer: TimerActivity?) {
        _state.update {
            val next = it.copy(timer = timer)
            if (next.activeSlots.size < 2) next.copy(swapPrimarySecondary = false) else next
        }
    }

    fun updateTransfer(transfer: TransferActivity?) {
        _state.update {
            val next = it.copy(transfer = transfer)
            if (next.activeSlots.size < 2) next.copy(swapPrimarySecondary = false) else next
        }
    }

    fun showNotification(banner: NotificationBanner) {
        _state.update { it.copy(notification = banner) }
    }

    fun dismissNotification(key: String? = null) {
        _state.update { current ->
            if (key == null || current.notification?.key == key) {
                val next = current.copy(notification = null)
                if (next.activeSlots.size < 2) next.copy(swapPrimarySecondary = false) else next
            } else {
                current
            }
        }
    }

    fun setExpanded(expanded: Boolean) {
        _state.update {
            it.copy(
                isExpanded = expanded,
                isManualExtended = if (!expanded) false else it.isManualExtended
            )
        }
    }

    fun updateEnvironment(isLandscape: Boolean, isFullscreen: Boolean) {
        _state.update {
            it.copy(
                isLandscape = isLandscape,
                isFullscreenImmersive = isFullscreen,
                isExpanded = if (isLandscape || isFullscreen) false else it.isExpanded,
                isManualExtended = if (isLandscape || isFullscreen) false else it.isManualExtended
            )
        }
    }

    fun getOrLoadAppVisual(context: Context, packageName: String): CachedAppVisual {
        visualCache.get(packageName)?.let { return it }

        val pm = context.packageManager
        var label = packageName.substringAfterLast('.')
        var bitmap: Bitmap? = null

        try {
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getApplicationInfo(packageName, PackageManager.ApplicationInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getApplicationInfo(packageName, 0)
            }
            label = pm.getApplicationLabel(appInfo).toString()
            val drawable = pm.getApplicationIcon(appInfo)
            bitmap = drawableToBitmap(drawable, 96)
        } catch (_: Exception) {
            try {
                val drawable = pm.getApplicationIcon(packageName)
                bitmap = drawableToBitmap(drawable, 96)
            } catch (_: Exception) {
            }
        }

        val accent = bitmap?.let { extractVibrantAccent(it) } ?: Color(0xFF38BDF8)
        val cached = CachedAppVisual(
            packageName = packageName,
            appLabel = label,
            icon = bitmap?.asImageBitmap(),
            accentColor = accent
        )
        visualCache.put(packageName, cached)
        return cached
    }

    private fun drawableToBitmap(drawable: Drawable, sizePx: Int): Bitmap {
        if (drawable is BitmapDrawable && drawable.bitmap != null) {
            return Bitmap.createScaledBitmap(drawable.bitmap, sizePx, sizePx, true)
        }
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        drawable.setBounds(0, 0, canvas.width, canvas.height)
        drawable.draw(canvas)
        return bmp
    }

    private fun extractVibrantAccent(bitmap: Bitmap): Color {
        var rSum = 0L
        var gSum = 0L
        var bSum = 0L
        var count = 0L

        val step = 4
        for (x in 0 until bitmap.width step step) {
            for (y in 0 until bitmap.height step step) {
                val px = bitmap.getPixel(x, y)
                val alpha = (px ushr 24) and 0xFF
                if (alpha < 180) continue
                val r = (px ushr 16) and 0xFF
                val g = (px ushr 8) and 0xFF
                val b = px and 0xFF
                val maxC = maxOf(r, g, b)
                val minC = minOf(r, g, b)
                if (maxC > 65 && (maxC - minC) > 35) {
                    rSum += r
                    gSum += g
                    bSum += b
                    count++
                }
            }
        }

        return if (count > 0L) {
            Color(
                red = (rSum / count).toInt().coerceIn(80, 255),
                green = (gSum / count).toInt().coerceIn(80, 255),
                blue = (bSum / count).toInt().coerceIn(80, 255)
            )
        } else {
            Color(0xFF38BDF8)
        }
    }
}
