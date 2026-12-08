package com.ios27.island.social

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.weight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/** Settings + live event surface for social sync; it does not keep a socket alive when the host UI backgrounds. */
@Composable
fun SocialSyncIslandUi(accent: Color, modifier: Modifier = Modifier) {
    val manager = remember { IslandSyncSocketManager() }
    val connection by manager.connection.collectAsState()
    var endpoint by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var roomCode by remember { mutableStateOf("") }
    var status by remember { mutableStateOf("Configure a secure wss:// relay URL") }
    var pulseText by remember { mutableStateOf("") }
    var lastPulse by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()

    DisposableEffect(manager) {
        val job = scope.launch {
            manager.events.collect { event ->
                if (event.type == "FRIEND_PULSE") lastPulse = event.payload.optString("text", "Friend pulse")
            }
        }
        onDispose { job.cancel(); manager.close() }
    }

    Card(
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)),
        colors = CardDefaults.cardColors(containerColor = Color(0xD9121619)),
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Text("Island Social Sync", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text(
                when (connection) {
                    SyncConnectionState.Connected -> "Connected"
                    SyncConnectionState.Connecting -> "Connecting…"
                    SyncConnectionState.Disconnected -> status
                    is SyncConnectionState.Failed -> (connection as SyncConnectionState.Failed).message
                },
                color = if (connection == SyncConnectionState.Connected) accent else Color(0xFFADB6C2), fontSize = 12.sp
            )
            OutlinedTextField(endpoint, { endpoint = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Relay URL (wss://…)") })
            OutlinedTextField(displayName, { displayName = it.take(48) }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Display name") })
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    runCatching { manager.connect(endpoint, displayName) }
                        .onSuccess { status = "Room creation requested" }
                        .onFailure { status = it.message ?: "Could not connect" }
                }) { Text("Create room") }
                TextButton(onClick = { manager.disconnect(); status = "Disconnected" }) { Text("Disconnect") }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(roomCode, { roomCode = it.filter(Char::isDigit).take(6) }, modifier = Modifier.weight(1f), singleLine = true, label = { Text("6-digit room") })
                Button(onClick = {
                    runCatching {
                        if (endpoint.isNotBlank()) manager.connect(endpoint, displayName)
                        manager.joinRoom(roomCode, displayName)
                    }.onSuccess { status = "Joining room…" }.onFailure { status = it.message ?: "Invalid room" }
                }) { Text("Join") }
            }
            if (lastPulse.isNotBlank()) {
                Text("Friend: $lastPulse", color = Color.White, fontWeight = FontWeight.Medium)
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("Coming!", "5 mins", "Can't talk").forEach { reply ->
                        TextButton(onClick = { runCatching { manager.sendFriendPulse(reply, haptic = true) } }) { Text(reply, color = accent, fontSize = 11.sp) }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(pulseText, { pulseText = it.take(240) }, modifier = Modifier.weight(1f), singleLine = true, label = { Text("Send a pulse") })
                Button(onClick = {
                    runCatching { manager.sendFriendPulse(pulseText) }
                        .onSuccess { pulseText = "" }
                        .onFailure { status = it.message ?: "Not connected to a room" }
                }, enabled = pulseText.isNotBlank() && connection == SyncConnectionState.Connected) { Text("Send") }
            }
        }
    }
}
