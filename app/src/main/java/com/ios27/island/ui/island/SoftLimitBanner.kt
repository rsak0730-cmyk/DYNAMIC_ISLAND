package com.ios27.island.ui.island

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ios27.island.data.IslandStateBus

@Composable
fun SoftLimitBanner(packageName: String) {
    Column(Modifier.fillMaxSize().padding(8.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Time's Up — Take a Breath", color = Color(0xFFE6D4FF), fontSize = 13.sp, fontWeight = FontWeight.Bold)
        Text(packageName.substringAfterLast('.'), color = Color(0xFFADB7C1), fontSize = 9.sp)
        Row(horizontalArrangement = Arrangement.Center) {
            TextButton(onClick = { IslandStateBus.onCloseLimitedApp?.invoke() }) { Text("Close App", color = Color(0xFFFFA6A6), fontSize = 9.sp) }
            TextButton(onClick = { IslandStateBus.onContinueLimitedApp?.invoke(packageName) }) { Text("+5 More Minutes", color = Color(0xFF8BE8D9), fontSize = 9.sp) }
        }
    }
}
