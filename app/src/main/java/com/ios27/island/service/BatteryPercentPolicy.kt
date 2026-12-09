package com.ios27.island.service

/** Converts Android's raw EXTRA_LEVEL / EXTRA_SCALE pair to a display percentage. */
object BatteryPercentPolicy {
    fun toPercent(level: Int, scale: Int): Int {
        if (scale <= 0) return 0
        return (level.coerceIn(0, scale).toLong() * 100L / scale)
            .toInt()
            .coerceIn(0, 100)
    }
}
