package com.ios27.island.sound

import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin

/** Procedural 44.1 kHz PCM generator for warm, click-free glass and marimba UI tones. */
object IslandSoundSynth {
    private const val RATE = 44_100
    data class Recipe(val frequencies: DoubleArray, val durationMs: Int, val repeat: Int = 1, val dry: Boolean = false)

    fun writeWav(directory: File, effect: IslandSoundEngine.Effect): String {
        if (!directory.exists()) directory.mkdirs()
        val file = File(directory, "${effect.name.lowercase()}.wav")
        if (file.exists() && file.length() > 44L) return file.absolutePath
        val recipe = recipe(effect)
        val frames = RATE * recipe.durationMs * recipe.repeat / 1000
        val dataBytes = frames * 2
        FileOutputStream(file).use { out ->
            out.write(byteArrayOf('R'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), 'F'.code.toByte()))
            writeLe(out, 36 + dataBytes, 4); out.write("WAVEfmt ".toByteArray(Charsets.US_ASCII)); writeLe(out, 16, 4); writeLe(out, 1, 2); writeLe(out, 1, 2)
            writeLe(out, RATE, 4); writeLe(out, RATE * 2, 4); writeLe(out, 2, 2); writeLe(out, 16, 2); out.write("data".toByteArray(Charsets.US_ASCII)); writeLe(out, dataBytes, 4)
            for (i in 0 until frames) {
                val t = i.toDouble() / RATE
                val localMs = (t * 1000.0) % recipe.durationMs
                val phaseFraction = localMs / recipe.durationMs
                val note = (phaseFraction * recipe.frequencies.size).toInt().coerceAtMost(recipe.frequencies.lastIndex)
                val noteLocal = (phaseFraction * recipe.frequencies.size) % 1.0
                val f0 = recipe.frequencies[note]
                val f1 = recipe.frequencies[(note + 1).coerceAtMost(recipe.frequencies.lastIndex)]
                val glide = f0 + (f1 - f0) * noteLocal
                val attack = (localMs / 8.0).coerceIn(0.0, 1.0)
                val decay = exp(-localMs / if (recipe.dry) 23.0 else recipe.durationMs * 0.60)
                val envelope = attack * decay
                val carrier = sin(2.0 * PI * glide * t) + 0.32 * sin(2.0 * PI * glide * 2.0 * t) + 0.12 * sin(2.0 * PI * glide * 3.0 * t)
                val sample = (carrier * envelope * 7_100.0).toInt().coerceIn(-32768, 32767)
                out.write(sample and 0xff); out.write((sample shr 8) and 0xff)
            }
        }
        return file.absolutePath
    }

    private fun recipe(effect: IslandSoundEngine.Effect): Recipe = when (effect) {
        IslandSoundEngine.Effect.OPEN, IslandSoundEngine.Effect.ISLAND_EXPAND -> Recipe(doubleArrayOf(560.0, 980.0), 90)
        IslandSoundEngine.Effect.CLOSE, IslandSoundEngine.Effect.ISLAND_COLLAPSE -> Recipe(doubleArrayOf(820.0, 460.0), 80)
        IslandSoundEngine.Effect.GESTURE, IslandSoundEngine.Effect.MULTIPLEX_SWIPE -> Recipe(doubleArrayOf(1240.0, 1480.0), 40, dry = true)
        IslandSoundEngine.Effect.NOTIFICATION, IslandSoundEngine.Effect.NOTIFICATION_CHIME -> Recipe(doubleArrayOf(880.0, 1175.0), 200)
        IslandSoundEngine.Effect.OTP_TELEGRAPH -> Recipe(doubleArrayOf(1175.0, 1397.0, 1760.0), 190)
        IslandSoundEngine.Effect.CHARGE_CONNECT -> Recipe(doubleArrayOf(523.0, 659.0, 988.0, 1319.0), 260)
        IslandSoundEngine.Effect.CHARGE_DISCONNECT -> Recipe(doubleArrayOf(659.0, 494.0), 180)
        IslandSoundEngine.Effect.BLUETOOTH_DOCK -> Recipe(doubleArrayOf(698.0, 1047.0), 190)
        IslandSoundEngine.Effect.TIMER_COMPLETE -> Recipe(doubleArrayOf(523.0, 784.0, 1319.0), 190, repeat = 2)
        IslandSoundEngine.Effect.DOWNLOAD_COMPLETE -> Recipe(doubleArrayOf(698.0, 1047.0), 140)
        IslandSoundEngine.Effect.FOCUS_BELL, IslandSoundEngine.Effect.SYSTEM_EVENT -> Recipe(doubleArrayOf(523.0, 1047.0), 320)
        IslandSoundEngine.Effect.LOW_BATTERY_SONAR -> Recipe(doubleArrayOf(659.0, 494.0), 170)
        IslandSoundEngine.Effect.RINGER_WOODBLOCK -> Recipe(doubleArrayOf(784.0), 50, dry = true)
        IslandSoundEngine.Effect.STOPWATCH_LAP -> Recipe(doubleArrayOf(1480.0, 1480.0), 30, dry = true)
        IslandSoundEngine.Effect.SCREEN_TIME_NUDGE -> Recipe(doubleArrayOf(587.0, 523.0), 160)
        IslandSoundEngine.Effect.VOICE_MEMO_START -> Recipe(doubleArrayOf(784.0, 1047.0), 150)
        IslandSoundEngine.Effect.VOICE_MEMO_STOP -> Recipe(doubleArrayOf(1047.0, 784.0), 150)
        IslandSoundEngine.Effect.ACTION_SHUTTER -> Recipe(doubleArrayOf(1650.0, 740.0), 60, dry = true)
        IslandSoundEngine.Effect.ERROR_THUD -> Recipe(doubleArrayOf(490.0, 440.0), 105, dry = true)
    }

    private fun writeLe(out: FileOutputStream, value: Int, count: Int) {
        repeat(count) { out.write((value shr (it * 8)) and 0xff) }
    }
}
