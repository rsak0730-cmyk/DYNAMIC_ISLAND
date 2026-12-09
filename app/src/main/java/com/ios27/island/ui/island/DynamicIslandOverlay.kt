package com.ios27.island.ui.island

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
import androidx.compose.runtime.mutableLongStateOf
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.lerp
import com.ios27.island.data.CallPhase
import com.ios27.island.data.IslandConfig
import com.ios27.island.data.IslandIdleStyle
import com.ios27.island.data.IslandSlotType
import com.ios27.island.data.IslandStateBus
import com.ios27.island.data.NotificationActionChip
import com.ios27.island.data.TimerActivity
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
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
    onToggleTorch: () -> Unit = {}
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

    LaunchedEffect(state.isManualExtended, state.manualExtendedAtMs, state.isExpanded, settings.quickHubAutoCollapseMs) {
        if (state.isManualExtended && !state.isExpanded) {
            delay(settings.quickHubAutoCollapseMs)
            if (IslandStateBus.state.value.isManualExtended && !IslandStateBus.state.value.isExpanded) {
                IslandStateBus.setManualExtended(false)
            }
        }
    }

    val hiddenByEnv = (settings.autoHideInLandscape && state.isLandscape) ||
        (settings.autoHideInFullscreen && state.isFullscreenImmersive)
    if (!settings.enabled || hiddenByEnv) return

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
        state.isExpanded -> 166f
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

    val activePkg = state.activePackageName
    val appVisual = remember(activePkg) {
        if (activePkg.isNotBlank()) IslandStateBus.getOrLoadAppVisual(context, activePkg) else null
    }
    val accentColor = when (primarySlot) {
        IslandSlotType.CALL -> if (state.call.phase == CallPhase.RINGING) Color(0xFF10B981) else Color(0xFF22D3EE)
        IslandSlotType.TIMER -> Color(0xFFF59E0B)
        IslandSlotType.DEVICE_EVENT -> state.deviceEvent?.accentColor ?: Color(0xFF22C55E)
        IslandSlotType.TRANSFER -> if (state.transfer?.completed == true) Color(0xFF22C55E) else (appVisual?.accentColor ?: Color(0xFF38BDF8))
        else -> appVisual?.accentColor ?: Color(0xFF38BDF8)
    }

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

    val morphDelta = abs(targetMorph - morphProgress)
    val isActivityLive = state.hasActiveContent || morphDelta > 0.03f

    Box(
        modifier = Modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter
    ) {
        // Invisible camera-ring + left/right side tap zone when collapsed/idle
        if (!state.hasActiveContent) {
            Box(
                modifier = Modifier
                    .width((idleWidthDp + 36f).dp)
                    .height((idleHeightDp + 14f).dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        IslandStateBus.setManualExtended(true)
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
                    .drawWithCache {
                        val cornerPx = settings.pillCornerRadiusDp.dp.toPx()
                        onDrawBehind {
                            if (isActivityLive && settings.pixelGlowStrength > 0.05f) {
                                val alpha = (0.28f * settings.pixelGlowStrength).coerceIn(0f, 0.55f)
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
                if (settings.pixelMatrixEnabled && (isActivityLive || morphProgress > 0.04f)) {
                    BatchedPixelMatrixCanvas(
                        accentColor = accentColor,
                        wavePhase = wavePhase,
                        shimmerSweep = shimmerSweep,
                        morphDelta = morphDelta,
                        isRinging = primarySlot == IslandSlotType.CALL && state.call.phase == CallPhase.RINGING,
                        isActiveAudio = (primarySlot == IslandSlotType.MEDIA && state.media?.isPlaying == true) ||
                            (primarySlot == IslandSlotType.CALL && state.call.phase == CallPhase.ACTIVE) ||
                            primarySlot == IslandSlotType.DEVICE_EVENT,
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
                        when (primarySlot) {
                            IslandSlotType.CALL -> {
                                CallIslandContent(
                                    callerName = state.call.callerName,
                                    phase = state.call.phase,
                                    connectedAtMs = state.call.connectedAtElapsedMs,
                                    accentColor = accentColor,
                                    wavePhase = wavePhase,
                                    expanded = state.isExpanded,
                                    alpha = contentAlpha
                                )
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
                                        title = notif.title,
                                        body = notif.body,
                                        actions = notif.actions,
                                        appIcon = if (settings.showActiveAppIcon) appVisual?.icon else null,
                                        accentColor = accentColor,
                                        expanded = state.isExpanded,
                                        alpha = contentAlpha,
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
                                        wavePhase = wavePhase,
                                        expanded = state.isExpanded,
                                        alpha = contentAlpha,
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
                            IslandSlotType.MANUAL_HUB, null -> {
                                ManualQuickHubContent(
                                    appLabel = appVisual?.appLabel ?: "Dynamic Island",
                                    appIcon = if (settings.showActiveAppIcon) appVisual?.icon else null,
                                    accentColor = accentColor,
                                    isTorchOn = state.isTorchOn,
                                    expanded = state.isExpanded,
                                    alpha = contentAlpha,
                                    onOpenApp = {
                                        IslandStateBus.setManualExtended(false)
                                        if (activePkg.isNotBlank()) onExpandMediaApp(activePkg)
                                    },
                                    onScreenshot = {
                                        IslandStateBus.setManualExtended(false)
                                        onTakeScreenshot()
                                    },
                                    onToggleTorch = onToggleTorch,
                                    onLock = {
                                        IslandStateBus.setManualExtended(false)
                                        onLockScreen()
                                    },
                                    onCollapse = {
                                        IslandStateBus.setManualExtended(false)
                                    }
                                )
                            }
                        }
                    }
                }
            }

            // Detached Companion Mini Pill when 2+ activities run concurrently (tap to swap)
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
                    IslandSlotType.TIMER -> Color(0xFFF59E0B)
                    else -> secVisual?.accentColor ?: Color(0xFF38BDF8)
                }
                val progressRing = if (secondarySlot == IslandSlotType.TRANSFER) {
                    state.transfer?.let {
                        if (it.maxProgress > 0) (it.progress.toFloat() / it.maxProgress).coerceIn(0f, 1f) else 0.5f
                    }
                } else {
                    null
                }

                Spacer(modifier = Modifier.width(6.dp))
                Box(
                    modifier = Modifier
                        .size(settings.compactPillHeightDp.dp)
                        .clip(CircleShape)
                        .background(Color.Black)
                        .border(1.5.dp, secColor.copy(alpha = 0.65f), CircleShape)
                        .clickable { IslandStateBus.toggleSwapSlots() },
                    contentAlignment = Alignment.Center
                ) {
                    if (progressRing != null) {
                        Canvas(modifier = Modifier.fillMaxSize().padding(2.dp)) {
                            drawArc(
                                color = secColor,
                                startAngle = -90f,
                                sweepAngle = 360f * progressRing,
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

/**
 * Single-pass GPU batched pixel matrix using [PointMode.Points] so Exynos 1330 / Mali-G68
 * renders all perimeter & audio-reactive pixels in 1 draw call per frame.
 */
@Composable
private fun BatchedPixelMatrixCanvas(
    accentColor: Color,
    wavePhase: Float,
    shimmerSweep: Float,
    morphDelta: Float,
    isRinging: Boolean,
    isActiveAudio: Boolean,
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

        for (c in 1..cols) {
            val normX = c.toFloat() / cols
            val x = c * stepX

            val audioWave = if (isActiveAudio) {
                0.5f + 0.5f * sin(wavePhase + normX * 9.5f) * cos(wavePhase * 0.7f - normX * 4f)
            } else {
                0.25f + 0.25f * sin(wavePhase + normX * 5f)
            }

            for (r in 1..rows) {
                val normY = r.toFloat() / rows
                val y = r * stepY

                val isBorderPixel = r == 1 || r == rows || c <= 2 || c >= cols - 1
                val isProgressFill = transferFraction != null && normX <= transferFraction && r >= rows - 1
                val isWavePixel = isActiveAudio && abs(normY - 0.5f) <= (audioWave * 0.42f) && (c <= 4 || c >= cols - 3)

                if (!isBorderPixel && !isProgressFill && !isWavePixel && morphDelta < 0.04f) continue

                val shimmerHit = abs(normX - shimmerSweep) < 0.16f
                if (isProgressFill || isWavePixel || shimmerHit || morphDelta > 0.08f) {
                    brightPoints.add(Offset(x, y))
                } else {
                    subtlePoints.add(Offset(x, y))
                }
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
                color = accentColor.copy(alpha = 0.85f * pulseFactor),
                strokeWidth = dotDiameter * 1.2f,
                cap = StrokeCap.Round
            )
        }
    }
}

@Composable
private fun ManualQuickHubContent(
    appLabel: String,
    appIcon: androidx.compose.ui.graphics.ImageBitmap?,
    accentColor: Color,
    isTorchOn: Boolean,
    expanded: Boolean,
    alpha: Float,
    onOpenApp: () -> Unit,
    onScreenshot: () -> Unit,
    onToggleTorch: () -> Unit,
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
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    AppAvatarBadge(icon = appIcon, accentColor = accentColor, sizeDp = 36.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Column {
                        Text(
                            text = appLabel,
                            color = Color.White,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Battery $batteryPct% • Quick Actions",
                            color = Color.White.copy(alpha = 0.7f),
                            fontSize = 11.sp
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                        .clickable { onCollapse() },
                    contentAlignment = Alignment.Center
                ) {
                    Text(text = "×", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                QuickChip(label = "App", color = accentColor, modifier = Modifier.weight(1f), onClick = onOpenApp)
                QuickChip(
                    label = if (isTorchOn) "Torch ON" else "Torch",
                    color = if (isTorchOn) Color(0xFFFACC15) else Color(0xFF94A3B8),
                    modifier = Modifier.weight(1f),
                    onClick = onToggleTorch
                )
                QuickChip(label = "Shot", color = Color(0xFF38BDF8), modifier = Modifier.weight(1f), onClick = onScreenshot)
                QuickChip(label = "Lock", color = Color(0xFFF59E0B), modifier = Modifier.weight(1f), onClick = onLock)
            }
        }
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
            .padding(vertical = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 11.sp,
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
    val formatted = String.format("%02d:%02d", m, s)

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
        PixelEqualizerBars(accentColor = accentColor, wavePhase = wavePhase)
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
    wavePhase: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier.size(width = 24.dp, height = 16.dp)) {
        val barCount = 5
        val barW = size.width / (barCount * 2f)
        for (i in 0 until barCount) {
            val amp = 0.28f + 0.72f * abs(sin(wavePhase + i * 1.15f))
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
    wavePhase: Float,
    expanded: Boolean,
    alpha: Float,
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
            PixelEqualizerBars(accentColor = accentColor, wavePhase = wavePhase)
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
                PixelEqualizerBars(accentColor = accentColor, wavePhase = wavePhase)
            }

            // Progress Bar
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

            // Transport Controls + Open App
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (!isInAppReels) {
                    QuickChip(
                        label = "Prev",
                        color = Color.White.copy(alpha = 0.4f),
                        modifier = Modifier.weight(1f),
                        onClick = { IslandStateBus.mediaTransport.onPrevious() }
                    )
                    QuickChip(
                        label = "Play/Pause",
                        color = accentColor,
                        modifier = Modifier.weight(1.3f),
                        onClick = { IslandStateBus.mediaTransport.onPlayPause() }
                    )
                    QuickChip(
                        label = "Next",
                        color = Color.White.copy(alpha = 0.4f),
                        modifier = Modifier.weight(1f),
                        onClick = { IslandStateBus.mediaTransport.onNext() }
                    )
                }
                QuickChip(
                    label = "Open",
                    color = accentColor,
                    modifier = Modifier.weight(1f),
                    onClick = onOpenApp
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
        String.format("%02d:%02d", m, s)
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
        PixelEqualizerBars(accentColor = accentColor, wavePhase = wavePhase)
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
    title: String,
    body: String,
    actions: List<NotificationActionChip>,
    appIcon: androidx.compose.ui.graphics.ImageBitmap?,
    accentColor: Color,
    expanded: Boolean,
    alpha: Float,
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
                horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                QuickChip(
                    label = "Dismiss",
                    color = Color.White.copy(alpha = 0.35f),
                    modifier = Modifier.weight(1f),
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
