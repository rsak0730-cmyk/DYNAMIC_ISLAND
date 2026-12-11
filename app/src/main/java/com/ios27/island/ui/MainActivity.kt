package com.ios27.island.ui

import android.Manifest
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.provider.Settings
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.animation.Crossfade
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ios27.island.data.CallActionKind
import com.ios27.island.data.ForegroundAppInfo
import com.ios27.island.data.AppPillBehavior
import com.ios27.island.data.AppDeepProfile
import com.ios27.island.data.AppPresentationMode
import com.ios27.island.data.AppNotifPolicy
import com.ios27.island.data.RendererMode
import com.ios27.island.data.IdleTransitionStyle
import com.ios27.island.data.MultiplexCategory
import com.ios27.island.data.AppPillRule
import com.ios27.island.data.IslandConfig
import com.ios27.island.data.IslandConfigStore
import com.ios27.island.data.IslandGestureAction
import com.ios27.island.data.IslandMode
import com.ios27.island.data.IslandStateBus
import com.ios27.island.data.IslandTheme
import com.ios27.island.data.LiveActivityItem
import com.ios27.island.data.NotificationAction
import com.ios27.island.data.TransientIslandAlert
import com.ios27.island.service.IslandNotificationService
import com.ios27.island.service.IslandOverlayService
import com.ios27.island.sound.IslandSoundEngine
import com.ios27.island.sound.VoiceMemoRecorder
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val AppBackground = Color(0xFF050507)
private val CardBackground = Color(0xFF111216)
private val Accent = Color(0xFF38BDF8)
private val MutedText = Color(0xFF94A3B8)
private fun Int.formatStepGoal(): String = String.format(Locale.ROOT, "%,d", this)
private fun previewAtomic(kind: com.ios27.island.data.AtomicIntentKind, detail: String, side: String) {
    IslandStateBus.putPersistentActivity(LiveActivityItem.AtomicIntent("preview:${kind.name}", "demo.preview", kind.name, detail, side, kind))
    IslandStateBus.setMode(IslandMode.COMPACT, userInitiated = false)
}

class MainActivity : ComponentActivity() {
    private var permissionRevision by mutableIntStateOf(0)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        IslandConfigStore.init(applicationContext)
        setContent {
            MaterialTheme(colorScheme = darkColorScheme(
                primary = Accent,
                onPrimary = Color(0xFF06251F),
                background = AppBackground,
                surface = CardBackground,
                onSurface = Color(0xFFE9EDF0),
                secondary = Color(0xFF8FC6FF)
            )) {
                IslandSettingsScreen(permissionRevision)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        permissionRevision += 1
    }
}

@Composable
private fun IslandSettingsScreen(permissionRevision: Int) {
    val context = LocalContext.current
    val config by IslandConfigStore.config.collectAsState()
    val state by IslandStateBus.state.collectAsState()
    var selectedTab by remember { mutableIntStateOf(0) }
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val activity = context as? ComponentActivity
        if (result[Manifest.permission.RECORD_AUDIO] == true && activity?.intent?.getBooleanExtra("request_audio_permission", false) == true) {
            activity.intent.removeExtra("request_audio_permission")
            VoiceMemoRecorder.start(context)
        }
    }
    LaunchedEffect(Unit) {
        if ((context as? ComponentActivity)?.intent?.getBooleanExtra("request_audio_permission", false) == true) {
            permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO))
        }
    }

    Scaffold(containerColor = AppBackground, bottomBar = {
        Row(Modifier.fillMaxWidth().background(Color(0xFF0B0C10)).padding(horizontal = 10.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            listOf("Studio", "Activities", "App Rules", "Audio & Backup").forEachIndexed { index, label ->
                Column(Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (selectedTab == index) Color(0xFF17232B) else Color.Transparent).clickable { selectedTab = index }.padding(vertical = 9.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(label, color = if (selectedTab == index) Accent else MutedText, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                }
            }
        }
    }) { insets ->
        Column(Modifier.fillMaxSize().padding(insets)) {
            Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 8.dp)) {
                Text("OLED CONTROL STUDIO", color = Color(0xFFF8FAFC), fontSize = 20.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                Text("Classic floating island · precise control", color = MutedText, fontSize = 11.sp)
                LivePreviewCard(config, state)
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(7.dp), modifier = Modifier.padding(top = 8.dp)) {
                    items(listOf("Idle", "Music", "Reels", "OTP", "Charging", "Call", "Share & Go")) { chip ->
                        Text(chip, Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0xFF17191F)).clickable {
                            when (chip) { "Idle" -> clearDemoItems(); "Music" -> triggerNotificationAndMusic(); "Reels" -> triggerDemoProgress(); "OTP" -> triggerDemoOtp(); "Charging" -> triggerDemoCharging(); "Call" -> triggerDemoCall(); else -> triggerDemoPocket() }
                        }.padding(horizontal = 11.dp, vertical = 7.dp), color = Color(0xFFE2E8F0), fontSize = 10.sp)
                    }
                }
            }
            androidx.compose.animation.Crossfade(targetState = selectedTab, label = "studio-tab") { page ->
                when (page) {
                    0 -> OverviewPage(config, state, onTab = { selectedTab = it })
                    1 -> FeaturesPage(config)
                    2 -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) { SectionCard("App Rules", "Per-app presentation, notification policy and usage limits") { RuleEditor(config) } }
                    else -> Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
                        SectionCard("Audio & Backup", "Sound previews, visual modes and device access") {
                            SettingSwitch("Master sound effects", config.soundEffectsEnabled) { v -> IslandConfigStore.update(context) { it.copy(soundEffectsEnabled = v) } }
                            SettingSwitch("Stealth Micro-Bar", config.stealthMicroBarEnabled) { v -> IslandConfigStore.update(context) { it.copy(stealthMicroBarEnabled = v) } }
                            SettingSwitch("Night Quiet Hours", config.quietHoursEnabled) { v -> IslandConfigStore.update(context) { it.copy(quietHoursEnabled = v) } }
                            FlowChips(listOf("Classic Smooth", "Dot-Matrix LED"), if (config.visualStyle == com.ios27.island.data.IslandVisualStyle.DOT_MATRIX) "Dot-Matrix LED" else "Classic Smooth") { value -> IslandConfigStore.update(context) { it.copy(visualStyle = if (value == "Dot-Matrix LED") com.ios27.island.data.IslandVisualStyle.DOT_MATRIX else com.ios27.island.data.IslandVisualStyle.CLASSIC) } }
                            TestAction("Play sound preview", Modifier.fillMaxWidth()) { IslandSoundEngine.playPreview(context) }
                            TestAction("Copy JSON preset", Modifier.fillMaxWidth()) {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Dynamic Island preset", IslandConfigStore.exportPreset()))
                            }
                            TestAction("Import JSON preset", Modifier.fillMaxWidth()) {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                IslandConfigStore.importPreset(context, clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty())
                            }
                            TextButton(onClick = { selectedTab = -1 }) { Text("Permissions and access") }
                        }
                        if (selectedTab == -1) PermissionsPage(permissionRevision, permissionLauncher)
                    }
                }
            }
        }
    }
}

@Composable
private fun OverviewPage(config: IslandConfig, state: com.ios27.island.data.IslandUiState, onTab: (Int) -> Unit) {
    val context = LocalContext.current
    var geometryOpen by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        LivePreviewCard(config, state)
        SectionCard("Precision geometry and motion", "Live-adjust the classic floating pill") {
            TextButton(onClick = { geometryOpen = !geometryOpen }) { Text(if (geometryOpen) "Hide controls" else "Open precision controls", color = Accent) }
            if (geometryOpen) {
                PrecisionSlider("Position X", config.offsetX, -300f..300f, "dp") { v -> IslandConfigStore.update(context) { it.copy(offsetX = v) } }
                PrecisionSlider("Position Y", config.offsetY, 0f..300f, "dp") { v -> IslandConfigStore.update(context) { it.copy(offsetY = v) } }
                PrecisionSlider("Idle width", config.idleWidth, 72f..360f, "dp") { v -> IslandConfigStore.update(context) { it.copy(idleWidth = v) } }
                PrecisionSlider("Idle height", config.idleHeight, 24f..100f, "dp") { v -> IslandConfigStore.update(context) { it.copy(idleHeight = v) } }
                PrecisionSlider("Spring damping", config.springDampingRatio, 0.15f..1.5f, "") { v -> IslandConfigStore.update(context) { it.copy(springDampingRatio = v) } }
                TextButton(onClick = { IslandConfigStore.reset(context) }) { Text("Reset geometry") }
            }
        }
        SectionCard("Live animation test studio", "Preview event flows without changing system media") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TestAction("Notif + Music", Modifier.weight(1f)) { triggerNotificationAndMusic() }
                    TestAction("Incoming call", Modifier.weight(1f)) { triggerDemoCall() }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TestAction("Progress", Modifier.weight(1f)) { triggerDemoProgress() }
                    TestAction("Timer", Modifier.weight(1f)) { triggerDemoTimer() }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TestAction("Plug In / Out", Modifier.weight(1f)) { triggerDemoCharging() }
                    TestAction("Bluetooth", Modifier.weight(1f)) { triggerDemoBluetooth() }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TestAction("Ringer mode", Modifier.weight(1f)) { triggerDemoRinger() }
                    TestAction("Foreground app", Modifier.weight(1f)) { triggerDemoForeground() }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TestAction("Open all-app drawer", Modifier.weight(1f)) {
                        IslandStateBus.onOpenLauncher?.invoke() ?: IslandStateBus.openQuickLauncher()
                    }
                    TestAction("Flashlight", Modifier.weight(1f)) { IslandStateBus.onToggleFlashlight?.invoke() }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TestAction("OTP Pill", Modifier.weight(1f)) { triggerDemoOtp() }
                    TestAction("Focus Mode", Modifier.weight(1f)) { IslandStateBus.startFocusLock(25) }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TestAction("Greeting Pulse", Modifier.weight(1f)) { IslandStateBus.showGreeting() }
                    TestAction("Share & Go Pocket", Modifier.weight(1f)) { triggerDemoPocket() }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TestAction("Sound preview", Modifier.weight(1f)) {
                        IslandSoundEngine.playPreview(context)
                    }
                    TestAction("Clear demo items", Modifier.weight(1f)) { clearDemoItems() }
                }
                Text("Demo media is added only when a real media session is not already active. Notifications remain separate from media state.", color = MutedText, fontSize = 11.sp)
            }
        }
        SectionCard("Quick setup", "Required access is controlled by Android settings") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { onTab(3) }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF19332F))) {
                    Icon(Icons.Rounded.CheckCircle, null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Review permissions")
                }
                OutlinedButton(onClick = { onTab(1) }) {
                    Icon(Icons.Rounded.Tune, null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Tune pill")
                }
            }
        }
    }
}

@Composable
private fun LivePreviewCard(config: IslandConfig, state: com.ios27.island.data.IslandUiState) {
    val context = LocalContext.current
    var previewTime by remember { mutableStateOf(LocalTime.now()) }
    val timeFormat = remember { DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault()) }
    LaunchedEffect(Unit) {
        while (true) {
            previewTime = LocalTime.now()
            kotlinx.coroutines.delay(1_000L - (System.currentTimeMillis() % 1_000L))
        }
    }
    val pillWidth = config.idleWidth.dp.coerceIn(72.dp, 320.dp)
    val pillHeight = config.idleHeight.dp.coerceIn(24.dp, 64.dp)
    SectionCard("Live pill preview", "Changes apply immediately to the accessibility overlay") {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.fillMaxWidth().height(100.dp).clip(RoundedCornerShape(18.dp)).background(Color(0xFF080A0D)),
                contentAlignment = Alignment.TopCenter
            ) {
                Row(
                    Modifier.padding(top = 20.dp).width(pillWidth).height(pillHeight)
                        .clip(RoundedCornerShape(config.cornerRadius.dp))
                        .background(previewSurface(config.theme))
                        .then(if (config.borderThicknessDp > 0f && config.borderOpacity > 0f) Modifier.border(config.borderThicknessDp.dp, Color.White.copy(alpha = config.borderOpacity), RoundedCornerShape(config.cornerRadius.dp)) else Modifier)
                        .graphicsLayer { clip = true },
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = when (state.mode) {
                            IslandMode.IDLE -> "${state.batteryPercent}%  ·  ${previewTime.format(timeFormat)}"
                            IslandMode.COMPACT -> state.activeMedia?.title ?: state.transientAlerts.lastOrNull()?.title ?: "Activity"
                            IslandMode.EXPANDED -> if (state.quickLauncherOpen) "All apps" else "Dynamic Island"
                        },
                        color = Color(0xFFE9EDF0), fontSize = 11.sp, fontWeight = FontWeight.SemiBold,
                        maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 10.dp)
                    )
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("X ${formatValue(config.offsetX)} dp  ·  Y ${formatValue(config.offsetY)} dp", color = MutedText, fontSize = 11.sp)
                Text("${config.idleWidth.toInt()} × ${config.idleHeight.toInt()} dp", color = MutedText, fontSize = 11.sp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TestAction("Reset all settings", Modifier.weight(1f)) { IslandConfigStore.reset(context) }
                TestAction("Show pill", Modifier.weight(1f)) { IslandConfigStore.update(context) { it.copy(enabled = true, showIdlePill = true) } }
            }
        }
    }
}

@Composable
private fun PrecisionPage(config: IslandConfig) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        LivePreviewCard(config, IslandStateBus.state.collectAsState().value)
        SectionCard("Position and capsule geometry", "Fine steps are exact dp adjustments; sliders remain continuous") {
            PrecisionSlider("Horizontal position X", config.offsetX, -300f..300f, "dp") { value ->
                IslandConfigStore.update(context) { it.copy(offsetX = value) }
            }
            PrecisionSlider("Vertical position Y", config.offsetY, 0f..300f, "dp") { value ->
                IslandConfigStore.update(context) { it.copy(offsetY = value) }
            }
            PrecisionSlider("Idle pill width", config.idleWidth, 72f..360f, "dp") { value ->
                IslandConfigStore.update(context) { it.copy(idleWidth = value) }
            }
            PrecisionSlider("Idle pill height", config.idleHeight, 24f..100f, "dp") { value ->
                IslandConfigStore.update(context) { it.copy(idleHeight = value) }
            }
            PrecisionSlider("Compact width", config.compactWidth, 140f..420f, "dp") { value ->
                IslandConfigStore.update(context) { it.copy(compactWidth = value) }
            }
            PrecisionSlider("Expanded width", config.expandedWidth, 240f..600f, "dp") { value ->
                IslandConfigStore.update(context) { it.copy(expandedWidth = value) }
            }
            PrecisionSlider("Expanded height", config.expandedHeight, 120f..600f, "dp") { value ->
                IslandConfigStore.update(context) { it.copy(expandedHeight = value) }
            }
            PrecisionSlider("Corner radius", config.cornerRadius, 8f..100f, "dp") { value ->
                IslandConfigStore.update(context) { it.copy(cornerRadius = value) }
            }
            PrecisionSlider("Split-bubble gap", config.splitBubbleGap, 0f..32f, "dp") { value ->
                IslandConfigStore.update(context) { it.copy(splitBubbleGap = value) }
            }
        }
        SectionCard("Spring physics", "Choose a preset, then adjust its exact parameters") {
            Text("Spring preset", color = MutedText, fontSize = 12.sp)
            FlowChips(com.ios27.island.data.SpringPhysicsPreset.entries.map { it.name.lowercase().replaceFirstChar { it.uppercase() } }, config.springPreset.name.lowercase().replaceFirstChar { it.uppercase() }) { label ->
                val preset = com.ios27.island.data.SpringPhysicsPreset.valueOf(label.uppercase())
                IslandConfigStore.update(context) {
                    it.copy(springPreset = preset, springDampingRatio = preset.dampingRatio, springStiffness = preset.stiffness)
                }
            }
            PrecisionSlider("Damping ratio", config.springDampingRatio, 0.15f..1.5f, "") { value ->
                IslandConfigStore.update(context) { it.copy(springPreset = com.ios27.island.data.SpringPhysicsPreset.CUSTOM, springDampingRatio = value) }
            }
            PrecisionSlider("Spring stiffness", config.springStiffness, 40f..1200f, "") { value ->
                IslandConfigStore.update(context) { it.copy(springPreset = com.ios27.island.data.SpringPhysicsPreset.CUSTOM, springStiffness = value) }
            }
        }
        SectionCard("Matte edge controls", "A thin, steady flat outline for visibility") {
            PrecisionSlider("Flat border thickness", config.borderThicknessDp, 0f..4f, "dp") { value ->
                IslandConfigStore.update(context) { it.copy(borderThicknessDp = value) }
            }
            PrecisionSlider("Flat border opacity", config.borderOpacity, 0f..1f, "%", displayMultiplier = 100f) { value ->
                IslandConfigStore.update(context) { it.copy(borderOpacity = value) }
            }
        }
        SectionCard("Matte theme", "OLED black, graphite, or midnight blue") {
            FlowChips(IslandTheme.entries.map { it.name.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() } }, config.theme.name.replace('_', ' ').lowercase().replaceFirstChar { it.uppercase() }) { label ->
                val theme = IslandTheme.valueOf(label.replace(' ', '_').uppercase())
                IslandConfigStore.update(context) { it.copy(theme = theme) }
            }
        }
        Button(onClick = { IslandConfigStore.reset(context) }, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1D3531))) {
            Text("One-tap Reset to Default · centered 114 × 32 dp")
        }
    }
}

@Composable
private fun PrecisionSlider(
    title: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    unit: String,
    displayMultiplier: Float = 1f,
    onChange: (Float) -> Unit
) {
    Column(Modifier.fillMaxWidth().padding(vertical = 7.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
            Text(title, color = Color(0xFFE4E8EB), fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text("${formatValue(value * displayMultiplier)} $unit", color = Accent, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"))
        }
        Slider(
            value = value.coerceIn(range.start, range.endInclusive),
            onValueChange = onChange,
            valueRange = range
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(-1f, -0.5f, 0.5f, 1f).forEach { delta ->
                OutlinedButton(
                    onClick = { onChange((value + delta).coerceIn(range.start, range.endInclusive)) },
                    modifier = Modifier.weight(1f).height(34.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 2.dp, vertical = 0.dp)
                ) { Text(if (delta < 0) "${delta}" else "+${delta}", fontSize = 10.sp, maxLines = 1) }
            }
        }
    }
}

@Composable
private fun FeaturesPage(config: IslandConfig) {
    val context = LocalContext.current
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionCard("Activity and event modules", "These switches control which sources the island presents") {
            SettingSwitch("Media player and seek controls", config.enableMediaModule) { enabled -> IslandConfigStore.update(context) { it.copy(enableMediaModule = enabled) } }
            SettingSwitch("Notification previews", config.enableNotificationsModule) { enabled -> IslandConfigStore.update(context) { it.copy(enableNotificationsModule = enabled) } }
            SettingSwitch("Call controls", config.enableCallModule) { enabled -> IslandConfigStore.update(context) { it.copy(enableCallModule = enabled) } }
            SettingSwitch("Battery / charging events", config.enableBatteryModule) { enabled -> IslandConfigStore.update(context) { it.copy(enableBatteryModule = enabled) } }
            SettingSwitch("Bluetooth events", config.enableBluetoothModule) { enabled -> IslandConfigStore.update(context) { it.copy(enableBluetoothModule = enabled) } }
            SettingSwitch("Ringer mode events", config.enableRingerModule) { enabled -> IslandConfigStore.update(context) { it.copy(enableRingerModule = enabled) } }
            SettingSwitch("Progress and timer activities", config.enableProgressActivities) { enabled -> IslandConfigStore.update(context) { it.copy(enableProgressActivities = enabled) } }
        }
        SectionCard("Pill behavior", "Visibility, app awareness, interaction, and timeout") {
            SettingSwitch("Keep idle pill visible", config.showIdlePill) { enabled -> IslandConfigStore.update(context) { it.copy(showIdlePill = enabled) } }
            SettingSwitch("Third-party foreground app indicator", config.enableForegroundAppIndicator) { enabled -> IslandConfigStore.update(context) { it.copy(enableForegroundAppIndicator = enabled) } }
            SettingSwitch("Auto-hide in landscape", config.autoHideInLandscape) { enabled -> IslandConfigStore.update(context) { it.copy(autoHideInLandscape = enabled) } }
            SettingSwitch("Auto-hide in banking / UPI apps", config.autoHideOnBankingApps) { enabled -> IslandConfigStore.update(context) { it.copy(autoHideOnBankingApps = enabled) } }
            SettingSwitch("Haptic feedback", config.enableHaptics) { enabled -> IslandConfigStore.update(context) { it.copy(enableHaptics = enabled) } }
            PrecisionSlider("Auto-collapse / normalization timer", config.autoCollapseSeconds, 0f..60f, "sec (0 = off)") { value ->
                IslandConfigStore.update(context) { it.copy(autoCollapseSeconds = value) }
            }
            GesturePicker("Single tap", config.singleTapAction) { action -> IslandConfigStore.update(context) { it.copy(singleTapAction = action) } }
            GesturePicker("Double tap", config.doubleTapAction) { action -> IslandConfigStore.update(context) { it.copy(doubleTapAction = action) } }
            GesturePicker("Long press", config.longPressAction) { action -> IslandConfigStore.update(context) { it.copy(longPressAction = action) } }
            GesturePicker("Swipe down", config.swipeDownAction) { action -> IslandConfigStore.update(context) { it.copy(swipeDownAction = action) } }
        }
        SectionCard("App Activity · Deep Controls", "Per-app foreground presentation and transient-window handling") {
            FlowChips(listOf("Crossfade", "Scale Pop", "Slide Vertical"), when (config.idleTransitionStyle) { IdleTransitionStyle.CROSSFADE -> "Crossfade"; IdleTransitionStyle.SCALE_POP -> "Scale Pop"; IdleTransitionStyle.SLIDE_VERTICAL -> "Slide Vertical" }) { value ->
                IslandConfigStore.update(context) { it.copy(idleTransitionStyle = when(value) { "Scale Pop" -> IdleTransitionStyle.SCALE_POP; "Slide Vertical" -> IdleTransitionStyle.SLIDE_VERTICAL; else -> IdleTransitionStyle.CROSSFADE }) }
            }
            SettingSwitch("Show Home indicator app", config.showHomeScreenIndicator) { v -> IslandConfigStore.update(context) { it.copy(showHomeScreenIndicator = v) } }
            SettingSwitch("Ignore transient keyboard/System UI overlays", config.ignoreTransientSystemOverlays) { v -> IslandConfigStore.update(context) { it.copy(ignoreTransientSystemOverlays = v) } }
            RuleEditor(config)
        }
        SectionCard("Media & Reels · Deep Controls", "Debounce rapid media-session changes and tune compact media") {
            PrecisionSlider("Reels swipe debounce", config.reelsDebounceMs.toFloat(), 200f..1500f, "ms") { v -> IslandConfigStore.update(context) { it.copy(reelsDebounceMs = v.toLong()) } }
            PrecisionSlider("Collapse after media pause", config.mediaCollapseAfterPauseSeconds, 0f..30f, "sec") { v -> IslandConfigStore.update(context) { it.copy(mediaCollapseAfterPauseSeconds = v) } }
            SettingSwitch("Compact artwork", config.showMediaArtworkInCompact) { v -> IslandConfigStore.update(context) { it.copy(showMediaArtworkInCompact = v) } }
            SettingSwitch("Compact media timestamp", config.showMediaTimestamp) { v -> IslandConfigStore.update(context) { it.copy(showMediaTimestamp = v) } }
        }
        SectionCard("Notifications & Privacy · Deep Controls", "Filter message previews and promote keywords") {
            SettingSwitch("Hide message body until expanded", config.privacyHideMessageBody) { v -> IslandConfigStore.update(context) { it.copy(privacyHideMessageBody = v) } }
            OutlinedTextField(config.blockedKeywordsCsv, { v -> IslandConfigStore.update(context) { it.copy(blockedKeywordsCsv = v) } }, Modifier.fillMaxWidth(), label = { Text("Blocked keywords · comma separated") })
            OutlinedTextField(config.priorityKeywordsCsv, { v -> IslandConfigStore.update(context) { it.copy(priorityKeywordsCsv = v) } }, Modifier.fillMaxWidth(), label = { Text("Priority keywords · comma separated") })
        }
        SectionCard("Multiplex Priority · Deep Controls", "Set queue capacity and swipe focus retention") {
            PrecisionSlider("Activity queue size", config.maxMultiplexQueueSize.toFloat(), 2f..10f, "items") { v -> IslandConfigStore.update(context) { it.copy(maxMultiplexQueueSize = v.toInt()) } }
            PrecisionSlider("Manual swipe lock", config.manualSwipeLockSeconds, 0f..60f, "sec") { v -> IslandConfigStore.update(context) { it.copy(manualSwipeLockSeconds = v) } }
            Text("Order: ${config.categoryPriorityOrder.joinToString(" → ") { it.name.replace('_', ' ') }}", color = MutedText, fontSize = 10.sp)
            FlowChips(MultiplexCategory.entries.map { it.name.replace('_', ' ') }, "Reorder categories") { label ->
                val category = MultiplexCategory.entries.first { it.name.replace('_', ' ') == label }
                IslandConfigStore.update(context) { cfg -> cfg.copy(categoryPriorityOrder = listOf(category) + cfg.categoryPriorityOrder.filterNot { it == category }) }
            }
        }
        SectionCard("Phase 6 · Multiplex and per-app rules", "Choose a visual language and behavior for any launchable app") {
            Text("Animation renderer", color = MutedText, fontSize = 12.sp)
            FlowChips(listOf("Classic Smooth", "Dot-Matrix LED"), if (config.visualStyle == com.ios27.island.data.IslandVisualStyle.CLASSIC) "Classic Smooth" else "Dot-Matrix LED") { label ->
                IslandConfigStore.update(context) { it.copy(visualStyle = if (label == "Classic Smooth") com.ios27.island.data.IslandVisualStyle.CLASSIC else com.ios27.island.data.IslandVisualStyle.DOT_MATRIX) }
            }
            RuleEditor(config)
        }
        SectionCard("Phase 7 · Micro utilities and context", "Individually toggle the new utility, sensor, focus, and sharing modules") {
            SettingSwitch("OTP extraction and copy pill", config.enableOtpPill) { enabled -> IslandConfigStore.update(context) { cfg -> cfg.copy(enableOtpPill = enabled) } }
            SettingSwitch("Sleep timer in expanded music card", config.enableSleepTimer) { enabled -> IslandConfigStore.update(context) { cfg -> cfg.copy(enableSleepTimer = enabled) } }
            SettingSwitch("Download / transfer progress", config.enableDownloadProgress) { enabled -> IslandConfigStore.update(context) { cfg -> cfg.copy(enableDownloadProgress = enabled) } }
            SettingSwitch("Headphone battery badge", config.enableBluetoothBattery) { enabled -> IslandConfigStore.update(context) { cfg -> cfg.copy(enableBluetoothBattery = enabled) } }
            SettingSwitch("Flip face-down mute (alert-only sensors)", config.enableFlipMute) { enabled -> IslandConfigStore.update(context) { cfg -> cfg.copy(enableFlipMute = enabled) } }
            SettingSwitch("Focus Lock", config.enableFocusLock) { enabled -> IslandConfigStore.update(context) { cfg -> cfg.copy(enableFocusLock = enabled) } }
            PrecisionSlider("Focus duration", config.focusDurationMinutes.toFloat(), 1f..180f, "min") { value -> IslandConfigStore.update(context) { cfg -> cfg.copy(focusDurationMinutes = value.toInt()) } }
            SettingSwitch("Low battery OLED mode", config.enableLowPowerPill) { enabled -> IslandConfigStore.update(context) { cfg -> cfg.copy(enableLowPowerPill = enabled) } }
            SettingSwitch("Daily unlock greeting", config.enableGreetingPulse) { enabled -> IslandConfigStore.update(context) { cfg -> cfg.copy(enableGreetingPulse = enabled) } }
            SettingSwitch("Share & Go Pocket Shelf", config.enableShareAndGo) { enabled -> IslandConfigStore.update(context) { cfg -> cfg.copy(enableShareAndGo = enabled) } }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Dynamic Island preset", IslandConfigStore.exportPreset()))
                }, modifier = Modifier.weight(1f)) { Text("Copy Preset JSON", fontSize = 11.sp) }
                OutlinedButton(onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    val pasted = clipboard.primaryClip?.getItemAt(0)?.coerceToText(context)?.toString().orEmpty()
                    IslandConfigStore.importPreset(context, pasted)
                }, modifier = Modifier.weight(1f)) { Text("Import Preset JSON", fontSize = 11.sp) }
            }
        }
        SectionCard("Phase 8 · Smart Automations", "OLED stealth mode, connectivity, screen-time and charging controls") {
            SettingSwitch("Stealth 26 × 5 dp idle micro-bar", config.stealthMicroBarEnabled) { v -> IslandConfigStore.update(context) { it.copy(stealthMicroBarEnabled = v) } }
            SettingSwitch("Live network download speed", config.showNetworkSpeed) { v -> IslandConfigStore.update(context) { it.copy(showNetworkSpeed = v) } }
            PrecisionSlider("Social / Reels nudge threshold", config.screenTimeNudgeMinutes.toFloat(), 5f..240f, "min") { v -> IslandConfigStore.update(context) { it.copy(screenTimeNudgeMinutes = v.toInt()) } }
            SettingSwitch("Quiet hours / bedtime dim", config.quietHoursEnabled) { v -> IslandConfigStore.update(context) { it.copy(quietHoursEnabled = v) } }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedTextField(config.quietHoursStart, { v -> IslandConfigStore.update(context) { it.copy(quietHoursStart = v) } }, Modifier.weight(1f), label = { Text("Quiet start HH:mm") }, singleLine = true)
                OutlinedTextField(config.quietHoursEnd, { v -> IslandConfigStore.update(context) { it.copy(quietHoursEnd = v) } }, Modifier.weight(1f), label = { Text("Quiet end HH:mm") }, singleLine = true)
            }
            SettingSwitch("Pocket / proximity touch shield", config.pocketTouchShieldEnabled) { v -> IslandConfigStore.update(context) { it.copy(pocketTouchShieldEnabled = v) } }
            Text("Charging target guard", color = MutedText, fontSize = 12.sp)
            FlowChips(listOf("Off", "80%", "85%", "90%"), if (config.chargingTargetPercent == 0) "Off" else "${config.chargingTargetPercent}%") { v ->
                IslandConfigStore.update(context) { it.copy(chargingTargetPercent = v.removeSuffix("%").toIntOrNull() ?: 0) }
            }
            SettingSwitch("Voice Memo quick launcher", config.voiceMemoEnabled) { v -> IslandConfigStore.update(context) { it.copy(voiceMemoEnabled = v) } }
            SettingSwitch("Clipboard QR generator", config.qrGeneratorEnabled) { v -> IslandConfigStore.update(context) { it.copy(qrGeneratorEnabled = v) } }
        }
        SectionCard("Phase 9 · OriginOS & Live Activity Controls", "Action pills, hardware tiles, step pace, StandBy clock and ambient adaptation") {
            SettingSwitch("Atomic Intent Pills & live scoreboard", config.atomicIntentPillsEnabled) { v -> IslandConfigStore.update(context) { it.copy(atomicIntentPillsEnabled = v) } }
            SettingSwitch("Four-tile hardware control strip", config.hardwareTilesEnabled) { v -> IslandConfigStore.update(context) { it.copy(hardwareTilesEnabled = v) } }
            SettingSwitch("Daily step pace monitor (low-power sensor)", config.stepCounterEnabled) { v -> IslandConfigStore.update(context) { it.copy(stepCounterEnabled = v) } }
            Text("Daily milestone goal", color = MutedText, fontSize = 12.sp)
            FlowChips(listOf("2,500", "5,000", "10,000"), "${config.dailyStepGoal.formatStepGoal()}") { label ->
                IslandConfigStore.update(context) { it.copy(dailyStepGoal = label.replace(",", "").toInt()) }
            }
            SettingSwitch("Docked StandBy Clock while charging", config.dockedStandbyClockEnabled) { v -> IslandConfigStore.update(context) { it.copy(dockedStandbyClockEnabled = v) } }
            SettingSwitch("Quick Share / Nearby radar", config.quickNearbyShareEnabled) { v -> IslandConfigStore.update(context) { it.copy(quickNearbyShareEnabled = v) } }
            SettingSwitch("Torch strength dimmer on supported devices", config.torchStrengthEnabled) { v -> IslandConfigStore.update(context) { it.copy(torchStrengthEnabled = v) } }
            SettingSwitch("Temporary drag-to-side and 10s recenter", config.temporaryDragToSideEnabled) { v -> IslandConfigStore.update(context) { it.copy(temporaryDragToSideEnabled = v) } }
            SettingSwitch("Ambient light auto-contrast", config.ambientAutoContrastEnabled) { v -> IslandConfigStore.update(context) { it.copy(ambientAutoContrastEnabled = v) } }
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TestAction("Ticket", Modifier.weight(1f)) { previewAtomic(com.ios27.island.data.AtomicIntentKind.TICKET, "Coach B2 • Seat 41", "19:30") }
                TestAction("Delivery", Modifier.weight(1f)) { previewAtomic(com.ios27.island.data.AtomicIntentKind.DELIVERY, "PIN 4821 • 3 min", "3 min") }
                TestAction("Score", Modifier.weight(1f)) { previewAtomic(com.ios27.island.data.AtomicIntentKind.SPORTS, "India 175/6 · Australia 171/9", "18 overs") }
                TestAction("Steps", Modifier.weight(1f)) { IslandStateBus.updateStepPace(5_000, true) }
            }
        }
        SectionCard("iOS 27 Sound Studio", "Preview procedural 44.1 kHz PCM UI tones; no audio focus is requested") {
            val effects = com.ios27.island.sound.IslandSoundEngine.Effect.entries
            effects.chunked(3).forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                row.forEach { effect -> TestAction(effect.name.replace('_', ' ').take(15), Modifier.weight(1f)) { com.ios27.island.sound.IslandSoundEngine.playPreviewEffect(context, effect) } }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            } }
        }
        SectionCard("Sound effects", "Subtle UI-only tones; no audio focus is requested") {
            SettingSwitch("Master sound effects", config.soundEffectsEnabled) { enabled -> IslandConfigStore.update(context) { it.copy(soundEffectsEnabled = enabled) } }
            SettingSwitch("Pill open / close", config.soundOnOpenClose) { enabled -> IslandConfigStore.update(context) { it.copy(soundOnOpenClose = enabled) } }
            SettingSwitch("Notifications", config.soundOnNotifications) { enabled -> IslandConfigStore.update(context) { it.copy(soundOnNotifications = enabled) } }
            SettingSwitch("Charging connect / disconnect", config.soundOnCharging) { enabled -> IslandConfigStore.update(context) { it.copy(soundOnCharging = enabled) } }
            SettingSwitch("System events and gestures", config.soundOnSystemEvents) { enabled -> IslandConfigStore.update(context) { it.copy(soundOnSystemEvents = enabled) } }
        }
    }
}

@Composable
private fun RuleEditor(config: IslandConfig) {
    val context = LocalContext.current
    var query by remember { mutableStateOf("") }
    var selectedApp by remember { mutableStateOf<Pair<String, String>?>(null) }
    val apps = remember(context) {
        context.packageManager.getInstalledApplications(0).mapNotNull { info ->
            val launch = context.packageManager.getLaunchIntentForPackage(info.packageName) ?: return@mapNotNull null
            val label = context.packageManager.getApplicationLabel(info).toString()
            info.packageName to label
        }.distinctBy { it.first }.sortedBy { it.second.lowercase(Locale.ROOT) }
    }
    OutlinedTextField(query, { query = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Search installed launchable apps") }, singleLine = true)
    apps.filter { it.second.contains(query, true) || it.first.contains(query, true) }.forEach { (pkg, label) ->
        val rule = config.appPillRules.firstOrNull { it.packageName == pkg }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = Color.White, fontSize = 11.sp, modifier = Modifier.weight(1f).clickable { selectedApp = pkg to label }, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (config.appDeepProfiles.any { it.packageName == pkg }) Text("DEEP RULE", color = Accent, fontSize = 8.sp)
            TextButton(onClick = { selectedApp = pkg to label }) { Text("Edit", color = Accent, fontSize = 9.sp) }
            TextButton(onClick = {
                val behaviors = AppPillBehavior.entries
                val next = behaviors[(behaviors.indexOf(rule?.behavior ?: AppPillBehavior.DEFAULT) + 1) % behaviors.size]
                IslandConfigStore.update(context) { cfg -> cfg.copy(appPillRules = (cfg.appPillRules.filterNot { it.packageName == pkg } + AppPillRule(pkg, next))) }
            }) { Text(rule?.behavior?.name?.replace('_', ' ') ?: "DEFAULT · Add", fontSize = 9.sp, color = Accent) }
            TextButton(onClick = {
                val nextColor = if (rule?.accentColor == null) 0xFF71DEC5L else null
                val nextRule = AppPillRule(pkg, rule?.behavior ?: AppPillBehavior.DEFAULT, nextColor)
                IslandConfigStore.update(context) { cfg -> cfg.copy(appPillRules = cfg.appPillRules.filterNot { it.packageName == pkg } + nextRule) }
            }) { Text(if (rule?.accentColor == null) "Accent +" else "Accent active", fontSize = 8.sp, color = Accent) }
        }
    }
    selectedApp?.let { (pkg, label) ->
        val existing = config.appDeepProfiles.firstOrNull { it.packageName == pkg } ?: AppDeepProfile(pkg)
        fun save(profile: AppDeepProfile?) {
            IslandConfigStore.update(context) { cfg -> cfg.copy(appDeepProfiles = cfg.appDeepProfiles.filterNot { it.packageName == pkg } + listOfNotNull(profile)) }
        }
        AlertDialog(
            onDismissRequest = { selectedApp = null },
            title = { Text("Deep Activity · $label") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Presentation", color = MutedText)
                    FlowChips(listOf("Normal Icon", "Icon + Name", "Icon + Live Timer", "Micro Dot", "Force Equalizer", "Hidden"), existing.presentationMode.name) { value ->
                        val mode = when(value) { "Icon + Name" -> AppPresentationMode.ICON_WITH_NAME; "Icon + Live Timer" -> AppPresentationMode.ICON_WITH_SESSION_TIMER; "Micro Dot" -> AppPresentationMode.MICRO_DOT_4DP; "Force Equalizer" -> AppPresentationMode.FORCE_EQUALIZER; "Hidden" -> AppPresentationMode.COMPLETELY_HIDDEN; else -> AppPresentationMode.NORMAL_ICON }; save(existing.copy(presentationMode = mode))
                    }
                    Text("Notification policy", color = MutedText)
                    FlowChips(listOf("Normal", "Silent Pill Only", "Immediate Expand", "Block"), existing.notificationPolicy.name) { value ->
                        save(existing.copy(notificationPolicy = when(value) { "Silent Pill Only" -> AppNotifPolicy.SILENT_PILL_ONLY; "Immediate Expand" -> AppNotifPolicy.IMMEDIATE_EXPAND; "Block" -> AppNotifPolicy.BLOCK_FROM_ISLAND; else -> AppNotifPolicy.NORMAL }))
                    }
                    Text("Priority ${existing.priorityWeight}", color = MutedText); Slider(value = existing.priorityWeight.toFloat(), onValueChange = { save(existing.copy(priorityWeight = it.toInt())) }, valueRange = 10f..100f)
                    Text("Collapse: ${if (existing.customCollapseSeconds < 0f) "Global" else "${existing.customCollapseSeconds.toInt()}s"}", color = MutedText)
                    Slider(value = existing.customCollapseSeconds.coerceAtLeast(0f), onValueChange = { save(existing.copy(customCollapseSeconds = it)) }, valueRange = 0f..30f)
                    TextButton(onClick = { save(existing.copy(customCollapseSeconds = -1f)) }) { Text("Use Global Default") }
                    Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { listOf(0xFF70DCC7L, 0xFF6AA8FFL, 0xFFFFB86BL, 0xFFE77D9CL).forEach { color -> OutlinedButton(onClick = { save(existing.copy(customAccentHex = color)) }) { Text("●", color = Color(color)) } } }
                    TextButton(onClick = { save(existing.copy(customAccentHex = null)) }) { Text("Clear accent override") }
                    FlowChips(listOf("Global", "Classic Smooth", "Dot-Matrix LED"), existing.rendererOverride?.name ?: "Global") { v -> save(existing.copy(rendererOverride = when(v) { "Classic Smooth" -> RendererMode.SMOOTH; "Dot-Matrix LED" -> RendererMode.DOT_MATRIX; else -> null })) }
                    Text("Daily app limit: ${if (existing.dailyLimitMinutes == 0) "Unlimited" else "${existing.dailyLimitMinutes} min"}", color = MutedText)
                    Slider(value = existing.dailyLimitMinutes.coerceAtLeast(15).toFloat(), onValueChange = { save(existing.copy(dailyLimitMinutes = it.toInt().let { minutes -> if (existing.dailyLimitMinutes == 0 && minutes == 15) 0 else minutes.coerceIn(15, 180) })) }, valueRange = 15f..180f)
                    TextButton(onClick = { save(existing.copy(dailyLimitMinutes = 0)) }) { Text("Unlimited daily use") }
                    SettingSwitch("Mute Island sounds in this app", existing.suppressSoundEffects) { save(existing.copy(suppressSoundEffects = it)) }
                    TextButton(onClick = { save(null); selectedApp = null }) { Text("Reset app rule", color = Color(0xFFFF9999)) }
                }
            },
            confirmButton = { TextButton(onClick = { selectedApp = null }) { Text("Done") } }
        )
    }
}

@Composable
private fun PermissionsPage(permissionRevision: Int, permissionLauncher: androidx.activity.compose.ManagedActivityResultLauncher<Array<String>, Map<String, Boolean>>) {
    val context = LocalContext.current
    val cameraGranted = context.checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    val bluetoothGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || context.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
    val accessibilityEnabled = remember(context, permissionRevision) { isAccessibilityEnabled(context) }
    val notificationAccess = remember(context, permissionRevision) { isNotificationListenerEnabled(context) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        SectionCard("Permission status", "Android requires explicit access for overlay and system event services") {
            PermissionRow("Accessibility overlay", accessibilityEnabled, "Required to display the island over other apps") {
                openSystemSettings(context, Settings.ACTION_ACCESSIBILITY_SETTINGS)
            }
            PermissionRow("Notification and media access", notificationAccess, "Reads notification events and active media sessions") {
                openSystemSettings(context, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
            }
            PermissionRow(
                "Camera / flashlight access",
                cameraGranted,
                "Required for the CameraManager torch toggle and synchronization",
                onClick = if (!cameraGranted) ({ permissionLauncher.launch(arrayOf(Manifest.permission.CAMERA)) }) else null
            )
            if (Build.VERSION.SDK_INT >= 29) PermissionRow(
                "Step counter activity recognition",
                context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) == PackageManager.PERMISSION_GRANTED,
                "Used only while the step counter is enabled and screen is on",
                onClick = if (context.checkSelfPermission(Manifest.permission.ACTIVITY_RECOGNITION) != PackageManager.PERMISSION_GRANTED) ({ permissionLauncher.launch(arrayOf(Manifest.permission.ACTIVITY_RECOGNITION)) }) else null
            )
            PermissionRow(
                "Voice Memo microphone",
                context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED,
                "Requested only when you start a recording",
                onClick = if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) ({ permissionLauncher.launch(arrayOf(Manifest.permission.RECORD_AUDIO)) }) else null
            )
            PermissionRow(
                "Nearby devices / Bluetooth",
                bluetoothGranted,
                "Required to read Bluetooth device names on Android 12+",
                onClick = if (!bluetoothGranted && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) ({ permissionLauncher.launch(arrayOf(Manifest.permission.BLUETOOTH_CONNECT)) }) else null
            )
            PermissionRow("Launchable apps visibility", true, "The app drawer queries all launchable activities and sorts app names A–Z")
        }
        SectionCard("About access", "No root access is used") {
            Text("The accessibility service creates a TYPE_ACCESSIBILITY_OVERLAY window. Notification access is separate and can be revoked at any time in Android Settings.", color = MutedText, fontSize = 12.sp)
            TextButton(onClick = {
                val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
                runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            }) { Text("Open app settings") }
        }
    }
}

@Composable
private fun PermissionRow(title: String, granted: Boolean, detail: String, onClick: (() -> Unit)? = null) {
    val rowModifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color(0xFF181D22))
        .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
        .padding(12.dp)
    Row(rowModifier, verticalAlignment = Alignment.CenterVertically) {
        Icon(
            if (granted) Icons.Rounded.CheckCircle else Icons.Rounded.Settings,
            contentDescription = null,
            tint = if (granted) Color(0xFF66D4A3) else Color(0xFFE6B86A),
            modifier = Modifier.size(22.dp)
        )
        Column(Modifier.weight(1f).padding(start = 10.dp, end = 8.dp)) {
            Text(title, color = Color.White, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            Text(detail, color = MutedText, fontSize = 10.sp)
        }
        Text(if (granted) "On" else "Set up", color = if (granted) Color(0xFF66D4A3) else Color(0xFFE6B86A), fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun SettingSwitch(title: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = Color(0xFFE3E7EA), fontSize = 12.sp, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun GesturePicker(title: String, value: IslandGestureAction, onSelect: (IslandGestureAction) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        OutlinedButton(onClick = { expanded = true }, modifier = Modifier.fillMaxWidth()) {
            Text("$title: ${value.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }}", maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            IslandGestureAction.entries.forEach { action ->
                DropdownMenuItem(
                    text = { Text(action.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }) },
                    onClick = { onSelect(action); expanded = false }
                )
            }
        }
    }
}

@Composable
private fun FlowChips(options: List<String>, selected: String, onSelected: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        options.chunked(3).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                row.forEach { option ->
                    val active = option == selected
                    TextButton(
                        onClick = { onSelected(option) },
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (active) Color(0xFF1A3933) else Color(0xFF191E23))
                    ) { Text(option, color = if (active) Accent else Color(0xFFCBD2D8), fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun SectionCard(title: String, subtitle: String, content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth().border(1.dp, Color(0xFF1F222A), RoundedCornerShape(20.dp)),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = CardBackground)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
            if (subtitle.isNotBlank()) Text(subtitle, color = MutedText, fontSize = 11.sp)
            content()
        }
    }
}

@Composable
private fun TestAction(label: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, modifier = modifier.height(44.dp), shape = RoundedCornerShape(12.dp)) {
        Text(label, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun previewSurface(theme: IslandTheme): Color = when (theme) {
    IslandTheme.OLED -> Color(0xFF030405)
    IslandTheme.GRAPHITE -> Color(0xFF121519)
    IslandTheme.MIDNIGHT_BLUE -> Color(0xFF0A1018)
}

private fun formatValue(value: Float): String = String.format(Locale.US, "%.1f", value).removeSuffix(".0")

private fun triggerNotificationAndMusic() {
    val state = IslandStateBus.state.value
    if (state.activeMedia == null) {
        IslandStateBus.putPersistentActivity(
            LiveActivityItem.Media(
                id = "demo:media",
                packageName = "com.ios27.island.demo.media",
                title = "Demo Track",
                artist = "Dynamic Island Preview",
                appLabel = "Demo Player",
                durationMillis = 210_000L,
                positionMillis = 48_000L,
                isPlaying = true,
                canSeek = true
            )
        )
    }
    IslandStateBus.addNotification(
        TransientIslandAlert(
            id = "demo:notification",
            packageName = "com.ios27.island.demo",
            title = "New message",
            message = "Your music session is still active.",
            appLabel = "Island Preview",
            expiresAtMillis = SystemClock.elapsedRealtime() + 25_000L
        )
    )
    IslandStateBus.setMode(IslandMode.COMPACT, userInitiated = false)
}

private fun triggerDemoCall() {
    IslandStateBus.putPersistentActivity(
        LiveActivityItem.Call(
            id = "demo:call",
            packageName = "com.ios27.island.demo.call",
            title = "Incoming call preview",
            detail = "Test call controls",
            isOngoing = false,
            actions = listOf(
                NotificationAction("Decline", null, CallActionKind.DECLINE),
                NotificationAction("Answer", null, CallActionKind.ACCEPT)
            ),
            notificationKey = "demo:call"
        )
    )
    IslandStateBus.setMode(IslandMode.COMPACT, userInitiated = false)
}

private fun triggerDemoProgress() {
    IslandStateBus.putPersistentActivity(
        LiveActivityItem.Progress(
            id = "demo:progress",
            packageName = "com.ios27.island.demo",
            title = "File transfer",
            detail = "42 of 100 MB",
            progress = 0.42f
        )
    )
    IslandStateBus.setMode(IslandMode.COMPACT, userInitiated = false)
}

private fun triggerDemoTimer() {
    val duration = 90_000L
    IslandStateBus.putPersistentActivity(
        LiveActivityItem.Countdown(
            id = "demo:timer",
            title = "Tea timer",
            durationMillis = duration,
            remainingMillis = duration,
            endsAtElapsedMillis = SystemClock.elapsedRealtime() + duration
        )
    )
    IslandStateBus.setMode(IslandMode.COMPACT, userInitiated = false)
}

private fun triggerDemoCharging() {
    val current = IslandStateBus.state.value
    val plugged = !current.isCharging
    IslandStateBus.setBattery(if (plugged) 81 else 80, plugged, if (plugged) 1 else 0)
    IslandStateBus.addNotification(
        TransientIslandAlert(
            id = "demo:charging",
            packageName = "com.ios27.island.demo",
            title = if (plugged) "Charging" else "Charger disconnected",
            message = "Battery ${if (plugged) 81 else 80}%",
            appLabel = "Battery",
            expiresAtMillis = SystemClock.elapsedRealtime() + 10_000L
        )
    )
}

private fun triggerDemoBluetooth() {
    val connect = !IslandStateBus.state.value.bluetoothConnected
    IslandStateBus.setBluetooth(connect, if (connect) "Galaxy Buds preview" else null)
    IslandStateBus.addNotification(
        TransientIslandAlert(
            id = "demo:bluetooth",
            packageName = "com.ios27.island.demo",
            title = if (connect) "Bluetooth connected" else "Bluetooth disconnected",
            message = if (connect) "Galaxy Buds preview" else "Device disconnected",
            appLabel = "Bluetooth",
            expiresAtMillis = SystemClock.elapsedRealtime() + 10_000L
        )
    )
}

private fun triggerDemoRinger() {
    val next = when (IslandStateBus.state.value.ringerMode) {
        android.media.AudioManager.RINGER_MODE_NORMAL -> android.media.AudioManager.RINGER_MODE_VIBRATE
        android.media.AudioManager.RINGER_MODE_VIBRATE -> android.media.AudioManager.RINGER_MODE_SILENT
        else -> android.media.AudioManager.RINGER_MODE_NORMAL
    }
    IslandStateBus.setRingerMode(next)
    val label = when (next) {
        android.media.AudioManager.RINGER_MODE_SILENT -> "Silent mode"
        android.media.AudioManager.RINGER_MODE_VIBRATE -> "Vibrate mode"
        else -> "Ring mode"
    }
    IslandStateBus.addNotification(
        TransientIslandAlert("demo:ringer", "com.ios27.island.demo", label, "Preview only", "Sound profile", expiresAtMillis = SystemClock.elapsedRealtime() + 10_000L)
    )
}

private fun triggerDemoOtp() {
    IslandStateBus.putPersistentActivity(LiveActivityItem.VerificationCode("demo:otp", "com.ios27.island.demo", code = "482913", expiresAtMillis = SystemClock.elapsedRealtime() + 12_000L))
    IslandStateBus.setMode(IslandMode.COMPACT, userInitiated = false)
}

private fun triggerDemoPocket() {
    IslandStateBus.addPocketItem(LiveActivityItem.PocketItem("demo:pocket", title = "Pocket Shelf link", mimeType = "text/plain", text = "https://example.com", expiresAtMillis = SystemClock.elapsedRealtime() + 300_000L))
    IslandStateBus.setMode(IslandMode.COMPACT, userInitiated = false)
}

private fun triggerDemoForeground() {
    IslandStateBus.updateForegroundApp(ForegroundAppInfo("com.ios27.island.demo", "Demo foreground app", isHome = false))
}

private fun clearDemoItems() {
    val state = IslandStateBus.state.value
    state.persistentActivities.filter { it.id.startsWith("demo:") }.forEach { IslandStateBus.removePersistentActivity(it.id) }
    state.transientAlerts.filter { it.id.startsWith("demo:") }.forEach { IslandStateBus.removeNotification(it.id) }
    IslandStateBus.setMode(if (IslandStateBus.state.value.persistentActivities.isEmpty()) IslandMode.IDLE else IslandMode.COMPACT, userInitiated = false)
}

private fun isAccessibilityEnabled(context: Context): Boolean {
    val component = ComponentName(context, IslandOverlayService::class.java).flattenToString()
    val enabled = runCatching { Settings.Secure.getInt(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0) == 1 }.getOrDefault(false)
    val services = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
    return enabled && services.split(':').any { it.equals(component, ignoreCase = true) }
}

private fun isNotificationListenerEnabled(context: Context): Boolean {
    val component = ComponentName(context, IslandNotificationService::class.java)
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        return runCatching { manager?.isNotificationListenerAccessGranted(component) == true }.getOrDefault(false)
    }
    val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
    return enabled.split(':').any { it.equals(component.flattenToString(), ignoreCase = true) }
}

private fun openSystemSettings(context: Context, action: String) {
    runCatching { context.startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}
