package com.ios27.island.ui.island

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import com.ios27.island.data.QuickAppShortcut
import kotlin.math.abs

@Composable
fun AppIconPillComponent(
    foregroundApp: QuickAppShortcut?,
    recentApps: List<QuickAppShortcut>,
    dominantColorHex: Long,
    pitchDegrees: Float,
    rollDegrees: Float,
    cameraActive: Boolean,
    microphoneActive: Boolean,
    downloadActive: Boolean,
    audioActive: Boolean,
    onLaunchApp: (String) -> Unit
) {
    if (foregroundApp?.icon == null) return
    var selectedPackage by remember { mutableStateOf(foregroundApp.packageName) }
    var dragDistance by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(foregroundApp.packageName) { selectedPackage = foregroundApp.packageName }
    val apps = remember(foregroundApp, recentApps) {
        (listOf(foregroundApp) + recentApps).distinctBy { it.packageName }.take(4)
    }
    val selectedIndex = apps.indexOfFirst { it.packageName == selectedPackage }.let { if (it < 0) 0 else it }
    val selected = apps.getOrNull(selectedIndex) ?: foregroundApp
    val shape = RoundedCornerShape(7.dp)
    val halo = Color(dominantColorHex)

    Box(
        modifier = Modifier
            .size(21.dp)
            .shadow(4.dp, shape, ambientColor = halo.copy(alpha = 0.52f), spotColor = halo.copy(alpha = 0.58f))
            .clip(shape)
            .background(halo.copy(alpha = 0.16f))
            .graphicsLayer {
                rotationX = (-pitchDegrees * 0.22f).coerceIn(-8f, 8f)
                rotationY = (rollDegrees * 0.22f).coerceIn(-8f, 8f)
                cameraDistance = 18f * density
            }
            .pointerInput(apps, selectedPackage) {
                detectHorizontalDragGestures(
                    onDragStart = { dragDistance = 0f },
                    onDragEnd = {
                        if (abs(dragDistance) > 18f && apps.size > 1) {
                            val delta = if (dragDistance < 0f) 1 else -1
                            val next = (selectedIndex + delta).mod(apps.size)
                            selectedPackage = apps[next].packageName
                        }
                        dragDistance = 0f
                    },
                    onHorizontalDrag = { change, amount ->
                        dragDistance += amount
                        change.consume()
                    }
                )
            }
            .clickable { onLaunchApp(selected.packageName) },
        contentAlignment = Alignment.Center
    ) {
        AnimatedContent(
            targetState = selected,
            transitionSpec = {
                (fadeIn(tween(140)) + scaleIn(initialScale = 0.72f, animationSpec = spring(dampingRatio = 0.5f, stiffness = 380f)))
                    .togetherWith(fadeOut(tween(110)) + scaleOut(targetScale = 0.72f))
            },
            label = "foregroundIconDropTrail"
        ) { app ->
            app.icon?.let {
                Image(
                    bitmap = it.asImageBitmap(),
                    contentDescription = app.label,
                    modifier = Modifier.fillMaxSize().clip(shape),
                    contentScale = ContentScale.Crop
                )
            }
        }

        val badgeColor = when {
            cameraActive -> Color(0xFF22C55E)
            microphoneActive -> Color(0xFFF97316)
            else -> Color.Transparent
        }
        when {
            cameraActive || microphoneActive -> PulsingSensorDot(badgeColor)
            downloadActive -> DownloadArcBadge()
            audioActive -> EqualizerBadge(halo)
        }
    }
}

@Composable
private fun BoxScope.PulsingSensorDot(color: Color) {
    val pulse = rememberInfiniteTransition(label = "sensorDotPulse")
    val alpha by pulse.animateFloat(
        initialValue = 0.55f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(500), RepeatMode.Reverse),
        label = "sensorDotAlpha"
    )
    Box(
        Modifier.align(Alignment.BottomEnd).offset(1.dp, 1.dp).size(7.dp)
            .shadow(3.dp, CircleShape, ambientColor = color, spotColor = color)
            .clip(CircleShape).background(color.copy(alpha = alpha))
    )
}

@Composable
private fun BoxScope.DownloadArcBadge() {
    val transition = rememberInfiniteTransition(label = "downloadBadge")
    val angle by transition.animateFloat(
        0f, 360f, infiniteRepeatable(tween(700, easing = LinearEasing)), label = "downloadArc"
    )
    Canvas(Modifier.align(Alignment.BottomEnd).offset(2.dp, 2.dp).size(8.dp)) {
        drawArc(Color(0xFF38BDF8), angle, 245f, false, style = Stroke(width = 1.7.dp.toPx()))
    }
}

@Composable
private fun BoxScope.EqualizerBadge(color: Color) {
    val transition = rememberInfiniteTransition(label = "miniEqualizer")
    val levels = List(3) { index ->
        transition.animateFloat(
            0.25f, 1f,
            infiniteRepeatable(tween(280 + index * 90, easing = LinearEasing), RepeatMode.Reverse),
            label = "miniEq$index"
        )
    }
    Canvas(Modifier.align(Alignment.BottomEnd).offset(2.dp, 2.dp).size(9.dp)) {
        val barWidth = size.width / 5f
        levels.forEachIndexed { index, level ->
            val h = size.height * level.value
            drawRoundRect(
                color,
                topLeft = androidx.compose.ui.geometry.Offset(index * (barWidth + 0.5.dp.toPx()), size.height - h),
                size = androidx.compose.ui.geometry.Size(barWidth, h),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(barWidth / 2f)
            )
        }
    }
}
