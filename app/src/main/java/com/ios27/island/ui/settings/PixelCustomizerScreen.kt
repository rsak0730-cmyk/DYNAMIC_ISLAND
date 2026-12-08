package com.ios27.island.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ios27.island.pixel.PixelAnimationKind
import com.ios27.island.pixel.PixelDisplayMode
import com.ios27.island.pixel.PixelGridCanvas
import com.ios27.island.pixel.PixelThemeConfig
import com.ios27.island.pixel.PixelThemeRepository
import com.ios27.island.ui.GlassCard
import kotlinx.coroutines.launch

@Composable
fun PixelCustomizerScreen(accent: Color) {
    val context = LocalContext.current.applicationContext
    val repository = remember(context) { PixelThemeRepository(context) }
    val config by repository.config.collectAsState(initial = PixelThemeConfig())
    val scope = rememberCoroutineScope()

    GlassCard(title = "Pixel Matrix", icon = Icons.Rounded.GridView, accent = accent) {
        Text("Choose how the live pill uses its dot-matrix layer.", color = Color(0xFFA7AFBA), fontSize = 12.sp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            PixelDisplayMode.entries.forEach { mode ->
                FilterChip(
                    selected = config.displayMode == mode,
                    onClick = { scope.launch { repository.setDisplayMode(mode) } },
                    label = { Text(mode.label, fontSize = 10.sp) }
                )
            }
        }

        val previewShape = RoundedCornerShape(26.dp)
        Box(
            Modifier.fillMaxWidth().height(58.dp)
                .clip(previewShape)
                .background(Color.Black)
                .border(1.dp, Color.White.copy(alpha = 0.22f), previewShape),
            contentAlignment = Alignment.Center
        ) {
            PixelGridCanvas(
                modifier = Modifier.fillMaxSize().clip(previewShape),
                color = accent,
                cellSize = config.cellSizeDp.dp,
                gap = config.cellGapDp.dp,
                mode = config.animation,
                columns = 38,
                rows = 8
            )
            Text("12:34:56", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        }

        Text("Pixel cell size · ${config.cellSizeDp} dp", color = Color(0xFFC4CAD2), fontSize = 12.sp)
        Slider(
            value = config.cellSizeDp.toFloat(),
            onValueChange = { value -> scope.launch { repository.setCellSize(value.toInt()) } },
            valueRange = 2f..4f,
            steps = 1
        )
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) {
                Text("Activity-adaptive animation", color = Color(0xFFE6EAF0), fontSize = 13.sp, fontWeight = FontWeight.Medium)
                Text("Use charge, audio, and drag state to select the effect.", color = Color(0xFFA7AFBA), fontSize = 11.sp)
            }
            Switch(checked = config.autoAdaptive, onCheckedChange = { value -> scope.launch { repository.setAutoAdaptive(value) } })
        }

        if (!config.autoAdaptive) {
            Text("Animation", color = Color(0xFFC4CAD2), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                PixelAnimationKind.entries.chunked(4).flatten().forEach { animation ->
                    FilterChip(
                        selected = config.animation == animation,
                        onClick = { scope.launch { repository.setAnimation(animation) } },
                        label = { Text(animation.label, fontSize = 10.sp) }
                    )
                }
            }
        }
    }
}
