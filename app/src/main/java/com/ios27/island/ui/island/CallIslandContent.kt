package com.ios27.island.ui.island

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ios27.island.data.LiveActivityItem
import kotlinx.coroutines.delay

@Composable
fun CallIslandContent(item: LiveActivityItem.NotificationBanner, compact: Boolean, onAction: (Int) -> Unit) {
    var now by remember(item.id) { mutableLongStateOf(android.os.SystemClock.elapsedRealtime()) }
    LaunchedEffect(item.id, item.callOngoing) {
        while (item.callOngoing) { now = android.os.SystemClock.elapsedRealtime(); delay(1000) }
    }
    val seconds = if (item.callStartedAtElapsed > 0L) ((now - item.callStartedAtElapsed) / 1000L).coerceAtLeast(0L) else 0L
    val timer = "%02d:%02d".format(seconds / 60, seconds % 60)
    if (compact) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Call, null, tint = Color(0xFF34D399), modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(7.dp))
            Text(item.title, Modifier.weight(1f), color = Color.White, fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (item.callOngoing) {
                Text(timer, color = Color(0xFF86EFAC), fontSize = 11.sp, fontWeight = FontWeight.Bold)
            } else Text("Incoming", color = Color(0xFF86EFAC), fontSize = 10.sp, maxLines = 1)
        }
    } else {
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(item.title, color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (item.callOngoing) timer else item.message, color = Color(0xFF86EFAC), fontSize = 14.sp,
                maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (item.callOngoing) {
                    listOf("Speaker" to Icons.Rounded.VolumeUp, "Mute" to Icons.Rounded.MicOff, "End Call" to Icons.Rounded.CallEnd)
                        .forEach { (label, icon) ->
                            val index = item.actionLabels.indexOfFirst { it.contains(label, true) }
                            if (index >= 0) PillButton(label, if (label == "End Call") Color(0xFFEF4444) else Color(0xFF155E4A),
                                modifier = Modifier.weight(1f), icon = icon) { onAction(index) }
                        }
                } else {
                    val decline = item.actionLabels.indexOfFirst { it.contains("decline", true) || it.contains("reject", true) }
                    val accept = item.actionLabels.indexOfFirst { it.contains("answer", true) || it.contains("accept", true) }
                    if (decline >= 0) PillButton("Decline", Color(0xFFEF4444), Modifier.weight(1f), Icons.Rounded.CallEnd) { onAction(decline) }
                    if (accept >= 0) PillButton("Accept", Color(0xFF22C55E), Modifier.weight(1f), Icons.Rounded.Call) { onAction(accept) }
                }
            }
        }
    }
}
