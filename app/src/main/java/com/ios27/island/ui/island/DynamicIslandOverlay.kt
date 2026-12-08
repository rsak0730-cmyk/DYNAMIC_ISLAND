package com.ios27.island.ui.island

import android.app.ActivityOptions
import android.app.PendingIntent
import android.os.Build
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.DeliveryDining
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Screenshot
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.VolumeUp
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
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ios27.island.data.IslandConfig
import com.ios27.island.data.IslandConfigStore
import com.ios27.island.data.IslandGestureAction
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
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DynamicIslandOverlay() {
    val cfg by IslandConfigStore.config.collectAsState()
    val ui by IslandStateBus.state.collectAsState()
    val context = LocalContext.current.applicationContext
    val pixelRepository = remember(context) { PixelThemeRepository(context) }
    val pixelConfig by pixelRepository.config.collectAsState(initial = com.ios27.island.pixel.PixelThemeConfig())
    val stashRepository = remember(context) { IslandStashRepository.get(context) }
    val stashItems by stashRepository.items.collectAsState()
    var stashExpanded by remember { mutableStateOf(false) }
    val compositionScope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current

    if (!cfg.enabled || ui.isHiddenBySmartRule) return
    if (ui.mode == IslandMode.IDLE && !cfg.showIdlePill) return

    val springSpecDp = spring<Dp>(dampingRatio = 0.68f, stiffness = 380f)
    val glowShader = remember { IslandSdfGlowShader.create() }

    val primary = ui.primaryActivity
    val secondary = ui.secondaryActivity
    val showSplitBubble = ui.mode == IslandMode.COMPACT && secondary != null
    val pixelEffect = if (pixelConfig.autoAdaptive) when {
        ui.deviceTelemetry.isCharging -> PixelAnimationKind.CHARGE_FILL
        ui.isReceivingDrop -> PixelAnimationKind.MATRIX_RAIN
        ui.deviceTelemetry.musicActive || ui.activities.any { it is LiveActivityItem.Media && it.isPlaying } -> PixelAnimationKind.EQUALIZER
        primary is LiveActivityItem.ProgressTask -> PixelAnimationKind.DITHER
        else -> PixelAnimationKind.WAVEFORM
    } else pixelConfig.animation

    val targetWidth = if (stashExpanded && ui.mode == IslandMode.IDLE) cfg.expandedWidth.dp else if (ui.isReceivingDrop) maxOf(cfg.compactWidth, cfg.idleWidth + 72f).dp else when (ui.mode) {
        IslandMode.IDLE -> maxOf(cfg.idleWidth, 170f).dp
        IslandMode.COMPACT -> cfg.compactWidth.dp
        IslandMode.EXPANDED -> cfg.expandedWidth.dp
        IslandMode.QUICK_LAUNCHER -> cfg.expandedWidth.dp
    }

    val targetHeight = if (stashExpanded && ui.mode == IslandMode.IDLE) 142.dp else when (ui.mode) {
        IslandMode.IDLE -> maxOf(cfg.idleHeight, 52f).dp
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
            null -> 124.dp
        }
        IslandMode.QUICK_LAUNCHER -> 178.dp
    }

    val targetCorner = if (stashExpanded) 28.dp else when (ui.mode) {
        IslandMode.IDLE, IslandMode.COMPACT -> 50.dp
        IslandMode.EXPANDED, IslandMode.QUICK_LAUNCHER -> 28.dp
    }

    val animWidth by animateDpAsState(targetWidth, springSpecDp, label = "islandWidth")
    val animHeight by animateDpAsState(targetHeight, springSpecDp, label = "islandHeight")
    val animCorner by animateDpAsState(targetCorner, springSpecDp, label = "islandCorner")

    val accentColor = remember(primary, cfg.accentColorHex, ui.deviceTelemetry.rimColorHex) {
        when (primary) {
            is LiveActivityItem.Media -> Color(primary.dominantColor)
            is LiveActivityItem.AudioIndicator -> Color(cfg.accentColorHex)
            is LiveActivityItem.SystemAlert -> if (primary.category == "battery") Color(ui.deviceTelemetry.rimColorHex) else Color(primary.accentHex)
            is LiveActivityItem.NotificationBanner -> if (primary.isCall) Color(0xFF34D399) else Color(cfg.accentColorHex)
            else -> Color(cfg.accentColorHex)
        }
    }

    // Animated specular shimmer for iOS 27 Liquid Glass feel
    val infiniteTransition = rememberInfiniteTransition(label = "liquidShimmer")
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

    Box(
        modifier = Modifier
            .curvedIslandGlow(
                shader = glowShader,
                width = animWidth,
                height = animHeight,
                cornerRadius = animCorner,
                primary = accentColor,
                secondary = Color(ui.deviceTelemetry.rimColorHex),
                intensity = (cfg.borderGlowIntensity * 0.55f).coerceIn(0f, 0.55f),
                timeSeconds = shimmerShift * 6.28318f
            )
            .padding(18.dp),
        contentAlignment = Alignment.TopCenter
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(cfg.splitBubbleGap.dp)
        ) {
            // Main Morphing Liquid Capsule
            val shape = RoundedCornerShape(animCorner)
            Box(
                modifier = Modifier
                    .width(animWidth)
                    .height(animHeight)
                    .shadow(
                        elevation = if (ui.mode == IslandMode.EXPANDED || ui.mode == IslandMode.QUICK_LAUNCHER) 20.dp else 8.dp,
                        shape = shape,
                        ambientColor = if (cfg.themeStyle == IslandThemeStyle.PITCH_BLACK) Color.White.copy(alpha = 0.16f) else accentColor.copy(alpha = 0.45f),
                        spotColor = if (cfg.themeStyle == IslandThemeStyle.PITCH_BLACK) Color.White.copy(alpha = 0.24f) else accentColor.copy(alpha = 0.55f)
                    )
                    .clip(shape)
                    .background(
                        if (pixelConfig.displayMode == PixelDisplayMode.FULL_PIXEL) Brush.verticalGradient(listOf(Color.Black, Color(0xFF05080A)))
                        else liquidBackgroundBrush(cfg, accentColor, shimmerShift)
                    )
                    .then(
                        when {
                            cfg.themeStyle == IslandThemeStyle.PITCH_BLACK -> Modifier.border(2.dp, Color.White.copy(alpha = 0.84f), shape)
                            pixelConfig.displayMode == PixelDisplayMode.FULL_PIXEL -> Modifier.border(1.dp, accentColor.copy(alpha = 0.74f), shape)
                            else -> Modifier.border(1.25.dp, liquidRimBrush(cfg, accentColor, shimmerShift), shape)
                        }
                    )
                    .clip(shape)
                    .pointerInput(ui.mode, cfg.swipeDownAction) {
                        detectDragGestures(
                            onDragStart = { dragX = 0f; dragY = 0f },
                            onDragEnd = {
                                when {
                                    dragY > 42f -> {
                                        if (cfg.enableHaptics) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        if (ui.mode == IslandMode.COMPACT || ui.mode == IslandMode.IDLE) {
                                            IslandStateBus.onExecuteGesture?.invoke(cfg.swipeDownAction)
                                        }
                                    }
                                    dragY < -36f -> {
                                        if (cfg.enableHaptics) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (stashItems.isNotEmpty()) {
                                            stashExpanded = false
                                            compositionScope.launch { stashRepository.clearAll() }
                                        } else {
                                            IslandStateBus.setMode(if (ui.activities.isEmpty()) IslandMode.IDLE else IslandMode.COMPACT)
                                        }
                                    }
                                    abs(dragX) > 48f -> {
                                        if (cfg.enableHaptics) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        if (ui.activities.size > 1) {
                                            IslandStateBus.cycleActivity(if (dragX > 0) 1 else -1)
                                        } else if (ui.mode == IslandMode.EXPANDED) {
                                            IslandStateBus.setMode(IslandMode.COMPACT)
                                        } else {
                                            primary?.let { IslandStateBus.removeActivity(it.id) }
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
                if (cfg.themeStyle != IslandThemeStyle.PITCH_BLACK && pixelConfig.displayMode != PixelDisplayMode.FULL_PIXEL) {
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

                if (pixelConfig.displayMode != PixelDisplayMode.GLASS) {
                    PixelGridCanvas(
                        modifier = Modifier.fillMaxSize().clip(shape).graphicsLayer {
                            alpha = if (pixelConfig.displayMode == PixelDisplayMode.HYBRID) 0.48f else 0.92f
                        },
                        color = accentColor,
                        cellSize = pixelConfig.cellSizeDp.dp,
                        gap = pixelConfig.cellGapDp.dp,
                        mode = pixelEffect,
                        progress = if (ui.deviceTelemetry.isCharging) ui.deviceTelemetry.batteryPercent / 100f else 0.52f,
                        amplitude = if (ui.deviceTelemetry.musicActive || ui.activities.any { it is LiveActivityItem.Media && it.isPlaying }) 0.82f else 0.48f,
                        tilt = ui.deviceTelemetry.tiltX,
                        columns = 34,
                        rows = 8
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
                        } else IdlePillContent(
                            isTorchOn = ui.isTorchOn,
                            foregroundApp = ui.foregroundApp.takeIf { cfg.enableForegroundAppIndicator },
                            telemetry = ui.deviceTelemetry,
                            downloadActive = ui.activities.any { it is LiveActivityItem.ProgressTask },
                            audioActive = ui.deviceTelemetry.musicActive || ui.activities.any {
                                (it is LiveActivityItem.Media && it.isPlaying) || it is LiveActivityItem.AudioIndicator
                            },
                            onLaunchApp = { IslandStateBus.onLaunchPackage?.invoke(it) }
                        )
                        IslandMode.COMPACT -> CompactActivityContent(item = primary, accent = accentColor, telemetry = ui.deviceTelemetry, onLaunchApp = { IslandStateBus.onLaunchPackage?.invoke(it) })
                        IslandMode.EXPANDED -> ExpandedActivityContent(
                            item = primary,
                            accent = accentColor,
                            telemetry = ui.deviceTelemetry,
                            onLaunchApp = { IslandStateBus.onLaunchPackage?.invoke(it) },
                            onCollapse = { IslandStateBus.setMode(IslandMode.COMPACT) }
                        )
                        IslandMode.QUICK_LAUNCHER -> QuickLauncherContent(
                            apps = ui.quickApps,
                            isTorchOn = ui.isTorchOn,
                            onClose = {
                                IslandStateBus.setMode(if (ui.activities.isEmpty()) IslandMode.IDLE else IslandMode.COMPACT)
                            }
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

            // Dual-Activity Detached Split Bubble (iOS 27 Multi-Tasking)
            AnimatedVisibility(
                visible = showSplitBubble,
                enter = scaleIn(spring(dampingRatio = 0.56f, stiffness = 360f)) + fadeIn(),
                exit = scaleOut(tween(160)) + fadeOut()
            ) {
                val bubbleSize = (cfg.idleHeight + 6f).dp
                val showChargingSecondary = secondary is LiveActivityItem.SystemAlert && secondary.category == "battery" &&
                    (ui.deviceTelemetry.isCharging || ui.deviceTelemetry.chargingPhase == ChargingPhase.UNPLUGGING)
                val bubbleWidth = when {
                    secondary is LiveActivityItem.NotificationBanner -> 112.dp
                    showChargingSecondary -> 142.dp
                    else -> bubbleSize
                }
                val bubbleShape = RoundedCornerShape(bubbleSize / 2)
                Box(
                    modifier = Modifier
                        .width(bubbleWidth)
                        .height(bubbleSize)
                        .shadow(
                            8.dp, bubbleShape,
                            ambientColor = if (cfg.themeStyle == IslandThemeStyle.PITCH_BLACK) Color.White.copy(alpha = 0.16f) else Color.Black,
                            spotColor = if (cfg.themeStyle == IslandThemeStyle.PITCH_BLACK) Color.White.copy(alpha = 0.24f) else Color.Black
                        )
                        .clip(bubbleShape)
                        .then(if (showChargingSecondary) Modifier else Modifier.background(liquidBackgroundBrush(cfg, accentColor, shimmerShift)))
                        .then(
                            if (showChargingSecondary) Modifier
                            else if (cfg.themeStyle == IslandThemeStyle.PITCH_BLACK) Modifier.border(2.dp, Color.White.copy(alpha = 0.84f), bubbleShape)
                            else Modifier.border(1.1.dp, liquidRimBrush(cfg, accentColor, shimmerShift), bubbleShape)
                        )
                        .clickable {
                            if (cfg.enableHaptics) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                            IslandStateBus.cycleActivity(1)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    if (secondary is LiveActivityItem.NotificationBanner) {
                        Row(
                            modifier = Modifier.fillMaxSize().padding(horizontal = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                if (secondary.isCall) Icons.Rounded.Call else Icons.Rounded.Notifications,
                                contentDescription = "Notification",
                                tint = if (secondary.isCall) Color(0xFF34D399) else accentColor,
                                modifier = Modifier.size(15.dp)
                            )
                            Text(secondary.title, color = Color.White, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    } else {
                        SecondaryBubbleIcon(item = secondary, accent = accentColor)
                    }
                }
            }
        }
    }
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
    foregroundApp: com.ios27.island.data.QuickAppShortcut? = null,
    telemetry: DeviceTelemetry = DeviceTelemetry(),
    downloadActive: Boolean = false,
    audioActive: Boolean = false,
    onLaunchApp: (String) -> Unit = {}
) {
    var clockTime by remember { mutableStateOf(LocalDateTime.now()) }
    val timeFormat = remember { DateTimeFormatter.ofPattern("HH:mm:ss", Locale.getDefault()) }
    val dateFormat = remember { DateTimeFormatter.ofPattern("EEE, d MMM", Locale.getDefault()) }
    LaunchedEffect(Unit) {
        while (true) {
            clockTime = LocalDateTime.now()
            delay(1000L - (System.currentTimeMillis() % 1000L))
        }
    }
    Row(
        modifier = Modifier.fillMaxSize().padding(horizontal = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (isTorchOn) {
            Icon(Icons.Rounded.FlashlightOn, contentDescription = "Torch on", tint = Color(0xFFFBBF24), modifier = Modifier.size(17.dp))
        } else if (foregroundApp?.icon != null) {
            AppIconPillComponent(
                foregroundApp = foregroundApp,
                recentApps = telemetry.recentApps,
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
                text = clockTime.format(timeFormat),
                color = Color(0xFFF2F4F7),
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 0.15.sp,
                maxLines = 1
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(clockTime.format(dateFormat), color = Color(0xFFA7AFBA), fontSize = 9.sp, maxLines = 1)
                Icon(
                    Icons.Rounded.BatteryChargingFull,
                    contentDescription = if (telemetry.isCharging) "Charging" else "Battery",
                    tint = if (telemetry.isCharging) Color(0xFF70C8B5) else Color(0xFFA7AFBA),
                    modifier = Modifier.size(12.dp)
                )
                val chargeLabel = if (telemetry.isCharging && telemetry.chargeWatts > 0f) {
                    "${telemetry.batteryPercent}% · ${"%.1f".format(Locale.getDefault(), telemetry.chargeWatts)}W"
                } else "${telemetry.batteryPercent}%"
                Text(chargeLabel, color = Color(0xFFC4CAD2), fontSize = 9.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun CompactActivityContent(
    item: LiveActivityItem?,
    accent: Color,
    telemetry: DeviceTelemetry,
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
                Icon(Icons.Rounded.Timer, null, tint = Color(0xFFFBBF24), modifier = Modifier.size(17.dp))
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
        Box(modifier = Modifier.fillMaxSize().padding(16.dp), contentAlignment = Alignment.Center) {
            Text("No Active Live Activity", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp)
        }
        return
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
                val progress = (item.positionMs.toFloat() / item.durationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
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
                    Box(Modifier.fillMaxWidth().height(7.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.14f))) {
                        Box(Modifier.fillMaxWidth(item.progress.coerceIn(0f, 1f)).fillMaxSize().clip(CircleShape).background(accent))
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
private fun QuickLauncherContent(
    apps: List<com.ios27.island.data.QuickAppShortcut>,
    isTorchOn: Boolean,
    onClose: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Apps, null, tint = Color(0xFF38BDF8), modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Quick Island Launcher", color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
            Icon(
                Icons.Rounded.Close, "Close", tint = Color.White.copy(alpha = 0.7f),
                modifier = Modifier.size(20.dp).clickable { onClose() }
            )
        }

        // Quick Action Notch Tools Row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            PillButton(
                label = if (isTorchOn) "Torch On" else "Torch",
                bg = if (isTorchOn) Color(0xFFFBBF24).copy(alpha = 0.35f) else Color.White.copy(alpha = 0.12f),
                icon = Icons.Rounded.FlashlightOn,
                modifier = Modifier.weight(1f)
            ) { IslandStateBus.onExecuteGesture?.invoke(IslandGestureAction.TOGGLE_FLASHLIGHT) }

            PillButton(
                label = "Shot",
                bg = Color.White.copy(alpha = 0.12f),
                icon = Icons.Rounded.Screenshot,
                modifier = Modifier.weight(1f)
            ) {
                onClose()
                IslandStateBus.onExecuteGesture?.invoke(IslandGestureAction.TAKE_SCREENSHOT)
            }

            PillButton(
                label = "Lock",
                bg = Color.White.copy(alpha = 0.12f),
                icon = Icons.Rounded.Lock,
                modifier = Modifier.weight(1f)
            ) { IslandStateBus.onExecuteGesture?.invoke(IslandGestureAction.LOCK_SCREEN) }
        }

        // Installed App Shortcuts Strip
        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            items(apps) { app ->
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .width(50.dp)
                        .clickable { IslandStateBus.onLaunchPackage?.invoke(app.packageName) }
                ) {
                    if (app.icon != null) {
                        Image(
                            bitmap = app.icon.asImageBitmap(),
                            contentDescription = app.label,
                            modifier = Modifier.size(38.dp).clip(RoundedCornerShape(12.dp))
                        )
                    }
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = app.label,
                        color = Color.White.copy(alpha = 0.85f),
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun SecondaryBubbleIcon(item: LiveActivityItem?, accent: Color) {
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
