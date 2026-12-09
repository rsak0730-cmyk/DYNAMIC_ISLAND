package com.ios27.island.ui

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ios27.island.data.AuraTheme
import com.ios27.island.data.CallActivity
import com.ios27.island.data.CallPhase
import com.ios27.island.data.IslandConfig
import com.ios27.island.data.IslandGestureAction
import com.ios27.island.data.IslandIdleStyle
import com.ios27.island.data.IslandStateBus
import com.ios27.island.data.MediaActivity
import com.ios27.island.data.NotchPetStyle
import com.ios27.island.data.SwipeGestureMode
import com.ios27.island.data.TimerActivity
import com.ios27.island.data.TransferActivity
import com.ios27.island.service.IslandNotificationService
import com.ios27.island.service.IslandOverlayService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        IslandConfig.init(this)
        setContent {
            IslandControlCenter()
        }
    }
}

@Composable
private fun IslandControlCenter() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val settings by IslandConfig.settings.collectAsState()
    val runtimeState by IslandStateBus.state.collectAsState()
    val savedTracks by IslandConfig.savedTracks.collectAsState()
    val scope = rememberCoroutineScope()

    var hasOverlay by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var hasAccessibility by remember { mutableStateOf(isAccessibilityEnabled(context)) }
    var hasNotifListener by remember { mutableStateOf(isNotificationListenerEnabled(context)) }
    var hasWriteSettings by remember { mutableStateOf(Settings.System.canWrite(context)) }
    var hasRuntimePerms by remember { mutableStateOf(areRuntimePermissionsGranted(context)) }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasRuntimePerms = areRuntimePermissionsGranted(context)
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlay = Settings.canDrawOverlays(context)
                hasAccessibility = isAccessibilityEnabled(context)
                hasNotifListener = isNotificationListenerEnabled(context)
                hasWriteSettings = Settings.System.canWrite(context)
                hasRuntimePerms = areRuntimePermissionsGranted(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val bgBrush = Brush.verticalGradient(
        colors = listOf(Color(0xFF060A14), Color(0xFF0B1324), Color(0xFF070B14))
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(bgBrush)
            .statusBarsPadding()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Dynamic Island Studio",
                    color = Color.White,
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Galaxy A14 5G • 1px RGB Border & 6-Mini Pill Loop",
                    color = Color(0xFF38BDF8),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            Switch(
                checked = settings.enabled,
                onCheckedChange = { enabled -> IslandConfig.update { it.copy(enabled = enabled) } },
                colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF0284C7))
            )
        }

        // Live Main Screen Pill Showcase (Default Pill + Extended Pill)
        LiveMainScreenPillShowcase(
            onTriggerDefaultPill = {
                IslandStateBus.setExpanded(false)
                IslandStateBus.setManualExtended(true)
            },
            onTriggerExtendedPill = {
                IslandStateBus.setManualExtended(true)
                IslandStateBus.setExpanded(true)
            }
        )

        // Section 1: Actions & Gesture Settings for the Pill
        GlassCard(title = "1. Pill Actions & Gesture Settings") {
            GestureSelectorRow(
                label = "Single Tap Action",
                currentLabel = settings.singleTapAction.label,
                onCycle = {
                    val list = IslandGestureAction.entries
                    val next = list[(list.indexOf(settings.singleTapAction) + 1) % list.size]
                    IslandConfig.update { it.copy(singleTapAction = next) }
                }
            )
            GestureSelectorRow(
                label = "Double Tap Action",
                currentLabel = settings.doubleTapAction.label,
                onCycle = {
                    val list = IslandGestureAction.entries
                    val next = list[(list.indexOf(settings.doubleTapAction) + 1) % list.size]
                    IslandConfig.update { it.copy(doubleTapAction = next) }
                }
            )
            GestureSelectorRow(
                label = "Long Press Action",
                currentLabel = settings.longPressAction.label,
                onCycle = {
                    val list = IslandGestureAction.entries
                    val next = list[(list.indexOf(settings.longPressAction) + 1) % list.size]
                    IslandConfig.update { it.copy(longPressAction = next) }
                }
            )
            GestureSelectorRow(
                label = "Horizontal Swipe Gesture",
                currentLabel = settings.swipeGestureMode.label,
                onCycle = {
                    val list = SwipeGestureMode.entries
                    val next = list[(list.indexOf(settings.swipeGestureMode) + 1) % list.size]
                    IslandConfig.update { it.copy(swipeGestureMode = next) }
                }
            )
            ToggleOption(
                title = "1px Circular RGB Shimmer Border",
                subtitle = "Rotating 1px chroma glow border around the main pill",
                checked = settings.rgbCircularBorderEnabled,
                onChecked = { v -> IslandConfig.update { it.copy(rgbCircularBorderEnabled = v) } }
            )
            ToggleOption(
                title = "Mini Pills 1s Show / 2s Hide Loop",
                subtitle = "Fluidly detaches up to 6 mini pills on 1s/2s loop",
                checked = settings.miniPillPulseLoopEnabled,
                onChecked = { v -> IslandConfig.update { it.copy(miniPillPulseLoopEnabled = v) } }
            )
            ToggleOption(
                title = "Always Show Charging Pill",
                subtitle = "Keep live charging pill active whenever charger is connected",
                checked = settings.alwaysShowChargingPill,
                onChecked = { v -> IslandConfig.update { it.copy(alwaysShowChargingPill = v) } }
            )
        }

        // Section 2: Required Services & Permissions
        GlassCard(title = "2. System Bridges & Sensors") {
            PermissionRow(
                label = "Display Over Apps",
                granted = hasOverlay,
                onClick = {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                            Uri.parse("package:${context.packageName}")
                        )
                    )
                }
            )
            PermissionRow(
                label = "Accessibility Overlay, Scroll & App Tracker",
                granted = hasAccessibility,
                onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            )
            PermissionRow(
                label = "Notification, Maps, Media & OTP Listener",
                granted = hasNotifListener,
                onClick = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            )
            PermissionRow(
                label = "Brightness Swipe Control (Write Settings)",
                granted = hasWriteSettings,
                onClick = {
                    context.startActivity(
                        Intent(
                            Settings.ACTION_MANAGE_WRITE_SETTINGS,
                            Uri.parse("package:${context.packageName}")
                        )
                    )
                }
            )
            PermissionRow(
                label = "Calls, Beat Visualizer, Bluetooth & Steps",
                granted = hasRuntimePerms,
                onClick = {
                    val perms = buildList {
                        add(Manifest.permission.READ_PHONE_STATE)
                        add(Manifest.permission.RECORD_AUDIO)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                            add(Manifest.permission.ACTIVITY_RECOGNITION)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            add(Manifest.permission.BLUETOOTH_CONNECT)
                        }
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }.toTypedArray()
                    permLauncher.launch(perms)
                }
            )
        }

        // Section 3: Test Up To 6 Mini Pills on Single Line
        GlassCard(title = "3. Test Fluid Detach & 6 Mini Pills") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        scope.launch {
                            IslandStateBus.updateMedia(
                                MediaActivity(
                                    packageName = "com.instagram.android",
                                    title = "Instagram Reels",
                                    isPlaying = true,
                                    isInAppAudioOnly = true
                                )
                            )
                            delay(5000L)
                            IslandStateBus.updateMedia(null)
                        }
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B))
                ) {
                    Text("Reels Pill", fontSize = 11.sp)
                }

                Button(
                    onClick = {
                        scope.launch {
                            IslandStateBus.updateCall(
                                CallActivity(phase = CallPhase.ACTIVE, callerName = "Call", connectedAtElapsedMs = System.currentTimeMillis())
                            )
                            IslandStateBus.updateMedia(
                                MediaActivity(packageName = "com.spotify.music", title = "Music", isPlaying = true, durationMs = 180_000L, positionMs = 45_000L)
                            )
                            IslandStateBus.updateTransfer(
                                TransferActivity(key = "t1", packageName = context.packageName, title = "Sync", progress = 68, maxProgress = 100)
                            )
                            IslandStateBus.updateTimer(
                                TimerActivity(key = "tm1", packageName = "com.sec.android.app.clockpackage", label = "Timer", baseWhenEpochMs = System.currentTimeMillis())
                            )
                            IslandStateBus.triggerBluetoothConnected("Buds", 88)
                            IslandStateBus.updatePrivacyRadar(cameraActive = false, micActive = true)
                            delay(9000L)
                            IslandStateBus.updatePrivacyRadar(cameraActive = false, micActive = false)
                            IslandStateBus.updateTimer(null)
                            IslandStateBus.updateTransfer(null)
                            IslandStateBus.updateMedia(null)
                            IslandStateBus.updateCall(CallActivity(phase = CallPhase.NONE))
                        }
                    },
                    modifier = Modifier.weight(1.4f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                ) {
                    Text("Test 6 Mini Pills Loop", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // Section 4: Galaxy A14 5G Auto Camera Cutout Fit
        GlassCard(title = "4. Galaxy A14 5G Camera Cutout Fit") {
            ToggleOption(
                title = "Auto-Fit Exact Camera Cutout",
                subtitle = "Automatically lock collar to hardware DisplayCutout coordinates",
                checked = settings.autoFitCameraCutout,
                onChecked = { v -> IslandConfig.update { it.copy(autoFitCameraCutout = v) } }
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        val detected = runtimeState.detectedCutout
                        if (detected != null) {
                            IslandConfig.applyDetectedCutoutDp(
                                centerOffsetXDp = detected.centerOffsetXDp,
                                widthDp = detected.widthDp,
                                heightDp = detected.heightDp
                            )
                        } else {
                            IslandConfig.applyGalaxyA14CameraPreset()
                        }
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                ) {
                    Text(
                        text = if (runtimeState.detectedCutout != null) "Re-Sync Cutout" else "Snap A14 V-Notch",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
                OutlinedButton(
                    onClick = {
                        val next = if (settings.idleStyle == IslandIdleStyle.CAMERA_ATTACHED) {
                            IslandIdleStyle.FLOATING_PILL
                        } else {
                            IslandIdleStyle.CAMERA_ATTACHED
                        }
                        IslandConfig.update { it.copy(idleStyle = next) }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = "Mode: ${settings.idleStyle.label}",
                        color = Color.White,
                        fontSize = 12.sp
                    )
                }
            }

            FineTuneSlider(
                label = "Horizontal X Offset",
                value = settings.offsetXDp,
                range = -40f..40f,
                unit = "dp",
                onValueChange = { v -> IslandConfig.update { it.copy(offsetXDp = v, autoFitCameraCutout = false) } }
            )
            FineTuneSlider(
                label = "Camera Collar Width",
                value = settings.cameraCollarWidthDp,
                range = 52f..120f,
                unit = "dp",
                onValueChange = { v -> IslandConfig.update { it.copy(cameraCollarWidthDp = v, autoFitCameraCutout = false) } }
            )
            FineTuneSlider(
                label = "Camera Collar Height",
                value = settings.cameraCollarHeightDp,
                range = 24f..52f,
                unit = "dp",
                onValueChange = { v -> IslandConfig.update { it.copy(cameraCollarHeightDp = v, autoFitCameraCutout = false) } }
            )
            FineTuneSlider(
                label = "Default Pill Width",
                value = settings.compactPillWidthDp,
                range = 160f..280f,
                unit = "dp",
                onValueChange = { v -> IslandConfig.update { it.copy(compactPillWidthDp = v) } }
            )
        }

        // Section 5: Aura Skins & 8-Bit Notch Pet
        GlassCard(title = "5. Aura Theme & 8-Bit Notch Pet") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                AuraTheme.entries.forEach { theme ->
                    SelectChip(
                        label = theme.label,
                        selected = settings.auraTheme == theme,
                        modifier = Modifier.weight(1f),
                        onClick = { IslandConfig.update { it.copy(auraTheme = theme) } }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                NotchPetStyle.entries.forEach { pet ->
                    SelectChip(
                        label = pet.label,
                        selected = settings.notchPetStyle == pet,
                        modifier = Modifier.weight(1f),
                        onClick = { IslandConfig.update { it.copy(notchPetStyle = pet) } }
                    )
                }
            }

            ToggleOption(
                title = "Auto-Chroma App Tinting",
                subtitle = "Tint pixels & glow to the active app's brand color",
                checked = settings.autoChromaTint,
                onChecked = { v -> IslandConfig.update { it.copy(autoChromaTint = v) } }
            )
            ToggleOption(
                title = "Real Beat FFT Visualizer",
                subtitle = "Pulse equalizer bars to live music & Reels bass",
                checked = settings.realBeatVisualizer,
                onChecked = { v -> IslandConfig.update { it.copy(realBeatVisualizer = v) } }
            )
        }

        // Section 6: Smart Utilities & UPI
        GlassCard(title = "6. Smart Utilities, Maps & UPI") {
            ToggleOption(
                title = "Google Maps Turn-by-Turn Pill",
                subtitle = "Show live turn distance & street inside the pill",
                checked = settings.mapsNavigationPill,
                onChecked = { v -> IslandConfig.update { it.copy(mapsNavigationPill = v) } }
            )
            ToggleOption(
                title = "Smart OTP Auto-Grabber",
                subtitle = "Pop out 4–6 digit login codes with 1-tap Copy",
                checked = settings.smartOtpGrabber,
                onChecked = { v -> IslandConfig.update { it.copy(smartOtpGrabber = v) } }
            )
            ToggleOption(
                title = "Privacy Dot+ (Mic & Camera Radar)",
                subtitle = "Alert when any app accesses microphone or camera",
                checked = settings.privacyRadarEnabled,
                onChecked = { v -> IslandConfig.update { it.copy(privacyRadarEnabled = v) } }
            )
            ToggleOption(
                title = "Landscape Gamer HUD Micro-Badge",
                subtitle = "Show °C temp, KB/s speed & DND shield in games",
                checked = settings.gamerHudInLandscape,
                onChecked = { v -> IslandConfig.update { it.copy(gamerHudInLandscape = v) } }
            )
            OutlinedTextField(
                value = settings.upiId,
                onValueChange = { v -> IslandConfig.update { it.copy(upiId = v.trim()) } },
                label = { Text("Your UPI ID (for Pay Pocket)", fontSize = 12.sp) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    focusedBorderColor = Color(0xFF38BDF8),
                    unfocusedBorderColor = Color.White.copy(alpha = 0.25f),
                    focusedLabelColor = Color(0xFF38BDF8),
                    unfocusedLabelColor = Color.White.copy(alpha = 0.6f)
                )
            )
            if (settings.mutedPackages.isNotEmpty()) {
                OutlinedButton(
                    onClick = { IslandConfig.clearMutedPackages() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Unmute ${settings.mutedPackages.size} Muted App(s)",
                        color = Color.White,
                        fontSize = 12.sp
                    )
                }
            }
        }

        // Section 7: Saved Tracks History
        GlassCard(title = "7. Saved Tracks (${savedTracks.size})") {
            if (savedTracks.isEmpty()) {
                Text(
                    text = "Tap 'ID Track' in the Quick Hub to save playing songs here.",
                    color = Color.White.copy(alpha = 0.6f),
                    fontSize = 12.sp
                )
            } else {
                savedTracks.take(5).forEach { track ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color.White.copy(alpha = 0.05f))
                            .clickable {
                                val query = Uri.encode("${track.title} ${track.artist}")
                                context.startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("https://www.youtube.com/results?search_query=$query")
                                    )
                                )
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                color = Color.White,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (track.artist.isNotBlank()) {
                                Text(
                                    text = track.artist,
                                    color = Color.White.copy(alpha = 0.6f),
                                    fontSize = 11.sp,
                                    maxLines = 1
                                )
                            }
                        }
                        Text(
                            text = "YouTube",
                            color = Color(0xFF38BDF8),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                OutlinedButton(
                    onClick = { IslandConfig.clearSavedTracks() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Clear Saved Tracks", color = Color.White, fontSize = 12.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
private fun LiveMainScreenPillShowcase(
    onTriggerDefaultPill: () -> Unit,
    onTriggerExtendedPill: () -> Unit
) {
    val infinite = rememberInfiniteTransition(label = "showcaseWave")
    val phase by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(1300, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "showcasePhase"
    )
    val rgbDeg by infinite.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "showcaseRgb"
    )

    GlassCard(title = "Live Pill Preview (1px RGB Shimmer & Mini Pills)") {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = "Default Pill", color = Color.White.copy(alpha = 0.78f), fontSize = 12.sp)
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.clickable { onTriggerDefaultPill() }
            ) {
                Row(
                    modifier = Modifier
                        .width(152.dp)
                        .height(34.dp)
                        .clip(CircleShape)
                        .background(Color.Black)
                        .drawWithContent {
                            drawContent()
                            val r = size.height / 2f
                            val sweep = Brush.sweepGradient(
                                listOf(
                                    Color(0xFFFF2A85),
                                    Color(0xFF8B5CF6),
                                    Color(0xFF06B6D4),
                                    Color(0xFF10B981),
                                    Color(0xFFFF2A85)
                                ),
                                center = center
                            )
                            rotate(rgbDeg, center) {
                                drawRoundRect(sweep, cornerRadius = CornerRadius(r, r), style = Stroke(1f))
                            }
                        }
                        .padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Box(
                        modifier = Modifier
                            .size(16.dp)
                            .clip(CircleShape)
                            .background(Color(0xFF38BDF8))
                    )
                    Text(
                        text = "Active Live",
                        color = Color.White,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                    Canvas(modifier = Modifier.size(width = 20.dp, height = 14.dp)) {
                        val barW = size.width / 8f
                        for (i in 0..3) {
                            val amp = 0.3f + 0.7f * abs(sin(phase + i * 1.1f))
                            val h = size.height * amp
                            val x = i * barW * 2f + barW * 0.4f
                            drawLine(
                                color = Color(0xFF38BDF8),
                                start = Offset(x, (size.height + h) / 2f),
                                end = Offset(x, (size.height - h) / 2f),
                                strokeWidth = barW,
                                cap = StrokeCap.Round
                            )
                        }
                    }
                }
                Box(
                    modifier = Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .background(Color.Black)
                        .border(1.2.dp, Color(0xFF22C55E).copy(alpha = 0.75f), CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text("⚡", color = Color(0xFF22C55E), fontSize = 12.sp)
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(22.dp))
                .background(Color.Black)
                .border(1.dp, Color(0xFF38BDF8).copy(alpha = 0.45f), RoundedCornerShape(22.dp))
                .clickable { onTriggerExtendedPill() }
                .padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Extended Pill (Quick Hub)",
                    color = Color.White,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Tap to Open",
                    color = Color(0xFF38BDF8),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("Top ↑", "Focus", "Torch", "Shot", "Lock").forEach { chip ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF38BDF8).copy(alpha = 0.20f))
                            .padding(vertical = 4.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(text = chip, color = Color.White, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun GestureSelectorRow(
    label: String,
    currentLabel: String,
    onCycle: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .clickable { onCycle() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = Color.White, fontSize = 12.sp, modifier = Modifier.weight(1f))
        Text(
            text = currentLabel,
            color = Color(0xFF38BDF8),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun GlassCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(Color(0xFF0F172A).copy(alpha = 0.85f))
            .border(1.dp, Color.White.copy(alpha = 0.10f), RoundedCornerShape(20.dp))
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold
        )
        content()
    }
}

@Composable
private fun SelectChip(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(if (selected) Color(0xFF0284C7) else Color.White.copy(alpha = 0.07f))
            .clickable { onClick() }
            .padding(vertical = 8.dp, horizontal = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = Color.White,
            fontSize = 10.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun PermissionRow(
    label: String,
    granted: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .clickable { onClick() }
            .padding(horizontal = 12.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(text = label, color = Color.White, fontSize = 13.sp, modifier = Modifier.weight(1f))
        Text(
            text = if (granted) "ACTIVE" else "ENABLE",
            color = if (granted) Color(0xFF22C55E) else Color(0xFF38BDF8),
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun FineTuneSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    unit: String,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(text = label, color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
            Text(
                text = "${value.roundToInt()} $unit",
                color = Color(0xFF38BDF8),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = { onValueChange(it.roundToInt().toFloat()) },
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Color(0xFF38BDF8),
                activeTrackColor = Color(0xFF0284C7)
            )
        )
    }
}

@Composable
private fun ToggleOption(
    title: String,
    subtitle: String,
    checked: Boolean,
    onChecked: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(text = title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(text = subtitle, color = Color.White.copy(alpha = 0.62f), fontSize = 11.sp)
        }
        Switch(
            checked = checked,
            onCheckedChange = onChecked,
            colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF0284C7))
        )
    }
}

private fun areRuntimePermissionsGranted(context: Context): Boolean {
    val phoneOk = ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
        PackageManager.PERMISSION_GRANTED
    val audioOk = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED
    return phoneOk && audioOk
}

private fun isAccessibilityEnabled(context: Context): Boolean {
    val expected = ComponentName(context, IslandOverlayService::class.java).flattenToString()
    val enabledServices = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
    ) ?: return false
    val splitter = TextUtils.SimpleStringSplitter(':')
    splitter.setString(enabledServices)
    while (splitter.hasNext()) {
        if (splitter.next().equals(expected, ignoreCase = true)) return true
    }
    return false
}

private fun isNotificationListenerEnabled(context: Context): Boolean {
    val expected = ComponentName(context, IslandNotificationService::class.java).flattenToString()
    val listeners = Settings.Secure.getString(
        context.contentResolver,
        "enabled_notification_listeners"
    ) ?: return false
    return listeners.split(':').any { it.equals(expected, ignoreCase = true) }
}
