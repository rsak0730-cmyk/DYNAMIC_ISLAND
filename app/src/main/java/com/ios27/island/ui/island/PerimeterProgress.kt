package com.ios27.island.ui.island

import android.graphics.Paint as NativePaint
import android.graphics.Path as NativePath
import android.graphics.PathMeasure as NativePathMeasure
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.drawscope.StrokeCap
import androidx.compose.ui.unit.dp

/** Thin progress trace following the complete rounded stadium perimeter. */
@androidx.compose.runtime.Composable
fun PerimeterProgressStroke(progress: Float, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val inset = 1.4.dp.toPx()
        val rect = RectF(inset, inset, size.width - inset, size.height - inset)
        if (rect.width() <= 0f || rect.height() <= 0f) return@Canvas
        val radius = rect.height() / 2f
        val outline = NativePath().apply { addRoundRect(rect, radius, radius, NativePath.Direction.CW) }
        val measure = NativePathMeasure(outline, false)
        val segment = NativePath()
        val length = measure.length
        measure.getSegment(0f, length * progress.coerceIn(0f, 1f), segment, true)
        val canvas = drawContext.canvas.nativeCanvas
        val track = NativePaint(NativePaint.ANTI_ALIAS_FLAG).apply {
            style = NativePaint.Style.STROKE
            strokeWidth = 2.4.dp.toPx()
            strokeCap = NativePaint.Cap.ROUND
            color = color.copy(alpha = 0.15f).toArgb()
        }
        canvas.drawPath(outline, track)
        track.color = color.copy(alpha = 0.95f).toArgb()
        canvas.drawPath(segment, track)
    }
}
