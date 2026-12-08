package com.ios27.island.widgets

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

/** Local-only quick utilities: dice, coin flip, focus timer, and a subtitle text strip. */
@Composable
fun IslandLocalUtilities(accent: Color, modifier: Modifier = Modifier) {
    var timerSeconds by remember { mutableStateOf(0) }
    var timerRunning by remember { mutableStateOf(false) }
    var coinHeads by remember { mutableStateOf<Boolean?>(null) }
    var diceValue by remember { mutableStateOf<Int?>(null) }
    var subtitle by remember { mutableStateOf("") }

    LaunchedEffect(timerRunning, timerSeconds) {
        while (timerRunning && timerSeconds > 0) {
            delay(1_000)
            timerSeconds = (timerSeconds - 1).coerceAtLeast(0)
            if (timerSeconds == 0) timerRunning = false
        }
    }

    Card(
        modifier = modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)),
        colors = CardDefaults.cardColors(containerColor = Color(0xD9121619)),
        shape = RoundedCornerShape(24.dp)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("Local Quick Tools", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text("Offline utilities · no account or network required", color = Color(0xFFAFB8C3), fontSize = 12.sp)

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = { diceValue = (1..6).random() }) {
                    Text(diceValue?.let { "🎲 $it" } ?: "Roll die")
                }
                Button(onClick = { coinHeads = listOf(true, false).random() }) {
                    Text(coinHeads?.let { if (it) "Heads" else "Tails" } ?: "Flip coin")
                }
            }

            Text("Pomodoro focus timer", color = Color.White, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                listOf(5, 15, 25).forEach { minutes ->
                    FilterChip(
                        selected = timerRunning && timerSeconds == minutes * 60,
                        onClick = {
                            timerSeconds = minutes * 60
                            timerRunning = true
                        },
                        label = { Text("${minutes}m") }
                    )
                }
                if (timerSeconds > 0) {
                    Text("%02d:%02d".format(timerSeconds / 60, timerSeconds % 60), color = accent)
                }
            }
            if (timerRunning) Button(onClick = { timerRunning = false }) { Text("Pause timer") }

            Text("Subtitle strip · type or paste text", color = Color.White, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(
                value = subtitle,
                onValueChange = { subtitle = it.take(240) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Subtitle text") }
            )
            Text(subtitle.ifBlank { "Waiting for subtitle text" }, color = Color(0xFFE8EDF3), fontSize = 14.sp)
            Text(
                "Local text display only; live speech recognition and translation are not connected.",
                color = Color(0xFF8994A2),
                fontSize = 10.sp
            )
        }
    }
}
