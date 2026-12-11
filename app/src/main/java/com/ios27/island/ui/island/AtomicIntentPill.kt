package com.ios27.island.ui.island

import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ios27.island.data.AtomicIntentKind
import com.ios27.island.data.IslandMode
import com.ios27.island.data.IslandStateBus
import com.ios27.island.data.LiveActivityItem

@Composable
fun AtomicIntentCompactContent(item: LiveActivityItem.AtomicIntent) {
    val tint = when (item.kind) {
        AtomicIntentKind.TICKET -> Color(0xFF77C8FF)
        AtomicIntentKind.DELIVERY -> Color(0xFFFFC66E)
        AtomicIntentKind.CALENDAR -> Color(0xFFB9A0FF)
        AtomicIntentKind.SPORTS -> Color(0xFF69D99B)
    }
    Row(Modifier.fillMaxSize().padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
        Text(when (item.kind) { AtomicIntentKind.TICKET -> "TKT"; AtomicIntentKind.DELIVERY -> "PIN"; AtomicIntentKind.CALENDAR -> "EVENT"; AtomicIntentKind.SPORTS -> "LIVE" }, color = tint, fontSize = 8.sp, fontWeight = FontWeight.Bold)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
            Text(item.title, color = Color.White, fontSize = if (item.kind == AtomicIntentKind.SPORTS) 9.sp else 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(item.detail, color = Color(0xFFBEC7D0), fontSize = 8.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (item.sideText.isNotBlank()) Text(item.sideText, color = tint, fontSize = 8.sp, maxLines = 1)
        if (item.kind == AtomicIntentKind.CALENDAR) TextButton(onClick = {
            IslandStateBus.removePersistentActivity(item.id)
            Handler(Looper.getMainLooper()).postDelayed({
                IslandStateBus.putPersistentActivity(item.copy(updatedAtMillis = android.os.SystemClock.elapsedRealtime()))
                if (IslandStateBus.state.value.mode == IslandMode.IDLE) IslandStateBus.setMode(IslandMode.COMPACT, userInitiated = false)
            }, 5 * 60_000L)
        }) { Text("Snooze 5m", color = tint, fontSize = 8.sp, maxLines = 1) }
    }
}
