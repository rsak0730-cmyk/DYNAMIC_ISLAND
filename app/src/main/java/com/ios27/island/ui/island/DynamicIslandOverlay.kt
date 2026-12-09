package com.ios27.island.ui.island

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.os.BatteryManager
import android.os.SystemClock
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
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
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp as lerpColor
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
import com.ios27.island.data.ChargingActivity
import com.ios27.island.data.DataBurnActivity
import com.ios27.island.data.FocusSessionActivity
import com.ios27.island.data.GamerHudMetrics
import com.ios27.island.data.IslandConfig
import com.ios27.island.data.IslandGestureAction
import com.ios27.island.data.IslandIdleStyle
import com.ios27.island.data.IslandSlotType
import com.ios27.island.data.IslandStateBus
import com.ios27.island.data.MediaActivity
import com.ios27.island.data.NavigationActivity
import com.ios27.island.data.NotchPetStyle
import com.ios27.island.data.NotificationActionChip
import com.ios27.island.data.OtpActivity
import com.ios27.island.data.PrivacyRadarActivity
import com.ios27.island.data.QuickHubPage
import com.ios27.island.data.SwipeGestureMode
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

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DynamicIslandOverlay(
    onExpandMediaApp: (String) -> Unit,
    onLockScreen: () -> Unit = {},
    onTakeScreenshot: () -> Unit = {},
    onToggleTorch: () -> Unit = {},
    onOpenUpiScanner: () -> Unit = {},
    onOpenSongSearch: () -> Unit = {},
    onOpenDataSettings: () -> Unit = {},
    onExecuteGestureAction: (IslandGestureAction) -> Unit = {},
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

    // Mini Pills Only: 1 second visible -> 2 seconds hidden continuous loop
    val rawSecondarySlots = if (!state.isExpanded) state.secondarySlots else emptyList()
    var miniPulseVisible by remember { mutableStateOf(true) }
    LaunchedEffect(rawSecondarySlots.isNotEmpty(), settings.miniPillPulseLoopEnabled) {
        if (rawSecondarySlots.isEmpty() || !settings.miniPillPulseLoopEnabled) {
            miniPulseVisible = true
            return@LaunchedEffect
        }
        while (true) {
            miniPulseVisible = true
            delay(1000L)
            miniPulseVisible = false
            delay(2000L)
        }
    }

    val miniFluidProgress by animateFloatAsState(
        targetValue = if (rawSecondarySlots.isNotEmpty() && miniPulseVisible) 1f else 0f,
        animationSpec = spring(dampingRatio = 0.76f, stiffness = 360f),
        label = "miniFluidDetach"
    )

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
    val effectiveMiniCount = if (miniFluidProgress > 0.05f) rawSecondarySlots.size else 0

    // Keep music, calls, and Reels scrolling in the sleek default pill with pixel animations
    val isDefaultPillLocked = primarySlot == IslandSlotType.CALL || primarySlot == IslandSlotType.MEDIA
    val effectiveExpanded = state.isExpanded && !isDefaultPillLocked

    val targetMorph = when {
        effectiveExpanded -> 1f
        state.hasActiveContent -> 1f
        !isAttachedMode -> 1f
        else -> 0f
    }

    val morphProgress by animateFloatAsState(
        targetValue = targetMorph,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 390f),
        label = "islandMorph"
    )

    val idleWidthDp = if (isAttachedMode) {
        settings.cameraCollarWidthDp + (settings.earCurveRadiusDp * 2f)
    } else {
        settings.cameraCollarWidthDp
    }
    val idleHeightDp = settings.cameraCollarHeightDp

    // Main pill shrinks smoothly to make room for up to 6 mini pills on the single line
    val fullMainWidthDp = settings.compactPillWidthDp
    val shrunkMainWidthDp = when (rawSecondarySlots.size) {
        0 -> fullMainWidthDp
        1 -> (fullMainWidthDp * 0.78f).coerceAtLeast(148f)
        2 -> (fullMainWidthDp * 0.64f).coerceAtLeast(124f)
        3 -> (fullMainWidthDp * 0.54f).coerceAtLeast(106f)
        else -> 92f
    }
    val proportionalMainWidthDp = lerp(fullMainWidthDp, shrunkMainWidthDp, miniFluidProgress)

    val targetWidthDp = when {
        effectiveExpanded -> 340f
        state.hasActiveContent -> proportionalMainWidthDp
        else -> idleWidthDp
    }
    val targetHeightDp = when {
        effectiveExpanded -> 196f
        state.hasActiveContent -> settings.compactPillHeightDp
        else -> idleHeightDp
    }
    val targetTopOffsetDp = when {
        effectiveExpanded -> settings.activeTopDropDp + 2f
        state.hasActiveContent -> settings.activeTopDropDp
        isAttachedMode -> 0f
        else -> 6f
    }

    val animWidthDp by animateFloatAsState(
        targetValue = targetWidthDp,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 385f),
        label = "islandWidth"
    )
    val animHeightDp by animateFloatAsState(
        targetValue = targetHeightDp,
        animationSpec = spring(dampingRatio = 0.80f, stiffness = 385f),
        label = "islandHeight"
    )
    val animTopOffsetDp by animateFloatAsState(
        targetValue = targetTopOffsetDp,
        animationSpec = spring(dampingRatio = 0.82f, stiffness = 400f),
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
    val rgbAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rgbCircularAngle"
    )

    val activePkg = state.activePackageName
    val appVisual = remember(activePkg) {
        if (activePkg.isNotBlank()) IslandStateBus.getOrLoadAppVisual(context, activePkg) else null
    }

    val baseAccent = when (primarySlot) {
        IslandSlotType.CALL -> if (state.call.phase == CallPhase.RINGING) Color(0xFF10B981) else Color(0xFF22D3EE)
        IslandSlotType.CHARGING -> Color(0xFF22C55E)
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
        AuraTheme.NEON_RGB -> Color.hsv(rgbAngle, 0.85f, 1f)
        AuraTheme.STEALTH_AMOLED -> Color.White.copy(alpha = 0.72f)
        AuraTheme.LIQUID_GLASS -> lerpColor(baseAccent, Color.White, 0.28f)
        AuraTheme.CYBER_PIXEL -> baseAccent
    }

    val morphDelta = abs(targetMorph - morphProgress)
    val isActivityLive = state.hasActiveContent || morphDelta > 0.03f
    var dragAccumPx by remember { mutableFloatStateOf(0f) }

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        // Invisible camera-ring + left/right side gesture zone when idle
        if (!state.hasActiveContent) {
            Box(
                modifier = Modifier
                    .width((idleWidthDp + 32f).dp)
                    .height((idleHeightDp + 12f).dp)
                    .pointerInput(settings.swipeGestureMode) {
                        if (settings.swipeGestureMode != SwipeGestureMode.NONE) {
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
                    }
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onExecuteGestureAction(settings.singleTapAction) },
                        onDoubleClick = { onExecuteGestureAction(settings.doubleTapAction) },
                        onLongClick = { onExecuteGestureAction(settings.longPressAction) }
                    )
            )
        }

        Row(
            modifier = Modifier.offset(y = animTopOffsetDp.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            // Primary Camera Collar / Shrinking Main Pill with 1px Shimmering RGB Border
            Box(
                modifier = Modifier
                    .width(animWidthDp.dp)
                    .height(animHeightDp.dp)
                    .pointerInput(settings.swipeGestureMode) {
                        if (settings.swipeGestureMode != SwipeGestureMode.NONE) {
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
                    .drawWithContent {
                        drawContent()
                        // 1px RGB colored glowy border that shimmers in circular motion
                        if (settings.rgbCircularBorderEnabled && morphProgress > 0.15f) {
                            val r = settings.pillCornerRadiusDp.dp.toPx()
                                .coerceAtMost(minOf(size.width, size.height) / 2f)
                            val rgbSweep = Brush.sweepGradient(
                                colors = listOf(
                                    Color(0xFFFF2A85),
                                    Color(0xFF8B5CF6),
                                    Color(0xFF06B6D4),
                                    Color(0xFF10B981),
                                    Color(0xFFF59E0B),
                                    Color(0xFFFF2A85)
                                ),
                                center = center
                            )
                            rotate(degrees = rgbAngle, pivot = center) {
                                // Outer soft 3px halo
                                drawRoundRect(
                                    brush = rgbSweep,
                                    cornerRadius = CornerRadius(r, r),
                                    alpha = 0.34f * morphProgress,
                                    style = Stroke(width = 3f)
                                )
                                // Crisp 1px RGB shimmering border
                                drawRoundRect(
                                    brush = rgbSweep,
                                    cornerRadius = CornerRadius(r, r),
                                    alpha = 0.95f * morphProgress,
                                    style = Stroke(width = 1f)
                                )
                            }
                        }
                    }
                    .combinedClickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {
                            when {
                                !state.hasActiveContent -> onExecuteGestureAction(settings.singleTapAction)
                                isDefaultPillLocked -> {
                                    if (activePkg.isNotBlank()) onExpandMediaApp(activePkg)
                                }
                                effectiveExpanded -> {
                                    IslandStateBus.setExpanded(false)
                                    IslandStateBus.setManualExtended(false)
                                }
                                else -> IslandStateBus.setExpanded(true)
                            }
                        },
                        onDoubleClick = { onExecuteGestureAction(settings.doubleTapAction) },
                        onLongClick = { onExecuteGestureAction(settings.longPressAction) }
                    )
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
                            primarySlot == IslandSlotType.CHARGING ||
                            primarySlot == IslandSlotType.DEVICE_EVENT,
                        beatBands = state.beatBands,
                        transferFraction = if (primarySlot == IslandSlotType.TRANSFER) {
                            state.transfer?.realFraction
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
                            .padding(horizontal = if (effectiveMiniCount >= 2) 7.dp else 11.dp, vertical = 5.dp),
                        contentAlignment = Alignment.Center
                    ) {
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
                                        compactMode = effectiveMiniCount >= 2,
                                        alpha = contentAlpha
                                    )
                                }
                                IslandSlotType.CHARGING -> {
                                    ChargingIslandContent(
                                        charging = state.charging,
                                        accentColor = accentColor,
                                        wavePhase = wavePhase,
                                        compactMode = effectiveMiniCount >= 2,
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
                                            expanded = effectiveExpanded,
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
                                            indeterminate = tr.indeterminate,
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
                                            expanded = effectiveExpanded,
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
                                            media = m,
                                            albumArt = m.albumArt,
                                            appIcon = if (settings.showActiveAppIcon) appVisual?.icon else null,
                                            accentColor = accentColor,
                                            beatBands = state.beatBands,
                                            wavePhase = wavePhase,
                                            compactMode = effectiveMiniCount >= 2,
                                            alpha = contentAlpha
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
                                        expanded = effectiveExpanded,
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

            // Fluid Detaching Circular Mini Pills (Up to 6 on the same line, 1s visible / 2s hidden loop)
            if (rawSecondarySlots.isNotEmpty() && miniFluidProgress > 0.02f && morphProgress > 0.45f) {
                val pillSize = 32.dp
                rawSecondarySlots.forEachIndexed { idx, slot ->
                    key(slot) {
                        val stagger = (1f - idx * 0.08f).coerceIn(0.55f, 1f)
                        val itemProgress = (miniFluidProgress * stagger).coerceIn(0f, 1f)
                        val detachOffsetPx = with(LocalDensity.current) {
                            (-16.dp.toPx()) * (1f - itemProgress)
                        }

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.graphicsLayer {
                                translationX = detachOffsetPx
                                scaleX = 0.35f + 0.65f * itemProgress
                                scaleY = 0.35f + 0.65f * itemProgress
                                alpha = itemProgress
                            }
                        ) {
                            // Viscous liquid detachment bridge between pills during separation
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .height(14.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                if (itemProgress in 0.12f..0.78f) {
                                    val neckAlpha = (1f - abs(itemProgress - 0.45f) * 2.5f).coerceIn(0f, 0.95f)
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        drawLine(
                                            color = Color.Black.copy(alpha = neckAlpha),
                                            start = Offset(0f, size.height / 2f),
                                            end = Offset(size.width, size.height / 2f),
                                            strokeWidth = 6.dp.toPx() * (1f - itemProgress * 0.6f),
                                            cap = StrokeCap.Round
                                        )
                                    }
                                }
                            }

                            CircularActivityMiniPill(
                                slot = slot,
                                pillSizeDp = pillSize,
                                wavePhase = wavePhase,
                                beatBands = state.beatBands,
                                stepGoal = settings.dailyStepGoal,
                                onPromote = { IslandStateBus.promoteSlot(slot) },
                                onTuck = { IslandStateBus.tuckSecondaryPill(true) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CircularActivityMiniPill(
    slot: IslandSlotType,
    pillSizeDp: Dp,
    wavePhase: Float,
    beatBands: List<Float>,
    stepGoal: Int,
    onPromote: () -> Unit,
    onTuck: () -> Unit
) {
    val context = LocalContext.current
    val state by IslandStateBus.state.collectAsState()
    val pkg = state.packageForSlot(slot).orEmpty()
    val visual = remember(pkg) {
        if (pkg.isNotBlank()) IslandStateBus.getOrLoadAppVisual(context, pkg) else null
    }

    val color = when (slot) {
        IslandSlotType.CALL -> Color(0xFF10B981)
        IslandSlotType.CHARGING -> Color(0xFF22C55E)
        IslandSlotType.OTP -> Color(0xFF38BDF8)
        IslandSlotType.PRIVACY -> Color(0xFFF59E0B)
        IslandSlotType.NAVIGATION -> Color(0xFF34D399)
        IslandSlotType.BLUETOOTH -> Color(0xFF60A5FA)
        IslandSlotType.DATA_ALERT -> Color(0xFFF97316)
        IslandSlotType.FOCUS_TIMER -> Color(0xFFA855F7)
        IslandSlotType.TIMER -> Color(0xFFF59E0B)
        else -> visual?.accentColor ?: Color(0xFF38BDF8)
    }

    val pulseAlpha = 0.50f + 0.45f * abs(sin(wavePhase * 1.5f))

    Box(
        modifier = Modifier
            .size(pillSizeDp)
            .clip(CircleShape)
            .background(Color.Black)
            .border(1.3.dp, color.copy(alpha = pulseAlpha), CircleShape)
            .pointerInput(slot) {
                detectHorizontalDragGestures { change, dragAmount ->
                    change.consume()
                    if (dragAmount < -18f) onTuck()
                }
            }
            .clickable { onPromote() },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(2.dp)) {
            when (slot) {
                IslandSlotType.CHARGING -> {
                    val frac = (state.charging.batteryPercent / 100f).coerceIn(0.05f, 1f)
                    drawArc(
                        color = color,
                        startAngle = -90f,
                        sweepAngle = 360f * frac,
                        useCenter = false,
                        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                IslandSlotType.TRANSFER -> {
                    val frac = state.transfer?.realFraction
                    if (frac != null) {
                        drawArc(
                            color = color,
                            startAngle = -90f,
                            sweepAngle = 360f * frac,
                            useCenter = false,
                            style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                        )
                    } else {
                        val spinDeg = ((wavePhase / (2f * PI.toFloat())) * 360f) % 360f
                        drawArc(
                            color = color,
                            startAngle = spinDeg,
                            sweepAngle = 120f,
                            useCenter = false,
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                }
                IslandSlotType.FOCUS_TIMER -> {
                    val frac = (state.sessionSteps.toFloat() / stepGoal.coerceAtLeast(100)).coerceIn(0.08f, 1f)
                    drawArc(
                        color = color,
                        startAngle = -90f,
                        sweepAngle = 360f * frac,
                        useCenter = false,
                        style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
                IslandSlotType.CALL -> {
                    val rFactor = 0.65f + 0.32f * abs(sin(wavePhase * 1.8f))
                    drawCircle(
                        color = color.copy(alpha = 0.50f),
                        radius = (size.minDimension / 2f) * rFactor,
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                }
                IslandSlotType.MEDIA -> {
                    val dotR = 1.5.dp.toPx()
                    for (i in 0..2) {
                        val b = beatBands.getOrElse(i) { 0.4f }
                        val lift = b * 3.dp.toPx() * abs(sin(wavePhase + i * 1.2f))
                        val cx = size.width * (0.32f + i * 0.18f)
                        val cy = size.height * 0.80f - lift
                        drawCircle(color = color, radius = dotR, center = Offset(cx, cy))
                    }
                }
                else -> {
                    val startDeg = ((wavePhase / (2f * PI.toFloat())) * 360f) % 360f
                    drawArc(
                        color = color.copy(alpha = 0.85f),
                        startAngle = startDeg,
                        sweepAngle = 110f,
                        useCenter = false,
                        style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }
        }

        if (slot == IslandSlotType.CHARGING) {
            Text(
                text = "${state.charging.batteryPercent}%",
                color = color,
                fontSize = 9.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
        } else {
            AppAvatarBadge(
                icon = visual?.icon,
                accentColor = color,
                sizeDp = 18.dp
            )
        }
    }
}

@Composable
private fun ChargingIslandContent(
    charging: ChargingActivity,
    accentColor: Color,
    wavePhase: Float,
    compactMode: Boolean,
    alpha: Float
) {
    val pulse = 0.6f + 0.4f * abs(sin(wavePhase * 1.5f))
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(accentColor.copy(alpha = 0.25f * pulse)),
            contentAlignment = Alignment.Center
        ) {
            Text(text = "⚡", color = accentColor, fontSize = 11.sp)
        }
        if (!compactMode) {
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (charging.isFastCharging) "Fast Charging" else "Charging",
                color = Color.White.copy(alpha = alpha),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = "${charging.batteryPercent}%",
            color = accentColor,
            fontSize = 12.sp,
            fontWeight = FontWeight.ExtraBold
        )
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
        privacy.cameraActive && privacy.micActive -> "Camera + Mic"
        privacy.cameraActive -> "Camera Active"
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
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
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
            text = "Lock-In • $steps",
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
            AppAvatarBadge(icon = appIcon, accentColor = accentColor, sizeDp = 20.dp)
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = appLabel,
                color = Color.White.copy(alpha = alpha),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = "$batteryPct%",
                color = accentColor,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .size(18.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.14f))
                    .clickable { onCollapse() },
                contentAlignment = Alignment.Center
            ) {
                Text(text = "×", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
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
        AppAvatarBadge(icon = appIcon, accentColor = accentColor, sizeDp = 20.dp)
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = timer.label,
            color = Color.White.copy(alpha = alpha),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(6.dp))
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
                .size(16.dp)
                .clip(CircleShape)
                .background(accentColor.copy(alpha = 0.28f)),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = title,
            color = Color.White.copy(alpha = alpha),
            fontSize = 12.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(
            text = subtitle,
            color = accentColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
        Spacer(modifier = Modifier.width(4.dp))
        PixelEqualizerBars(accentColor = accentColor, beatBands = beatBands, wavePhase = wavePhase)
    }
}

@Composable
private fun AppAvatarBadge(
    icon: androidx.compose.ui.graphics.ImageBitmap?,
    accentColor: Color,
    sizeDp: Dp = 20.dp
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
    Canvas(modifier = modifier.size(width = 22.dp, height = 14.dp)) {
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
    media: MediaActivity,
    albumArt: androidx.compose.ui.graphics.ImageBitmap?,
    appIcon: androidx.compose.ui.graphics.ImageBitmap?,
    accentColor: Color,
    beatBands: List<Float>,
    wavePhase: Float,
    compactMode: Boolean,
    alpha: Float
) {
    // Live accurate playback progress ticker
    var liveFraction by remember(media.packageName, media.durationMs, media.positionMs, media.isPlaying) {
        mutableStateOf(media.liveProgressFraction())
    }
    LaunchedEffect(media.packageName, media.durationMs, media.positionMs, media.isPlaying) {
        if (media.durationMs > 0L) {
            while (media.isPlaying) {
                liveFraction = media.liveProgressFraction(SystemClock.elapsedRealtime())
                delay(500L)
            }
            liveFraction = media.liveProgressFraction(SystemClock.elapsedRealtime())
        } else {
            liveFraction = null
        }
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.Center
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            AppAvatarBadge(
                icon = albumArt ?: appIcon,
                accentColor = accentColor,
                sizeDp = 20.dp
            )
            if (!compactMode) {
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = media.title.ifEmpty { if (media.isInAppAudioOnly) "Reels" else "Playing" },
                    color = Color.White.copy(alpha = alpha),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            PixelEqualizerBars(accentColor = accentColor, beatBands = beatBands, wavePhase = wavePhase)
        }
        val prog = liveFraction
        if (prog != null && !compactMode) {
            Spacer(modifier = Modifier.height(2.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(prog)
                        .height(2.dp)
                        .clip(CircleShape)
                        .background(accentColor)
                )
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
    compactMode: Boolean,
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
        "Ring"
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Box(
            modifier = Modifier
                .size(18.dp)
                .clip(CircleShape)
                .background(accentColor.copy(alpha = 0.25f)),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(accentColor)
            )
        }
        if (!compactMode) {
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = callerName.ifEmpty { "Call" },
                color = Color.White.copy(alpha = alpha),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = timerLabel,
            color = accentColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
        Spacer(modifier = Modifier.width(4.dp))
        PixelEqualizerBars(accentColor = accentColor, beatBands = beatBands, wavePhase = wavePhase)
    }
}

@Composable
private fun TransferIslandContent(
    title: String,
    progress: Int,
    maxProgress: Int,
    indeterminate: Boolean,
    completed: Boolean,
    appIcon: androidx.compose.ui.graphics.ImageBitmap?,
    accentColor: Color,
    alpha: Float
) {
    val pct = if (!indeterminate && maxProgress > 0) {
        ((progress * 100f) / maxProgress).roundToInt().coerceIn(0, 100)
    } else {
        -1
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        AppAvatarBadge(icon = appIcon, accentColor = accentColor, sizeDp = 20.dp)
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = if (completed) "Done" else title,
            color = Color.White.copy(alpha = alpha),
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = when {
                completed -> "100%"
                pct >= 0 -> "$pct%"
                else -> "Live"
            },
            color = accentColor,
            fontSize = 11.sp,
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
            AppAvatarBadge(icon = appIcon, accentColor = accentColor, sizeDp = 20.dp)
            Spacer(modifier = Modifier.width(6.dp))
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
        Spacer(modifier = Modifier.width(6.dp))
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
