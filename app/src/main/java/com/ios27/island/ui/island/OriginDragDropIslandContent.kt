package com.ios27.island.ui.island

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AttachFile
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ios27.island.stash.StashedItem
import java.io.File

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun OriginDragDropIslandContent(
    items: List<StashedItem>,
    expanded: Boolean,
    onExpandToggle: () -> Unit,
    onStartDrag: (String) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color = Color(0xFF38BDF8)
) {
    var selectedId by remember { mutableStateOf(items.lastOrNull()?.id) }
    val context = LocalContext.current
    LaunchedEffect(items) { if (items.none { it.id == selectedId }) selectedId = items.lastOrNull()?.id }
    val selected = items.firstOrNull { it.id == selectedId }

    if (!expanded) {
        Row(
            modifier = modifier.fillMaxSize().clip(CircleShape)
                .combinedClickable(onClick = onExpandToggle, onLongClick = { selected?.let { onStartDrag(it.id) } })
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            selected?.let { StashThumbnail(it, accent, Modifier.size(34.dp)) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                Text("ISLAND STASH · ${items.size}", color = accent, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(selected?.displayName ?: "Saved items", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.Rounded.AttachFile, contentDescription = "Open stash", tint = Color.White.copy(alpha = 0.9f), modifier = Modifier.size(18.dp))
        }
    } else {
        Column(modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text("ISLAND STASH · ${items.size}/6", color = accent, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Icon(Icons.Rounded.Close, contentDescription = "Collapse stash", tint = Color.White.copy(alpha = 0.8f), modifier = Modifier.size(18.dp).clickable(onClick = onExpandToggle))
            }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                items.forEach { item ->
                    Column(
                        modifier = Modifier.width(72.dp).clip(RoundedCornerShape(12.dp))
                            .background(if (item.id == selectedId) accent.copy(alpha = 0.24f) else Color.White.copy(alpha = 0.07f))
                            .combinedClickable(onClick = { selectedId = item.id }, onLongClick = { onStartDrag(item.id) })
                            .padding(6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        StashThumbnail(item, accent, Modifier.size(34.dp))
                        Text(item.displayName, color = Color.White, fontSize = 9.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                selected?.let { item ->
                    Row(Modifier.clip(CircleShape).background(accent.copy(alpha = 0.22f)).clickable {
                        val intent = Intent(Intent.ACTION_SEND).apply {
                            type = item.mimeType
                            if (item.contentUri != null) {
                                putExtra(Intent.EXTRA_STREAM, Uri.parse(item.contentUri))
                                clipData = android.content.ClipData.newUri(context.contentResolver, item.displayName, Uri.parse(item.contentUri))
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            } else putExtra(Intent.EXTRA_TEXT, item.text.orEmpty())
                        }
                        runCatching { context.startActivity(Intent.createChooser(intent, "Share stash item").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                    }.padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Share, null, tint = accent, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(4.dp)); Text("Share", color = Color.White, fontSize = 10.sp)
                    }
                }
                Row(Modifier.clip(CircleShape).background(Color(0x33EF4444)).clickable(onClick = onClearAll).padding(horizontal = 10.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.DeleteSweep, null, tint = Color(0xFFFF8B8B), modifier = Modifier.size(14.dp)); Spacer(Modifier.width(4.dp)); Text("Clear all", color = Color.White, fontSize = 10.sp)
                }
            }
        }
    }
}

@Composable
private fun StashThumbnail(item: StashedItem, accent: Color, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(11.dp)
    Box(modifier.clip(shape).background(Color.White.copy(alpha = 0.11f)), contentAlignment = Alignment.Center) {
        if (item.thumbnail != null) Image(item.thumbnail.asImageBitmap(), contentDescription = item.displayName, modifier = Modifier.fillMaxSize().clip(shape))
        else Text(when (item.kind.name) { "IMAGE" -> "IMG"; "VIDEO" -> "VID"; "DOCUMENT" -> "PDF"; "APK" -> "APK"; "LINK" -> "URL"; else -> "TXT" }, color = Color.White, fontSize = 9.sp, fontWeight = FontWeight.Bold)
        Canvas(Modifier.fillMaxSize().padding(1.dp)) {
            drawArc(color = Color.White.copy(alpha = 0.18f), startAngle = -90f, sweepAngle = 360f, useCenter = false, style = Stroke(width = 1.5.dp.toPx(), cap = StrokeCap.Round))
            drawArc(color = accent, startAngle = -90f, sweepAngle = item.remainingFraction() * 360f, useCenter = false, style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round))
        }
    }
}
