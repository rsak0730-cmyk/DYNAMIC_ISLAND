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
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import kotlin.math.abs
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DynamicIslandOverlay() {
    val cfg by IslandConfigStore.config.collectAsState()
    val ui by IslandStateBus.state.collectAsState()
    val haptic = LocalHapticFeedback.current

    if (!cfg.enabled || ui.isHiddenBySmartRule) return
    if (ui.mode == IslandMode.IDLE && !cfg.showIdlePill) return

    val springSpecDp = spring<Dp>(
        dampingRatio = cfg.springPreset.dampingRatio,
        stiffness = cfg.springPreset.stiffness
    )

    val primary = ui.primaryActivity
    val secondary = ui.secondaryActivity
    val showSplitBubble = ui.mode == IslandMode.COMPACT && secondary != null

    val targetWidth = if (ui.isReceivingDrop) maxOf(cfg.compactWidth, cfg.idleWidth + 72f).dp else when (ui.mode) {
        IslandMode.IDLE -> cfg.idleWidth.dp
        IslandMode.COMPACT -> cfg.compactWidth.dp
        IslandMode.EXPANDED -> cfg.expandedWidth.dp
        IslandMode.QUICK_LAUNCHER -> cfg.expandedWidth.dp
    }

    val targetHeight = when (ui.mode) {
        IslandMode.IDLE -> cfg.idleHeight.dp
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

    val targetCorner = when (ui.mode) {
        IslandMode.IDLE, IslandMode.COMPACT -> cfg.cornerRadius.dp
        IslandMode.EXPANDED, IslandMode.QUICK_LAUNCHER -> (cfg.cornerRadius + 10f).coerceAtMost(42f).dp
    }

    val animWidth by animateDpAsState(targetWidth, springSpecDp, label = "islandWidth")
    val animHeight by animateDpAsState(targetHeight, springSpecDp, label = "islandHeight")
    val animCorner by animateDpAsState(targetCorner, springSpecDp, label = "islandCorner")

    val accentColor = remember(primary, cfg.accentColorHex) {
        when (primary) {
            is LiveActivityItem.Media -> Color(primary.dominantColor)
            is LiveActivityItem.AudioIndicator -> Color(cfg.accentColorHex)
            is LiveActivityItem.SystemAlert -> Color(primary.accentHex)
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
        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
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
                        ambientColor = accentColor.copy(alpha = 0.45f),
                        spotColor = accentColor.copy(alpha = 0.55f)
                    )
                    .clip(shape)
                    .background(liquidBackgroundBrush(cfg, accentColor, shimmerShift))
                    .border(
                        width = if (cfg.themeStyle == IslandThemeStyle.PITCH_BLACK) 0.8.dp else 1.25.dp,
                        brush = liquidRimBrush(cfg, accentColor, shimmerShift),
                        shape = shape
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
                                        IslandStateBus.setMode(
                                            if (ui.activities.isEmpty()) IslandMode.IDLE else IslandMode.COMPACT
                                        )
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
                if (cfg.themeStyle != IslandThemeStyle.PITCH_BLACK) {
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

                AnimatedContent(
                    targetState = Triple(ui.mode, primary?.id, ui.activities.size),
                    transitionSpec = {
                        (fadeIn(tween(220)) + scaleIn(initialScale = 0.92f, animationSpec = tween(220)))
                            .togetherWith(fadeOut(tween(150)) + scaleOut(targetScale = 0.94f, animationSpec = tween(150)))
                            .using(SizeTransform(clip = false))
                    },
                    modifier = Modifier.fillMaxSize().clip(shape),
                    label = "islandBody"
                ) { (mode, _, _) ->
                    when (mode) {
                        IslandMode.IDLE -> IdlePillContent(isTorchOn = ui.isTorchOn, foregroundApp = ui.foregroundApp.takeIf { cfg.enableForegroundAppIndicator })
                        IslandMode.COMPACT -> CompactActivityContent(item = primary, accent = accentColor)
                        IslandMode.EXPANDED -> ExpandedActivityContent(
                            item = primary,
                            accent = accentColor,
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
                        text = "Release to share",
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
                val bubbleWidth = if (secondary is LiveActivityItem.NotificationBanner) 112.dp else bubbleSize
                val bubbleShape = RoundedCornerShape(bubbleSize / 2)
                Box(
                    modifier = Modifier
                        .width(bubbleWidth)
                        .height(bubbleSize)
                        .shadow(8.dp, bubbleShape)
                        .clip(bubbleShape)
                        .background(liquidBackgroundBrush(cfg, accentColor, shimmerShift))
                        .border(1.1.dp, liquidRimBrush(cfg, accentColor, shimmerShift), bubbleShape)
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
private fun IdlePillContent(isTorchOn: Boolean, foregroundApp: com.ios27.island.data.QuickAppShortcut? = null) {
    var clockTime by remember { mutableStateOf(LocalTime.now()) }
    val clockFormat = remember { DateTimeFormatter.ofPattern("HH:mm") }
    LaunchedEffect(Unit) {
        while (true) {
            clockTime = LocalTime.now()
            delay(1000L - (System.currentTimeMillis() % 1000L))
        }
    }
    Row(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        if (isTorchOn) {
            Icon(
                imageVector = Icons.Rounded.FlashlightOn,
                contentDescription = null,
                tint = Color(0xFFFBBF24),
                modifier = Modifier.size(14.dp)
            )
        } else if (foregroundApp?.icon != null) {
            val pulse = rememberInfiniteTransition(label = "foregroundIconPulse")
            val scale by pulse.animateFloat(0.88f, 1f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "iconPulse")
            AnimatedContent(
                targetState = foregroundApp,
                transitionSpec = { fadeIn(tween(140)).togetherWith(fadeOut(tween(100))) },
                modifier = Modifier.size(16.dp).graphicsLayer(scaleX = scale, scaleY = scale).clip(CircleShape),
                label = "foregroundAppChange"
            ) { app ->
                if (app?.icon != null) {
                    Image(
                        bitmap = app.icon.asImageBitmap(),
                        contentDescription = app.label,
                        modifier = Modifier.fillMaxSize().clip(CircleShape),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Spacer(Modifier.fillMaxSize())
                }
            }
        } else {
            Spacer(modifier = Modifier.size(8.dp))
        }
        Text(
            text = clockTime.format(clockFormat),
            color = Color(0xFF7DD3FC),
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            fontFamily = FontFamily.Monospace,
            letterSpacing = 0.35.sp,
            modifier = Modifier.padding(horizontal = 3.dp)
        )
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (isTorchOn) Color(0xFFFBBF24) else Color.White.copy(alpha = 0.14f))
        )
    }
}

@Composable
private fun CompactActivityContent(item: LiveActivityItem?, accent: Color) {
    if (item == null) {
        IdlePillContent(isTorchOn = false)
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
                Icon(
                    imageVector = if (item.isCall) Icons.Rounded.Call else Icons.Rounded.Notifications,
                    contentDescription = null,
                    tint = if (item.isCall) Color(0xFF34D399) else accent,
                    modifier = Modifier.size(17.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = item.title,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (item.isCall) {
                    AnimatedAudioWaveform(isPlaying = true, color = Color(0xFF34D399))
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
                val icon = when (item.category) {
                    "battery" -> Icons.Rounded.BatteryChargingFull
                    "bluetooth" -> Icons.Rounded.Bluetooth
                    "flashlight" -> Icons.Rounded.FlashlightOn
                    else -> Icons.Rounded.VolumeUp
                }
                if (item.category == "battery" && (item.title == "Charging" || item.title == "Charger Disconnected")) {
                    AnimatedBatteryGlyph(accent, 18.dp)
                } else {
                    Icon(icon, null, tint = accent, modifier = Modifier.size(18.dp))
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = item.title,
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (item.percent != null) {
                    Text(
                        text = "${item.percent}%",
                        color = accent,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
private fun ExpandedActivityContent(
    item: LiveActivityItem?,
    accent: Color,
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
            is LiveActivityItem.NotificationBanner -> {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    if (item.icon != null) {
                        Image(
                            bitmap = item.icon.asImageBitmap(),
                            contentDescription = null,
                            modifier = Modifier.size(40.dp).clip(CircleShape)
                        )
                    } else {
                        Box(
                            modifier = Modifier.size(40.dp).clip(CircleShape).background(accent.copy(alpha = 0.22f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                if (item.isCall) Icons.Rounded.Call else Icons.Rounded.Notifications,
                                null, tint = accent, modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(item.message, color = Color.White.copy(alpha = 0.78f), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    if (item.isCall) {
                        PillButton(
                            label = "Decline",
                            bg = Color(0xFFEF4444),
                            icon = Icons.Rounded.CallEnd,
                            modifier = Modifier.weight(1f)
                        ) {
                            firePendingIntent(item.actionIntents.getOrNull(0))
                            IslandStateBus.removeActivity(item.id)
                        }
                        PillButton(
                            label = "Accept",
                            bg = Color(0xFF22C55E),
                            icon = Icons.Rounded.Call,
                            modifier = Modifier.weight(1f)
                        ) {
                            firePendingIntent(item.actionIntents.getOrNull(1) ?: item.contentIntent)
                            onCollapse()
                        }
                    } else {
                        PillButton(
                            label = "Open ${item.appName}",
                            bg = accent.copy(alpha = 0.35f),
                            modifier = Modifier.weight(1f)
                        ) {
                            if (item.contentIntent != null) firePendingIntent(item.contentIntent)
                            else IslandStateBus.onLaunchPackage?.invoke(item.packageName)
                            onCollapse()
                        }
                        PillButton(
                            label = "Dismiss",
                            bg = Color.White.copy(alpha = 0.14f),
                            modifier = Modifier.width(94.dp)
                        ) {
                            IslandStateBus.removeActivity(item.id)
                        }
                    }
                }
            }

            is LiveActivityItem.ProgressTask -> {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                    Icon(Icons.Rounded.Timer, null, tint = Color(0xFFFBBF24), modifier = Modifier.size(28.dp))
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(item.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                        Text(item.subtitle, color = Color(0xFFFBBF24), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                    Icon(
                        Icons.Rounded.Close, "Dismiss", tint = Color.White.copy(alpha = 0.65f),
                        modifier = Modifier.size(22.dp).clickable { IslandStateBus.removeActivity(item.id) }
                    )
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f))
                ) {
                    val animFrac by animateFloatAsState(item.progress, label = "prog")
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animFrac)
                            .height(8.dp)
                            .clip(CircleShape)
                            .background(Color(0xFFFBBF24))
                    )
                }
            }

            is LiveActivityItem.SystemAlert -> {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column {
                        Text(item.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(item.detail, color = accent, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    if (item.category == "battery" && (item.title == "Charging" || item.title == "Charger Disconnected")) {
                        AnimatedBatteryGlyph(accent, 24.dp)
                    }
                    if (item.percent != null) {
                        MiniCircularProgress(progress = item.percent / 100f, color = accent, size = 38.dp)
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
private fun PillButton(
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
