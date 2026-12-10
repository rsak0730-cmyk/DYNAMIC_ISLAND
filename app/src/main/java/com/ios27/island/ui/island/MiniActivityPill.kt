package com.ios27.island.ui.island

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.ios27.island.data.IslandStateBus
import com.ios27.island.data.LiveActivityItem

@Composable
internal fun MiniActivityPill(
    item: LiveActivityItem,
    accent: Color,
    onClick: () -> Unit
) {
    var horizontalDrag by remember(item.id) { mutableFloatStateOf(0f) }
    Box(
        modifier = Modifier
            .size(31.dp)
            .border(1.dp, accent.copy(alpha = 0.82f), CircleShape)
            .background(Color(0xF2080A10), CircleShape)
            .clickable(onClick = onClick)
            .pointerInput(item.id) {
                detectDragGestures(
                    onDragStart = { horizontalDrag = 0f },
                    onDragEnd = {
                        if (horizontalDrag < -18.dp.toPx()) IslandStateBus.tuckMiniPill(item.id)
                        horizontalDrag = 0f
                    },
                    onDragCancel = { horizontalDrag = 0f },
                    onDrag = { change, amount ->
                        horizontalDrag += amount.x
                        change.consume()
                    }
                )
            },
        contentAlignment = Alignment.Center
    ) {
        SecondaryBubbleIcon(item = item, accent = accent)
    }
}
