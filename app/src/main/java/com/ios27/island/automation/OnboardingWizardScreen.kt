package com.ios27.island.automation

import android.app.AppOpsManager
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

private data class AccessStep(val title: String, val granted: Boolean, val action: () -> Unit)

@Composable
fun OnboardingWizardScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current
    val refresh = remember { mutableStateListOf(0) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) refresh.add(1) }
        lifecycle.lifecycle.addObserver(observer)
        onDispose { lifecycle.lifecycle.removeObserver(observer) }
    }
    val refreshCount = refresh.size
    val steps = remember(context, refreshCount) { accessSteps(context) }
    Card(modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Color(0xD9121619))) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Launcher & access setup", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text("Each permission is optional until its feature is used. Android will ask you to grant access in system settings.", color = Color(0xFFADB7C3), fontSize = 12.sp)
            steps.forEach { step ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(step.title, color = if (step.granted) Color(0xFF86EFAC) else Color(0xFFFBBF24), modifier = Modifier.weight(1f), fontSize = 13.sp)
                    if (!step.granted) Button(onClick = step.action) { Text("Open") }
                    else Text("Ready", color = Color(0xFF86EFAC), fontSize = 12.sp)
                }
            }
        }
    }
}

private fun accessSteps(context: Context): List<AccessStep> {
    val home = if (Build.VERSION.SDK_INT >= 29) {
        context.getSystemService(RoleManager::class.java).isRoleHeld(RoleManager.ROLE_HOME)
    } else false
    val accessibility = runCatching {
        val enabled = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES).orEmpty()
        enabled.split(':').any { it.contains(context.packageName, ignoreCase = true) }
    }.getOrDefault(false)
    val notifications = runCatching {
        val enabled = Settings.Secure.getString(context.contentResolver, "enabled_notification_listeners").orEmpty()
        enabled.split(':').any { it.contains(context.packageName, ignoreCase = true) }
    }.getOrDefault(false)
    val usage = runCatching {
        val ops = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val mode = if (Build.VERSION.SDK_INT >= 29) {
            ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), context.packageName)
        } else {
            @Suppress("DEPRECATION")
            ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, android.os.Process.myUid(), context.packageName)
        }
        mode == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)
    val overlay = Settings.canDrawOverlays(context)
    val shizukuInstalled = runCatching { context.packageManager.getPackageInfo("moe.shizuku.privileged.api", 0) }.isSuccess
    return listOf(
        AccessStep("Default home app", home, { if (Build.VERSION.SDK_INT >= 29) context.startActivity(context.getSystemService(RoleManager::class.java).createRequestRoleIntent(RoleManager.ROLE_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) else open(context, Settings.ACTION_HOME_SETTINGS) }),
        AccessStep("Draw over other apps", overlay, { open(context, Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")) }),
        AccessStep("Accessibility service", accessibility, { open(context, Settings.ACTION_ACCESSIBILITY_SETTINGS) }),
        AccessStep("Notification listener", notifications, { open(context, Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }),
        AccessStep("Usage access", usage, { open(context, Settings.ACTION_USAGE_ACCESS_SETTINGS) }),
        AccessStep(if (shizukuInstalled) "Shizuku installed · authorization not yet checked" else "Shizuku app not installed", false, { openPackage(context, "moe.shizuku.privileged.api") })
    )
}

private fun open(context: Context, action: String, data: Uri? = null) {
    runCatching { context.startActivity(Intent(action).apply { if (data != null) this.data = data; addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }) }
}
private fun openPackage(context: Context, packageName: String) {
    runCatching { context.startActivity(context.packageManager.getLaunchIntentForPackage(packageName)?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) ?: Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

@Composable
fun AutomationControlsScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val snapshot by AutomationEngineService.state.collectAsState()
    val preferences = remember(context) { context.getSharedPreferences(AutomationEngineService.PREFS, Context.MODE_PRIVATE) }
    var studySsid by remember { mutableStateOf(preferences.getString(AutomationEngineService.KEY_STUDY_SSID, "") ?: "") }
    var homeSsid by remember { mutableStateOf(preferences.getString(AutomationEngineService.KEY_HOME_SSID, "") ?: "") }
    Card(modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), colors = CardDefaults.cardColors(containerColor = Color(0xD9121619))) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Context automation", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text("Profile: ${snapshot.profile} · Wi-Fi: ${snapshot.ssid ?: "not available"} · Lux: ${snapshot.lux?.let { "%.1f".format(it) } ?: "—"}", color = Color(0xFFB8C2CF), fontSize = 12.sp)
            Text(if (snapshot.nightFilter) "Night dimmer condition active (<5 lux, night hours)" else "Night dimmer inactive", color = if (snapshot.nightFilter) Color(0xFFFBBF24) else Color(0xFF9AA5B1), fontSize = 12.sp)
            OutlinedTextField(studySsid, { studySsid = it.take(64) }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Study Wi-Fi SSID") })
            OutlinedTextField(homeSsid, { homeSsid = it.take(64) }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Home Wi-Fi SSID") })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    AutomationEngineService.saveWifiProfiles(context, studySsid, homeSsid)
                    val intent = Intent(context, AutomationEngineService::class.java)
                    if (Build.VERSION.SDK_INT >= 26) context.startForegroundService(intent) else context.startService(intent)
                }) { Text("Save & enable") }
                Button(onClick = { context.stopService(Intent(context, AutomationEngineService::class.java)) }) { Text("Stop") }
            }
            Text("Android may redact Wi-Fi SSIDs without location permission and Location enabled. Shizuku-only refresh-rate/ADB actions are intentionally not run without an authorized Shizuku client.", color = Color(0xFF8994A2), fontSize = 10.sp)
        }
    }
}
