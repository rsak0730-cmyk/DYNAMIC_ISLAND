package com.ios27.island.data

import android.app.PendingIntent
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.os.SystemClock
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
    OTP,
    PRIVACY,
    NAVIGATION,
    BLUETOOTH,
    DATA_ALERT,
    NOTIFICATION,
    TRANSFER,
    FOCUS_TIMER,
    TIMER,
    MEDIA,
    CHARGING,
    DEVICE_EVENT,
    APP_SPARK,
    FLIP_CLOCK,
    MANUAL_HUB
}

enum class QuickHubPage {
    ACTIONS,
    DROPZONE,
    CALC,
    UPI_QR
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
    val playbackSpeed: Float = 1.0f,
    val updatedAtElapsedMs: Long = SystemClock.elapsedRealtime()
) {
    fun liveProgressFraction(nowElapsedMs: Long = SystemClock.elapsedRealtime()): Float? {
        if (durationMs <= 0L) return null
        val elapsedDelta = if (isPlaying) {
            ((nowElapsedMs - updatedAtElapsedMs).coerceAtLeast(0L) * playbackSpeed).toLong()
        } else {
            0L
        }
        val currentPos = (positionMs + elapsedDelta).coerceIn(0L, durationMs)
        return (currentPos.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f)
    }
}

data class ChargingActivity(
    val isCharging: Boolean = false,
    val batteryPercent: Int = 0,
    val isFastCharging: Boolean = false
)

data class CallActivity(
    val phase: CallPhase = CallPhase.NONE,
    val callerName: String = "",
    val packageName: String = "com.samsung.android.dialer",
    val connectedAtElapsedMs: Long = 0L,
    val isVoip: Boolean = false
)

data class NavigationActivity(
    val key: String,
    val packageName: String,
    val distanceText: String,
    val instructionText: String
)

data class SwipeSliderHud(
    val fraction: Float,
    val updatedAtMs: Long = System.currentTimeMillis()
)

data class OtpActivity(
    val code: String,
    val sender: String,
    val packageName: String,
    val detectedAtMs: Long = System.currentTimeMillis()
)

data class BluetoothDeviceActivity(
    val deviceName: String,
    val batteryPercent: Int,
    val connectedAtMs: Long = System.currentTimeMillis()
)

data class PrivacyRadarActivity(
    val cameraActive: Boolean,
    val micActive: Boolean,
    val packageName: String
)

data class DataBurnActivity(
    val sessionUsedMb: Int,
    val speedKbps: Int
)

data class FocusSessionActivity(
    val endEpochMs: Long,
    val totalMinutes: Int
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
) {
    val realFraction: Float?
        get() = if (indeterminate || maxProgress <= 0) null else (progress.toFloat() / maxProgress.toFloat()).coerceIn(0f, 1f)
}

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

data class GamerHudMetrics(
    val tempCelsius: Float = 34.0f,
    val netSpeedKbps: Int = 0,
    val dndShieldActive: Boolean = false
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
    /** Automatically pops out the extended pill for 1 second when a big activity starts */
    val isBigActivityAutoExtended: Boolean = false,
    val bigActivityTick: Long = 0L,
    val quickHubPage: QuickHubPage = QuickHubPage.ACTIONS,
    val isFlipClockGlance: Boolean = false,
    val flipClockAtMs: Long = 0L,
    val isTorchOn: Boolean = false,
    val promotedSlot: IslandSlotType? = null,
    val isSecondaryTucked: Boolean = false,
    val isRingerSilent: Boolean = false,
    val petJumpTick: Long = 0L,
    val detectedCutout: DetectedCutoutDp? = null,
    val swipeHud: SwipeSliderHud? = null,
    val beatBands: List<Float> = listOf(0.2f, 0.35f, 0.5f, 0.35f, 0.2f),
    val sessionSteps: Int = 0,
    val liveNetSpeedKbps: Int = 0,
    val gamerHud: GamerHudMetrics = GamerHudMetrics(),
    val dropZoneItems: List<String> = emptyList(),
    val charging: ChargingActivity = ChargingActivity(),
    val media: MediaActivity? = null,
    val call: CallActivity = CallActivity(),
    val navigation: NavigationActivity? = null,
    val otp: OtpActivity? = null,
    val bluetooth: BluetoothDeviceActivity? = null,
    val privacy: PrivacyRadarActivity? = null,
    val dataAlert: DataBurnActivity? = null,
    val focusSession: FocusSessionActivity? = null,
    val timer: TimerActivity? = null,
    val transfer: TransferActivity? = null,
    val notification: NotificationBanner? = null,
    val appSpark: AppSparkEvent? = null,
    val deviceEvent: DeviceActivityEvent? = null
) {
    val activeMiniSlots: List<IslandSlotType>
        get() {
            if (isSecondaryTucked) return emptyList()
            return buildList {
                if (call.phase != CallPhase.NONE) add(IslandSlotType.CALL)
                if (otp != null) add(IslandSlotType.OTP)
                if (privacy != null && (privacy.cameraActive || privacy.micActive)) add(IslandSlotType.PRIVACY)
                if (navigation != null) add(IslandSlotType.NAVIGATION)
                if (bluetooth != null) add(IslandSlotType.BLUETOOTH)
                if (dataAlert != null) add(IslandSlotType.DATA_ALERT)
                if (notification != null) add(IslandSlotType.NOTIFICATION)
                if (transfer != null) add(IslandSlotType.TRANSFER)
                if (focusSession != null) add(IslandSlotType.FOCUS_TIMER)
                if (timer != null) add(IslandSlotType.TIMER)
                if (media != null && media.isPlaying) add(IslandSlotType.MEDIA)
                if (charging.isCharging && IslandConfig.settings.value.alwaysShowChargingPill) {
                    add(IslandSlotType.CHARGING)
                }
                if (deviceEvent != null) add(IslandSlotType.DEVICE_EVENT)
                if (appSpark != null) add(IslandSlotType.APP_SPARK)
            }.take(6)
        }

    val primarySlot: IslandSlotType?
        get() = promotedSlot ?: activeMiniSlots.firstOrNull()

    val isExtendedShown: Boolean
        get() = isExpanded || isManualExtended || isBigActivityAutoExtended || isFlipClockGlance || swipeHud != null

    val hasActiveContent: Boolean
        get() = activeMiniSlots.isNotEmpty() || isExtendedShown

    val activePackageName: String
        get() = packageForSlot(primarySlot) ?: foregroundPackage

    fun packageForSlot(slot: IslandSlotType?): String? = when (slot) {
        IslandSlotType.CALL -> call.packageName
        IslandSlotType.OTP -> otp?.packageName
        IslandSlotType.PRIVACY -> privacy?.packageName
        IslandSlotType.NAVIGATION -> navigation?.packageName
        IslandSlotType.TRANSFER -> transfer?.packageName
        IslandSlotType.TIMER -> timer?.packageName
        IslandSlotType.NOTIFICATION -> notification?.packageName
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
        val spark = if (IslandConfig.settings.value.showAppOpenSpark && pkg !in IslandConfig.settings.value.mutedPackages) {
            AppSparkEvent(packageName = pkg, appLabel = visual.appLabel)
        } else {
            null
        }

        _state.update {
            it.copy(
                foregroundPackage = pkg,
                appSpark = spark,
                isSecondaryTucked = false
            )
        }
    }

    fun clearAppSpark(triggeredAtMs: Long) {
        _state.update { current ->
            if (current.appSpark?.triggeredAtMs == triggeredAtMs) current.copy(appSpark = null) else current
        }
    }

    fun dismissBigActivityAutoExtend(tick: Long) {
        _state.update { current ->
            if (current.bigActivityTick == tick) {
                current.copy(isBigActivityAutoExtended = false)
            } else {
                current
            }
        }
    }

    fun updateCharging(isCharging: Boolean, batteryPercent: Int, isFastCharging: Boolean) {
        val wasCharging = _state.value.charging.isCharging
        val nowMs = System.currentTimeMillis()
        _state.update {
            it.copy(
                charging = ChargingActivity(
                    isCharging = isCharging,
                    batteryPercent = batteryPercent.coerceIn(0, 100),
                    isFastCharging = isFastCharging
                ),
                isBigActivityAutoExtended = if (isCharging && !wasCharging) true else it.isBigActivityAutoExtended,
                bigActivityTick = if (isCharging && !wasCharging) nowMs else it.bigActivityTick,
                promotedSlot = if (isCharging && !wasCharging) IslandSlotType.CHARGING else it.promotedSlot
            )
        }
    }

    fun promoteSlot(slot: IslandSlotType) {
        _state.update {
            it.copy(
                promotedSlot = slot,
                isExpanded = true,
                isManualExtended = true,
                isBigActivityAutoExtended = false
            )
        }
    }

    fun showVolumeHud(fraction: Float) {
        _state.update {
            it.copy(
                swipeHud = SwipeSliderHud(fraction = fraction.coerceIn(0f, 1f))
            )
        }
    }

    fun clearSwipeHud(updatedAtMs: Long) {
        _state.update { current ->
            if (current.swipeHud?.updatedAtMs == updatedAtMs) current.copy(swipeHud = null) else current
        }
    }

    fun updateNavigation(nav: NavigationActivity?) {
        _state.update { it.copy(navigation = nav, isSecondaryTucked = false) }
    }

    fun tuckSecondaryPill(tucked: Boolean) {
        _state.update { it.copy(isSecondaryTucked = tucked) }
    }

    fun triggerOtp(otp: OtpActivity) {
        val nowMs = System.currentTimeMillis()
        _state.update {
            it.copy(
                otp = otp,
                promotedSlot = IslandSlotType.OTP,
                isBigActivityAutoExtended = true,
                bigActivityTick = nowMs,
                isSecondaryTucked = false
            )
        }
    }

    fun clearOtp(detectedAtMs: Long? = null) {
        _state.update { current ->
            if (detectedAtMs == null || current.otp?.detectedAtMs == detectedAtMs) {
                current.copy(otp = null)
            } else {
                current
            }
        }
    }

    fun triggerBluetoothConnected(deviceName: String, batteryPercent: Int) {
        val nowMs = System.currentTimeMillis()
        _state.update {
            it.copy(
                bluetooth = BluetoothDeviceActivity(deviceName = deviceName, batteryPercent = batteryPercent),
                promotedSlot = IslandSlotType.BLUETOOTH,
                isBigActivityAutoExtended = true,
                bigActivityTick = nowMs,
                isSecondaryTucked = false
            )
        }
    }

    fun clearBluetooth(connectedAtMs: Long) {
        _state.update { current ->
            if (current.bluetooth?.connectedAtMs == connectedAtMs) current.copy(bluetooth = null) else current
        }
    }

    fun updatePrivacyRadar(cameraActive: Boolean, micActive: Boolean) {
        if (!IslandConfig.settings.value.privacyRadarEnabled || (!cameraActive && !micActive)) {
            _state.update { it.copy(privacy = null) }
            return
        }
        val pkg = _state.value.foregroundPackage
        val nowMs = System.currentTimeMillis()
        _state.update {
            it.copy(
                privacy = PrivacyRadarActivity(
                    cameraActive = cameraActive,
                    micActive = micActive,
                    packageName = pkg
                ),
                promotedSlot = IslandSlotType.PRIVACY,
                isBigActivityAutoExtended = true,
                bigActivityTick = nowMs
            )
        }
    }

    fun updateDataAlert(alert: DataBurnActivity?) {
        val nowMs = System.currentTimeMillis()
        _state.update {
            it.copy(
                dataAlert = alert,
                promotedSlot = if (alert != null) IslandSlotType.DATA_ALERT else it.promotedSlot,
                isBigActivityAutoExtended = if (alert != null) true else it.isBigActivityAutoExtended,
                bigActivityTick = if (alert != null) nowMs else it.bigActivityTick
            )
        }
    }

    fun startFocusSession(minutes: Int) {
        val endMs = System.currentTimeMillis() + (minutes * 60_000L)
        _state.update {
            it.copy(
                focusSession = FocusSessionActivity(endEpochMs = endMs, totalMinutes = minutes),
                isManualExtended = false,
                isExpanded = false,
                isBigActivityAutoExtended = false
            )
        }
    }

    fun stopFocusSession() {
        _state.update { it.copy(focusSession = null) }
    }

    fun updateSessionSteps(steps: Int) {
        _state.update { it.copy(sessionSteps = steps.coerceAtLeast(0)) }
    }

    fun updateLiveTelemetry(netSpeedKbps: Int, tempCelsius: Float) {
        _state.update {
            it.copy(
                liveNetSpeedKbps = netSpeedKbps,
                gamerHud = it.gamerHud.copy(tempCelsius = tempCelsius, netSpeedKbps = netSpeedKbps)
            )
        }
    }

    fun toggleGamerDndShield() {
        _state.update {
            it.copy(gamerHud = it.gamerHud.copy(dndShieldActive = !it.gamerHud.dndShieldActive))
        }
    }

    fun updateBeatBands(bands: List<Float>) {
        if (bands.size == 5) {
            _state.update { it.copy(beatBands = bands) }
        }
    }

    fun stashClipboardText(context: Context) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        val text = cm.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString()?.trim().orEmpty()
        if (text.isEmpty()) return
        _state.update { current ->
            val updated = (listOf(text) + current.dropZoneItems.filterNot { it == text }).take(3)
            current.copy(dropZoneItems = updated)
        }
    }

    fun copyFromDropZone(context: Context, text: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cm.setPrimaryClip(ClipData.newPlainText("Island DropZone", text))
    }

    fun triggerFlipClockGlance() {
        _state.update {
            it.copy(
                isFlipClockGlance = true,
                flipClockAtMs = System.currentTimeMillis(),
                petJumpTick = System.currentTimeMillis()
            )
        }
    }

    fun clearFlipClockGlance(atMs: Long) {
        _state.update { current ->
            if (current.flipClockAtMs == atMs) current.copy(isFlipClockGlance = false) else current
        }
    }

    fun setQuickHubPage(page: QuickHubPage) {
        _state.update { it.copy(quickHubPage = page, manualExtendedAtMs = System.currentTimeMillis()) }
    }

    fun setRingerSilent(silent: Boolean) {
        _state.update { it.copy(isRingerSilent = silent) }
    }

    fun triggerPetJump() {
        _state.update { it.copy(petJumpTick = System.currentTimeMillis()) }
    }

    fun triggerDeviceEvent(title: String, subtitle: String, accentColor: Color) {
        val nowMs = System.currentTimeMillis()
        _state.update {
            it.copy(
                deviceEvent = DeviceActivityEvent(
                    title = title,
                    subtitle = subtitle,
                    accentColor = accentColor
                ),
                promotedSlot = IslandSlotType.DEVICE_EVENT,
                isBigActivityAutoExtended = true,
                bigActivityTick = nowMs
            )
        }
    }

    fun clearDeviceEvent(triggeredAtMs: Long) {
        _state.update { current ->
            if (current.deviceEvent?.triggeredAtMs == triggeredAtMs) current.copy(deviceEvent = null) else current
        }
    }

    fun setManualExtended(extended: Boolean) {
        _state.update {
            it.copy(
                isManualExtended = extended,
                manualExtendedAtMs = if (extended) System.currentTimeMillis() else 0L,
                quickHubPage = if (extended) QuickHubPage.ACTIONS else it.quickHubPage,
                isExpanded = extended,
                isBigActivityAutoExtended = false,
                promotedSlot = if (!extended) null else it.promotedSlot,
                isSecondaryTucked = false,
                petJumpTick = if (extended) System.currentTimeMillis() else it.petJumpTick
            )
        }
    }

    fun setTorchState(on: Boolean) {
        _state.update { it.copy(isTorchOn = on) }
    }

    fun updateDetectedCutout(cutout: DetectedCutoutDp?) {
        _state.update { it.copy(detectedCutout = cutout) }
        if (cutout != null && IslandConfig.settings.value.autoFitCameraCutout) {
            IslandConfig.applyDetectedCutoutDp(
                centerOffsetXDp = cutout.centerOffsetXDp,
                widthDp = cutout.widthDp,
                heightDp = cutout.heightDp
            )
        }
    }

    fun updateMedia(media: MediaActivity?) {
        _state.update { it.copy(media = media) }
    }

    fun updateInAppAudioActive(context: Context, activePackage: String?, isPlaying: Boolean) {
        val currentMedia = _state.value.media
        if (currentMedia != null && !currentMedia.isInAppAudioOnly && currentMedia.isPlaying) return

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
        val nowMs = System.currentTimeMillis()
        val isBigCall = call.phase != CallPhase.NONE
        _state.update {
            it.copy(
                call = call,
                promotedSlot = if (isBigCall) IslandSlotType.CALL else it.promotedSlot,
                isBigActivityAutoExtended = isBigCall,
                bigActivityTick = if (isBigCall) nowMs else it.bigActivityTick,
                isSecondaryTucked = false
            )
        }
    }

    fun updateTimer(timer: TimerActivity?) {
        _state.update { it.copy(timer = timer) }
    }

    fun updateTransfer(transfer: TransferActivity?) {
        _state.update { it.copy(transfer = transfer) }
    }

    fun showNotification(banner: NotificationBanner) {
        if (banner.packageName in IslandConfig.settings.value.mutedPackages) return
        if (_state.value.isLandscape && _state.value.gamerHud.dndShieldActive) return
        val nowMs = System.currentTimeMillis()
        _state.update {
            it.copy(
                notification = banner,
                promotedSlot = IslandSlotType.NOTIFICATION,
                isBigActivityAutoExtended = true,
                bigActivityTick = nowMs,
                isSecondaryTucked = false
            )
        }
    }

    fun dismissNotification(key: String? = null) {
        _state.update { current ->
            if (key == null || current.notification?.key == key) current.copy(notification = null) else current
        }
    }

    fun setExpanded(expanded: Boolean) {
        _state.update {
            it.copy(
                isExpanded = expanded,
                isManualExtended = expanded,
                isBigActivityAutoExtended = false,
                promotedSlot = if (!expanded) null else it.promotedSlot
            )
        }
    }

    fun updateEnvironment(isLandscape: Boolean, isFullscreen: Boolean) {
        _state.update {
            it.copy(
                isLandscape = isLandscape,
                isFullscreenImmersive = isFullscreen,
                isExpanded = if (isLandscape || isFullscreen) false else it.isExpanded,
                isManualExtended = if (isLandscape || isFullscreen) false else it.isManualExtended,
                isBigActivityAutoExtended = if (isLandscape || isFullscreen) false else it.isBigActivityAutoExtended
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
