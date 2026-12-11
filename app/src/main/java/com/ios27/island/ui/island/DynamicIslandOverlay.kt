package com.ios27.island.ui.island

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.media.AudioManager
import android.os.SystemClock
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Canvas as ComposeCanvas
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ios27.island.data.CallActionKind
import com.ios27.island.data.ForegroundAppInfo
import com.ios27.island.data.IslandConfig
import com.ios27.island.data.IslandConfigStore
import com.ios27.island.data.IslandGestureAction
import com.ios27.island.data.IslandMode
import com.ios27.island.data.IslandStateBus
import com.ios27.island.data.IslandTheme
import com.ios27.island.data.IslandUiState
import com.ios27.island.data.LiveActivityItem
import com.ios27.island.data.NotificationAction
import com.ios27.island.data.TransientIslandAlert
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel

private data class LaunchableApp(val packageName: String, val label: String, val icon: Bitmap?)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DynamicIslandOverlay() {
    val config by IslandConfigStore.config.collectAsState()
    val state by IslandStateBus.state.collectAsState()
    val configuration = LocalConfiguration.current
    val screenWidth = configuration.screenWidthDp.dp
    val primary = selectPrimaryActivity(state)
    val foregroundRule = config.appPillRules.firstOrNull { it.packageName == state.foregroundApp?.packageName || it.packageName == primary?.packageName }
    val microDot = foregroundRule?.behavior == com.ios27.island.data.AppPillBehavior.AUTO_HIDE_MICRO_DOT
    val forceEqualizer = foregroundRule?.behavior == com.ios27.island.data.AppPillBehavior.FORCE_AUDIO_EQUALIZER
    val maxPillWidth = (screenWidth - 24.dp).coerceAtLeast(120.dp)
    val idleWidth = if (microDot && state.mode == IslandMode.IDLE) 4.dp else config.idleWidth.dp.coerceAtMost(maxPillWidth)
    val compactWidth = config.compactWidth.dp.coerceAtMost(maxPillWidth)
    val expandedWidth = config.expandedWidth.dp.coerceAtMost(maxPillWidth)
    val compactHeight = (config.idleHeight + 8f).dp.coerceIn(38.dp, 76.dp)
    val targetWidth = when (state.mode) {
        IslandMode.IDLE -> idleWidth
        IslandMode.COMPACT -> compactWidth
        IslandMode.EXPANDED -> expandedWidth
    }
    val targetHeight = if (microDot && state.mode == IslandMode.IDLE) 4.dp else when (state.mode) {
        IslandMode.IDLE -> config.idleHeight.dp
        IslandMode.COMPACT -> compactHeight
        IslandMode.EXPANDED -> config.expandedHeight.dp.coerceIn(120.dp, 600.dp)
    }
    val animSpec = spring<androidx.compose.ui.unit.Dp>(
        dampingRatio = config.springDampingRatio,
        stiffness = config.springStiffness
    )
    val animatedWidth by animateDpAsState(targetWidth, animSpec, label = "pillWidth")
    val animatedHeight by animateDpAsState(targetHeight, animSpec, label = "pillHeight")
    val animatedCorner by animateDpAsState(
        minOf(config.cornerRadius.dp, targetHeight / 2f),
        animSpec,
        label = "pillCorner"
    )
    val transient = state.transientAlerts.lastOrNull().takeIf { SystemClock.elapsedRealtime() < state.alertOverrideUntilElapsedMillis }
    val secondaryMedia = if (transient != null) state.activeMedia else {
        state.persistentActivities.filterNot { it.id == primary?.id }.firstOrNull()
    }
    val surfaceColor = if (state.lowPowerPill) Color.Black else when (config.theme) {
        IslandTheme.OLED -> Color(0xFF030405)
        IslandTheme.GRAPHITE -> Color(0xFF121519)
        IslandTheme.MIDNIGHT_BLUE -> Color(0xFF0A1018)
    }
    val outlineColor = (foregroundRule?.accentColor?.let { Color(it) } ?: when (config.theme) {
        IslandTheme.OLED -> Color(0xFF283039)
        IslandTheme.GRAPHITE -> Color(0xFF38414A)
        IslandTheme.MIDNIGHT_BLUE -> Color(0xFF253849)
    }).copy(alpha = config.borderOpacity)
    val shape = RoundedCornerShape(animatedCorner)
    val haptics = LocalHapticFeedback.current

    if (!config.enabled || state.smartHidden) return

    val showSecondary = state.mode != IslandMode.EXPANDED && secondaryMedia != null
    val bubbleSlotWidth = 66.dp
    val sideAllowance = if (showSecondary) (bubbleSlotWidth + config.splitBubbleGap.dp) * 2f else 0.dp
    val overlayHeight = if (showSecondary) maxOf(animatedHeight, 38.dp) else animatedHeight
    Box(
        modifier = Modifier.width(animatedWidth + sideAllowance).height(overlayHeight),
        contentAlignment = Alignment.TopCenter
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .width(animatedWidth)
                .height(animatedHeight)
                .graphicsLayer {
                    this.shape = shape
                    clip = true
                    compositingStrategy = CompositingStrategy.Offscreen
                }
                .clip(shape)
                .background(surfaceColor)
                .then(
                    if (config.borderThicknessDp > 0f && config.borderOpacity > 0f) {
                        Modifier.border(config.borderThicknessDp.dp, outlineColor, shape)
                    } else Modifier
                )
                .pointerInput(config.swipeDownAction, state.mode) {
                    var dx = 0f
                    var dy = 0f
                    val threshold = 32.dp.toPx()
                    detectDragGestures(
                        onDragStart = { dx = 0f; dy = 0f },
                        onDragEnd = {
                            val horizontal = abs(dx) >= threshold && abs(dx) > abs(dy) * 1.15f
                            val vertical = abs(dy) >= threshold && abs(dy) > abs(dx) * 1.15f
                            when {
                                horizontal -> {
                                    if (config.enableHaptics) haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    IslandStateBus.cycleActivity(if (dx < 0f) 1 else -1)
                                    IslandStateBus.recordUserInteraction()
                                }
                                vertical && dy > 0f -> performGesture(config.swipeDownAction)
                                vertical && dy < 0f -> {
                                    IslandStateBus.recordUserInteraction()
                                    IslandStateBus.setMode(if (state.mode == IslandMode.EXPANDED) IslandMode.COMPACT else IslandMode.EXPANDED)
                                }
                            }
                        },
                        onDrag = { change, amount ->
                            change.consume()
                            dx += amount.x
                            dy += amount.y
                        }
                    )
                }
                .combinedClickable(
                    onClick = { performGesture(config.singleTapAction) },
                    onDoubleClick = { performGesture(config.doubleTapAction) },
                    onLongClick = { performGesture(config.longPressAction) }
                ),
            contentAlignment = Alignment.Center
        ) {
            AnimatedContent(
                targetState = Triple(state.mode, state.quickLauncherOpen, primary?.id),
                transitionSpec = {
                    (fadeIn() + scaleIn(initialScale = 0.96f)) togetherWith
                        (fadeOut() + scaleOut(targetScale = 0.96f)) using SizeTransform(clip = false)
                },
                modifier = Modifier.fillMaxSize(),
                label = "islandContent"
            ) { (mode, launcherOpen, _) ->
                when {
                    state.shareTrayOpen -> Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                        DotMatrixAnimations(Modifier.size(112.dp, 54.dp), kind = "progress", progress = 0.7f)
                        Text("Drop to Stash & Share", color = Color(0xFF91E2CF), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    mode == IslandMode.EXPANDED && launcherOpen -> QuickLauncherDrawer(
                        onLaunch = { packageName ->
                            IslandStateBus.closeQuickLauncher()
                            IslandStateBus.setMode(IslandMode.COMPACT)
                            IslandStateBus.onLaunchPackage?.invoke(packageName)
                        },
                        onClose = {
                            IslandStateBus.closeQuickLauncher()
                            IslandStateBus.setMode(if (state.persistentActivities.isEmpty()) IslandMode.IDLE else IslandMode.COMPACT)
                        }
                    )
                    mode == IslandMode.EXPANDED -> ExpandedActivityContent(
                        state = state,
                        primary = primary,
                        config = config
                    )
                    mode == IslandMode.COMPACT && state.lowPowerPill -> LowPowerCompactContent(state)
                    mode == IslandMode.COMPACT && forceEqualizer -> DotMatrixAnimations(Modifier.fillMaxSize().padding(8.dp), kind = "equalizer", tint = foregroundRule?.accentColor?.let { Color(it) } ?: Color(0xFF6DE8C3))
                    mode == IslandMode.COMPACT -> CompactActivityContent(
                        config = config,
                        activity = if (transient != null) null else primary,
                        alert = transient,
                        state = state,
                        accent = foregroundRule?.accentColor?.let { Color(it) } ?: Color(0xFF6DE8C3)
                    )
                    else -> IdlePillContent(config, state)
                }
            }
            if (state.persistentActivities.size > 1 && state.mode != IslandMode.EXPANDED) {
                Text("${state.activeActivityIndex + 1}/${state.persistentActivities.size}", color = Color(0xFF8BE8D9), fontSize = 7.sp,
                    modifier = Modifier.align(Alignment.BottomEnd).padding(end = 9.dp, bottom = 3.dp))
            }
        }

        AnimatedVisibility(
            visible = showSecondary,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .offset(x = animatedWidth / 2f + config.splitBubbleGap.dp + bubbleSlotWidth / 2f),
            enter = fadeIn() + scaleIn(initialScale = 0.88f),
            exit = fadeOut() + scaleOut(targetScale = 0.88f)
        ) {
            SecondaryActivityBubble(
                item = secondaryMedia,
                onClick = {
                    IslandStateBus.cycleActivity(1)
                    IslandStateBus.setMode(IslandMode.COMPACT)
                    IslandStateBus.recordUserInteraction()
                }
            )
        }
    }
}

private fun selectPrimaryActivity(state: IslandUiState): LiveActivityItem? = state.primaryActivity

private fun performGesture(action: IslandGestureAction) {
    IslandStateBus.recordUserInteraction()
    IslandStateBus.onExecuteGesture?.invoke(action) ?: when (action) {
        IslandGestureAction.TOGGLE_EXPANDED -> IslandStateBus.setMode(
            if (IslandStateBus.state.value.mode == IslandMode.EXPANDED) IslandMode.COMPACT else IslandMode.EXPANDED
        )
        IslandGestureAction.COLLAPSE -> IslandStateBus.setMode(IslandMode.IDLE)
        IslandGestureAction.OPEN_LAUNCHER -> IslandStateBus.openQuickLauncher()
        IslandGestureAction.TOGGLE_FLASHLIGHT -> Unit
        IslandGestureAction.OPEN_APP -> IslandStateBus.state.value.foregroundApp?.packageName?.let { IslandStateBus.onLaunchPackage?.invoke(it) }
        IslandGestureAction.NEXT_ACTIVITY -> IslandStateBus.cycleActivity(1)
        IslandGestureAction.PREVIOUS_ACTIVITY -> IslandStateBus.cycleActivity(-1)
    }
}

@Composable
private fun IdlePillContent(config: IslandConfig, state: IslandUiState) {
    var now by remember { mutableStateOf(LocalTime.now()) }
    val timeFormat = remember { DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault()) }
    LaunchedEffect(Unit) {
        while (true) {
            now = LocalTime.now()
            kotlinx.coroutines.delay(1_000L - (System.currentTimeMillis() % 1_000L))
        }
    }
    val foreground = state.foregroundApp.takeIf { config.enableForegroundAppIndicator }
    val nowElapsed = SystemClock.elapsedRealtime()
    if (state.flipMutedUntilElapsedMillis > nowElapsed) {
        DotMatrixAnimations(Modifier.fillMaxSize().padding(7.dp), kind = "muted", tint = Color(0xFF9DB4AA))
        return
    }
    if (state.greetingExpiresAtElapsedMillis > nowElapsed) {
        Row(Modifier.fillMaxSize().padding(horizontal = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Hi", color = Color(0xFF9AE2CC), fontSize = 10.sp, fontWeight = FontWeight.Bold)
            Text("${state.batteryPercent}%", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
            val alarmText = rememberNextAlarm(LocalContext.current)
            Text(alarmText, color = Color(0xFFB5C1C8), fontSize = 8.sp, maxLines = 1)
        }
        return
    }
    if (state.lowPowerPill) {
        Row(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            DotMatrixAnimations(Modifier.size(32.dp, 22.dp), kind = "bolt", progress = state.batteryPercent / 100f, tint = Color(0xFFDAE2DE), paused = state.lowPowerAnimationsPaused)
            Text("${state.batteryPercent}% · Low Power", color = Color.White, fontSize = 8.sp, maxLines = 1)
            Text(if (state.lowPowerAnimationsPaused) "Resume" else "Pause", color = Color(0xFF9AE2CC), fontSize = 8.sp,
                modifier = Modifier.clickable { IslandStateBus.setLowPowerAnimationsPaused(!state.lowPowerAnimationsPaused) })
        }
        return
    }
    if (config.idleWidth < 96f) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(now.format(timeFormat), color = Color(0xFFF4F5F6), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        return
    }
    Row(
        modifier = Modifier.fillMaxSize().padding(horizontal = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        if (foreground?.icon != null) {
            Image(
                bitmap = foreground.icon.asImageBitmap(),
                contentDescription = foreground.label,
                modifier = Modifier.size(16.dp).clip(RoundedCornerShape(5.dp))
            )
        } else {
            Icon(
                imageVector = if (state.flashlightOn) Icons.Rounded.FlashlightOn else Icons.Rounded.MusicNote,
                contentDescription = null,
                tint = Color(0xFFB9C2CC),
                modifier = Modifier.size(15.dp)
            )
        }
        Text(
            text = now.format(timeFormat),
            color = Color(0xFFF4F5F6),
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            Icon(
                imageVector = if (state.isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatteryChargingFull,
                contentDescription = if (state.isCharging) "Charging" else "Battery",
                tint = if (state.isCharging) Color(0xFF62D7B0) else Color(0xFFB9C2CC),
                modifier = Modifier.size(12.dp)
            )
            Text("${state.batteryPercent}%", color = Color(0xFFD0D5DA), fontSize = 8.sp, maxLines = 1)
            state.bluetoothBatteryPercent?.let { percent ->
                Icon(Icons.Rounded.Bluetooth, "Headphone battery", tint = Color(0xFF8BE8D9), modifier = Modifier.size(9.dp))
                Text("$percent%", color = Color(0xFF8BE8D9), fontSize = 7.sp, maxLines = 1)
            }
        }
    }
}

@Composable
private fun CompactActivityContent(
    config: IslandConfig,
    activity: LiveActivityItem?,
    alert: TransientIslandAlert?,
    state: IslandUiState,
    accent: Color
) {
    when {
        alert != null -> NotificationPreview(alert)
        activity == null -> IdlePillContent(config, state)
        activity is LiveActivityItem.Media -> MediaCompactContent(activity, config.compactWidth, config.visualStyle)
        activity is LiveActivityItem.AudioFallback -> AudioFallbackCompactContent(activity, config.visualStyle, accent)
        activity is LiveActivityItem.Call -> CallCompactContent(activity, config.visualStyle == com.ios27.island.data.IslandVisualStyle.DOT_MATRIX)
        activity is LiveActivityItem.Progress -> ProgressCompactContent(activity, config.visualStyle == com.ios27.island.data.IslandVisualStyle.DOT_MATRIX)
        activity is LiveActivityItem.Countdown -> CountdownCompactContent(activity, config.visualStyle == com.ios27.island.data.IslandVisualStyle.DOT_MATRIX)
        activity is LiveActivityItem.VerificationCode -> OtpCompactContent(activity)
        activity is LiveActivityItem.Transfer -> TransferCompactContent(activity)
        activity is LiveActivityItem.PocketItem -> PocketCompactContent(activity)
        activity is LiveActivityItem.NotificationEvent -> NotificationPreview(activity.alert)
    }
}

private fun dispatchMediaCommand(item: LiveActivityItem.Media, command: String, positionMillis: Long?) {
    if (item.id != "demo:media") {
        IslandStateBus.onMediaCommand?.invoke(item.packageName, command, positionMillis)
        return
    }
    val updated = when (command) {
        "toggle", "play", "pause" -> item.copy(isPlaying = if (command == "play") true else if (command == "pause") false else !item.isPlaying)
        "seek" -> item.copy(positionMillis = (positionMillis ?: item.positionMillis).coerceIn(0L, item.durationMillis))
        "next" -> item.copy(title = "Demo Next Track", positionMillis = 0L)
        "previous" -> item.copy(title = "Demo Previous Track", positionMillis = 0L)
        else -> item
    }.copy(updatedAtMillis = SystemClock.elapsedRealtime())
    IslandStateBus.putPersistentActivity(updated)
}

@Composable
private fun MediaCompactContent(item: LiveActivityItem.Media, compactWidth: Float, visualStyle: com.ios27.island.data.IslandVisualStyle) {
    Row(
        modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        MediaArtwork(item.albumArt, Modifier.size(25.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Text(item.title, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(item.artist.ifBlank { item.appLabel }, color = Color(0xFFADB5BE), fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (compactWidth >= 190f) {
            IconButton(onClick = { dispatchMediaCommand(item, "previous", null) }, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Rounded.SkipPrevious, "Previous", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
        IconButton(onClick = { dispatchMediaCommand(item, "toggle", null) }, modifier = Modifier.size(30.dp)) {
            Icon(if (item.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play or pause", tint = Color.White, modifier = Modifier.size(18.dp))
        }
        if (compactWidth >= 190f) {
            IconButton(onClick = { dispatchMediaCommand(item, "next", null) }, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Rounded.SkipNext, "Next", tint = Color.White, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun AudioFallbackCompactContent(item: LiveActivityItem.AudioFallback, visualStyle: com.ios27.island.data.IslandVisualStyle, accent: Color) {
    Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        AppIcon(item.appIcon, item.appLabel, Modifier.size(23.dp))
        Column(Modifier.weight(1f)) {
            Text(item.appLabel, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("Audio Playing", color = Color(0xFFAFBAC5), fontSize = 10.sp)
        }
        if (visualStyle == com.ios27.island.data.IslandVisualStyle.DOT_MATRIX) DotMatrixAnimations(Modifier.width(40.dp).height(24.dp), kind = "equalizer", tint = accent) else AudioBars(accent)
    }
}

@Composable
private fun CallCompactContent(item: LiveActivityItem.Call, dotMatrix: Boolean) {
    Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (dotMatrix) DotMatrixAnimations(Modifier.size(26.dp), kind = "call") else Icon(Icons.Rounded.Call, null, tint = Color(0xFF4ED49B), modifier = Modifier.size(19.dp))
        Column(Modifier.weight(1f)) {
            Text(item.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(item.detail.ifBlank { if (item.isOngoing) "Ongoing call" else "Incoming call" }, color = Color(0xFFB5BEC8), fontSize = 9.sp, maxLines = 1)
        }
        item.actions.firstOrNull { it.kind == CallActionKind.ACCEPT }?.let { action ->
            TextButton(onClick = { performCallAction(item, action) }) { Text("Answer", color = Color(0xFF69E3AE), fontSize = 10.sp) }
        }
    }
}

@Composable
private fun ProgressCompactContent(item: LiveActivityItem.Progress, dotMatrix: Boolean) {
    Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            Text(item.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(item.detail.ifBlank { "In progress" }, color = Color(0xFFADB7C1), fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        item.progress?.let { if (dotMatrix) DotMatrixAnimations(Modifier.width(34.dp).height(22.dp), kind = "progress", progress = it) else ProgressRing(it, Color(0xFF69D8BD)) } ?: AudioBars()
    }
}

@Composable
private fun CountdownCompactContent(item: LiveActivityItem.Countdown, dotMatrix: Boolean) {
    val remaining = rememberRemaining(item)
    Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(item.title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (dotMatrix || item.id == "focus-lock") DotMatrixAnimations(Modifier.width(38.dp).height(23.dp), kind = "timer", progress = 1f - (remaining.toFloat() / item.durationMillis.coerceAtLeast(1L)), tint = if (item.id == "focus-lock") Color.LightGray else Color(0xFF6DE8C3))
        Text(formatDuration(remaining), color = if (item.id == "focus-lock") Color.LightGray else Color(0xFF8BE8D9), fontSize = 13.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun LowPowerCompactContent(state: IslandUiState) {
    Row(Modifier.fillMaxSize().padding(horizontal = 11.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        DotMatrixAnimations(Modifier.size(32.dp, 22.dp), kind = "bolt", progress = state.batteryPercent / 100f, tint = Color(0xFFD7E2DD), paused = state.lowPowerAnimationsPaused)
        Text("${state.batteryPercent}%", color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        Text(if (state.lowPowerAnimationsPaused) "Resume" else "Pause", color = Color(0xFF9AE2CC), fontSize = 9.sp,
            modifier = Modifier.clickable { IslandStateBus.setLowPowerAnimationsPaused(!state.lowPowerAnimationsPaused) })
    }
}

@Composable
private fun OtpCompactContent(item: LiveActivityItem.VerificationCode) {
    val context = LocalContext.current
    Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        DotMatrixAnimations(Modifier.width(86.dp).height(28.dp), kind = "digits", label = item.code, tint = Color(0xFF8BE8D9))
        TextButton(onClick = {
            val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            clipboard.setPrimaryClip(ClipData.newPlainText("Verification code", item.code))
            IslandStateBus.removePersistentActivity(item.id)
        }) { Text("Copy & Dismiss", color = Color.White, fontSize = 10.sp) }
    }
}

@Composable
private fun TransferCompactContent(item: LiveActivityItem.Transfer) {
    Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        CircularProgressIndicator(progress = { item.progress ?: 0f }, modifier = Modifier.size(24.dp), color = Color(0xFF70DCC7), strokeWidth = 2.dp)
        Column(Modifier.weight(1f)) {
            Text(item.title, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(item.detail, color = Color(0xFFAFBAC4), fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("${((item.progress ?: 0f) * 100).toInt()}%", color = Color(0xFF8BE8D9), fontSize = 11.sp)
    }
}

@Composable
private fun PocketCompactContent(item: LiveActivityItem.PocketItem) {
    Row(Modifier.fillMaxSize().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("STASH", color = Color(0xFF8BE8D9), fontSize = 9.sp, fontWeight = FontWeight.Bold)
        Text(item.text.ifBlank { item.title }, color = Color.White, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        IconButton(onClick = { IslandStateBus.removePersistentActivity(item.id) }, modifier = Modifier.size(28.dp)) { Icon(Icons.Rounded.Close, "Clear stash", tint = Color.LightGray, modifier = Modifier.size(15.dp)) }
    }
}

@Composable
private fun NotificationPreview(alert: TransientIslandAlert) {
    Row(
        Modifier.fillMaxSize().clickable { IslandStateBus.onNotificationAction?.invoke(alert.id, alert.contentIntent) }.padding(horizontal = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        if (alert.title.contains("charg", true) || alert.title.contains("unplug", true)) {
            val connected = IslandStateBus.state.value.isCharging
            DotMatrixAnimations(Modifier.size(24.dp), kind = if (connected) "bolt" else "disconnect", progress = IslandStateBus.state.value.batteryPercent / 100f)
        } else if (alert.isCall) DotMatrixAnimations(Modifier.size(24.dp), kind = "call")
        else AppIcon(alert.icon, alert.appLabel, Modifier.size(22.dp))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Text(alert.title, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(alert.message, color = Color(0xFFBAC2CB), fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (alert.isCall) Icon(Icons.Rounded.Call, null, tint = Color(0xFF5BDBA0), modifier = Modifier.size(17.dp))
        else Icon(Icons.Rounded.Notifications, null, tint = Color(0xFFB8C0C9), modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun ExpandedActivityContent(
    state: IslandUiState,
    primary: LiveActivityItem?,
    config: IslandConfig
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 15.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Dynamic Island", color = Color(0xFFE8EBEE), fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            if (config.enableFocusLock) TextButton(onClick = {
                if (state.focusLockEndsAtElapsedMillis > SystemClock.elapsedRealtime()) IslandStateBus.stopFocusLock() else IslandStateBus.startFocusLock(config.focusDurationMinutes)
            }) { Text(if (state.focusLockEndsAtElapsedMillis > SystemClock.elapsedRealtime()) "Stop Focus" else "Focus Lock", color = Color(0xFF8BE8D9), fontSize = 9.sp) }
            TextButton(onClick = { IslandStateBus.onOpenLauncher?.invoke() ?: IslandStateBus.openQuickLauncher() }) {
                Icon(Icons.Rounded.Search, null, tint = Color(0xFFB9C5CE), modifier = Modifier.size(16.dp))
                Text("Apps", color = Color(0xFFB9C5CE), fontSize = 11.sp)
            }
            IconButton(onClick = { IslandStateBus.setMode(if (state.persistentActivities.isEmpty()) IslandMode.IDLE else IslandMode.COMPACT) }, modifier = Modifier.size(30.dp)) {
                Icon(Icons.Rounded.Close, "Collapse", tint = Color(0xFFAEB7C1), modifier = Modifier.size(17.dp))
            }
        }

        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            val latestAlert = state.transientAlerts.lastOrNull()
            if (latestAlert != null) NotificationBanner(latestAlert, compact = true)

            when {
                primary is LiveActivityItem.Call -> CallExpandedContent(primary, config.visualStyle == com.ios27.island.data.IslandVisualStyle.DOT_MATRIX)
                primary is LiveActivityItem.Media -> MediaExpandedContent(primary, config, state)
                primary is LiveActivityItem.AudioFallback -> AudioFallbackExpandedContent(primary)
                primary is LiveActivityItem.Progress -> ProgressExpandedContent(primary, config.visualStyle == com.ios27.island.data.IslandVisualStyle.DOT_MATRIX)
                primary is LiveActivityItem.Transfer -> TransferExpandedContent(primary, config.visualStyle == com.ios27.island.data.IslandVisualStyle.DOT_MATRIX)
                primary is LiveActivityItem.Countdown -> CountdownExpandedContent(primary, config.visualStyle == com.ios27.island.data.IslandVisualStyle.DOT_MATRIX)
                primary is LiveActivityItem.VerificationCode -> OtpExpandedContent(primary)
                primary is LiveActivityItem.PocketItem -> PocketExpandedContent(primary)
                primary is LiveActivityItem.NotificationEvent -> NotificationBanner(primary.alert, compact = false)
                latestAlert != null -> NotificationBanner(latestAlert, compact = false)
                else -> IdleExpandedContent(state)
            }
        }
        if (state.persistentActivities.size > 1) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                state.persistentActivities.forEachIndexed { index, item ->
                    Text(if (item.id == primary?.id) "●" else "·", color = if (item.id == primary?.id) Color(0xFF8BE8D9) else Color(0xFF58616A), fontSize = 13.sp,
                        modifier = Modifier.clickable { IslandStateBus.selectActivity(item.id); IslandStateBus.recordUserInteraction() }.padding(horizontal = 3.dp))
                }
            }
        }
    }
}

@Composable
private fun OtpExpandedContent(item: LiveActivityItem.VerificationCode) = OtpCompactContent(item)

@Composable
private fun TransferExpandedContent(item: LiveActivityItem.Transfer, dotMatrix: Boolean) = ProgressExpandedContent(LiveActivityItem.Progress(item.id, item.packageName, item.title, item.detail, item.progress), dotMatrix)

@Composable
private fun PocketExpandedContent(item: LiveActivityItem.PocketItem) {
    val context = LocalContext.current
    var showQr by remember(item.id) { mutableStateOf(false) }
    val isUrl = item.text.startsWith("http://") || item.text.startsWith("https://")
    val isImage = item.mimeType.startsWith("image/") || item.mimeType.startsWith("video/")
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("Pocket Shelf · 5 min", color = Color(0xFF8BE8D9), fontSize = 12.sp, fontWeight = FontWeight.Bold)
        Text(item.text.ifBlank { item.title }, color = Color.White, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (showQr && isUrl) QrMatrix(item.text, Modifier.size(112.dp).align(Alignment.CenterHorizontally))
        Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            val actions = when {
                isImage -> listOf("WhatsApp", "Instagram", "Photos", "Share")
                isUrl -> listOf("Chrome", "Telegram", "WhatsApp", "Copy Link", "Show QR")
                else -> listOf("Maps", "Keep", "Copy", "Share")
            }
            actions.forEach { action ->
                TextButton(onClick = {
                    when (action) {
                        "Show QR" -> showQr = !showQr
                        "Copy", "Copy Link" -> (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText(item.title, item.text))
                        "Chrome" -> runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(item.text)).setPackage("com.android.chrome").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        else -> {
                            val intent = Intent(Intent.ACTION_SEND).setType(item.mimeType.ifBlank { "text/plain" }).putExtra(Intent.EXTRA_TEXT, item.text)
                            item.uri?.let { intent.putExtra(Intent.EXTRA_STREAM, android.net.Uri.parse(it)); intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION) }
                            val target = when (action) { "WhatsApp" -> "com.whatsapp"; "Instagram" -> "com.instagram.android"; "Photos" -> "com.google.android.apps.photos"; "Telegram" -> "org.telegram.messenger"; "Keep" -> "com.google.android.keep"; "Maps" -> "com.google.android.apps.maps"; else -> null }
                            if (target != null) intent.setPackage(target)
                            runCatching { context.startActivity(Intent.createChooser(intent, "Share from Pocket Shelf").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        }
                    }
                }) { Text(action, color = Color.White, fontSize = 8.sp, maxLines = 1) }
            }
            TextButton(onClick = { IslandStateBus.removePersistentActivity(item.id) }) { Text("Clear", color = Color(0xFFFFA6A6), fontSize = 9.sp) }
        }
    }
}

@Composable
private fun QrMatrix(value: String, modifier: Modifier = Modifier) {
    val matrix = remember(value) { runCatching {
        QRCodeWriter().encode(value, BarcodeFormat.QR_CODE, 37, 37, mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 1))
    }.getOrNull() }
    ComposeCanvas(modifier.background(Color.White).padding(6.dp)) {
        val bits = matrix ?: return@ComposeCanvas
        val cell = size.minDimension / bits.width
        for (x in 0 until bits.width) for (y in 0 until bits.height) {
            if (bits[x, y]) drawRect(Color.Black, topLeft = Offset(x * cell, y * cell), size = androidx.compose.ui.geometry.Size(cell, cell))
        }
    }
}

@Composable
private fun NotificationBanner(alert: TransientIslandAlert, compact: Boolean) {
    Row(
        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(Color(0xFF1B2026)).padding(horizontal = 10.dp, vertical = if (compact) 6.dp else 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp)
    ) {
        AppIcon(alert.icon, alert.appLabel, Modifier.size(if (compact) 24.dp else 30.dp))
        Column(Modifier.weight(1f)) {
            Text(alert.title, color = Color.White, fontSize = if (compact) 10.sp else 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(alert.message, color = Color(0xFFC3CBD3), fontSize = if (compact) 9.sp else 11.sp, maxLines = if (compact) 1 else 2, overflow = TextOverflow.Ellipsis)
        }
        val action = alert.actions.firstOrNull()
        if (action != null) TextButton(onClick = { IslandStateBus.onNotificationAction?.invoke(alert.id, action.pendingIntent) }) {
            Text(action.title, color = Color(0xFF8BE8D9), fontSize = 10.sp, maxLines = 1)
        }
    }
}

@Composable
private fun MediaExpandedContent(item: LiveActivityItem.Media, config: IslandConfig, state: IslandUiState) {
    var livePositionMs by remember(item.id, item.positionMillis, item.lastUpdateTimeMs) { mutableLongStateOf(item.currentPositionMs()) }
    var isScrubbing by remember(item.id) { mutableStateOf(false) }
    LaunchedEffect(item.id, item.isPlaying, item.positionMillis, item.lastUpdateTimeMs, item.playbackSpeed) {
        livePositionMs = item.currentPositionMs()
        while (item.isPlaying) {
            kotlinx.coroutines.delay(500L)
            if (!isScrubbing) livePositionMs = item.currentPositionMs()
        }
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.size(64.dp), contentAlignment = Alignment.Center) {
                MediaArtwork(item.albumArt, Modifier.size(58.dp), rounded = 12.dp)
                if (state.sleepTimerEndsAtElapsedMillis > SystemClock.elapsedRealtime()) {
                    val remaining = ((state.sleepTimerEndsAtElapsedMillis - SystemClock.elapsedRealtime()) / 1000L).coerceAtLeast(0L)
                    CircularProgressIndicator(progress = { (remaining / 10_800f).coerceIn(0f, 1f) }, modifier = Modifier.fillMaxSize(), color = Color(0xFF71DEC5), trackColor = Color(0xFF36413F), strokeWidth = 2.dp)
                }
            }
            Column(Modifier.weight(1f)) {
                Text(item.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(item.artist.ifBlank { item.appLabel }, color = Color(0xFFB8C1CA), fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (item.album.isNotBlank()) Text(item.album, color = Color(0xFF87919B), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (item.canSeek && item.durationMillis > 0L) {
            Slider(
                value = livePositionMs.toFloat().coerceIn(0f, item.durationMillis.toFloat()),
                onValueChange = { isScrubbing = true; livePositionMs = it.toLong() },
                onValueChangeFinished = { dispatchMediaCommand(item, "seek", livePositionMs); isScrubbing = false },
                valueRange = 0f..item.durationMillis.toFloat(),
                modifier = Modifier.fillMaxWidth().height(28.dp)
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(formatDuration(livePositionMs), color = Color(0xFF9CA6B0), fontSize = 9.sp)
                Text(formatDuration(item.durationMillis), color = Color(0xFF9CA6B0), fontSize = 9.sp)
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            IconButton(onClick = { dispatchMediaCommand(item, "previous", null) }) { Icon(Icons.Rounded.SkipPrevious, "Previous", tint = Color.White) }
            IconButton(onClick = { dispatchMediaCommand(item, "toggle", null) }) {
                Icon(if (item.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow, "Play or pause", tint = Color.White, modifier = Modifier.size(28.dp))
            }
            IconButton(onClick = { dispatchMediaCommand(item, "next", null) }) { Icon(Icons.Rounded.SkipNext, "Next", tint = Color.White) }
        }
        if (config.enableSleepTimer) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Text("Sleep", color = Color(0xFF9EA9B3), fontSize = 10.sp)
                listOf(15, 30, 45, 0).forEach { minute ->
                    TextButton(onClick = { IslandStateBus.setSleepTimer(minute) }) { Text(if (minute == 0) "Off" else "${minute}m", fontSize = 10.sp, color = Color(0xFF8BE8D9)) }
                }
            }
        }
    }
}

@Composable
private fun CallExpandedContent(call: LiveActivityItem.Call, dotMatrix: Boolean) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(7.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            if (dotMatrix) DotMatrixAnimations(Modifier.size(36.dp), kind = "call") else Icon(Icons.Rounded.Call, null, tint = Color(0xFF4ED49B), modifier = Modifier.size(27.dp))
            Column {
                Text(call.title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(call.detail.ifBlank { if (call.isOngoing) "Ongoing call" else "Incoming call" }, color = Color(0xFFB8C1CA), fontSize = 12.sp)
            }
        }
        val callActions = call.actions.filter { it.kind == CallActionKind.DECLINE || it.kind == CallActionKind.ACCEPT }.take(2)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (callActions.isNotEmpty()) {
                callActions.forEach { action ->
                    Button(
                        onClick = { performCallAction(call, action) },
                        modifier = Modifier.weight(1f)
                    ) { Text(action.title, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            } else if (call.contentIntent != null) {
                Button(onClick = { IslandStateBus.onNotificationAction?.invoke(call.id, call.contentIntent) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Open call", maxLines = 1)
                }
            }
        }
    }
}

private fun performCallAction(call: LiveActivityItem.Call, action: NotificationAction) {
    val pendingIntent = action.pendingIntent
    if (pendingIntent == null) {
        IslandStateBus.removePersistentActivity(call.id)
    } else {
        IslandStateBus.onNotificationAction?.invoke(call.id, pendingIntent)
    }
}

@Composable
private fun AudioFallbackExpandedContent(item: LiveActivityItem.AudioFallback) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        AppIcon(item.appIcon, item.appLabel, Modifier.size(46.dp))
        Column(Modifier.weight(1f)) {
            Text(item.appLabel, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Text("Audio Playing", color = Color(0xFFB3BDC6), fontSize = 12.sp)
        }
        AudioBars()
    }
}

@Composable
private fun ProgressExpandedContent(item: LiveActivityItem.Progress, dotMatrix: Boolean = false) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(item.title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (item.detail.isNotBlank()) Text(item.detail, color = Color(0xFFB8C1CA), fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val progress = item.progress
        if (progress != null) {
            if (dotMatrix) DotMatrixAnimations(Modifier.fillMaxWidth().height(26.dp), kind = "progress", progress = progress)
            else androidx.compose.material3.LinearProgressIndicator(progress = { progress.coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth(), color = Color(0xFF6CD8C2))
            Text("${(progress * 100).toInt()}%", color = Color(0xFFB8C1CA), fontSize = 10.sp)
        } else AudioBars()
    }
}

@Composable
private fun CountdownExpandedContent(item: LiveActivityItem.Countdown, dotMatrix: Boolean) {
    val remaining = rememberRemaining(item)
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(item.title, color = Color(0xFFCDD3D9), fontSize = 13.sp)
        if (dotMatrix || item.id == "focus-lock") DotMatrixAnimations(Modifier.width(126.dp).height(42.dp), kind = "timer", progress = 1f - remaining.toFloat() / item.durationMillis.coerceAtLeast(1L), tint = if (item.id == "focus-lock") Color.LightGray else Color(0xFF6DE8C3))
        Text(formatDuration(remaining), color = Color.White, fontSize = 36.sp, fontWeight = FontWeight.Light)
        Text(if (item.isRunning) "Running" else "Paused", color = Color(0xFF99A4AE), fontSize = 11.sp)
    }
}

@Composable
private fun IdleExpandedContent(state: IslandUiState) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("${state.batteryPercent}%", color = Color.White, fontSize = 24.sp, fontWeight = FontWeight.Light)
        Text(if (state.isCharging) "Charging" else "Ready", color = Color(0xFFADB7C1), fontSize = 12.sp)
        if (state.bluetoothDeviceName != null) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Icon(Icons.Rounded.Bluetooth, null, tint = Color(0xFF6BC8FF), modifier = Modifier.size(14.dp))
                Text(state.bluetoothDeviceName, color = Color(0xFF8EA2B1), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (state.ringerMode == AudioManager.RINGER_MODE_SILENT) Text("Silent mode", color = Color(0xFF9DA8B1), fontSize = 10.sp)
        if (state.ringerMode == AudioManager.RINGER_MODE_VIBRATE) Text("Vibrate mode", color = Color(0xFF9DA8B1), fontSize = 10.sp)
        IconButton(onClick = { IslandStateBus.onToggleFlashlight?.invoke() }) {
            Icon(Icons.Rounded.FlashlightOn, "Toggle flashlight", tint = if (state.flashlightOn) Color(0xFFF7D77B) else Color(0xFFB9C2CC))
        }
    }
}

@Composable
private fun SecondaryActivityBubble(item: LiveActivityItem?, onClick: () -> Unit) {
    if (item == null) return
    Row(
        modifier = Modifier
            .height(38.dp)
            .clip(CircleShape)
            .background(Color(0xFF101317))
            .border(1.dp, Color(0xFF303740), CircleShape)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        when (item) {
            is LiveActivityItem.Media -> {
                MediaArtwork(item.albumArt, Modifier.size(24.dp), rounded = 7.dp)
                if (item.isPlaying) AudioBars() else Icon(Icons.Rounded.MusicNote, null, tint = Color(0xFFBDC6CF), modifier = Modifier.size(15.dp))
            }
            is LiveActivityItem.AudioFallback -> { AppIcon(item.appIcon, item.appLabel, Modifier.size(21.dp)); AudioBars() }
            is LiveActivityItem.Call -> Icon(Icons.Rounded.Call, null, tint = Color(0xFF57D7A0), modifier = Modifier.size(18.dp))
            is LiveActivityItem.Progress -> item.progress?.let { ProgressRing(it, Color(0xFF6CD8C2)) } ?: AudioBars()
            is LiveActivityItem.Countdown -> Text("⏱", color = Color.White, fontSize = 15.sp)
            is LiveActivityItem.VerificationCode -> Text("••••", color = Color(0xFF8BE8D9), fontSize = 11.sp)
            is LiveActivityItem.Transfer -> item.progress?.let { ProgressRing(it, Color(0xFF6CD8C2)) } ?: AudioBars()
            is LiveActivityItem.PocketItem -> Text("ST", color = Color(0xFF8BE8D9), fontSize = 10.sp)
            is LiveActivityItem.NotificationEvent -> Icon(Icons.Rounded.Notifications, null, tint = Color(0xFFB8C0C9), modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
private fun QuickLauncherDrawer(onLaunch: (String) -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val apps = remember(context) { queryLaunchableApps(context) }
    var query by remember { mutableStateOf("") }
    val filtered = remember(apps, query) { apps.filter { it.label.contains(query.trim(), ignoreCase = true) } }
    Column(Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("All apps", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            IconButton(onClick = onClose, modifier = Modifier.size(30.dp)) { Icon(Icons.Rounded.Close, "Close app drawer", tint = Color(0xFFBEC6CF)) }
        }
        Row(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(13.dp)).background(Color(0xFF1B2026)).padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(Icons.Rounded.Search, null, tint = Color(0xFF9FAAB4), modifier = Modifier.size(18.dp))
            BasicTextField(
                value = query,
                onValueChange = { query = it },
                singleLine = true,
                textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 13.sp),
                keyboardOptions = KeyboardOptions.Default,
                modifier = Modifier.weight(1f),
                decorationBox = { inner ->
                    if (query.isEmpty()) Text("Search installed apps", color = Color(0xFF8F9AA4), fontSize = 13.sp)
                    inner()
                }
            )
        }
        Spacer(Modifier.height(5.dp))
        if (filtered.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("No matching apps", color = Color(0xFFADB7C1), fontSize = 12.sp) }
        } else {
            LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(filtered.chunked(4), key = { row -> row.joinToString { it.packageName } }) { rowApps ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        rowApps.forEach { app ->
                            Column(
                                modifier = Modifier.weight(1f).height(64.dp).clip(RoundedCornerShape(10.dp)).clickable { onLaunch(app.packageName) }.padding(4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center
                            ) {
                                AppIcon(app.icon, app.label, Modifier.size(30.dp))
                                Text(app.label, color = Color(0xFFE2E6EA), fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        repeat(4 - rowApps.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

private fun queryLaunchableApps(context: Context): List<LaunchableApp> {
    val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
    val results: List<ResolveInfo> = runCatching {
        context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
    }.getOrDefault(emptyList())
    return results.mapNotNull { resolve ->
        val packageName = resolve.activityInfo?.packageName ?: return@mapNotNull null
        val label = runCatching { resolve.loadLabel(context.packageManager).toString() }.getOrDefault(packageName)
        val icon = runCatching { drawableToBitmap(resolve.loadIcon(context.packageManager)) }.getOrNull()
        LaunchableApp(packageName, label, icon)
    }.distinctBy { it.packageName }
        .sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
}

@Composable
private fun MediaArtwork(bitmap: Bitmap?, modifier: Modifier = Modifier, rounded: androidx.compose.ui.unit.Dp = 8.dp) {
    if (bitmap != null) Image(bitmap.asImageBitmap(), null, modifier.clip(RoundedCornerShape(rounded)))
    else Box(modifier.clip(RoundedCornerShape(rounded)).background(Color(0xFF252C33)), contentAlignment = Alignment.Center) {
        Icon(Icons.Rounded.MusicNote, null, tint = Color(0xFFB8C3CD), modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun AppIcon(bitmap: Bitmap?, label: String, modifier: Modifier = Modifier) {
    if (bitmap != null) Image(bitmap.asImageBitmap(), label, modifier.clip(RoundedCornerShape(7.dp)))
    else Box(modifier.clip(RoundedCornerShape(7.dp)).background(Color(0xFF28313A)), contentAlignment = Alignment.Center) {
        Text(label.take(1).uppercase(Locale.getDefault()), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun AudioBars(accent: Color = Color(0xFF79DCC8)) {
    Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.height(18.dp)) {
        listOf(7, 13, 9, 16, 6).forEachIndexed { index, height ->
            Box(Modifier.width(2.dp).height(height.dp).clip(CircleShape).background(if (index == 1 || index == 3) accent else accent.copy(alpha = 0.62f)))
        }
    }
}

@Composable
private fun ProgressRing(progress: Float, color: Color) {
    Box(Modifier.size(22.dp).clip(CircleShape).background(color.copy(alpha = 0.18f)), contentAlignment = Alignment.Center) {
        Text("${(progress.coerceIn(0f, 1f) * 100).toInt()}", color = Color.White, fontSize = 7.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun rememberRemaining(item: LiveActivityItem.Countdown): Long {
    var now by remember(item.id) { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    LaunchedEffect(item.id, item.isRunning, item.endsAtElapsedMillis) {
        while (item.isRunning && item.endsAtElapsedMillis != null) {
            now = SystemClock.elapsedRealtime()
            kotlinx.coroutines.delay(250L)
        }
    }
    return if (item.isRunning && item.endsAtElapsedMillis != null) {
        (item.endsAtElapsedMillis - now).coerceAtLeast(0L)
    } else item.remainingMillis.coerceAtLeast(0L)
}

@Composable
private fun rememberNextAlarm(context: Context): String {
    val alarm = runCatching { (context.getSystemService(Context.ALARM_SERVICE) as android.app.AlarmManager).nextAlarmClock?.triggerTime }.getOrNull()
        ?: return "No alarm"
    return remember(alarm) {
        java.text.SimpleDateFormat("h:mm a", Locale.getDefault()).format(java.util.Date(alarm))
    }
}

private fun formatDuration(millis: Long): String {
    val totalSeconds = (millis / 1000L).coerceAtLeast(0L)
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%02d:%02d".format(minutes, seconds)
}

private fun drawableToBitmap(drawable: Drawable): Bitmap {
    if (drawable is BitmapDrawable) drawable.bitmap?.let { return it }
    val width = drawable.intrinsicWidth.coerceAtLeast(1).coerceAtMost(256)
    val height = drawable.intrinsicHeight.coerceAtLeast(1).coerceAtMost(256)
    return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).also { bitmap ->
        Canvas(bitmap).apply { drawable.setBounds(0, 0, width, height); drawable.draw(this) }
    }
}
