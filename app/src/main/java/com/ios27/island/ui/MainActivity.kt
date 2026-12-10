package com.ios27.island.ui

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import android.text.TextUtils
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ios27.island.service.IslandNotificationService
import com.ios27.island.service.IslandOverlayService
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ios27.island.IslandApplication
import com.ios27.island.data.IslandConfigStore
import com.ios27.island.data.IslandGestureAction
import com.ios27.island.data.IslandMode
import com.ios27.island.data.IslandStateBus
import com.ios27.island.data.IslandThemeStyle
import com.ios27.island.data.SpringPhysicsPreset
import com.ios27.island.ui.settings.PixelCustomizerScreen
import kotlin.math.roundToInt

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        IslandConfigStore.init(applicationContext)

        setContent {
            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFF38BDF8),
                    background = Color(0xFF090B0F),
                    surface = Color(0xFF14171C),
                    onSurface = Color(0xFFF2F4F7),
                    onBackground = Color(0xFFF2F4F7)
                )
            ) {
                IslandCustomizerDashboard()
            }
        }
    }
}

@Composable
fun IslandCustomizerDashboard() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val cfg by IslandConfigStore.config.collectAsState()
    var accessibilityEnabled by remember { mutableStateOf(isAccessibilityServiceEnabled(context)) }
    var notificationAccessEnabled by remember { mutableStateOf(isNotificationListenerEnabled(context)) }
    var permissionFeedback by remember { mutableStateOf<String?>(null) }

    fun refreshPermissionState() {
        accessibilityEnabled = isAccessibilityServiceEnabled(context)
        notificationAccessEnabled = isNotificationListenerEnabled(context)
    }
    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshPermissionState()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val bluetoothPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        permissionFeedback = if (granted) "Bluetooth access granted." else "Bluetooth alerts need Bluetooth access."
    }

    val accent = Color(cfg.accentColorHex)

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF090B0F))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text(
                        text = "Dynamic Island",
                        color = Color(0xFFF2F4F7),
                        fontSize = 26.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Overlay, appearance and activity controls",
                        color = Color(0xFFA7AFBA),
                        fontSize = 13.sp
                    )
                }
                Switch(
                    checked = cfg.enabled,
                    onCheckedChange = { on -> IslandConfigStore.update(context) { it.copy(enabled = on) } },
                    colors = SwitchDefaults.colors(
                        checkedTrackColor = accent.copy(alpha = 0.72f),
                        checkedThumbColor = Color.White,
                        uncheckedTrackColor = Color(0xFF292E35),
                        uncheckedThumbColor = Color(0xFFB8C0CA),
                        uncheckedBorderColor = Color(0xFF414852)
                    )
                )
            }

            GlassCard(title = "Live Pill Preview · Galaxy A14", icon = Icons.Rounded.AutoAwesome, accent = accent) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .clip(RoundedCornerShape(24.dp))
                            .background(Color(0xFF050609))
                            .border(1.dp, Brush.sweepGradient(listOf(Color.Red, Color.Yellow, Color.Green, Color.Cyan, Color.Blue, Color.Magenta, Color.Red)), RoundedCornerShape(24.dp))
                            .clickable { IslandStateBus.setMode(IslandMode.IDLE) },
                        contentAlignment = Alignment.Center
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                            repeat(4) { index ->
                                Box(Modifier.width(3.dp).height((8 + index * 3).dp).clip(RoundedCornerShape(2.dp)).background(accent))
                            }
                            Text("Default Collar", color = Color.White, fontSize = 11.sp, modifier = Modifier.padding(start = 6.dp))
                        }
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(56.dp)
                            .clip(RoundedCornerShape(20.dp))
                            .background(Color(0xFF080A10))
                            .border(1.dp, accent.copy(alpha = 0.75f), RoundedCornerShape(20.dp))
                            .clickable {
                                if (IslandStateBus.state.value.activities.isEmpty()) IslandStateBus.triggerDemoMusic()
                                IslandStateBus.setMode(IslandMode.EXPANDED)
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Extended Quick Hub", color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
                Text("Tap either preview to switch the live overlay state.", color = Color(0xFFA7AFBA), fontSize = 11.sp)
            }

            PermissionManagerCard(
                context = context,
                accessibilityEnabled = accessibilityEnabled,
                notificationAccessEnabled = notificationAccessEnabled,
                feedback = permissionFeedback,
                accent = accent,
                onOpenAccessibility = {
                    permissionFeedback = openSettings(context, Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                },
                onOpenNotificationAccess = {
                    permissionFeedback = openSettings(context, Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                },
                onRequestBluetooth = {
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
                    ) bluetoothPermissionLauncher.launch(Manifest.permission.BLUETOOTH_CONNECT)
                    else permissionFeedback = "Bluetooth access is already granted or not required on this Android version."
                }
            )
            FailureDiagnosticsCard(context, accent)

            // PixelMatrixCanvas is composed inside the island capsule itself; this card exposes its style controls.
            PixelCustomizerScreen(accent)

            // 2. Live Animation Test Studio
            GlassCard(title = "Test Live Island Animations", icon = Icons.Rounded.AutoAwesome, accent = accent) {
                Text(
                    "Tap buttons below to preview morphing, dual-split bubbles, and gestures live at the top of your screen:",
                    color = Color(0xFFB3BAC4),
                    fontSize = 12.sp
                )
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DemoChip("Music", accent) { IslandStateBus.triggerDemoMusic() }
                    DemoChip("+ Split Timer", Color(0xFFFBBF24)) { IslandStateBus.triggerDemoTimer() }
                    DemoChip("Incoming Call", Color(0xFF34D399)) { IslandStateBus.triggerDemoCall() }
                    DemoChip("Charging", Color(0xFF22C55E)) { IslandStateBus.triggerDemoCharging() }
                    DemoChip("Clear", Color(0xFFFB7185)) { IslandStateBus.clearDemos() }
                }
            }

            // 3. Position & Size Calibration
            GlassCard(title = "Position, Cutout & Size", icon = Icons.Rounded.Tune, accent = accent) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DemoChip("Left Hole", Color.White.copy(alpha = 0.18f)) {
                        IslandConfigStore.update(context) { it.copy(offsetX = -115f) }
                    }
                    DemoChip("Center Hole", accent.copy(alpha = 0.45f)) {
                        IslandConfigStore.update(context) { it.copy(offsetX = 0f) }
                    }
                    DemoChip("Right Hole", Color.White.copy(alpha = 0.18f)) {
                        IslandConfigStore.update(context) { it.copy(offsetX = 115f) }
                    }
                    DemoChip("Reset", Color(0xFFFB7185).copy(alpha = 0.35f)) {
                        IslandConfigStore.update(context) {
                            it.copy(offsetX = 0f, offsetY = 6f, idleWidth = 170f, idleHeight = 52f, compactWidth = 212f, expandedWidth = 352f, cornerRadius = 28f)
                        }
                    }
                }

                ToggleRow("Auto-fit Galaxy camera cutout", cfg.autoFitCameraCutout, accent) { v ->
                    IslandConfigStore.update(context) { it.copy(autoFitCameraCutout = v) }
                }
                LabeledSlider("Camera collar width", cfg.cameraCutoutWidthDp, 18f..72f, "${cfg.cameraCutoutWidthDp.roundToInt()} dp", accent) { v ->
                    IslandConfigStore.update(context) { it.copy(cameraCutoutWidthDp = v) }
                }
                LabeledSlider("Camera collar depth", cfg.cameraCutoutHeightDp, 6f..36f, "${cfg.cameraCutoutHeightDp.roundToInt()} dp", accent) { v ->
                    IslandConfigStore.update(context) { it.copy(cameraCutoutHeightDp = v) }
                }
                LabeledSlider("Horizontal Position (X)", cfg.offsetX, -180f..180f, "${cfg.offsetX.roundToInt()} dp", accent) { v ->
                    IslandConfigStore.update(context) { it.copy(offsetX = v) }
                }
                LabeledSlider("Vertical Position (Y)", cfg.offsetY, 0f..80f, "${cfg.offsetY.roundToInt()} dp", accent) { v ->
                    IslandConfigStore.update(context) { it.copy(offsetY = v) }
                }
                LabeledSlider("Idle Pill Width", cfg.idleWidth, 56f..360f, "${cfg.idleWidth.roundToInt()} dp", accent) { v ->
                    IslandConfigStore.update(context) { it.copy(idleWidth = v) }
                }
                LabeledSlider("Idle Pill Height", cfg.idleHeight, 20f..96f, "${cfg.idleHeight.roundToInt()} dp", accent) { v ->
                    IslandConfigStore.update(context) { it.copy(idleHeight = v) }
                }
                LabeledSlider("Compact Active Width", cfg.compactWidth, 160f..290f, "${cfg.compactWidth.roundToInt()} dp", accent) { v ->
                    IslandConfigStore.update(context) { it.copy(compactWidth = v) }
                }
                LabeledSlider("Expanded Card Width", cfg.expandedWidth, 280f..400f, "${cfg.expandedWidth.roundToInt()} dp", accent) { v ->
                    IslandConfigStore.update(context) { it.copy(expandedWidth = v) }
                }
                LabeledSlider("Corner Roundness", cfg.cornerRadius, 12f..40f, "${cfg.cornerRadius.roundToInt()} dp", accent) { v ->
                    IslandConfigStore.update(context) { it.copy(cornerRadius = v) }
                }
                LabeledSlider("Dual-Bubble Split Gap", cfg.splitBubbleGap, 2f..20f, "${cfg.splitBubbleGap.roundToInt()} dp", accent) { v ->
                    IslandConfigStore.update(context) { it.copy(splitBubbleGap = v) }
                }
                LabeledSlider("Auto-normalize / Activity Timeout", cfg.autoCollapseSeconds, 0f..30f, if (cfg.autoCollapseSeconds == 0f) "Off" else "${cfg.autoCollapseSeconds.roundToInt()} sec", accent) { v ->
                    IslandConfigStore.update(context) { it.copy(autoCollapseSeconds = v) }
                }
            }

            // 4. Liquid Glass & Spring Motion Studio
            GlassCard(title = "Liquid Glass & Motion Physics", icon = Icons.Rounded.AutoAwesome, accent = accent) {
                Text("Glass Visual Theme", color = Color(0xFFC4CAD2), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    IslandThemeStyle.entries.forEach { style ->
                        FilterChip(
                            selected = cfg.themeStyle == style,
                            onClick = { IslandConfigStore.update(context) { it.copy(themeStyle = style) } },
                            label = { Text(style.label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = accent.copy(alpha = 0.35f))
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text("Spring Animation Feel", color = Color(0xFFC4CAD2), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SpringPhysicsPreset.entries.forEach { preset ->
                        FilterChip(
                            selected = cfg.springPreset == preset,
                            onClick = { IslandConfigStore.update(context) { it.copy(springPreset = preset) } },
                            label = { Text(preset.label, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(selectedContainerColor = accent.copy(alpha = 0.35f))
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))
                Text("Accent Glow Color", color = Color(0xFFC4CAD2), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                val swatches = listOf(0xFF38BDF8, 0xFFA855F7, 0xFF34D399, 0xFFF472B6, 0xFFFBBF24, 0xFFFFFFFF)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(vertical = 6.dp)) {
                    swatches.forEach { hex ->
                        Box(
                            modifier = Modifier
                                .size(30.dp)
                                .clip(CircleShape)
                                .background(Color(hex))
                                .border(
                                    width = if (cfg.accentColorHex == hex) 2.5.dp else 1.dp,
                                    color = if (cfg.accentColorHex == hex) Color.White else Color.White.copy(alpha = 0.25f),
                                    shape = CircleShape
                                )
                                .clickable { IslandConfigStore.update(context) { it.copy(accentColorHex = hex) } }
                        )
                    }
                }

                LabeledSlider("Glass Specular Glow", cfg.borderGlowIntensity, 0.15f..1f, "${(cfg.borderGlowIntensity * 100).roundToInt()}%", accent) { v ->
                    IslandConfigStore.update(context) { it.copy(borderGlowIntensity = v) }
                }
                ToggleRow("Keep Idle Pill Visible Around Camera", cfg.showIdlePill, accent) { v ->
                    IslandConfigStore.update(context) { it.copy(showIdlePill = v) }
                }
                ToggleRow("RGB camera-collar border", cfg.rgbBorderEnabled, accent) { v ->
                    IslandConfigStore.update(context) { it.copy(rgbBorderEnabled = v) }
                }
                ToggleRow("Persistent charging indicator", cfg.alwaysShowChargingPill, accent) { v ->
                    IslandConfigStore.update(context) { it.copy(alwaysShowChargingPill = v) }
                }
                ToggleRow("Tactile Haptic Feedback", cfg.enableHaptics, accent) { v ->
                    IslandConfigStore.update(context) { it.copy(enableHaptics = v) }
                }
                ToggleRow("Animated Foreground App Icon", cfg.enableForegroundAppIndicator, accent) { v ->
                    IslandConfigStore.update(context) { it.copy(enableForegroundAppIndicator = v) }
                }
                ToggleRow("Sound Effects", cfg.soundEffectsEnabled, accent) { v ->
                    IslandConfigStore.update(context) { it.copy(soundEffectsEnabled = v) }
                }
                ToggleRow("Open / Close Sound", cfg.soundOnOpenClose, accent) { v ->
                    IslandConfigStore.update(context) { it.copy(soundOnOpenClose = v) }
                }
                ToggleRow("Notification Sound", cfg.soundOnNotifications, accent) { v ->
                    IslandConfigStore.update(context) { it.copy(soundOnNotifications = v) }
                }
                ToggleRow("Charging / Unplug Sound", cfg.soundOnCharging, accent) { v ->
                    IslandConfigStore.update(context) { it.copy(soundOnCharging = v) }
                }
                ToggleRow("Drag & Share Sound", cfg.soundOnSharing, accent) { v ->
                    IslandConfigStore.update(context) { it.copy(soundOnSharing = v) }
                }
            }

            // 5. Action Notch & Gestures
            GlassCard(title = "Action Notch Gestures", icon = Icons.Rounded.TouchApp, accent = accent) {
                GesturePicker("Single Tap", cfg.singleTapAction, accent) { a ->
                    IslandConfigStore.update(context) { it.copy(singleTapAction = a) }
                }
                GesturePicker("Double Tap", cfg.doubleTapAction, accent) { a ->
                    IslandConfigStore.update(context) { it.copy(doubleTapAction = a) }
                }
                GesturePicker("Long Press", cfg.longPressAction, accent) { a ->
                    IslandConfigStore.update(context) { it.copy(longPressAction = a) }
                }
                GesturePicker("Swipe Up", cfg.swipeUpAction, accent) { a ->
                    IslandConfigStore.update(context) { it.copy(swipeUpAction = a) }
                }
                GesturePicker("Swipe Down", cfg.swipeDownAction, accent) { a ->
                    IslandConfigStore.update(context) { it.copy(swipeDownAction = a) }
                }
            }

            // 6. Live Modules & Smart Auto-Hide
            GlassCard(title = "Modules & Smart Protection", icon = Icons.Rounded.Refresh, accent = accent) {
                ToggleRow("Music & Beat Waveform Controls", cfg.enableMediaModule, accent) { v ->
                    IslandConfigStore.update(context) { it.copy(enableMediaModule = v) }
                }
                ToggleRow("Notifications & Call Popups", cfg.enableNotificationsModule, accent) { v ->
                    IslandConfigStore.update(context) { it.copy(enableNotificationsModule = v) }
                }
                ToggleRow("Timers & Live Progress Bars", cfg.enableProgressActivities, accent) { v ->
                    IslandConfigStore.update(context) { it.copy(enableProgressActivities = v) }
                }
                ToggleRow("Charging & Low Battery Popups", cfg.enableBatteryModule, accent) { v ->
                    IslandConfigStore.update(context) { it.copy(enableBatteryModule = v) }
                }
                ToggleRow("Bluetooth Headset Alerts", cfg.enableBluetoothModule, accent) { v ->
                    IslandConfigStore.update(context) { it.copy(enableBluetoothModule = v) }
                }
                ToggleRow("Silent / Vibrate / Ring Alerts", cfg.enableRingerModule, accent) { v ->
                    IslandConfigStore.update(context) { it.copy(enableRingerModule = v) }
                }
                ToggleRow("Auto-Hide in Landscape Videos/Games", cfg.autoHideInLandscape, accent) { v ->
                    IslandConfigStore.update(context) { it.copy(autoHideInLandscape = v) }
                }
                ToggleRow("Auto-Hide on UPI & Banking Apps", cfg.autoHideOnBankingApps, accent) { v ->
                    IslandConfigStore.update(context) { it.copy(autoHideOnBankingApps = v) }
                }
                ToggleRow("Quiet hours · 10 PM–7 AM (calls still show)", cfg.quietHoursEnabled, accent) { v ->
                    IslandConfigStore.update(context) { it.copy(quietHoursEnabled = v) }
                }
                ToggleRow("Reduce motion", cfg.reducedMotion, accent) { v ->
                    IslandConfigStore.update(context) { it.copy(reducedMotion = v) }
                }
                ToggleRow("Larger touch targets", cfg.largeTouchTargets, accent) { v ->
                    IslandConfigStore.update(context) { it.copy(largeTouchTargets = v) }
                }
                ToggleRow("High-contrast controls", cfg.highContrastControls, accent) { v ->
                    IslandConfigStore.update(context) { it.copy(highContrastControls = v) }
                }
                ToggleRow("Respect system Battery Saver", cfg.respectSystemBatterySaver, accent) { v ->
                    IslandConfigStore.update(context) { it.copy(respectSystemBatterySaver = v) }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

@Composable
private fun FailureDiagnosticsCard(context: Context, accent: Color) {
    var report by remember(context) { mutableStateOf(IslandApplication.readLatestFailure(context)) }
    if (report.isNullOrBlank()) return

    GlassCard(title = "Service diagnostic", icon = Icons.Rounded.Refresh, accent = accent) {
        Text(
            "A startup or service failure was captured locally. Share this report to help identify why Accessibility marks the overlay as not working.",
            color = Color(0xFFA7AFBA), fontSize = 12.sp
        )
        Text(
            report.orEmpty().takeLast(6000),
            color = Color(0xFFE6EAF0),
            fontSize = 10.sp,
            maxLines = 14,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = {
                runCatching {
                    val share = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "Dynamic Island accessibility failure")
                        putExtra(Intent.EXTRA_TEXT, report)
                    }
                    context.startActivity(Intent.createChooser(share, "Share diagnostic"))
                }
            }) { Text("Share report", fontSize = 11.sp) }
            Button(onClick = {
                IslandApplication.clearLatestFailure(context)
                report = null
            }) { Text("Clear", fontSize = 11.sp) }
        }
    }
}

@Composable
private fun PermissionManagerCard(
    context: Context,
    accessibilityEnabled: Boolean,
    notificationAccessEnabled: Boolean,
    feedback: String?,
    accent: Color,
    onOpenAccessibility: () -> Unit,
    onOpenNotificationAccess: () -> Unit,
    onRequestBluetooth: () -> Unit
) {
    GlassCard(title = "Permission Manager", icon = Icons.Rounded.Refresh, accent = accent) {
        Text(
            "Enable Accessibility to load the pill. Notification access adds live alerts; Bluetooth access enables headset alerts.",
            color = Color(0xFFA7AFBA), fontSize = 12.sp
        )
        PermissionActionRow(
            title = "Accessibility service · required for pill",
            granted = accessibilityEnabled,
            accent = accent,
            actionLabel = if (accessibilityEnabled) "Manage" else "Enable",
            onClick = onOpenAccessibility
        )
        PermissionActionRow(
            title = "Notification listener · optional",
            granted = notificationAccessEnabled,
            accent = accent,
            actionLabel = if (notificationAccessEnabled) "Manage" else "Enable",
            onClick = onOpenNotificationAccess
        )
        val bluetoothGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        PermissionActionRow(
            title = "Bluetooth headset alerts · optional",
            granted = bluetoothGranted,
            accent = accent,
            actionLabel = if (bluetoothGranted) "Granted" else "Allow",
            onClick = onRequestBluetooth
        )
        feedback?.let { Text(it, color = accent, fontSize = 11.sp) }
    }
}

@Composable
private fun PermissionActionRow(
    title: String,
    granted: Boolean,
    accent: Color,
    actionLabel: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Text(if (granted) "Enabled" else "Not enabled", color = if (granted) Color(0xFF34D399) else Color(0xFFFBBF24), fontSize = 10.sp)
        }
        Button(onClick = onClick, colors = ButtonDefaults.buttonColors(containerColor = accent.copy(alpha = 0.2f))) {
            Text(actionLabel, color = Color.White, fontSize = 11.sp)
        }
    }
}

private fun openSettings(context: Context, intent: Intent): String? = runCatching {
    context.startActivity(intent)
}.fold({ null }, { "Could not open system settings: ${it.localizedMessage ?: "unknown error"}" })

private fun isAccessibilityServiceEnabled(context: Context): Boolean = runCatching {
    val expected = ComponentName(context, IslandOverlayService::class.java).flattenToString()
    val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
        ?: return@runCatching false
    val splitter = TextUtils.SimpleStringSplitter(':')
    splitter.setString(enabled)
    while (splitter.hasNext()) if (splitter.next().equals(expected, ignoreCase = true)) return@runCatching true
    false
}.getOrDefault(false)

private fun isNotificationListenerEnabled(context: Context): Boolean = runCatching {
    val expected = ComponentName(context, IslandNotificationService::class.java).flattenToString()
    val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return@runCatching false
    enabled.split(':').any { it.equals(expected, ignoreCase = true) }
}.getOrDefault(false)

@Composable
internal fun GlassCard(
    title: String,
    icon: ImageVector,
    accent: Color,
    content: @Composable ColumnScope.() -> Unit
) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(Color(0xFF14171C))
            .border(1.dp, Color(0xFF292E35), shape)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = accent, modifier = Modifier.size(20.dp))
            Spacer(modifier = Modifier.width(8.dp))
            Text(title, color = Color.White, fontSize = 16.sp, fontWeight = FontWeight.Bold)
        }
        content()
    }
}

@Composable
private fun LabeledSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    valueLabel: String,
    accent: Color,
    onChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = Color.White.copy(alpha = 0.85f), fontSize = 12.sp)
            Text(valueLabel, color = accent, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range,
            colors = SliderDefaults.colors(
                thumbColor = Color.White,
                activeTrackColor = accent,
                inactiveTrackColor = Color(0xFF353B44)
            )
        )
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, accent: Color, onToggle: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, color = Color.White.copy(alpha = 0.88f), fontSize = 13.sp, modifier = Modifier.weight(1f))
        Switch(
            checked = checked,
            onCheckedChange = onToggle,
            colors = SwitchDefaults.colors(checkedTrackColor = accent)
        )
    }
}

@Composable
private fun GesturePicker(
    gestureName: String,
    selected: IslandGestureAction,
    accent: Color,
    onSelect: (IslandGestureAction) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(gestureName, color = Color.White.copy(alpha = 0.82f), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        Row(
            modifier = Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            IslandGestureAction.entries.forEach { action ->
                FilterChip(
                    selected = selected == action,
                    onClick = { onSelect(action) },
                    label = { Text(action.label, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = accent.copy(alpha = 0.35f))
                )
            }
        }
    }
}

@Composable
private fun DemoChip(label: String, bg: Color, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = bg.copy(alpha = 0.16f)),
        modifier = Modifier.height(36.dp).border(1.dp, bg.copy(alpha = 0.34f), RoundedCornerShape(12.dp)),
        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp, pressedElevation = 0.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 0.dp)
    ) {
        Text(label, color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}
