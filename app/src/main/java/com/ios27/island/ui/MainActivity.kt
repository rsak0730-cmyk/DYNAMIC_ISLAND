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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.ios27.island.data.IslandConfig
import com.ios27.island.data.IslandIdleStyle
import com.ios27.island.data.IslandStateBus
import com.ios27.island.data.MediaActivity
import com.ios27.island.data.NotchPetStyle
import com.ios27.island.data.OtpActivity
import com.ios27.island.data.TransferActivity
import com.ios27.island.service.IslandNotificationService
import com.ios27.island.service.IslandOverlayService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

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
                    text = "Galaxy A14 5G • Compact Suite",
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

        // Section 1: Required Services & Permissions
        GlassCard(title = "1. System Bridges & Sensors") {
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

        // Section 2: Aura Skins & 8-Bit Notch Pet
        GlassCard(title = "2. Aura Theme & 8-Bit Notch Pet") {
            Text(text = "Aura Visual Skin", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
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

            Text(text = "Idle Notch Pet", color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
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

        // Section 3: Galaxy A14 5G Camera Fit & Position Calibration
        GlassCard(title = "3. Galaxy A14 5G Camera Fit & Position") {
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
                        text = if (runtimeState.detectedCutout != null) "Auto-Detect Cutout" else "Snap A14 V-Notch",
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
                onValueChange = { v -> IslandConfig.update { it.copy(offsetXDp = v) } }
            )
            FineTuneSlider(
                label = "Camera Collar Width",
                value = settings.cameraCollarWidthDp,
                range = 52f..120f,
                unit = "dp",
                onValueChange = { v -> IslandConfig.update { it.copy(cameraCollarWidthDp = v) } }
            )
            FineTuneSlider(
                label = "Camera Collar Height",
                value = settings.cameraCollarHeightDp,
                range = 24f..52f,
                unit = "dp",
                onValueChange = { v -> IslandConfig.update { it.copy(cameraCollarHeightDp = v) } }
            )
            FineTuneSlider(
                label = "Infinity-V Ear Flare",
                value = settings.earCurveRadiusDp,
                range = 0f..26f,
                unit = "dp",
                onValueChange = { v -> IslandConfig.update { it.copy(earCurveRadiusDp = v) } }
            )
            FineTuneSlider(
                label = "Extended Pill Width",
                value = settings.compactPillWidthDp,
                range = 160f..280f,
                unit = "dp",
                onValueChange = { v -> IslandConfig.update { it.copy(compactPillWidthDp = v) } }
            )
        }

        // Section 4: Smart Compact Utilities & Guards
        GlassCard(title = "4. Smart Gestures, Maps & Guards") {
            ToggleOption(
                title = "Smart Swipe (Volume / Brightness)",
                subtitle = "Swipe pill horizontally for Volume (audio) or Brightness (idle)",
                checked = settings.smartSwipeSlider,
                onChecked = { v -> IslandConfig.update { it.copy(smartSwipeSlider = v) } }
            )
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
                title = "Bluetooth Buds Battery Ring",
                subtitle = "Show connected headset/watch battery in mini pill",
                checked = settings.bluetoothBatteryRing,
                onChecked = { v -> IslandConfig.update { it.copy(bluetoothBatteryRing = v) } }
            )
            ToggleOption(
                title = "Landscape Gamer HUD Micro-Badge",
                subtitle = "Show °C temp, KB/s speed & DND shield in games",
                checked = settings.gamerHudInLandscape,
                onChecked = { v -> IslandConfig.update { it.copy(gamerHudInLandscape = v) } }
            )
            ToggleOption(
                title = "Mobile Data Burn Guard",
                subtitle = "Alert when session mobile data passes threshold",
                checked = settings.dataBurnGuardEnabled,
                onChecked = { v -> IslandConfig.update { it.copy(dataBurnGuardEnabled = v) } }
            )
            FineTuneSlider(
                label = "Data Alert Threshold",
                value = settings.dataSessionLimitMb.toFloat(),
                range = 100f..2000f,
                unit = "MB",
                onValueChange = { v -> IslandConfig.update { it.copy(dataSessionLimitMb = v.roundToInt()) } }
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

        // Section 5: Saved Tracks History
        GlassCard(title = "5. Saved Tracks (${savedTracks.size})") {
            if (savedTracks.isEmpty()) {
                Text(
                    text = "Tap 'Save' on any expanded music pill to bookmark tracks here.",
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

        // Section 6: Live Preview Triggers
        GlassCard(title = "6. Live Test Triggers") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = {
                        scope.launch {
                            IslandStateBus.triggerOtp(
                                OtpActivity(
                                    code = "849210",
                                    sender = "Login OTP",
                                    packageName = context.packageName
                                )
                            )
                        }
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B))
                ) {
                    Text("Test OTP", fontSize = 12.sp)
                }

                Button(
                    onClick = {
                        scope.launch {
                            IslandStateBus.updateMedia(
                                MediaActivity(
                                    packageName = "com.spotify.music",
                                    title = "Starboy (Live)",
                                    artist = "The Weeknd",
                                    isPlaying = true
                                )
                            )
                            delay(600L)
                            for (p in 25..100 step 25) {
                                IslandStateBus.updateTransfer(
                                    TransferActivity(
                                        key = "dual_demo",
                                        packageName = context.packageName,
                                        title = "APK Sync",
                                        progress = p,
                                        maxProgress = 100,
                                        completed = p >= 100
                                    )
                                )
                                delay(650L)
                            }
                            delay(900L)
                            IslandStateBus.updateTransfer(null)
                            delay(1500L)
                            IslandStateBus.updateMedia(null)
                        }
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0284C7))
                ) {
                    Text("Dual Pill", fontSize = 12.sp)
                }

                Button(
                    onClick = {
                        IslandStateBus.triggerBluetoothConnected("Galaxy Buds", 88)
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B))
                ) {
                    Text("Test Buds", fontSize = 12.sp)
                }
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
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
