package com.ios27.island.ui.island

import android.app.ActivityOptions
import android.app.PendingIntent
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeliveryDining
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.lerp as lerpColor
import androidx.compose.ui.util.lerp
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ios27.island.data.IslandConfig
import com.ios27.island.data.IslandConfigStore
import com.ios27.island.data.IslandMode
import com.ios27.island.data.IslandStateBus
import com.ios27.island.data.IslandThemeStyle
import com.ios27.island.data.LiveActivityItem
import com.ios27.island.data.DeviceTelemetry
import com.ios27.island.data.ChargingPhase
import com.ios27.island.pixel.PixelAnimationKind
import com.ios27.island.pixel.PixelDisplayMode
import com.ios27.island.pixel.PixelGridCanvas
import com.ios27.island.pixel.PixelThemeRepository
import com.ios27.island.stash.IslandStashRepository
import com.ios27.island.ui.island.OriginDragDropIslandContent
import kotlin.math.abs
import kotlin.math.roundToInt
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DynamicIslandOverlay() {
    val cfg by IslandConfigStore.config.collectAsState()
    val ui by IslandStateBus.state.collectAsState()
    val context = LocalContext.current.applicationContext
    val batterySaverOn = cfg.respectSystemBatterySaver && context.getSystemService(PowerManager::class.java)?.isPowerSaveMode == true
    val pixelRepository = remember(context) { PixelThemeRepository(context) }
    val pixelConfig by pixelRepository.config.collectAsState(initial = com.ios27.island.pixel.PixelThemeConfig())
    val stashRepository = remember(context) { IslandStashRepository.get(context) }
    val stashItems by stashRepository.items.collectAsState()
    var stashExpanded by remember { mutableStateOf(false) }
    val compositionScope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current

    if (!cfg.enabled || ui.isHiddenBySmartRule) return
    if (ui.mode == IslandMode.IDLE && !cfg.showIdlePill) return

    val springSpecDp = spring<Dp>(
        dampingRatio = cfg.springPreset.dampingRatio,
        stiffness = cfg.springPreset.stiffness
    )
    val primary = ui.primaryActivity
    val screenWidthDp = LocalConfiguration.current.screenWidthDp.toFloat()
    val miniPillCapacity = ((screenWidthDp - cfg.compactWidth - 36f - cfg.splitBubbleGap - 4f) / 35f)
        .toInt().coerceIn(0, 5)
    val miniActivities = ui.activities
        .filterNot { it.id == primary?.id || it.id in ui.tuckedMiniPillIds }
        .take(miniPillCapacity)
    val miniActivityKey = miniActivities.map { it.id }
    var miniPillsVisible by remember { mutableStateOf(true) }
    LaunchedEffect(miniActivityKey) {
        if (miniActivityKey.isEmpty()) {
            miniPillsVisible = false
        } else {
            while (true) {
                miniPillsVisible = true
                delay(1_000L)
                miniPillsVisible = false
                delay(2_000L)
            }
        }
    }
    val showMiniPills = ui.mode == IslandMode.COMPACT && miniActivities.isNotEmpty() && miniPillsVisible
    val pixelEffect = if (pixelConfig.autoAdaptive) when {
        ui.isReceivingDrop -> PixelAnimationKind.MATRIX_RAIN
        ui.deviceTelemetry.isCharging -> PixelAnimationKind.CHARGE_FILL
        primary is LiveActivityItem.NotificationBanner && primary.isCall && !primary.callOngoing -> PixelAnimationKind.HEARTBEAT
        primary is LiveActivityItem.NotificationBanner && primary.isCall -> PixelAnimationKind.ECG
        ui.deviceTelemetry.musicActive || ui.activities.any { it is LiveActivityItem.Media && it.isPlaying } -> PixelAnimationKind.EQUALIZER
        primary is LiveActivityItem.ProgressTask -> PixelAnimationKind.DITHER
        primary is LiveActivityItem.DeliveryTracker -> PixelAnimationKind.NAVIGATION
        primary is LiveActivityItem.OtpCode -> PixelAnimationKind.ENCRYPTION_LOCK
        primary is LiveActivityItem.SportsScore -> PixelAnimationKind.STADIUM_WAVE
        primary is LiveActivityItem.NotificationBanner -> PixelAnimationKind.MORSE
        primary is LiveActivityItem.SystemAlert -> PixelAnimationKind.SONAR
        else -> PixelAnimationKind.WAVEFORM
    } else pixelConfig.animation
    val pixelIsQuietIdle = ui.mode == IslandMode.IDLE && ui.activities.isEmpty() && !ui.deviceTelemetry.isCharging && !ui.deviceTelemetry.musicActive && !ui.isReceivingDrop
    val animationsEnabled = !cfg.reducedMotion && !batterySaverOn && !pixelIsQuietIdle
    val idleCameraCollarOnly = ui.mode == IslandMode.IDLE && cfg.autoFitCameraCutout &&
        ui.activities.isEmpty() && stashItems.isEmpty() && !ui.isReceivingDrop
    val collarEdgeDp = with(density) { 5f.toDp() }

    val targetWidth = if (stashExpanded && ui.mode == IslandMode.IDLE) cfg.expandedWidth.dp else if (ui.isReceivingDrop) maxOf(cfg.compactWidth, cfg.idleWidth + 72f).dp else when (ui.mode) {
        IslandMode.IDLE -> if (idleCameraCollarOnly) cfg.cameraCutoutWidthDp.dp + collarEdgeDp * 2f else cfg.idleWidth.dp
        IslandMode.COMPACT -> cfg.compactWidth.dp
        IslandMode.EXPANDED -> cfg.expandedWidth.dp
    }

    val targetHeight = if (stashExpanded && ui.mode == IslandMode.IDLE) 142.dp else when (ui.mode) {
        IslandMode.IDLE -> if (idleCameraCollarOnly) cfg.cameraCutoutHeightDp.dp + collarEdgeDp else cfg.idleHeight.dp
        IslandMode.COMPACT -> (cfg.idleHeight + 6f).dp
        IslandMode.EXPANDED -> when (primary) {
            is LiveActivityItem.Media -> 182.dp
            is LiveActivityItem.AudioIndicator -> 118.dp
            is LiveActivityItem.DeliveryTracker -> 126.dp
            is LiveActivityItem.OtpCode -> 112.dp
            is LiveActivityItem.SportsScore -> 112.dp
            is LiveActivityItem.NotificationBanner -> 144.dp
            is LiveActivityItem.ProgressTask -> 132.dp
            is LiveActivityItem.SystemAlert -> 114.dp
            null -> 210.dp
        }
    }

    val targetCorner = if (stashExpanded) cfg.cornerRadius.dp else when (ui.mode) {
        IslandMode.IDLE, IslandMode.COMPACT -> minOf(cfg.cornerRadius.dp, targetHeight / 2)
        IslandMode.EXPANDED -> cfg.cornerRadius.dp
    }

    val animWidth by animateDpAsState(targetWidth, springSpecDp, label = "islandWidth")
    val animHeight by animateDpAsState(targetHeight + if (cfg.largeTouchTargets && !idleCameraCollarOnly) 8.dp else 0.dp, springSpecDp, label = "islandHeight")
    val animCorner by animateDpAsState(targetCorner, springSpecDp, label = "islandCorner")

    val accentColor = remember(primary, cfg.accentColorHex, ui.deviceTelemetry.rimColorHex, ui.deviceTelemetry.isCharging) {
        val base = when (primary) {
            is LiveActivityItem.Media -> Color(primary.dominantColor)
            is LiveActivityItem.AudioIndicator -> Color(cfg.accentColorHex)
            is LiveActivityItem.SystemAlert -> if (primary.category == "battery") Color(ui.deviceTelemetry.rimColorHex) else Color(primary.accentHex)
            is LiveActivityItem.NotificationBanner -> if (primary.isCall) Color(0xFF34D399) else Color(cfg.accentColorHex)
            else -> Color(cfg.accentColorHex)
        }
        lerpColor(base, Color(ui.deviceTelemetry.rimColorHex), if (ui.deviceTelemetry.isCharging) 0.2f else 0f)
    }

    // Animated specular shimmer for iOS 27 Liquid Glass feel
    val infiniteTransition = rememberInfiniteTransition(label = "liquidShimmer")
    val rgbAngle by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rgbBorderAngle"
    )
    val shimmerShift by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4200, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "shimmerShift"
    )

    var dragX by remember { mutableFloatStateOf(0f) }
    var dragY by remember { mutableFloatStateOf(0f) }
    val swipeThresholdPx = with(LocalDensity.current) { 32.dp.toPx() }

    Box(
        modifier = Modifier.padding(18.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(cfg.splitBubbleGap.dp)
        ) {
            // Main Morphing Liquid Capsule
            val shape: Shape = if (ui.mode == IslandMode.IDLE) {
                cameraAttachedCollarShape(
                    notchWidthPx = with(density) { cfg.cameraCutoutWidthDp.dp.toPx() },
                    notchDepthPx = with(density) { cfg.cameraCutoutHeightDp.dp.toPx() },
                    cornerRadiusPx = with(density) { animCorner.toPx() }
                )
            } else RoundedCornerShape(animCorner)
            val rgbBorderColors = remember(rgbAngle) {
                List(7) { index -> Color.hsv((lerp(0f, 360f, rgbAngle / 360f) + index * 60f) % 360f, 1f, 1f) }
            }
            Box(
                modifier = Modifier
                    .width(animWidth)
                    .height(animHeight)
                    .shadow(
                        elevation = when {
                            ui.mode == IslandMode.EXPANDED -> 22.dp
                            idleCameraCollarOnly -> with(density) { 3f.toDp() }
                            else -> 12.dp
                        },
                        shape = shape,
                        ambientColor = (if (cfg.themeStyle == IslandThemeStyle.PITCH_BLACK) Color.White else accentColor)
                            .copy(alpha = (cfg.borderGlowIntensity * 0.30f).coerceIn(0f, 0.30f)),
                        spotColor = (if (cfg.themeStyle == IslandThemeStyle.PITCH_BLACK) Color.White else accentColor)
                            .copy(alpha = (cfg.borderGlowIntensity * 0.48f).coerceIn(0f, 0.48f))
                    )
                    .clip(shape)
                    .background(
                        if (pixelConfig.displayMode == PixelDisplayMode.FULL_PIXEL) Brush.verticalGradient(listOf(Color.Black, Color(0xFF05080A)))
                        else liquidBackgroundBrush(cfg, accentColor, shimmerShift)
                    )
                    .then(
                        when {
                            ui.mode == IslandMode.IDLE && cfg.rgbBorderEnabled -> Modifier.border(with(density) { 1f.toDp() }, Brush.sweepGradient(rgbBorderColors), shape)
                            cfg.highContrastControls -> Modifier.border(1.5.dp, Color.White, shape)
                            cfg.themeStyle == IslandThemeStyle.PITCH_BLACK -> Modifier.border(1.dp, Color.White.copy(alpha = 0.92f), shape)
                            pixelConfig.displayMode == PixelDisplayMode.FULL_PIXEL -> Modifier.border(1.dp, accentColor.copy(alpha = 0.74f), shape)
                            else -> Modifier.border(1.25.dp, liquidRimBrush(cfg, accentColor, shimmerShift), shape)
                        }
                    )
                    .clip(shape)
                    .pointerInput(ui.mode, ui.activityRevision, cfg.swipeUpAction, cfg.swipeDownAction, cfg.enableHaptics, stashItems.size, stashExpanded) {
                        detectDragGestures(
                            onDragStart = { dragX = 0f; dragY = 0f },
                            onDragEnd = {
                                val horizontalSwipe = abs(dragX) >= swipeThresholdPx && abs(dragX) > abs(dragY) * 1.15f
                                val verticalSwipe = abs(dragY) >= swipeThresholdPx && abs(dragY) > abs(dragX) * 1.15f
                                when {
                                    horizontalSwipe -> {
                                        if (cfg.enableHaptics) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        when {
                                            ui.activities.size > 1 -> IslandStateBus.cycleActivity(if (dragX > 0f) 1 else -1)
                                            primary != null -> IslandStateBus.setMode(
                                                if (ui.mode == IslandMode.EXPANDED) IslandMode.COMPACT else IslandMode.EXPANDED
                                            )
                                            ui.mode == IslandMode.EXPANDED -> IslandStateBus.setMode(IslandMode.IDLE)
                                        }
                                    }
                                    verticalSwipe && dragY > 0f -> {
                                        if (cfg.enableHaptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        IslandStateBus.onExecuteGesture?.invoke(cfg.swipeDownAction)
                                    }
                                    verticalSwipe && dragY < 0f -> {
                                        if (cfg.enableHaptics) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (stashItems.isNotEmpty() && stashExpanded) {
                                            stashExpanded = false
                                            compositionScope.launch { stashRepository.clearAll() }
                                        } else {
                                            IslandStateBus.onExecuteGesture?.invoke(cfg.swipeUpAction)
                                        }
                                    }
                                }
                            },
                            onDrag = { _, dragAmount ->
                                dragX += dragAmount.x
                                dragY += dragAmount.y
                            }
                        )
                    }
                    .combinedClickable(
                        onClick = {
                            if (cfg.enableHaptics) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            if (ui.mode == IslandMode.IDLE || ui.mode == IslandMode.COMPACT) {
                                IslandStateBus.onExecuteGesture?.invoke(cfg.singleTapAction)
                            }
                        },
                        onDoubleClick = {
                            if (cfg.enableHaptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            IslandStateBus.onExecuteGesture?.invoke(cfg.doubleTapAction)
                        },
                        onLongClick = {
                            if (cfg.enableHaptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            IslandStateBus.onExecuteGesture?.invoke(cfg.longPressAction)
                        }
                    ),
                contentAlignment = Alignment.Center
            ) {
                // Specular top glass highlight sheen
                if (!idleCameraCollarOnly && cfg.themeStyle != IslandThemeStyle.PITCH_BLACK && pixelConfig.displayMode != PixelDisplayMode.FULL_PIXEL) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(animHeight * 0.42f)
                            .align(Alignment.TopCenter)
                            .background(
                                Brush.verticalGradient(
                                    colors = listOf(
                                        Color.White.copy(alpha = 0.14f * cfg.borderGlowIntensity),
                                        Color.Transparent
                                    )
                                )
                            )
                    )
                }

                if (!idleCameraCollarOnly && pixelConfig.displayMode != PixelDisplayMode.GLASS) {
                    PixelGridCanvas(
                        modifier = Modifier.fillMaxSize().clip(shape).graphicsLayer {
                            alpha = if (pixelIsQuietIdle) 0.22f else if (pixelConfig.displayMode == PixelDisplayMode.HYBRID) 0.48f else 0.92f
                        },
                        color = accentColor,
                        cellSize = pixelConfig.cellSizeDp.dp,
                        gap = pixelConfig.cellGapDp.dp,
                        mode = pixelEffect,
                        progress = if (ui.deviceTelemetry.isCharging) ui.deviceTelemetry.batteryPercent / 100f else 0.52f,
                        amplitude = if (ui.deviceTelemetry.musicActive || ui.activities.any { it is LiveActivityItem.Media && it.isPlaying }) 0.82f else 0.48f,
                        tilt = ui.deviceTelemetry.tiltX,
                        animate = animationsEnabled,
                        columns = (animWidth.value / (pixelConfig.cellSizeDp + pixelConfig.cellGapDp).coerceAtLeast(1)).roundToInt().coerceIn(10, 64),
                        rows = (animHeight.value / (pixelConfig.cellSizeDp + pixelConfig.cellGapDp).coerceAtLeast(1)).roundToInt().coerceIn(4, 24)
                    )
                }

                AnimatedContent(
                    targetState = Triple(ui.mode, primary?.id, ui.activities.size + if (stashExpanded) 1 else 0),
                    transitionSpec = {
                        (fadeIn(tween(220)) + scaleIn(initialScale = 0.92f, animationSpec = tween(220)))
                            .togetherWith(fadeOut(tween(150)) + scaleOut(targetScale = 0.94f, animationSpec = tween(150)))
                            .using(SizeTransform(clip = false))
                    },
                    modifier = Modifier.fillMaxSize().clip(shape),
                    label = "islandBody"
                ) { (mode, _, _) ->
                    when (mode) {
                        IslandMode.IDLE -> if (stashItems.isNotEmpty()) {
                            OriginDragDropIslandContent(
                                items = stashItems,
                                expanded = stashExpanded,
                                onExpandToggle = { stashExpanded = !stashExpanded },
                                onStartDrag = { IslandStateBus.onStartStashDrag?.invoke(it) },
                                onClearAll = { stashExpanded = false; IslandStateBus.setReceivingDrop(false); compositionScope.launch { stashRepository.clearAll() } },
                                accent = accentColor
                            )
                        } else if (idleCameraCollarOnly) {
                            Box(Modifier.fillMaxSize())
                        } else IdlePillContent(
                            isTorchOn = ui.isTorchOn,
                            foregroundApp = ui.foregroundApp.takeIf { cfg.enableForegroundAppIndicator },
                            telemetry = ui.deviceTelemetry,
                            clockGlance = ui.isClockGlanceFlipped,
                            downloadActive = ui.activities.any { it is LiveActivityItem.ProgressTask },
                            audioActive = ui.deviceTelemetry.musicActive || ui.activities.any {
                                (it is LiveActivityItem.Media && it.isPlaying) || it is LiveActivityItem.AudioIndicator
                            },
                            compactLayout = cfg.idleWidth < 125f || cfg.idleHeight < 36f,
                            tinyLayout = cfg.idleWidth < 90f,
                            onLaunchApp = { IslandStateBus.onLaunchPackage?.invoke(it) }
                        )
                        IslandMode.COMPACT -> CompactActivityContent(
                            item = primary,
                            accent = accentColor,
                            telemetry = ui.deviceTelemetry,
                            foregroundApp = ui.foregroundApp.takeIf { cfg.enableForegroundAppIndicator },
                            onLaunchApp = { IslandStateBus.onLaunchPackage?.invoke(it) }
                        )
                        IslandMode.EXPANDED -> ExpandedActivityContent(
                            item = primary,
                            accent = accentColor,
                            telemetry = ui.deviceTelemetry,
                            onLaunchApp = { IslandStateBus.onLaunchPackage?.invoke(it) },
                            onCollapse = { IslandStateBus.setMode(IslandMode.COMPACT) }
                        )
                    }
                }

                this@Row.AnimatedVisibility(
                    visible = ui.isReceivingDrop,
                    modifier = Modifier.align(Alignment.Center),
                    enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.88f),
                    exit = fadeOut(tween(100)) + scaleOut(targetScale = 0.9f)
                ) {
                    Text(
                        text = "Release to stash · ${ui.dropPreviewLabel ?: "item"}",
                        color = Color.White,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(Color(0xFF0E7490).copy(alpha = 0.92f))
                            .padding(horizontal = 14.dp, vertical = 7.dp)
                    )
                }
            }

            AnimatedVisibility(
                visible = showMiniPills,
                enter = slideInHorizontally(initialOffsetX = { -it / 2 }, animationSpec = spring(dampingRatio = 0.56f, stiffness = 360f)) +
                    scaleIn(spring(dampingRatio = 0.56f, stiffness = 360f)) + fadeIn(),
                exit = scaleOut(tween(160)) + fadeOut()
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                    miniActivities.forEachIndexed { index, activity ->
                        if (index == 0) {
                            Box(
                                Modifier.width(4.dp).height(8.dp).clip(RoundedCornerShape(50))
                                    .background(Color(0xF2080A10))
                            )
                        }
                        MiniActivityPill(
                            item = activity,
                            accent = accentColor,
                            onClick = { IslandStateBus.selectActivity(activity.id) }
                        )
                    }
                }
            }
        }
    }
}

private fun cameraAttachedCollarShape(
    notchWidthPx: Float,
    notchDepthPx: Float,
    cornerRadiusPx: Float
): Shape = GenericShape { size, _ ->
    val width = size.width
    val height = size.height
    val radius = cornerRadiusPx.coerceAtMost(height / 2f).coerceAtMost(width / 2f)
    val notchWidth = notchWidthPx.coerceIn(0f, width * 0.6f)
    val notchDepth = notchDepthPx.coerceIn(0f, height * 0.45f)
    val center = width / 2f
    moveTo(0f, radius)
    quadraticTo(0f, 0f, radius, 0f)
    lineTo(center - notchWidth / 2f, 0f)
    lineTo(center - notchWidth / 2f, notchDepth * 0.55f)
    quadraticTo(center - notchWidth / 2f, notchDepth, center, notchDepth)
    quadraticTo(center + notchWidth / 2f, notchDepth, center + notchWidth / 2f, notchDepth * 0.55f)
    lineTo(center + notchWidth / 2f, 0f)
    lineTo(width - radius, 0f)
    quadraticTo(width, 0f, width, radius)
    lineTo(width, height - radius)
    quadraticTo(width, height, width - radius, height)
    lineTo(radius, height)
    quadraticTo(0f, height, 0f, height - radius)
    close()
}

private fun liquidBackgroundBrush(cfg: IslandConfig, accent: Color, shift: Float): Brush {
    return when (cfg.themeStyle) {
        IslandThemeStyle.PITCH_BLACK -> Brush.verticalGradient(listOf(Color(0xFF000000), Color(0xFF050508)))
        IslandThemeStyle.LIQUID_GLASS -> Brush.linearGradient(
            colors = listOf(
                Color(0xEB0B0F19),
                Color(0xF206080E),
                accent.copy(alpha = 0.16f * cfg.borderGlowIntensity)
            ),
            start = Offset(0f, 0f),
            end = Offset(420f * (0.4f + shift), 260f)
        )
        IslandThemeStyle.NEON_AURORA -> Brush.linearGradient(
            colors = listOf(
                Color(0xEE090914),
                accent.copy(alpha = 0.28f * cfg.borderGlowIntensity),
                Color(0xEE120B24)
            ),
            start = Offset(300f * shift, 0f),
            end = Offset(120f, 300f)
        )
        IslandThemeStyle.FROSTED_CRYSTAL -> Brush.verticalGradient(
            colors = listOf(
                Color(0xCC1E293B),
                Color(0xD90F172A)
            )
        )
    }
}

private fun liquidRimBrush(cfg: IslandConfig, accent: Color, shift: Float): Brush {
    val g = cfg.borderGlowIntensity.coerceIn(0.15f, 1f)
    return when (cfg.themeStyle) {
        IslandThemeStyle.PITCH_BLACK -> Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.14f), Color.White.copy(alpha = 0.04f))
        )
        IslandThemeStyle.LIQUID_GLASS, IslandThemeStyle.FROSTED_CRYSTAL -> Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.55f * g),
                accent.copy(alpha = 0.48f * g),
                Color.White.copy(alpha = 0.16f * g)
            ),
            start = Offset(0f, 0f),
            end = Offset(340f * (0.3f + shift), 180f)
        )
        IslandThemeStyle.NEON_AURORA -> Brush.linearGradient(
            colors = listOf(
                accent.copy(alpha = 0.9f * g),
                Color(0xFFA855F7).copy(alpha = 0.85f * g),
                Color(0xFF38BDF8).copy(alpha = 0.85f * g)
            ),
            start = Offset(300f * shift, 0f),
            end = Offset(0f, 200f)
        )
    }
}

@Composable
private fun IdlePillContent(
    isTorchOn: Boolean,
    foregroundApp: com.ios27.island.data.ForegroundAppInfo? = null,
    telemetry: DeviceTelemetry = DeviceTelemetry(),
    clockGlance: Boolean = false,
    downloadActive: Boolean = false,
    audioActive: Boolean = false,
    compactLayout: Boolean = false,
    tinyLayout: Boolean = false,
    onLaunchApp: (String) -> Unit = {}
) {
    var clockTime by remember { mutableStateOf(LocalDateTime.now()) }
    val timeFormat = remember { DateTimeFormatter.ofPattern("HH:mm:ss", Locale.getDefault()) }
    val compactTimeFormat = remember { DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault()) }
    val dateFormat = remember { DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault()) }
    LaunchedEffect(Unit) {
        while (true) {
            clockTime = LocalDateTime.now()
            delay(1000L - (System.currentTimeMillis() % 1000L))
        }
    }
    Row(
        modifier = Modifier.fillMaxSize().padding(horizontal = if (compactLayout) 2.dp else 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (!compactLayout && isTorchOn) {
            Icon(Icons.Rounded.FlashlightOn, contentDescription = "Torch on", tint = Color(0xFFFBBF24), modifier = Modifier.size(17.dp))
        } else if (!compactLayout && foregroundApp?.icon != null) {
            AppIconPillComponent(
                foregroundApp = foregroundApp,
                dominantColorHex = telemetry.appDominantColor,
                pitchDegrees = telemetry.pitchDegrees,
                rollDegrees = telemetry.rollDegrees,
                cameraActive = telemetry.cameraActive,
                microphoneActive = telemetry.microphoneActive,
                downloadActive = downloadActive,
                audioActive = audioActive,
                onLaunchApp = onLaunchApp
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = if (clockGlance) clockTime.format(dateFormat) else clockTime.format(if (compactLayout) compactTimeFormat else timeFormat),
                color = Color(0xFFF2F4F7),
                fontSize = if (tinyLayout) 8.sp else if (compactLayout) 11.sp else 14.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 0.15.sp,
                maxLines = 1
            )
            if (!compactLayout) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(clockTime.format(if (clockGlance) compactTimeFormat else dateFormat), color = Color(0xFFA7AFBA), fontSize = 9.sp, maxLines = 1)
                    Icon(
                        Icons.Rounded.BatteryChargingFull,
                        contentDescription = if (telemetry.isCharging) "Charging" else "Battery",
                        tint = if (telemetry.isCharging) Color(0xFF70C8B5) else Color(0xFFA7AFBA),
                        modifier = Modifier.size(12.dp)
                    )
                    val chargeLabel = when {
                        telemetry.isCharging && telemetry.chargeWatts > 0f -> "Charging ${telemetry.batteryPercent}% · ${"%.1f".format(Locale.getDefault(), telemetry.chargeWatts)}W"
                        telemetry.isCharging -> "Charging ${telemetry.batteryPercent}%"
                        else -> "${telemetry.batteryPercent}%"
                    }
                    Text(chargeLabel, color = Color(0xFFC4CAD2), fontSize = 9.sp, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun CompactActivityContent(
    item: LiveActivityItem?,
    accent: Color,
    telemetry: DeviceTelemetry,
    foregroundApp: com.ios27.island.data.ForegroundAppInfo? = null,
    onLaunchApp: (String) -> Unit
) {
    if (item == null) {
        IdlePillContent(isTorchOn = false, telemetry = telemetry, onLaunchApp = onLaunchApp)
        return
    }
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        when (item) {
            is LiveActivityItem.Media -> {
                if (item.albumArt != null) {
                    Image(
                        bitmap = item.albumArt.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(22.dp)
                            .clip(RoundedCornerShape(6.dp))
                    )
                } else {
                    Icon(Icons.Rounded.MusicNote, null, tint = accent, modifier = Modifier.size(18.dp))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = item.title,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                AnimatedAudioWaveform(isPlaying = item.isPlaying, color = accent)
            }

            is LiveActivityItem.AudioIndicator -> {
                Icon(Icons.Rounded.MusicNote, null, tint = accent, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Audio playback", color = Color.White, fontSize = 12.sp, maxLines = 1, modifier = Modifier.weight(1f))
                AnimatedAudioWaveform(isPlaying = item.isPlaying, color = accent)
            }

            is LiveActivityItem.DeliveryTracker -> {
                Icon(Icons.Rounded.DeliveryDining, null, tint = Color(0xFF34D399), modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(item.provider, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f), maxLines = 1)
                Text(item.etaText ?: item.status.take(14), color = Color(0xFF86EFAC), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            is LiveActivityItem.OtpCode -> {
                Icon(Icons.Rounded.ContentCopy, null, tint = Color(0xFFFBBF24), modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                Text("•••• ${item.code.takeLast(4)}", color = Color.White, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Text("OTP", color = Color(0xFFFBBF24), fontSize = 10.sp)
            }
            is LiveActivityItem.SportsScore -> {
                Icon(Icons.Rounded.MusicNote, null, tint = Color(0xFFFB923C), modifier = Modifier.size(17.dp))
                Spacer(Modifier.width(8.dp))
                Text(item.update, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
            }

            is LiveActivityItem.NotificationBanner -> {
                if (item.isCall) {
                    CallIslandContent(item, compact = true) { index ->
                        firePendingIntent(item.actionIntents.getOrNull(index))
                        if (item.callOngoing) IslandStateBus.removeActivity(item.id)
                    }
                } else {
                    Icon(imageVector = Icons.Rounded.Notifications, contentDescription = null, tint = accent, modifier = Modifier.size(17.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(item.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                }
            }

            is LiveActivityItem.ProgressTask -> {
                val activeIcon = foregroundApp?.icon
                if (activeIcon != null) {
                    Image(
                        bitmap = activeIcon.asImageBitmap(),
                        contentDescription = foregroundApp.label,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.size(19.dp).clip(RoundedCornerShape(5.dp))
                    )
                } else {
                    Icon(Icons.Rounded.Timer, null, tint = Color(0xFFFBBF24), modifier = Modifier.size(17.dp))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = item.subtitle,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                MiniCircularProgress(progress = item.progress, color = Color(0xFFFBBF24))
            }

            is LiveActivityItem.SystemAlert -> {
                if (item.category == "battery" && (telemetry.isCharging || telemetry.chargingPhase == ChargingPhase.UNPLUGGING)) {
                    ChargingAnimationPill(telemetry, compact = true, modifier = Modifier.fillMaxSize())
                } else {
                    val icon = when (item.category) {
                        "battery" -> Icons.Rounded.BatteryChargingFull
                        "bluetooth" -> Icons.Rounded.Bluetooth
                        "flashlight" -> Icons.Rounded.FlashlightOn
                        else -> Icons.Rounded.VolumeUp
                    }
                    Icon(icon, null, tint = accent, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(item.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                    item.percent?.let { Text("$it%", color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                }
            }
        }
    }
}

@Composable
private fun ExpandedActivityContent(
    item: LiveActivityItem?,
    accent: Color,
    telemetry: DeviceTelemetry,
    onLaunchApp: (String) -> Unit,
    onCollapse: () -> Unit
) {
    if (item == null) {
        QuickHubContent(telemetry = telemetry, accent = accent, onClose = onCollapse)
        return
    }

    var mediaClockElapsed by remember(item.id) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(item.id, (item as? LiveActivityItem.Media)?.isPlaying) {
        while (item is LiveActivityItem.Media && item.isPlaying) {
            mediaClockElapsed = SystemClock.elapsedRealtime()
            delay(250L)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        when (item) {
            is LiveActivityItem.Media -> {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    if (item.albumArt != null) {
                        Image(
                            bitmap = item.albumArt.asImageBitmap(),
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(14.dp))
                        )
                    } else {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(accent.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.MusicNote, null, tint = accent, modifier = Modifier.size(26.dp))
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(item.artist, color = Color.White.copy(alpha = 0.68f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    AnimatedAudioWaveform(isPlaying = item.isPlaying, color = accent)
                }

                // Interactive Scrub / Seek Bar
                val duration = item.durationMs.coerceAtLeast(1L)
                val livePosition = if (item.isPlaying && item.lastPositionUpdateTimeMs > 0L) {
                    item.positionMs + ((mediaClockElapsed - item.lastPositionUpdateTimeMs).coerceAtLeast(0L) * item.playbackSpeed).toLong()
                } else item.positionMs
                val progress = (livePosition.coerceIn(0L, duration).toFloat() / duration.toFloat()).coerceIn(0f, 1f)
                Slider(
                    value = progress,
                    onValueChange = { fraction ->
                        IslandStateBus.onMediaSeek?.invoke((fraction * item.durationMs).toLong())
                    },
                    colors = SliderDefaults.colors(
                        thumbColor = Color.White,
                        activeTrackColor = accent,
                        inactiveTrackColor = Color.White.copy(alpha = 0.2f)
                    ),
                    modifier = Modifier.height(26.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.SkipPrevious, "Previous", tint = Color.White,
                        modifier = Modifier.size(30.dp).clickable { IslandStateBus.onMediaPrev?.invoke() }
                    )
                    Box(
                        modifier = Modifier
                            .size(42.dp)
                            .clip(CircleShape)
                            .background(Color.White.copy(alpha = 0.16f))
                            .clickable { IslandStateBus.onMediaPlayPause?.invoke() },
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            if (item.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                            "PlayPause",
                            tint = Color.White,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Icon(
                        Icons.Rounded.SkipNext, "Next", tint = Color.White,
                        modifier = Modifier.size(30.dp).clickable { IslandStateBus.onMediaNext?.invoke() }
                    )
                    Icon(
                        Icons.Rounded.Close, "Collapse", tint = Color.White.copy(alpha = 0.6f),
                        modifier = Modifier.size(22.dp).clickable { onCollapse() }
                    )
                }
            }

            is LiveActivityItem.AudioIndicator -> {
                Row(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(Icons.Rounded.MusicNote, null, tint = accent, modifier = Modifier.size(30.dp))
                    Spacer(modifier = Modifier.width(14.dp))
                    Text("Audio playback", color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.width(14.dp))
                    AnimatedAudioWaveform(isPlaying = item.isPlaying, color = accent)
                }
                Icon(Icons.Rounded.Close, "Collapse", tint = Color.White.copy(alpha = 0.65f), modifier = Modifier.align(Alignment.End).size(22.dp).clickable { onCollapse() })
            }

            is LiveActivityItem.DeliveryTracker -> {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.DeliveryDining, null, tint = Color(0xFF34D399), modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.provider, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(item.status, color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        item.etaText?.let { Text(it, color = Color(0xFF86EFAC), fontWeight = FontWeight.Bold) }
                    }
                    Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f))) {
                        Box(Modifier.fillMaxWidth(item.progress.coerceIn(0f, 1f)).fillMaxSize().clip(CircleShape).background(Color(0xFF34D399)))
                    }
                }
            }
            is LiveActivityItem.OtpCode -> {
                val clipboard = LocalClipboardManager.current
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Verification code", color = Color.White.copy(alpha = 0.72f), fontSize = 12.sp)
                        Text("•••• ${item.code.takeLast(4)}", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Bold, fontFamily = FontFamily.Monospace)
                        Text(item.appName, color = accent, fontSize = 12.sp)
                    }
                    PillButton(label = "Copy", bg = Color(0xFF0E7490), modifier = Modifier.width(104.dp), icon = Icons.Rounded.ContentCopy) {
                        clipboard.setText(AnnotatedString(item.code))
                        IslandStateBus.removeActivity(item.id)
                    }
                }
            }
            is LiveActivityItem.SportsScore -> {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.MusicNote, null, tint = Color(0xFFFB923C), modifier = Modifier.size(28.dp))
                    Spacer(Modifier.width(12.dp))
                    Text(item.update, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 3, overflow = TextOverflow.Ellipsis)
                }
            }
            is LiveActivityItem.ProgressTask -> {
                Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(item.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(item.subtitle, color = accent, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (item.isIndeterminate) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp).align(Alignment.End), color = accent, strokeWidth = 2.dp)
                    } else {
                        Box(Modifier.fillMaxWidth().height(7.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f))) {
                            Box(Modifier.fillMaxWidth(item.progress.coerceIn(0f, 1f)).fillMaxSize().clip(CircleShape).background(accent))
                        }
                    }
                }
            }
            is LiveActivityItem.NotificationBanner -> {
                if (item.isCall) {
                    CallIslandContent(item, compact = false) { index ->
                        firePendingIntent(item.actionIntents.getOrNull(index))
                        if (item.callOngoing) IslandStateBus.removeActivity(item.id)
                    }
                } else {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        item.icon?.let { Image(bitmap = it.asImageBitmap(), contentDescription = null, modifier = Modifier.size(40.dp).clip(CircleShape)) }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(item.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(item.message, color = Color.White.copy(alpha = 0.78f), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        }
                    }
                    PillButton("Open ${item.appName}", accent.copy(alpha = 0.35f), Modifier.fillMaxWidth()) { firePendingIntent(item.contentIntent) }
                }
            }

            is LiveActivityItem.SystemAlert -> {
                if (item.category == "battery" && (telemetry.isCharging || telemetry.chargingPhase == ChargingPhase.UNPLUGGING)) {
                    ChargingAnimationPill(telemetry, compact = false, modifier = Modifier.fillMaxWidth())
                } else {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            Text(item.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Text(item.detail, color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        }
                        if (item.percent != null) MiniCircularProgress(progress = item.percent / 100f, color = accent, size = 38.dp)
                    }
                }
            }
        }
    }
}

@Composable
internal fun SecondaryBubbleIcon(item: LiveActivityItem?, accent: Color) {
    when (item) {
        is LiveActivityItem.Media -> Icon(Icons.Rounded.MusicNote, null, tint = accent, modifier = Modifier.size(16.dp))
        is LiveActivityItem.AudioIndicator -> AnimatedAudioWaveform(isPlaying = item.isPlaying, color = accent)
        is LiveActivityItem.DeliveryTracker -> Icon(Icons.Rounded.DeliveryDining, null, tint = Color(0xFF34D399), modifier = Modifier.size(16.dp))
        is LiveActivityItem.OtpCode -> Icon(Icons.Rounded.ContentCopy, null, tint = Color(0xFFFBBF24), modifier = Modifier.size(16.dp))
        is LiveActivityItem.SportsScore -> Icon(Icons.Rounded.MusicNote, null, tint = Color(0xFFFB923C), modifier = Modifier.size(16.dp))
        is LiveActivityItem.ProgressTask -> MiniCircularProgress(progress = item.progress, color = Color(0xFFFBBF24), size = 20.dp)
        is LiveActivityItem.NotificationBanner -> Icon(
            if (item.isCall) Icons.Rounded.Call else Icons.Rounded.Notifications,
            null, tint = if (item.isCall) Color(0xFF34D399) else accent, modifier = Modifier.size(16.dp)
        )
        is LiveActivityItem.SystemAlert -> Icon(Icons.Rounded.BatteryChargingFull, null, tint = accent, modifier = Modifier.size(16.dp))
        null -> Unit
    }
}

@Composable
private fun AnimatedBatteryGlyph(color: Color, size: Dp) {
    val transition = rememberInfiniteTransition(label = "batteryPulse")
    val scale by transition.animateFloat(
        initialValue = 0.9f,
        targetValue = 1.12f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "batteryScale"
    )
    Icon(
        Icons.Rounded.BatteryChargingFull,
        contentDescription = "Charging status",
        tint = color,
        modifier = Modifier.size(size).graphicsLayer(scaleX = scale, scaleY = scale)
    )
}

@Composable
private fun AnimatedAudioWaveform(isPlaying: Boolean, color: Color) {
    val transition = rememberInfiniteTransition(label = "wave")
    val bars = List(4) { idx ->
        transition.animateFloat(
            initialValue = 0.25f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 360 + idx * 110, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "bar$idx"
        )
    }
    Row(
        horizontalArrangement = Arrangement.spacedBy(2.5.dp),
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.height(16.dp)
    ) {
        bars.forEach { state ->
            val h = if (isPlaying) (16f * state.value).dp else 4.dp
            Box(
                modifier = Modifier
                    .width(2.6.dp)
                    .height(h)
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

@Composable
private fun MiniCircularProgress(progress: Float, color: Color, size: Dp = 20.dp) {
    Canvas(modifier = Modifier.size(size)) {
        val stroke = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
        drawCircle(color = Color.White.copy(alpha = 0.16f), style = stroke)
        drawArc(
            color = color,
            startAngle = -90f,
            sweepAngle = 360f * progress.coerceIn(0f, 1f),
            useCenter = false,
            style = stroke
        )
    }
}

@Composable
internal fun PillButton(
    label: String,
    bg: Color,
    modifier: Modifier = Modifier,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .clickable { onClick() }
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(icon, null, tint = Color.White, modifier = Modifier.size(16.dp))
            Spacer(modifier = Modifier.width(5.dp))
        }
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

private fun firePendingIntent(pi: PendingIntent?) {
    if (pi == null) return
    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val opts = ActivityOptions.makeBasic()
                .setPendingIntentBackgroundActivityStartMode(
                    ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED
                )
            pi.send(null, 0, null, null, null, null, opts.toBundle())
        } else {
            pi.send()
        }
    }
}
