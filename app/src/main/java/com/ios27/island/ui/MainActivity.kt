package com.ios27.island.ui

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.TextUtils
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Warning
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.ios27.island.automation.AutomationControlsScreen
import com.ios27.island.automation.OnboardingWizardScreen
import com.ios27.island.data.IslandConfig
import com.ios27.island.data.IslandConfigStore
import com.ios27.island.data.IslandGestureAction
import com.ios27.island.data.IslandStateBus
import com.ios27.island.data.IslandThemeStyle
import com.ios27.island.data.SpringPhysicsPreset
import com.ios27.island.service.IslandNotificationService
import com.ios27.island.service.IslandOverlayService
import com.ios27.island.widgets.IslandLocalUtilities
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

    var hasAccessibility by remember { mutableStateOf(isAccessibilityEnabled(context)) }
    var hasNotificationAccess by remember { mutableStateOf(isNotificationListenerEnabled(context)) }
    var hasBatteryIgnore by remember { mutableStateOf(isIgnoringBatteryOptimizations(context)) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasAccessibility = runCatching { isAccessibilityEnabled(context) }.getOrDefault(false)
                hasNotificationAccess = runCatching { isNotificationListenerEnabled(context) }.getOrDefault(false)
                hasBatteryIgnore = runCatching { isIgnoringBatteryOptimizations(context) }.getOrDefault(false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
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

            // 1. Permissions Setup Card
            GlassCard(title = "Required Permissions", icon = Icons.Rounded.Shield, accent = accent) {
                PermissionRow(
                    title = "Accessibility Overlay (Required)",
                    subtitle = "Draws the pill over the status bar & camera cutout",
                    granted = hasAccessibility
                ) {
                    context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
                PermissionRow(
                    title = "Notification & Media Access",
                    subtitle = "Reads music, timers, calls, and live notifications",
                    granted = hasNotificationAccess
                ) {
                    context.startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
                PermissionRow(
                    title = "Unrestricted Battery",
                    subtitle = "Prevents One UI from closing the island in background",
                    granted = hasBatteryIgnore
                ) {
                    runCatching {
                        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                            data = Uri.parse("package:${context.packageName}")
                        }
                        context.startActivity(intent)
                    }
                }
            }

            OgAiManagerCard(context)
            PixelCustomizerScreen(accent)
            IslandLocalUtilities(accent)
            OnboardingWizardScreen()
            AutomationControlsScreen()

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

                LabeledSlider("Horizontal Position (X)", cfg.offsetX, -180f..180f, "${cfg.offsetX.roundToInt()} dp", accent) { v ->
                    IslandConfigStore.update(context) { it.copy(offsetX = v) }
                }
                LabeledSlider("Vertical Position (Y)", cfg.offsetY, 0f..80f, "${cfg.offsetY.roundToInt()} dp", accent) { v ->
                    IslandConfigStore.update(context) { it.copy(offsetY = v) }
                }
                LabeledSlider("Idle Pill Width", cfg.idleWidth, 150f..190f, "${cfg.idleWidth.roundToInt()} dp", accent) { v ->
                    IslandConfigStore.update(context) { it.copy(idleWidth = v) }
                }
                LabeledSlider("Idle Pill Height", cfg.idleHeight, 44f..60f, "${cfg.idleHeight.roundToInt()} dp", accent) { v ->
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
            }

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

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
private fun PermissionRow(title: String, subtitle: String, granted: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(Color.White.copy(alpha = 0.05f))
            .clickable { onClick() }
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(subtitle, color = Color(0xFFA7AFBA), fontSize = 11.sp)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Icon(
            imageVector = if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.Warning,
            contentDescription = null,
            tint = if (granted) Color(0xFF34D399) else Color(0xFFFBBF24),
            modifier = Modifier.size(22.dp)
        )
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

private fun isAccessibilityEnabled(context: Context): Boolean = runCatching {
    val expected = ComponentName(context, IslandOverlayService::class.java).flattenToString()
    val enabled = Settings.Secure.getString(
        context.contentResolver,
        Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
    ) ?: return@runCatching false
    val splitter = TextUtils.SimpleStringSplitter(':')
    splitter.setString(enabled)
    while (splitter.hasNext()) {
        if (splitter.next().equals(expected, ignoreCase = true)) return@runCatching true
    }
    false
}.getOrDefault(false)

private fun isNotificationListenerEnabled(context: Context): Boolean = runCatching {
    val expected = ComponentName(context, IslandNotificationService::class.java).flattenToString()
    val flat = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners") ?: return@runCatching false
    flat.split(':').any { it.equals(expected, ignoreCase = true) }
}.getOrDefault(false)

private fun isIgnoringBatteryOptimizations(context: Context): Boolean = runCatching {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) true
    else (context.getSystemService(Context.POWER_SERVICE) as? PowerManager)
        ?.isIgnoringBatteryOptimizations(context.packageName) == true
}.getOrDefault(false)
