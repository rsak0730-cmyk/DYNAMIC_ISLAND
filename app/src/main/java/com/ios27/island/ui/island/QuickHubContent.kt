package com.ios27.island.ui.island

import android.content.Intent
import android.net.Uri
import android.provider.MediaStore
import android.app.SearchManager
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ios27.island.data.ChargingPhase
import com.ios27.island.data.DeviceTelemetry
import com.ios27.island.data.IslandGestureAction
import com.ios27.island.data.IslandStateBus
import com.ios27.island.data.LiveActivityItem
import com.ios27.island.stash.IslandStashRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

private enum class QuickHubTab(val label: String) { HUB("Hub"), STASH("Stash"), CALC("Calc"), PAY("Pay") }

@Composable
internal fun QuickHubContent(
    telemetry: DeviceTelemetry,
    accent: Color,
    onClose: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    val repository = remember(context) { IslandStashRepository.get(context) }
    val stashItems by repository.items.collectAsState(initial = emptyList())
    var tab by remember { mutableStateOf(QuickHubTab.HUB) }
    var focusEndsAt by remember { mutableLongStateOf(0L) }
    var focusNow by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var expression by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<String?>(null) }
    var upiId by remember { mutableStateOf(context.getSharedPreferences("island_quick_hub", 0).getString("upi_id", "").orEmpty()) }

    LaunchedEffect(focusEndsAt) {
        while (focusEndsAt > 0L && System.currentTimeMillis() < focusEndsAt) {
            focusNow = System.currentTimeMillis()
            delay(1_000L)
        }
        if (focusEndsAt > 0L) {
            focusEndsAt = 0L
            focusNow = System.currentTimeMillis()
        }
    }

    Column(
        modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            QuickHubTab.entries.forEach { choice ->
                val selected = tab == choice
                Box(
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(50))
                        .background(if (selected) accent.copy(alpha = 0.32f) else Color.White.copy(alpha = 0.07f))
                        .clickable { tab = choice }.padding(vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    androidx.compose.material3.Text(choice.label, color = Color.White, fontSize = 10.sp, fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium)
                }
            }
            androidx.compose.material3.Text("×", modifier = Modifier.clickable(onClick = onClose).padding(horizontal = 3.dp), color = Color.White.copy(alpha = 0.75f), fontSize = 16.sp)
        }

        when (tab) {
            QuickHubTab.HUB -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.material3.Text("${telemetry.batteryPercent}% battery", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    if (telemetry.isCharging) androidx.compose.material3.Text(
                        if (telemetry.chargingPhase == ChargingPhase.FULL) "FULL" else "CHARGING",
                        color = Color(0xFF34D399), fontSize = 9.sp, fontWeight = FontWeight.Bold
                    )
                    if (focusEndsAt > focusNow) {
                        val remaining = focusEndsAt - focusNow
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(progress = { (remaining / 1_500_000f).coerceIn(0f, 1f) }, modifier = Modifier.size(18.dp), color = accent, strokeWidth = 2.dp)
                            Spacer(Modifier.width(4.dp))
                            androidx.compose.material3.Text("${remaining / 60_000}:${((remaining / 1_000) % 60).toString().padStart(2, '0')}", color = Color.White, fontSize = 10.sp)
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    HubAction("Top ↑", accent) { IslandStateBus.onExecuteGesture?.invoke(IslandGestureAction.SCROLL_FEED_TOP) }
                    HubAction(if (focusEndsAt > focusNow) "Stop focus" else "Focus 25m", accent) {
                        focusEndsAt = if (focusEndsAt > focusNow) 0L else System.currentTimeMillis() + 25 * 60_000L
                    }
                    HubAction("ID Track", accent) {
                        val track = IslandStateBus.state.value.activities.filterIsInstance<LiveActivityItem.Media>().firstOrNull()
                        if (track != null) scope.launch { repository.stashText("${track.title} — ${track.artist}") }
                        else runCatching {
                            context.startActivity(Intent(MediaStore.INTENT_ACTION_MEDIA_PLAY_FROM_SEARCH).apply {
                                putExtra(SearchManager.QUERY, "music")
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            })
                        }
                    }
                    HubAction("Pay", accent) { tab = QuickHubTab.PAY }
                    HubAction("App", accent) { IslandStateBus.onExecuteGesture?.invoke(IslandGestureAction.OPEN_APP) }
                }
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    HubAction(if (IslandStateBus.state.value.isTorchOn) "Torch off" else "Torch", accent) { IslandStateBus.onExecuteGesture?.invoke(IslandGestureAction.TOGGLE_FLASHLIGHT) }
                    HubAction("Shot", accent) { IslandStateBus.onExecuteGesture?.invoke(IslandGestureAction.TAKE_SCREENSHOT) }
                    HubAction("Lock", accent) { IslandStateBus.onExecuteGesture?.invoke(IslandGestureAction.LOCK_SCREEN) }
                }
            }
            QuickHubTab.STASH -> {
                if (stashItems.isEmpty()) {
                    androidx.compose.material3.Text("Share text or files to Island Stash; up to six items are kept temporarily.", color = Color.White.copy(alpha = 0.72f), fontSize = 10.sp)
                } else {
                    stashItems.takeLast(3).forEach { item ->
                        Row(Modifier.fillMaxWidth().clickable {
                            item.text?.let { clipboard.setText(AnnotatedString(it)) }
                        }, verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.Text(item.displayName, color = Color.White, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                            androidx.compose.material3.Text(if (item.text != null) "Copy" else item.kind.name, color = accent, fontSize = 9.sp)
                        }
                    }
                }
            }
            QuickHubTab.CALC -> {
                BasicTextField(
                    value = result ?: expression,
                    onValueChange = { expression = it; result = null },
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.08f)).padding(7.dp)
                )
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    listOf("7", "8", "9", "+", "4", "5", "6", "-", "1", "2", "3", "*", "0", ".", "/", "=").forEach { key ->
                        HubAction(key, accent) {
                            if (key == "=") {
                                result = evaluateSimpleExpression(expression)
                            } else {
                                expression += key
                                result = null
                            }
                        }
                    }
                    HubAction("Copy", accent) {
                        result?.let { clipboard.setText(AnnotatedString(it)) }
                    }
                }
            }
            QuickHubTab.PAY -> {
                androidx.compose.material3.Text("Saved UPI ID", color = Color.White.copy(alpha = 0.72f), fontSize = 10.sp)
                BasicTextField(
                    value = upiId,
                    onValueChange = {
                        upiId = it
                        context.getSharedPreferences("island_quick_hub", 0).edit().putString("upi_id", it).apply()
                    },
                    singleLine = true,
                    textStyle = androidx.compose.ui.text.TextStyle(color = Color.White, fontSize = 12.sp),
                    modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.08f)).padding(7.dp)
                )
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    HubAction("Copy ID", accent) { if (upiId.isNotBlank()) clipboard.setText(AnnotatedString(upiId)) }
                    HubAction("UPI scanner", accent) {
                        runCatching {
                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("upi://pay?pa=${Uri.encode(upiId)}")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HubAction(label: String, accent: Color, onClick: () -> Unit) {
    Box(
        Modifier.clip(RoundedCornerShape(50)).background(accent.copy(alpha = 0.18f))
            .clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 5.dp),
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.material3.Text(label, color = Color.White, fontSize = 9.sp, maxLines = 1)
    }
}

private fun evaluateSimpleExpression(input: String): String? {
    val match = Regex("^\\s*(-?\\d+(?:\\.\\d+)?)\\s*([+*/-])\\s*(-?\\d+(?:\\.\\d+)?)\\s*$").matchEntire(input) ?: return null
    val left = match.groupValues[1].toDoubleOrNull() ?: return null
    val right = match.groupValues[3].toDoubleOrNull() ?: return null
    val answer = when (match.groupValues[2]) {
        "+" -> left + right
        "-" -> left - right
        "*" -> left * right
        "/" -> if (right == 0.0) return null else left / right
        else -> return null
    }
    return String.format(Locale.US, "%.6f", answer).trimEnd('0').trimEnd('.')
}
