package com.ios27.island.ui.island

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.BatteryManager
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.ios27.island.data.AuraTheme
import com.ios27.island.data.BluetoothDeviceActivity
import com.ios27.island.data.CallPhase
import com.ios27.island.data.DataBurnActivity
import com.ios27.island.data.FocusSessionActivity
import com.ios27.island.data.GamerHudMetrics
import com.ios27.island.data.IslandConfig
import com.ios27.island.data.IslandIdleStyle
import com.ios27.island.data.IslandSlotType
import com.ios27.island.data.IslandStateBus
import com.ios27.island.data.NavigationActivity
import com.ios27.island.data.NotchPetStyle
import com.ios27.island.data.NotificationActionChip
import com.ios27.island.data.OtpActivity
import com.ios27.island.data.PrivacyRadarActivity
import com.ios27.island.data.QuickHubPage
import com.ios27.island.data.SwipeSliderHud
import com.ios27.island.data.TimerActivity
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private class CameraCollarToPillShape(
    private val morphProgress: Float,
    private val earRadiusPx: Float,
    private val pillCornerPx: Float
) : Shape {
    override fun createOutline(
        size: Size,
        layoutDirection: LayoutDirection,
        density: Density
    ): Outline {
        val m = morphProgress.coerceIn(0f, 1f)
        if (m >= 0.96f) {
            val r = pillCornerPx.coerceAtMost(minOf(size.width, size.height) / 2f)
            return Outline.Rounded(
                RoundRect(
                    left = 0f,
                    top = 0f,
                    right = size.width,
                    bottom = size.height,
                    cornerRadius = CornerRadius(r, r)
                )
            )
        }

        val ear = earRadiusPx * (1f - m)
        val topCorner = pillCornerPx * m
        val bottomCorner = lerp(
            start = (size.width - ear * 2f) * 0.46f,
            stop = pillCornerPx,
            fraction = m
        ).coerceAtMost(size.height * 0.85f)

        val bodyLeft = ear
        val bodyRight = (size.width - ear).coerceAtLeast(bodyLeft + 4f)
        val w = size.width
        val h = size.height

        val path = Path().apply {
            moveTo(0f, topCorner)
            if (m > 0.01f) {
                quadraticBezierTo(0f, 0f, topCorner, 0f)
                lineTo(w - topCorner, 0f)
                quadraticBezierTo(w, 0f, w, topCorner)
            } else {
                lineTo(w, 0f)
            }

            if (ear > 0.5f) {
                cubicTo(
                    w - ear * 0.35f, 0f,
                    bodyRight, ear * 0.25f,
                    bodyRight, ear.coerceAtMost(h * 0.45f)
                )
            }
            lineTo(bodyRight, (h - bottomCorner).coerceAtLeast(ear))

            quadraticBezierTo(
                bodyRight, h,
                (bodyRight - bottomCorner).coerceAtLeast(w * 0.5f), h
            )
            lineTo((bodyLeft + bottomCorner).coerceAtMost(w * 0.5f), h)

            quadraticBezierTo(
                bodyLeft, h,
                bodyLeft, (h - bottomCorner).coerceAtLeast(ear)
            )

            lineTo(bodyLeft, ear.coerceAtMost(h * 0.45f))
            if (ear > 0.5f) {
                cubicTo(
                    bodyLeft, ear * 0.25f,
                    ear * 0.35f, 0f,
                    0f, 0f
                )
            }
            close()
        }
        return Outline.Generic(path)
    }
}

@Composable
fun DynamicIslandOverlay(
    onExpandMediaApp: (String) -> Unit,
    onLockScreen: () -> Unit = {},
    onTakeScreenshot: () -> Unit = {},
    onToggleTorch: () -> Unit = {},
    onOpenUpiScanner: () -> Unit = {},
    onOpenSongSearch: () -> Unit = {},
    onOpenDataSettings: () -> Unit = {},
    onSmartHorizontalSwipe: (Float) -> Unit = {},
    onScrollToTop: () -> Unit = {}
) {
    val context = LocalContext.current
    val settings by IslandConfig.settings.collectAsState()
    val state by IslandStateBus.state.collectAsState()

    val sparkEvent = state.appSpark
    LaunchedEffect(sparkEvent?.triggeredAtMs) {
        if (sparkEvent != null) {
            delay(settings.appOpenSparkDurationMs)
            IslandStateBus.clearAppSpark(sparkEvent.triggeredAtMs)
        }
    }

    val deviceEvent = state.deviceEvent
    LaunchedEffect(deviceEvent?.triggeredAtMs) {
        if (deviceEvent != null) {
            delay(2800L)
            IslandStateBus.clearDeviceEvent(deviceEvent.triggeredAtMs)
        }
    }

    val swipeHud = state.swipeHud
    LaunchedEffect(swipeHud?.updatedAtMs) {
        if (swipeHud != null) {
            delay(1400L)
            IslandStateBus.clearSwipeHud(swipeHud.updatedAtMs)
        }
    }

    val otpEvent = state.otp
    LaunchedEffect(otpEvent?.detectedAtMs) {
        if (otpEvent != null) {
            delay(15_000L)
            IslandStateBus.clearOtp(otpEvent.detectedAtMs)
        }
    }

    val btEvent = state.bluetooth
    LaunchedEffect(btEvent?.connectedAtMs) {
        if (btEvent != null) {
            delay(4200L)
            IslandStateBus.clearBluetooth(btEvent.connectedAtMs)
        }
    }

    val flipClockAt = state.flipClockAtMs
    LaunchedEffect(state.isFlipClockGlance, flipClockAt) {
        if (state.isFlipClockGlance) {
            delay(4000L)
            IslandStateBus.clearFlipClockGlance(flipClockAt)
        }
    }

    LaunchedEffect(state.isManualExtended, state.manualExtendedAtMs, state.isExpanded, settings.quickHubAutoCollapseMs) {
        if (state.isManualExtended && !state.isExpanded) {
            delay(settings.quickHubAutoCollapseMs)
            if (IslandStateBus.state.value.isManualExtended && !IslandStateBus.state.value.isExpanded) {
                IslandStateBus.setManualExtended(false)
            }
        }
    }

    val showGamerBadge = state.isLandscape && settings.gamerHudInLandscape && !state.isFullscreenImmersive
    val hiddenByEnv = (state.isLandscape && !settings.gamerHudInLandscape) ||
        (settings.autoHideInFullscreen && state.isFullscreenImmersive && !showGamerBadge)
    if (!settings.enabled || hiddenByEnv) return

    if (showGamerBadge) {
        GamerHudBadge(
            metrics = state.gamerHud,
            onToggleDnd = { IslandStateBus.toggleGamerDndShield() }
        )
        return
    }

    val isAttachedMode = settings.idleStyle == IslandIdleStyle.CAMERA_ATTACHED
    val primarySlot = state.primarySlot
    val secondarySlot = if (!state.isExpanded) state.secondarySlot else null

    val targetMorph = when {
        state.isExpanded -> 1f
        state.hasActiveContent -> 1f
        !isAttachedMode -> 1f
        else -> 0f
    }

    val morphProgress by animateFloatAsState(
        targetValue = targetMorph,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 410f),
        label = "islandMorph"
    )

    val idleWidthDp = if (isAttachedMode) {
        settings.cameraCollarWidthDp + (settings.earCurveRadiusDp * 2f)
    } else {
        settings.cameraCollarWidthDp
    }
    val idleHeightDp = settings.cameraCollarHeightDp

    val targetWidthDp = when {
        state.isExpanded -> 340f
        state.hasActiveContent -> settings.compactPillWidthDp
        else -> idleWidthDp
    }
    val targetHeightDp = when {
        state.isExpanded -> 196f
        state.hasActiveContent -> settings.compactPillHeightDp
        else -> idleHeightDp
    }
    val targetTopOffsetDp = when {
        state.isExpanded -> settings.activeTopDropDp + 2f
        state.hasActiveContent -> settings.activeTopDropDp
        isAttachedMode -> 0f
        else -> 6f
    }

    val animWidthDp by animateFloatAsState(
        targetValue = targetWidthDp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 400f),
        label = "islandWidth"
    )
    val animHeightDp by animateFloatAsState(
        targetValue = targetHeightDp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = 400f),
        label = "islandHeight"
    )
    val animTopOffsetDp by animateFloatAsState(
        targetValue = targetTopOffsetDp,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 420f),
        label = "islandTopDrop"
    )

    val infiniteTransition = rememberInfiniteTransition(label = "pixelPulse")
    val wavePhase by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1350, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "wavePhase"
    )
    val shimmerSweep by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "shimmerSweep"
    )
    val rgbHue by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rgbHue"
    )

    val activePkg = state.activePackageName
    val appVisual = remember(activePkg) {
        if (activePkg.isNotBlank()) IslandStateBus.getOrLoadAppVisual(context, activePkg) else null
    }

    val baseAccent = when (primarySlot) {
        IslandSlotType.CALL -> if (state.call.phase == CallPhase.RINGING) Color(0xFF10B981) else Color(0xFF22D3EE)
        IslandSlotType.OTP -> Color(0xFF38BDF8)
        IslandSlotType.PRIVACY -> if (state.privacy?.cameraActive == true) Color(0xFF22C55E) else Color(0xFFF59E0B)
        IslandSlotType.NAVIGATION -> Color(0xFF34D399)
        IslandSlotType.BLUETOOTH -> Color(0xFF60A5FA)
        IslandSlotType.DATA_ALERT -> Color(0xFFF97316)
        IslandSlotType.FOCUS_TIMER -> Color(0xFFA855F7)
        IslandSlotType.TIMER -> Color(0xFFF59E0B)
        IslandSlotType.DEVICE_EVENT -> state.deviceEvent?.accentColor ?: Color(0xFF22C55E)
        IslandSlotType.TRANSFER -> if (state.transfer?.completed == true) Color(0xFF22C55E) else (appVisual?.accentColor ?: Color(0xFF38BDF8))
        else -> if (settings.autoChromaTint && appVisual != null) appVisual.accentColor else Color(0xFF38BDF8)
    }

    val accentColor = when (settings.auraTheme) {
        AuraTheme.NEON_RGB -> Color.hsv(rgbHue, 0.85f, 1f)
        AuraTheme.STEALTH_AMOLED -> Color.White.copy(alpha = 0.72f)
        AuraTheme.LIQUID_GLASS -> lerp(baseAccent, Color.White, 0.28f)
        AuraTheme.CYBER_PIXEL -> baseAccent
    }

    val morphDelta = abs(targetMorph - morphProgress)
    val isActivityLive = state.hasActiveContent || morphDelta > 0.03f
    var lastTapMs by remember { mutableLongStateOf(0L) }
    var dragAccumPx by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        // Invisible camera-ring + left/right side tap & swipe zone when idle
        if (!state.hasActiveContent) {
            Box(
                modifier = Modifier
                    .width((idleWidthDp + 36f).dp)
                    .height((idleHeightDp + 14f).dp)
                    .pointerInput(settings.smartSwipeSlider) {
                        detectHorizontalDragGestures(
                            onDragStart = { dragAccumPx = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                dragAccumPx += dragAmount
                                if (abs(dragAccumPx) >= 24f) {
                                    onSmartHorizontalSwipe(dragAccumPx / 260f)
                                    dragAccumPx = 0f
                                }
                            }
                        )
                    }
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        val now = System.currentTimeMillis()
                        if (now - lastTapMs < 320L) {
                            IslandStateBus.triggerFlipClockGlance()
                        } else {
                            IslandStateBus.setManualExtended(true)
                        }
                        lastTapMs = now
                    }
            )
        }

        Row(
            modifier = Modifier.offset(y = animTopOffsetDp.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            // Primary Camera Collar / Extended Pill
            Box(
                modifier = Modifier
                    .width(animWidthDp.dp)
                    .height(animHeightDp.dp)
                    .pointerInput(settings.smartSwipeSlider) {
                        detectHorizontalDragGestures(
                            onDragStart = { dragAccumPx = 0f },
                            onHorizontalDrag = { change, dragAmount ->
                                change.consume()
                                dragAccumPx += dragAmount
                                if (abs(dragAccumPx) >= 24f) {
                                    onSmartHorizontalSwipe(dragAccumPx / 260f)
                                    dragAccumPx = 0f
                                }
                            }
                        )
                    }
                    .drawWithCache {
                        val cornerPx = settings.pillCornerRadiusDp.dp.toPx()
                        onDrawBehind {
                            if (isActivityLive && settings.pixelGlowStrength > 0.05f &&
                                settings.auraTheme != AuraTheme.STEALTH_AMOLED
                            ) {
                                val alpha = (0.30f * settings.pixelGlowStrength).coerceIn(0f, 0.58f)
                                drawRoundRect(
                                    brush = Brush.horizontalGradient(
                                        colors = listOf(
                                            accentColor.copy(alpha = alpha * 0.4f),
                                            accentColor.copy(alpha = alpha),
                                            accentColor.copy(alpha = alpha * 0.4f)
                                        )
                                    ),
                                    cornerRadius = CornerRadius(cornerPx, cornerPx)
                                )
                            }
                        }
                    }
                    .clip(
                        CameraCollarToPillShape(
                            morphProgress = morphProgress,
                            earRadiusPx = with(LocalDensity.current) {
                                settings.earCurveRadiusDp.dp.toPx()
                            },
                            pillCornerPx = with(LocalDensity.current) {
                                settings.pillCornerRadiusDp.dp.toPx()
                            }
                        )
                    )
                    .background(Color.Black)
                    .then(
                        if (settings.auraTheme == AuraTheme.LIQUID_GLASS && morphProgress > 0.5f) {
                            Modifier.border(
                                1.dp,
                                Brush.verticalGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.34f),
                                        accentColor.copy(alpha = 0.14f)
                                    )
                                ),
                                RoundedCornerShape(settings.pillCornerRadiusDp.dp)
                            )
                        } else {
                            Modifier
                        }
                    )
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        when {
                            !state.hasActiveContent -> IslandStateBus.setManualExtended(true)
                            state.isExpanded -> {
                                IslandStateBus.setExpanded(false)
                                IslandStateBus.setManualExtended(false)
                            }
                            else -> IslandStateBus.setExpanded(true)
                        }
                    }
            ) {
                if (settings.pixelMatrixEnabled &&
                    (isActivityLive || morphProgress > 0.04f || settings.notchPetStyle != NotchPetStyle.NONE)
                ) {
                    BatchedPixelMatrixCanvas(
                        accentColor = accentColor,
                        wavePhase = wavePhase,
                        shimmerSweep = shimmerSweep,
                        morphDelta = morphDelta,
                        isIdleCollar = !isActivityLive && morphProgress <= 0.04f,
                        petStyle = settings.notchPetStyle,
                        isPetWearingHeadphones = state.media?.isPlaying == true,
                        isPetSleeping = state.isRingerSilent,
                        petJumpTick = state.petJumpTick,
                        isRinging = primarySlot == IslandSlotType.CALL && state.call.phase == CallPhase.RINGING,
                        isActiveAudio = (primarySlot == IslandSlotType.MEDIA && state.media?.isPlaying == true) ||
                            (primarySlot == IslandSlotType.CALL && state.call.phase == CallPhase.ACTIVE) ||
                            primarySlot == IslandSlotType.DEVICE_EVENT,
                        beatBands = state.beatBands,
                        transferFraction = if (primarySlot == IslandSlotType.TRANSFER) {
                            state.transfer?.let {
                                if (it.maxProgress > 0) it.progress.toFloat() / it.maxProgress else 0.5f
                            }
                        } else {
                            null
                        }
                    )
                }

                if (morphProgress > 0.35f && state.hasActiveContent) {
                    val contentAlpha = ((morphProgress - 0.35f) / 0.65f).coerceIn(0f, 1f)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 12.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        // Smart Swipe Volume / Brightness HUD takes priority during active swipe
                        val activeSwipe = state.swipeHud
                        if (activeSwipe != null) {
                            SwipeSliderContent(
                                hud = activeSwipe,
                                accentColor = accentColor,
                                alpha = contentAlpha
                            )
                        } else {
                            when (primarySlot) {
                                IslandSlotType.CALL -> {
                                    CallIslandContent(
                                        callerName = state.call.callerName,
                                        phase = state.call.phase,
                                        connectedAtMs = state.call.connectedAtElapsedMs,
                                        accentColor = accentColor,
                                        beatBands = state.beatBands,
                                        wavePhase = wavePhase,
                                        expanded = state.isExpanded,
                                        alpha = contentAlpha
                                    )
                                }
                                IslandSlotType.OTP -> {
                                    state.otp?.let { otp ->
                                        OtpIslandContent(
                                            otp = otp,
                                            accentColor = accentColor,
                                            alpha = contentAlpha,
                                            onCopyOtp = {
                                                val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                                cm?.setPrimaryClip(ClipData.newPlainText("OTP", otp.code))
                                                IslandStateBus.clearOtp(otp.detectedAtMs)
                                            }
                                        )
                                    }
                                }
                                IslandSlotType.PRIVACY -> {
                                    state.privacy?.let { priv ->
                                        PrivacyRadarContent(
                                            privacy = priv,
                                            appIcon = if (settings.showActiveAppIcon) appVisual?.icon else null,
                                            accentColor = accentColor,
                                            alpha = contentAlpha
                                        )
                                    }
                                }
                                IslandSlotType.NAVIGATION -> {
                                    state.navigation?.let { nav ->
                                        NavigationIslandContent(
                                            nav = nav,
                                            appIcon = if (settings.showActiveAppIcon) appVisual?.icon else null,
                                            accentColor = accentColor,
                                            alpha = contentAlpha
                                        )
                                    }
                                }
                                IslandSlotType.BLUETOOTH -> {
                                    state.bluetooth?.let { bt ->
                                        BluetoothBatteryContent(
                                            bt = bt,
                                            accentColor = accentColor,
                                            alpha = contentAlpha
                                        )
                                    }
                                }
                                IslandSlotType.DATA_ALERT -> {
                                    state.dataAlert?.let { alert ->
                                        DataBurnAlertContent(
                                            alert = alert,
                                            accentColor = accentColor,
                                            alpha = contentAlpha,
                                            onOpenData = {
                                                IslandStateBus.updateDataAlert(null)
                                                onOpenDataSettings()
                                            }
                                        )
                                    }
                                }
                                IslandSlotType.FOCUS_TIMER -> {
                                    state.focusSession?.let { focus ->
                                        FocusSessionContent(
                                            session = focus,
                                            steps = state.sessionSteps,
                                            accentColor = accentColor,
                                            expanded = state.isExpanded,
                                            alpha = contentAlpha,
                                            onStop = { IslandStateBus.stopFocusSession() }
                                        )
                                    }
                                }
                                IslandSlotType.TIMER -> {
                                    state.timer?.let { tmr ->
                                        TimerIslandContent(
                                            timer = tmr,
                                            appIcon = if (settings.showActiveAppIcon) appVisual?.icon else null,
                                            accentColor = accentColor,
                                            alpha = contentAlpha
                                        )
                                    }
                                }
                                IslandSlotType.TRANSFER -> {
                                    state.transfer?.let { tr ->
                                        TransferIslandContent(
                                            title = tr.title,
                                            progress = tr.progress,
                                            maxProgress = tr.maxProgress,
                                            completed = tr.completed,
                                            appIcon = if (settings.showActiveAppIcon) appVisual?.icon else null,
                                            accentColor = accentColor,
                                            alpha = contentAlpha
                                        )
                                    }
                                }
                                IslandSlotType.NOTIFICATION -> {
                                    state.notification?.let { notif ->
                                        NotificationIslandContent(
                                            packageName = notif.packageName,
                                            title = notif.title,
                                            body = notif.body,
                                            actions = notif.actions,
                                            appIcon = if (settings.showActiveAppIcon) appVisual?.icon else null,
                                            accentColor = accentColor,
                                            expanded = state.isExpanded,
                                            alpha = contentAlpha,
                                            onMuteApp = {
                                                IslandConfig.mutePackage(notif.packageName)
                                                IslandStateBus.dismissNotification(notif.key)
                                            },
                                            onDismiss = { IslandStateBus.dismissNotification(notif.key) }
                                        )
                                    }
                                }
                                IslandSlotType.MEDIA -> {
                                    state.media?.let { m ->
                                        MediaIslandContent(
                                            title = m.title,
                                            artist = m.artist,
                                            isInAppReels = m.isInAppAudioOnly,
                                            albumArt = m.albumArt,
                                            appIcon = if (settings.showActiveAppIcon) appVisual?.icon else null,
                                            durationMs = m.durationMs,
                                            positionMs = m.positionMs,
                                            accentColor = accentColor,
                                            beatBands = state.beatBands,
                                            wavePhase = wavePhase,
                                            expanded = state.isExpanded,
                                            alpha = contentAlpha,
                                            onSaveTrack = onOpenSongSearch,
                                            onOpenApp = { onExpandMediaApp(m.packageName) }
                                        )
                                    }
                                }
                                IslandSlotType.DEVICE_EVENT -> {
                                    state.deviceEvent?.let { dev ->
                                        DeviceActivityContent(
                                            title = dev.title,
                                            subtitle = dev.subtitle,
                                            accentColor = accentColor,
                                            beatBands = state.beatBands,
                                            wavePhase = wavePhase,
                                            alpha = contentAlpha
                                        )
                                    }
                                }
                                IslandSlotType.APP_SPARK -> {
                                    state.appSpark?.let { sp ->
                                        AppSparkContent(
                                            appLabel = sp.appLabel,
                                            appIcon = if (settings.showActiveAppIcon) appVisual?.icon else null,
                                            accentColor = accentColor,
                                            alpha = contentAlpha
                                        )
                                    }
                                }
                                IslandSlotType.FLIP_CLOCK -> {
                                    FlipClockGlanceContent(
                                        netSpeedKbps = state.liveNetSpeedKbps,
                                        accentColor = accentColor,
                                        alpha = contentAlpha
                                    )
                                }
                                IslandSlotType.MANUAL_HUB, null -> {
                                    ManualQuickHubContent(
                                        appLabel = appVisual?.appLabel ?: "Dynamic Island",
                                        appIcon = if (settings.showActiveAppIcon) appVisual?.icon else null,
                                        accentColor = accentColor,
                                        isTorchOn = state.isTorchOn,
                                        hubPage = state.quickHubPage,
                                        dropZoneItems = state.dropZoneItems,
                                        upiId = settings.upiId,
                                        steps = state.sessionSteps,
                                        stepGoal = settings.dailyStepGoal,
                                        expanded = state.isExpanded,
                                        alpha = contentAlpha,
                                        onOpenApp = {
                                            IslandStateBus.setManualExtended(false)
                                            if (activePkg.isNotBlank()) onExpandMediaApp(activePkg)
                                        },
                                        onScrollTop = {
                                            IslandStateBus.setManualExtended(false)
                                            onScrollToTop()
                                        },
                                        onScreenshot = {
                                            IslandStateBus.setManualExtended(false)
                                            onTakeScreenshot()
                                        },
                                        onToggleTorch = onToggleTorch,
                                        onUpiScan = {
                                            IslandStateBus.setManualExtended(false)
                                            onOpenUpiScanner()
                                        },
                                        onSongSearch = {
                                            IslandStateBus.setManualExtended(false)
                                            onOpenSongSearch()
                                        },
                                        onLock = {
                                            IslandStateBus.setManualExtended(false)
                                            onLockScreen()
                                        },
                                        onCollapse = { IslandStateBus.setManualExtended(false) }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Detached Companion Mini Pill (Tap to swap, swipe inward to tuck away)
            AnimatedVisibility(
                visible = secondarySlot != null && morphProgress > 0.55f,
                enter = fadeIn(tween(200)) + scaleIn(spring(dampingRatio = 0.72f, stiffness = 420f)),
                exit = fadeOut(tween(160)) + scaleOut(tween(160))
            ) {
                val secPkg = state.packageForSlot(secondarySlot).orEmpty()
                val secVisual = remember(secPkg) {
                    if (secPkg.isNotBlank()) IslandStateBus.getOrLoadAppVisual(context, secPkg) else null
                }
                val secColor = when (secondarySlot) {
                    IslandSlotType.CALL -> Color(0xFF10B981)
                    IslandSlotType.OTP -> Color(0xFF38BDF8)
                    IslandSlotType.PRIVACY -> Color(0xFFF59E0B)
                    IslandSlotType.NAVIGATION -> Color(0xFF34D399)
                    IslandSlotType.FOCUS_TIMER -> Color(0xFFA855F7)
                    IslandSlotType.TIMER -> Color(0xFFF59E0B)
                    else -> secVisual?.accentColor ?: Color(0xFF38BDF8)
                }
                val ringFraction = when (secondarySlot) {
                    IslandSlotType.TRANSFER -> state.transfer?.let {
                        if (it.maxProgress > 0) (it.progress.toFloat() / it.maxProgress).coerceIn(0f, 1f) else 0.5f
                    }
                    IslandSlotType.FOCUS_TIMER -> (state.sessionSteps.toFloat() / settings.dailyStepGoal.coerceAtLeast(100))
                        .coerceIn(0.08f, 1f)
                    else -> null
                }

                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(settings.compactPillHeightDp.dp)
                        .clip(CircleShape)
                        .background(Color.Black)
                        .border(1.5.dp, secColor.copy(alpha = 0.65f), CircleShape)
                        .pointerInput(Unit) {
                            detectHorizontalDragGestures { change, dragAmount ->
                                change.consume()
                                if (dragAmount < -18f) {
                                    IslandStateBus.tuckSecondaryPill(true)
                                }
                            }
                        }
                        .clickable { IslandStateBus.toggleSwapSlots() },
                    contentAlignment = Alignment.Center
                ) {
                    if (ringFraction != null) {
                        Canvas(modifier = Modifier.fillMaxSize().padding(2.dp)) {
                            drawArc(
                                color = secColor,
                                startAngle = -90f,
                                sweepAngle = 360f * ringFraction,
                                useCenter = false,
                                style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }
                    AppAvatarBadge(
                        icon = secVisual?.icon,
                        accentColor = secColor,
                        sizeDp = 22.dp
                    )
                }
            }
        }
    }
}

@Composable
private fun SwipeSliderContent(
    hud: SwipeSliderHud,
    accentColor: Color,
    alpha: Float
) {
    val pct = (hud.fraction * 100f).roundToInt().coerceIn(0, 100)
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = if (hud.isVolume) "VOL" else "BRT",
            color = accentColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.ExtraBold
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(6.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.18f))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(hud.fraction)
                    .height(6.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
        }
        Text(
            text = "$pct%",
            color = Color.White.copy(alpha = alpha),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun NavigationIslandContent(
    nav: NavigationActivity,
    appIcon: androidx.compose.ui.graphics.ImageBitmap?,
    accentColor: Color,
    alpha: Float
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        AppAvatarBadge(icon = appIcon, accentColor = accentColor, sizeDp = 20.dp)
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = nav.distanceText,
            color = accentColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold,
            maxLines = 1
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = nav.instructionText,
            color = Color.White.copy(alpha = alpha),
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun GamerHudBadge(
    metrics: GamerHudMetrics,
    onToggleDnd: () -> Unit
) {
    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        Row(
            modifier = Modifier
                .offset(y = 4.dp)
                .clip(CircleShape)
                .background(Color.Black.copy(alpha = 0.78f))
                .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.45f), CircleShape)
                .clickable { onToggleDnd() }
                .padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "${String.format(Locale.US, "%.1f", metrics.tempCelsius)}°C",
                color = if (metrics.tempCelsius >= 41f) Color(0xFFEF4444) else Color(0xFF22C55E),
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${metrics.netSpeedKbps}KB/s",
                color = Color(0xFF38BDF8),
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = if (metrics.dndShieldActive) "DND ON" else "HUD",
                color = if (metrics.dndShieldActive) Color(0xFFFACC15) else Color.White.copy(alpha = 0.75f),
                fontSize = 10.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun BatchedPixelMatrixCanvas(
    accentColor: Color,
    wavePhase: Float,
    shimmerSweep: Float,
    morphDelta: Float,
    isIdleCollar: Boolean,
    petStyle: NotchPetStyle,
    isPetWearingHeadphones: Boolean,
    isPetSleeping: Boolean,
    petJumpTick: Long,
    isRinging: Boolean,
    isActiveAudio: Boolean,
    beatBands: List<Float>,
    transferFraction: Float?
) {
    Canvas(modifier = Modifier.fillMaxSize()) {
        val cols = 26
        val rows = 7
        val stepX = size.width / (cols + 1)
        val stepY = size.height / (rows + 1)
        val dotDiameter = 2.6.dp.toPx()

        val subtlePoints = ArrayList<Offset>(96)
        val brightPoints = ArrayList<Offset>(64)

        if (!isIdleCollar) {
            for (c in 1..cols) {
                val normX = c.toFloat() / cols
                val x = c * stepX

                val bandVal = beatBands[(c % beatBands.size)]
                val audioWave = if (isActiveAudio) {
                    (0.35f + 0.65f * bandVal * abs(sin(wavePhase + normX * 8f))).coerceIn(0.2f, 1f)
                } else {
                    0.25f + 0.25f * sin(wavePhase + normX * 5f)
                }

                for (r in 1..rows) {
                    val normY = r.toFloat() / rows
                    val y = r * stepY

                    val isBorderPixel = r == 1 || r == rows || c <= 2 || c >= cols - 1
                    val isProgressFill = transferFraction != null && normX <= transferFraction && r >= rows - 1
                    val isWavePixel = isActiveAudio && abs(normY - 0.5f) <= (audioWave * 0.44f) && (c <= 4 || c >= cols - 3)

                    if (!isBorderPixel && !isProgressFill && !isWavePixel && morphDelta < 0.04f) continue

                    val shimmerHit = abs(normX - shimmerSweep) < 0.16f
                    if (isProgressFill || isWavePixel || shimmerHit || morphDelta > 0.08f) {
                        brightPoints.add(Offset(x, y))
                    } else {
                        subtlePoints.add(Offset(x, y))
                    }
                }
            }
        }

        if (petStyle != NotchPetStyle.NONE) {
            val jumpOffset = if (System.currentTimeMillis() - petJumpTick < 450L) -2.5.dp.toPx() else 0f
            val bobY = sin(wavePhase * (if (isPetSleeping) 0.5f else 1.5f)) * 1.1.dp.toPx() + jumpOffset
            val baseX = size.width * 0.72f
            val baseY = size.height * 0.72f + bobY
            val pStep = 2.1.dp.toPx()

            val sprite = when (petStyle) {
                NotchPetStyle.CYBER_CAT -> listOf(
                    0 to -2, 3 to -2,
                    0 to -1, 1 to -1, 2 to -1, 3 to -1,
                    0 to 0, 3 to 0,
                    1 to 1, 2 to 1
                )
                NotchPetStyle.GHOST -> listOf(
                    1 to -2, 2 to -2,
                    0 to -1, 1 to -1, 2 to -1, 3 to -1,
                    0 to 0, 1 to 0, 2 to 0, 3 to 0,
                    0 to 1, 2 to 1, 3 to 1
                )
                NotchPetStyle.ORB -> listOf(
                    1 to -1, 2 to -1,
                    0 to 0, 1 to 0, 2 to 0, 3 to 0,
                    1 to 1, 2 to 1
                )
                NotchPetStyle.NONE -> emptyList()
            }
            for ((dx, dy) in sprite) {
                brightPoints.add(Offset(baseX + dx * pStep, baseY + dy * pStep))
            }
            if (isPetWearingHeadphones) {
                brightPoints.add(Offset(baseX - pStep, baseY - pStep))
                brightPoints.add(Offset(baseX + 4 * pStep, baseY - pStep))
            }
        }

        val pulseFactor = if (isRinging) (0.55f + 0.45f * sin(wavePhase * 2.2f)) else 1f
        if (subtlePoints.isNotEmpty()) {
            drawPoints(
                points = subtlePoints,
                pointMode = PointMode.Points,
                color = accentColor.copy(alpha = 0.28f * pulseFactor),
                strokeWidth = dotDiameter,
                cap = StrokeCap.Round
            )
        }
        if (brightPoints.isNotEmpty()) {
            drawPoints(
                points = brightPoints,
                pointMode = PointMode.Points,
                color = accentColor.copy(alpha = 0.88f * pulseFactor),
                strokeWidth = dotDiameter * 1.15f,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun OtpIslandContent(
    otp: OtpActivity,
    accentColor: Color,
    alpha: Float,
    onCopyOtp: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = otp.sender,
            color = Color.White.copy(alpha = 0.8f * alpha),
            fontSize = 11.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = otp.code,
            color = accentColor,
            fontSize = 14.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.ExtraBold
        )
        Spacer(modifier = Modifier.width(8.dp))
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(accentColor.copy(alpha = 0.25f))
                .clickable { onCopyOtp() }
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(text = "Copy", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun PrivacyRadarContent(
    privacy: PrivacyRadarActivity,
    appIcon: androidx.compose.ui.graphics.ImageBitmap?,
    accentColor: Color,
    alpha: Float
) {
    val label = when {
        privacy.cameraActive && privacy.micActive -> "Camera + Mic Active"
        privacy.cameraActive -> "Camera In Use"
        else -> "Mic Listening"
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        AppAvatarBadge(icon = appIcon, accentColor = accentColor, sizeDp = 20.dp)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = label,
            color = Color.White.copy(alpha = alpha),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.weight(1f)
        )
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(accentColor)
        )
    }
}

@Composable
private fun BluetoothBatteryContent(
    bt: BluetoothDeviceActivity,
    accentColor: Color,
    alpha: Float
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = bt.deviceName,
            color = Color.White.copy(alpha = alpha),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = if (bt.batteryPercent in 0..100) "${bt.batteryPercent}%" else "Connected",
            color = accentColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun DataBurnAlertContent(
    alert: DataBurnActivity,
    accentColor: Color,
    alpha: Float,
    onOpenData: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "Data ${alert.sessionUsedMb}MB",
            color = Color.White.copy(alpha = alpha),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f)
        )
        Box(
            modifier = Modifier
                .clip(RoundedCornerShape(8.dp))
                .background(accentColor.copy(alpha = 0.25f))
                .clickable { onOpenData() }
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(text = "Guard", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun FocusSessionContent(
    session: FocusSessionActivity,
    steps: Int,
    accentColor: Color,
    expanded: Boolean,
    alpha: Float,
    onStop: () -> Unit
) {
    var remSec by remember { mutableLongStateOf(0L) }
    LaunchedEffect(session.endEpochMs) {
        while (true) {
            val left = ((session.endEpochMs - System.currentTimeMillis()) / 1000L).coerceAtLeast(0L)
            remSec = left
            if (left == 0L) {
                onStop()
                break
            }
            delay(1000L)
        }
    }
    val m = remSec / 60
    val s = remSec % 60
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "Lock-In • $steps steps",
            color = Color.White.copy(alpha = alpha),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Text(
            text = String.format(Locale.US, "%02d:%02d", m, s),
            color = accentColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
        if (expanded) {
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFFEF4444).copy(alpha = 0.3f))
                    .clickable { onStop() }
                    .padding(horizontal = 8.dp, vertical = 3.dp)
            ) {
                Text(text = "End", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun FlipClockGlanceContent(
    netSpeedKbps: Int,
    accentColor: Color,
    alpha: Float
) {
    val timeStr = remember {
        SimpleDateFormat("hh:mm a", Locale.getDefault()).format(Date())
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = timeStr,
            color = Color.White.copy(alpha = alpha),
            fontSize = 13.sp,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "${netSpeedKbps} KB/s",
            color = accentColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

@Composable
private fun ManualQuickHubContent(
    appLabel: String,
    appIcon: androidx.compose.ui.graphics.ImageBitmap?,
    accentColor: Color,
    isTorchOn: Boolean,
    hubPage: QuickHubPage,
    dropZoneItems: List<String>,
    upiId: String,
    steps: Int,
    stepGoal: Int,
    expanded: Boolean,
    alpha: Float,
    onOpenApp: () -> Unit,
    onScrollTop: () -> Unit,
    onScreenshot: () -> Unit,
    onToggleTorch: () -> Unit,
    onUpiScan: () -> Unit,
    onSongSearch: () -> Unit,
    onLock: () -> Unit,
    onCollapse: () -> Unit
) {
    val context = LocalContext.current
    val batteryPct = remember {
        val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100) ?: 100
    }

    if (!expanded) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            AppAvatarBadge(icon = appIcon, accentColor = accentColor, sizeDp = 22.dp)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = appLabel,
                color = Color.White.copy(alpha = alpha),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = "$batteryPct%",
                color = accentColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .clickable { onCollapse() },
                contentAlignment = Alignment.Center
            ) {
                Text(text = "×", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TabPill("Hub", hubPage == QuickHubPage.ACTIONS, accentColor) {
                        IslandStateBus.setQuickHubPage(QuickHubPage.ACTIONS)
                    }
                    TabPill("Stash", hubPage == QuickHubPage.DROPZONE, accentColor) {
                        IslandStateBus.stashClipboardText(context)
                        IslandStateBus.setQuickHubPage(QuickHubPage.DROPZONE)
                    }
                    TabPill("Calc", hubPage == QuickHubPage.CALC, accentColor) {
                        IslandStateBus.setQuickHubPage(QuickHubPage.CALC)
                    }
                    TabPill("Pay", hubPage == QuickHubPage.UPI_QR, accentColor) {
                        IslandStateBus.setQuickHubPage(QuickHubPage.UPI_QR)
                    }
                }
                Box(
                    modifier = Modifier
                        .size(22.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .clickable { onCollapse() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "×", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            when (hubPage) {
                QuickHubPage.ACTIONS -> {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = "Battery $batteryPct% • Steps $steps / $stepGoal",
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 11.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            QuickChip("Top ↑", Color(0xFF38BDF8), Modifier.weight(0.8f), onScrollTop)
                            QuickChip("Focus 25m", Color(0xFFA855F7), Modifier.weight(1.1f)) {
                                IslandStateBus.startFocusSession(25)
                            }
                            QuickChip("ID Track", Color(0xFFEC4899), Modifier.weight(1f), onSongSearch)
                            QuickChip("Pay", Color(0xFF22C55E), Modifier.weight(0.8f), onUpiScan)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            QuickChip("App", accentColor, Modifier.weight(1f), onOpenApp)
                            QuickChip(
                                label = if (isTorchOn) "Torch ON" else "Torch",
                                color = if (isTorchOn) Color(0xFFFACC15) else Color(0xFF94A3B8),
                                modifier = Modifier.weight(1f),
                                onClick = onToggleTorch
                            )
                            QuickChip("Shot", Color(0xFF38BDF8), Modifier.weight(1f), onScreenshot)
                            QuickChip("Lock", Color(0xFFF59E0B), Modifier.weight(1f), onLock)
                        }
                    }
                }
                QuickHubPage.DROPZONE -> {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Text(
                            text = "DropZone Clipboard (Tap to Copy)",
                            color = Color.White.copy(alpha = 0.72f),
                            fontSize = 11.sp
                        )
                        if (dropZoneItems.isEmpty()) {
                            Text(
                                text = "Copy any text/link, then open Stash to pin it here.",
                                color = Color.White.copy(alpha = 0.55f),
                                fontSize = 11.sp
                            )
                        } else {
                            dropZoneItems.forEach { clip ->
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(Color.White.copy(alpha = 0.08f))
                                        .clickable {
                                            IslandStateBus.copyFromDropZone(context, clip)
                                            onCollapse()
                                        }
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = clip,
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
                QuickHubPage.CALC -> {
                    QuickCalcBar(accentColor = accentColor, onCopyResult = { res ->
                        IslandStateBus.copyFromDropZone(context, res)
                        onCollapse()
                    })
                }
                QuickHubPage.UPI_QR -> {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = if (upiId.isNotBlank()) "UPI ID: $upiId" else "Set UPI ID in Studio for instant copy",
                            color = Color.White,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            QuickChip("Open Scanner", Color(0xFF22C55E), Modifier.weight(1f), onUpiScan)
                            if (upiId.isNotBlank()) {
                                QuickChip("Copy UPI ID", accentColor, Modifier.weight(1f)) {
                                    IslandStateBus.copyFromDropZone(context, upiId)
                                    onCollapse()
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickCalcBar(
    accentColor: Color,
    onCopyResult: (String) -> Unit
) {
    var expr by remember { mutableStateOf("") }
    val result = remember(expr) { evalSimpleMath(expr) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = expr.ifEmpty { "Tap keys: e.g. 499*2" },
                color = Color.White,
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace
            )
            if (result.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(accentColor.copy(alpha = 0.28f))
                        .clickable { onCopyResult(result) }
                        .padding(horizontal = 8.dp, vertical = 2.dp)
                ) {
                    Text("= $result (Copy)", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
        val keys = listOf("7", "8", "9", "/", "4", "5", "6", "*", "1", "2", "3", "-", "0", ".", "C", "+")
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            keys.chunked(8).forEach { rowKeys ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    rowKeys.forEach { k ->
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(6.dp))
                                .background(Color.White.copy(alpha = 0.10f))
                                .clickable {
                                    expr = if (k == "C") "" else (expr + k).take(16)
                                }
                                .padding(vertical = 3.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(text = k, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}

private fun evalSimpleMath(input: String): String {
    if (input.isBlank()) return ""
    return try {
        val opIdx = input.indexOfAny(charArrayOf('+', '-', '*', '/'), startIndex = 1)
        if (opIdx <= 0 || opIdx >= input.lastIndex) return ""
        val a = input.substring(0, opIdx).toDouble()
        val b = input.substring(opIdx + 1).toDouble()
        val ans = when (input[opIdx]) {
            '+' -> a + b
            '-' -> a - b
            '*' -> a * b
            '/' -> if (b != 0.0) a / b else return "Err"
            else -> return ""
        }
        if (ans % 1.0 == 0.0) ans.toLong().toString() else String.format(Locale.US, "%.2f", ans)
    } catch (_: Exception) {
        ""
    }
}

@Composable
private fun TabPill(
    label: String,
    selected: Boolean,
    accentColor: Color,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .clip(CircleShape)
            .background(if (selected) accentColor.copy(alpha = 0.30f) else Color.White.copy(alpha = 0.08f))
            .clickable { onClick() }
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
        )
    }
}

@Composable
private fun QuickChip(
    label: String,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(color.copy(alpha = 0.24f))
            .clickable { onClick() }
            .padding(vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
    }
}

@Composable
private fun TimerIslandContent(
    timer: TimerActivity,
    appIcon: androidx.compose.ui.graphics.ImageBitmap?,
    accentColor: Color,
    alpha: Float
) {
    var sec by remember { mutableLongStateOf(0L) }
    LaunchedEffect(timer.baseWhenEpochMs, timer.isCountdown) {
        while (true) {
            val diff = if (timer.isCountdown) {
                timer.baseWhenEpochMs - System.currentTimeMillis()
            } else {
                System.currentTimeMillis() - timer.baseWhenEpochMs
            }
            sec = (diff / 1000L).coerceAtLeast(0L)
            delay(1000L)
        }
    }
    val m = sec / 60
    val s = sec % 60
    val formatted = String.format(Locale.US, "%02d:%02d", m, s)

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        AppAvatarBadge(icon = appIcon, accentColor = accentColor, sizeDp = 22.dp)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = timer.label,
            color = Color.White.copy(alpha = alpha),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = formatted,
            color = accentColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun DeviceActivityContent(
    title: String,
    subtitle: String,
    accentColor: Color,
    beatBands: List<Float>,
    wavePhase: Float,
    alpha: Float
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(accentColor.copy(alpha = 0.28f)),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = title,
            color = Color.White.copy(alpha = alpha),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = subtitle,
            color = accentColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(modifier = Modifier.width(6.dp))
        PixelEqualizerBars(accentColor = accentColor, beatBands = beatBands, wavePhase = wavePhase)
    }
}

@Composable
private fun AppAvatarBadge(
    icon: androidx.compose.ui.graphics.ImageBitmap?,
    accentColor: Color,
    sizeDp: Dp = 22.dp
) {
    if (icon != null) {
        Image(
            bitmap = icon,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(sizeDp)
                .clip(CircleShape)
        )
    } else {
        Box(
            modifier = Modifier
                .size(sizeDp)
                .clip(CircleShape)
                .background(accentColor.copy(alpha = 0.28f)),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(sizeDp * 0.45f)
                    .clip(CircleShape)
                    .background(accentColor)
            )
        }
    }
}

@Composable
private fun PixelEqualizerBars(
    accentColor: Color,
    beatBands: List<Float>,
    wavePhase: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(width = 24.dp, height = 16.dp)) {
        val barCount = 5
        val barW = size.width / (barCount * 2f)
        for (i in 0 until barCount) {
            val band = beatBands.getOrElse(i) { 0.4f }
            val amp = (0.24f + 0.76f * band * abs(sin(wavePhase + i * 1.15f))).coerceIn(0.22f, 1f)
            val barH = size.height * amp
            val left = i * barW * 2f + barW * 0.3f
            val top = (size.height - barH) / 2f
            drawLine(
                color = accentColor,
                start = Offset(left, top + barH),
                end = Offset(left, top),
                strokeWidth = barW,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun MediaIslandContent(
    title: String,
    artist: String,
    isInAppReels: Boolean,
    albumArt: androidx.compose.ui.graphics.ImageBitmap?,
    appIcon: androidx.compose.ui.graphics.ImageBitmap?,
    durationMs: Long,
    positionMs: Long,
    accentColor: Color,
    beatBands: List<Float>,
    wavePhase: Float,
    expanded: Boolean,
    alpha: Float,
    onSaveTrack: () -> Unit,
    onOpenApp: () -> Unit
) {
    if (!expanded) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            AppAvatarBadge(
                icon = albumArt ?: appIcon,
                accentColor = accentColor,
                sizeDp = 22.dp
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title.ifEmpty { if (isInAppReels) "Reels Audio" else "Playing" },
                color = Color.White.copy(alpha = alpha),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(8.dp))
            PixelEqualizerBars(accentColor = accentColor, beatBands = beatBands, wavePhase = wavePhase)
        }
    } else {
        val progress = if (durationMs > 0L) (positionMs.toFloat() / durationMs).coerceIn(0f, 1f) else 0.45f
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                AppAvatarBadge(
                    icon = albumArt ?: appIcon,
                    accentColor = accentColor,
                    sizeDp = 42.dp
                )
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title.ifEmpty { "Active Audio" },
                        color = Color.White,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = artist.ifEmpty { if (isInAppReels) "In-App Video / Reels" else "Media Session" },
                        color = Color.White.copy(alpha = 0.72f),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                PixelEqualizerBars(accentColor = accentColor, beatBands = beatBands, wavePhase = wavePhase)
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(progress)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isInAppReels) {
                    QuickChip("Prev", Color.White.copy(alpha = 0.4f), Modifier.weight(0.9f)) {
                        IslandStateBus.mediaTransport.onPrevious()
                    }
                    QuickChip("Play/Pause", accentColor, Modifier.weight(1.3f)) {
                        IslandStateBus.mediaTransport.onPlayPause()
                    }
                    QuickChip("Next", Color.White.copy(alpha = 0.4f), Modifier.weight(0.9f)) {
                        IslandStateBus.mediaTransport.onNext()
                    }
                }
                QuickChip("Save", Color(0xFFEC4899), Modifier.weight(0.9f), onSaveTrack)
                QuickChip("Open", accentColor, Modifier.weight(0.9f), onOpenApp)
            }
        }
    }
}

@Composable
private fun CallIslandContent(
    callerName: String,
    phase: CallPhase,
    connectedAtMs: Long,
    accentColor: Color,
    beatBands: List<Float>,
    wavePhase: Float,
    expanded: Boolean,
    alpha: Float
) {
    var elapsedSec by remember { mutableLongStateOf(0L) }
    LaunchedEffect(phase, connectedAtMs) {
        while (phase == CallPhase.ACTIVE) {
            val base = if (connectedAtMs > 0L) connectedAtMs else System.currentTimeMillis()
            elapsedSec = ((System.currentTimeMillis() - base) / 1000L).coerceAtLeast(0L)
            delay(1000L)
        }
    }

    val timerLabel = if (phase == CallPhase.ACTIVE) {
        val m = elapsedSec / 60
        val s = elapsedSec % 60
        String.format(Locale.US, "%02d:%02d", m, s)
    } else {
        "Ringing"
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
            Box(
                modifier = Modifier
                    .size(if (expanded) 34.dp else 20.dp)
                    .clip(CircleShape)
                    .background(accentColor.copy(alpha = 0.25f)),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = callerName.ifEmpty { "Call" },
                color = Color.White.copy(alpha = alpha),
                fontSize = if (expanded) 14.sp else 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = timerLabel,
            color = accentColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.width(6.dp))
        PixelEqualizerBars(accentColor = accentColor, beatBands = beatBands, wavePhase = wavePhase)
    }
}

@Composable
private fun TransferIslandContent(
    title: String,
    progress: Int,
    maxProgress: Int,
    completed: Boolean,
    appIcon: androidx.compose.ui.graphics.ImageBitmap?,
    accentColor: Color,
    alpha: Float
) {
    val pct = if (maxProgress > 0) ((progress * 100f) / maxProgress).toInt().coerceIn(0, 100) else 0
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        AppAvatarBadge(icon = appIcon, accentColor = accentColor, sizeDp = 22.dp)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = if (completed) "Done" else title,
            color = Color.White.copy(alpha = alpha),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = if (completed) "100%" else "$pct%",
            color = accentColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun NotificationIslandContent(
    packageName: String,
    title: String,
    body: String,
    actions: List<NotificationActionChip>,
    appIcon: androidx.compose.ui.graphics.ImageBitmap?,
    accentColor: Color,
    expanded: Boolean,
    alpha: Float,
    onMuteApp: () -> Unit,
    onDismiss: () -> Unit
) {
    if (!expanded) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AppAvatarBadge(icon = appIcon, accentColor = accentColor, sizeDp = 22.dp)
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title.ifEmpty { body },
                color = Color.White.copy(alpha = alpha),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(4.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                AppAvatarBadge(icon = appIcon, accentColor = accentColor, sizeDp = 34.dp)
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    if (title.isNotEmpty()) {
                        Text(
                            text = title,
                            color = Color.White,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (body.isNotEmpty()) {
                        Text(
                            text = body,
                            color = Color.White.copy(alpha = 0.78f),
                            fontSize = 11.sp,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                actions.forEach { chip ->
                    QuickChip(
                        label = chip.label,
                        color = accentColor,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            try {
                                chip.pendingIntent.send()
                            } catch (_: Exception) {
                            }
                            onDismiss()
                        }
                    )
                }
                if (packageName.isNotBlank()) {
                    QuickChip(
                        label = "Mute App",
                        color = Color(0xFFEF4444),
                        modifier = Modifier.weight(0.9f),
                        onClick = onMuteApp
                    )
                }
                QuickChip(
                    label = "Dismiss",
                    color = Color.White.copy(alpha = 0.35f),
                    modifier = Modifier.weight(0.9f),
                    onClick = onDismiss
                )
            }
        }
    }
}

@Composable
private fun AppSparkContent(
    appLabel: String,
    appIcon: androidx.compose.ui.graphics.ImageBitmap?,
    accentColor: Color,
    alpha: Float
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        AppAvatarBadge(icon = appIcon, accentColor = accentColor, sizeDp = 20.dp)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = appLabel,
            color = Color.White.copy(alpha = alpha),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
