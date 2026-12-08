package com.ios27.island.widgets

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

/** Standalone compact utility suite designed to be hosted in the expanded island or settings preview. */
@Composable
fun IslandMiniWidgets(accent: Color, modifier: Modifier = Modifier) {
    var expression by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    var convertInput by remember { mutableStateOf("1") }
    var conversion by remember { mutableStateOf("Select a conversion") }
    var usdInrRate by remember { mutableStateOf("83.0") }
    var timerSeconds by remember { mutableStateOf(0) }
    var timerRunning by remember { mutableStateOf(false) }
    var coinHeads by remember { mutableStateOf<Boolean?>(null) }
    var diceValue by remember { mutableStateOf<Int?>(null) }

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
            Text("Island Mini Widgets", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text("Calculator · Converters · Arcade · Quick tools", color = Color(0xFFAFB8C3), fontSize = 12.sp)

            Text("${expression.ifBlank { "0" }}${if (answer.isNotBlank()) " = $answer" else ""}", color = accent, fontWeight = FontWeight.SemiBold, fontSize = 20.sp)
            listOf(listOf("7", "8", "9", "÷"), listOf("4", "5", "6", "×"), listOf("1", "2", "3", "-"), listOf("C", "0", ".", "+", "=" )).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { key ->
                        Button(modifier = Modifier.weight(1f), onClick = {
                            when (key) {
                                "C" -> { expression = ""; answer = "" }
                                "=" -> answer = runCatching { DecimalExpression(expression).evaluate().formatNumber() }.getOrElse { "Invalid expression" }
                                else -> { expression = (expression + key).take(48); answer = "" }
                            }
                        }) { Text(key) }
                    }
                }
            }

            Text("Quick convert", color = Color.White, fontWeight = FontWeight.SemiBold)
            OutlinedTextField(convertInput, { convertInput = it.take(20) }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("Value") })
            OutlinedTextField(usdInrRate, { usdInrRate = it.take(12) }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("USD to INR rate (editable)") })
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("USD→INR", "INR→USD", "MB→GB", "km→mi", "°C→°F").forEach { unit ->
                    FilterChip(selected = false, onClick = {
                        val value = convertInput.toDoubleOrNull()
                        conversion = if (value == null) "Enter a valid number" else when (unit) {
                            "USD→INR" -> usdInrRate.toDoubleOrNull()?.let { "₹${(value * it).formatNumber()}" } ?: "Enter a valid rate"
                            "INR→USD" -> usdInrRate.toDoubleOrNull()?.takeIf { it > 0 }?.let { "$${(value / it).formatNumber()}" } ?: "Enter a positive rate"
                            "MB→GB" -> "${(value / 1024.0).formatNumber()} GB"
                            "km→mi" -> "${(value * 0.621371).formatNumber()} mi"
                            else -> "${(value * 9.0 / 5.0 + 32.0).formatNumber()} °F"
                        }
                    }, label = { Text(unit, fontSize = 10.sp) })
                }
            }
            Text(conversion, color = accent, fontWeight = FontWeight.Medium)

            Text("Pong", color = Color.White, fontWeight = FontWeight.SemiBold)
            IslandPong(accent)

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Button(onClick = { diceValue = (1..6).random() }) { Text(diceValue?.let { "🎲 $it" } ?: "Roll die") }
                Button(onClick = { coinHeads = listOf(true, false).random() }) { Text(coinHeads?.let { if (it) "Heads" else "Tails" } ?: "Flip coin") }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(5, 15, 25).forEach { minutes ->
                    FilterChip(selected = timerRunning && timerSeconds == minutes * 60, onClick = {
                        timerSeconds = minutes * 60
                        timerRunning = true
                    }, label = { Text("${minutes}m focus") })
                }
                if (timerSeconds > 0) Text("%02d:%02d".format(timerSeconds / 60, timerSeconds % 60), color = accent, modifier = Modifier.align(Alignment.CenterVertically))
            }
            if (timerRunning) Button(onClick = { timerRunning = false }) { Text("Pause focus timer") }

            Text("Subtitle strip · type or paste captured text", color = Color.White, fontWeight = FontWeight.SemiBold)
            var subtitle by remember { mutableStateOf("") }
            OutlinedTextField(subtitle, { subtitle = it.take(240) }, modifier = Modifier.fillMaxWidth(), label = { Text("Subtitle text") })
            Text(subtitle.ifBlank { "Waiting for subtitle text" }, color = Color(0xFFE8EDF3), fontSize = 14.sp)
            Text("Live SpeechRecognizer capture/translation requires microphone permission and a translation provider; this view only renders text supplied to it.", color = Color(0xFF8994A2), fontSize = 10.sp)
        }
    }
}

@Composable
private fun IslandPong(accent: Color) {
    var ballX by remember { mutableStateOf(0.5f) }
    var ballY by remember { mutableStateOf(0.35f) }
    var vx by remember { mutableStateOf(0.33f) }
    var vy by remember { mutableStateOf(0.38f) }
    var paddleX by remember { mutableStateOf(0.5f) }
    val bricks = remember { mutableStateListOf<Boolean>().apply { repeat(18) { add(true) } } }

    LaunchedEffect(Unit) {
        var last = 0L
        while (true) {
            val now = androidx.compose.runtime.withFrameNanos { it }
            if (last != 0L) {
                val dt = ((now - last) / 1_000_000_000f).coerceIn(0f, 0.04f)
                var x = ballX + vx * dt
                var y = ballY + vy * dt
                var dx = vx; var dy = vy
                if (x < 0.025f || x > 0.975f) { dx = -dx; x = x.coerceIn(0.025f, 0.975f) }
                if (y < 0.04f) { dy = abs(dy); y = 0.04f }
                if (y > 0.82f && y < 0.92f && abs(x - paddleX) < 0.15f) { dy = -abs(dy); dx += (x - paddleX) * 0.5f }
                if (y > 1.08f) { x = 0.5f; y = 0.35f; dx = 0.33f; dy = 0.38f }
                if (y < 0.3f) {
                    val col = (x * 6).toInt().coerceIn(0, 5)
                    val row = (y / 0.1f).toInt().coerceIn(0, 2)
                    val index = row * 6 + col
                    if (bricks[index]) { bricks[index] = false; dy = abs(dy) }
                    if (bricks.none { it }) repeat(18) { bricks[it] = true }
                }
                ballX = x; ballY = y; vx = dx; vy = dy
            }
            last = now
        }
    }

    Canvas(
        Modifier.fillMaxWidth().height(118.dp).clip(RoundedCornerShape(14.dp))
            .pointerInput(Unit) { detectDragGestures { change, _ -> paddleX = (change.position.x / size.width).coerceIn(0.08f, 0.92f) } }
    ) {
        drawRoundRect(Color(0xFF070B12), size = size, cornerRadius = androidx.compose.ui.geometry.CornerRadius(18f))
        val bw = size.width / 7f; val bh = size.height * 0.075f
        bricks.forEachIndexed { i, active -> if (active) {
            val col = i % 6; val row = i / 6
            drawRoundRect(accent.copy(alpha = 0.72f), Offset(col * bw + 3f, row * bh + 3f), androidx.compose.ui.geometry.Size(bw - 6f, bh - 5f), androidx.compose.ui.geometry.CornerRadius(5f))
        } }
        drawRoundRect(Color.White, Offset((paddleX * size.width - size.width * 0.09f).coerceIn(0f, size.width * 0.82f), size.height * 0.88f), androidx.compose.ui.geometry.Size(size.width * 0.18f, 5.dp.toPx()), androidx.compose.ui.geometry.CornerRadius(8f))
        drawCircle(accent, 5.dp.toPx(), Offset(ballX * size.width, ballY * size.height))
    }
}

private class DecimalExpression(private val input: String) {
    private var index = 0
    fun evaluate(): Double { val result = expression(); skip(); require(index == input.length && result.isFinite()); return result }
    private fun expression(): Double {
        var value = term()
        while (true) {
            skip()
            value = when (peek()) { '+' -> { index++; value + term() }; '-' -> { index++; value - term() }; else -> return value }
        }
    }
    private fun term(): Double {
        var value = factor()
        while (true) {
            skip()
            value = when (peek()) {
                '×', '*' -> { index++; value * factor() }
                '÷', '/' -> { index++; val divisor = factor(); require(divisor != 0.0); value / divisor }
                else -> return value
            }
        }
    }
    private fun factor(): Double {
        skip()
        if (peek() == '+') { index++; return factor() }
        if (peek() == '-') { index++; return -factor() }
        if (peek() == '(') { index++; val value = expression(); skip(); require(peek() == ')'); index++; return value }
        val start = index
        while (peek()?.let { it.isDigit() || it == '.' } == true) index++
        require(index > start)
        return input.substring(start, index).toDouble()
    }
    private fun skip() { while (peek()?.isWhitespace() == true) index++ }
    private fun peek(): Char? = input.getOrNull(index)
}

private fun Double.formatNumber(): String = if (isFinite()) String.format(java.util.Locale.US, "%.4f", this).trimEnd('0').trimEnd('.') else "Invalid"
