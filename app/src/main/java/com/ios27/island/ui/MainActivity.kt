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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ios27.island.data.CallActivity
import com.ios27.island.data.CallPhase
import com.ios27.island.data.IslandConfig
import com.ios27.island.data.IslandIdleStyle
import com.ios27.island.data.IslandStateBus
import com.ios27.island.data.MediaActivity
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
    val scope = rememberCoroutineScope()

    var hasOverlay by remember { mutableStateOf(Settings.canDrawOverlays(context)) }
    var hasAccessibility by remember { mutableStateOf(isAccessibilityEnabled(context)) }
    var hasNotifListener by remember { mutableStateOf(isNotificationListenerEnabled(context)) }
    var hasPhonePerm by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_PHONE_STATE) ==
                PackageManager.PERMISSION_GRANTED
        )
    }

    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        hasPhonePerm = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE
        ) == PackageManager.PERMISSION_GRANTED
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasOverlay = Settings.canDrawOverlays(context)
                hasAccessibility = isAccessibilityEnabled(context)
                hasNotifListener = isNotificationListenerEnabled(context)
                hasPhonePerm = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_PHONE_STATE
                ) == PackageManager.PERMISSION_GRANTED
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
                    text = "Galaxy A14 5G • Camera-Attached & Dual Pill",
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
        GlassCard(title = "1. System Bridges") {
            PermissionRow(
                label = "Display Over Apps",
                granted = hasOverlay,
                onClick = {
                    val intent = Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                    context.startActivity(intent)
                }
            )
            PermissionRow(
                label = "Accessibility Overlay & App Tracker",
                granted = hasAccessibility,
                onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
            )
            PermissionRow(
                label = "Notification & Media Listener",
                granted = hasNotifListener,
                onClick = { context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) }
            )
            PermissionRow(
                label = "Call State & Notification Permission",
                granted = hasPhonePerm,
                onClick = {
                    val perms = buildList {
                        add(Manifest.permission.READ_PHONE_STATE)
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            add(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }.toTypedArray()
                    permLauncher.launch(perms)
                }
            )
        }

        // Section 2: Galaxy A14 5G Camera Fit & Position Calibration
        GlassCard(title = "2. Galaxy A14 5G Camera Fit & Position") {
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
                        text = if (settings.idleStyle == IslandIdleStyle.CAMERA_ATTACHED) {
                            "Mode: Camera Collar"
                        } else {
                            "Mode: Floating Pill"
                        },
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
                label = "Top Bezel Y Offset",
                value = settings.offsetYDp,
                range = -6f..36f,
                unit = "dp",
                onValueChange = { v -> IslandConfig.update { it.copy(offsetYDp = v) } }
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
                range = 150f..280f,
                unit = "dp",
                onValueChange = { v -> IslandConfig.update { it.copy(compactPillWidthDp = v) } }
            )
            FineTuneSlider(
                label = "Quick Hub Auto-Collapse",
                value = settings.quickHubAutoCollapseMs / 1000f,
                range = 2f..15f,
                unit = "sec",
                onValueChange = { sec ->
                    IslandConfig.update { it.copy(quickHubAutoCollapseMs = (sec * 1000f).toLong()) }
                }
            )
        }

        // Section 3: Pixel Animations & Page Protection
        GlassCard(title = "3. Live Pixels & Page Protection") {
            ToggleOption(
                title = "Batched Dot-Matrix Pixels",
                subtitle = "90Hz single-pass pixel wave on morph, music, calls & transfers",
                checked = settings.pixelMatrixEnabled,
                onChecked = { v -> IslandConfig.update { it.copy(pixelMatrixEnabled = v) } }
            )
            ToggleOption(
                title = "Instagram Reels & In-App Audio",
                subtitle = "Detect audio playback without media notifications",
                checked = settings.detectInAppAudioReels,
                onChecked = { v -> IslandConfig.update { it.copy(detectInAppAudioReels = v) } }
            )
            ToggleOption(
                title = "App-Open Pixel Spark",
                subtitle = "Briefly show active app icon & name on launch",
                checked = settings.showAppOpenSpark,
                onChecked = { v -> IslandConfig.update { it.copy(showAppOpenSpark = v) } }
            )
            ToggleOption(
                title = "Auto-Hide in Fullscreen / Games",
                subtitle = "Hide during landscape games and fullscreen video",
                checked = settings.autoHideInFullscreen,
                onChecked = { v ->
                    IslandConfig.update { it.copy(autoHideInFullscreen = v, autoHideInLandscape = v) }
                }
            )
        }

        // Section 4: Live Animation Preview Triggers
        GlassCard(title = "4. Test Morph, Dual Mini-Pill & Pixels") {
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
                                    artist = "Live Audio Wave",
                                    isPlaying = true,
                                    isInAppAudioOnly = true
                                )
                            )
                            delay(4500L)
                            IslandStateBus.updateMedia(null)
                        }
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B))
                ) {
                    Text("Test Reels", fontSize = 12.sp)
                }

                Button(
                    onClick = {
                        scope.launch {
                            IslandStateBus.updateMedia(
                                MediaActivity(
                                    packageName = "com.spotify.music",
                                    title = "Midnight Mix",
                                    artist = "Playing",
                                    isPlaying = true
                                )
                            )
                            delay(700L)
                            for (p in 20..100 step 20) {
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
                        scope.launch {
                            IslandStateBus.updateCall(
                                CallActivity(
                                    phase = CallPhase.RINGING,
                                    callerName = "Incoming Call"
                                )
                            )
                            delay(2200L)
                            IslandStateBus.updateCall(
                                CallActivity(
                                    phase = CallPhase.ACTIVE,
                                    callerName = "Voice Call",
                                    connectedAtElapsedMs = System.currentTimeMillis()
                                )
                            )
                            delay(3200L)
                            IslandStateBus.updateCall(CallActivity(phase = CallPhase.NONE))
                        }
                    },
                    modifier = Modifier.weight(1f),
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1E293B))
                ) {
                    Text("Test Call", fontSize = 12.sp)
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
