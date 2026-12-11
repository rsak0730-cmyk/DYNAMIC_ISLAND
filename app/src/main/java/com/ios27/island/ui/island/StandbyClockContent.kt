package com.ios27.island.ui.island

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ios27.island.data.IslandUiState
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun StandbyClockContent(state: IslandUiState) {
    var now by remember { mutableStateOf(LocalTime.now()) }
    val formatter = remember { DateTimeFormatter.ofPattern("HH:mm", Locale.getDefault()) }
    LaunchedEffect(Unit) { while (true) { now = LocalTime.now(); kotlinx.coroutines.delay(1_000L) } }
    Row(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(now.format(formatter), color = Color(0xFFE4F0F0), fontSize = 19.sp, fontWeight = FontWeight.Light)
        Text("CHG  ${state.batteryPercent}%", color = Color(0xFF80DDB1), fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}
