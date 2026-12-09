package com.ios27.island.service

import org.junit.Assert.assertEquals
import org.junit.Test

class BatteryPercentPolicyTest {
    @Test
    fun calculatesPercentForStandardAndroidScale() {
        assertEquals(40, BatteryPercentPolicy.toPercent(level = 40, scale = 100))
    }

    @Test
    fun supportsVendorBatteryScalesAboveOneHundred() {
        assertEquals(80, BatteryPercentPolicy.toPercent(level = 4_000, scale = 5_000))
    }

    @Test
    fun clampsOutOfRangeValuesAndHandlesInvalidScale() {
        assertEquals(100, BatteryPercentPolicy.toPercent(level = 6_000, scale = 5_000))
        assertEquals(0, BatteryPercentPolicy.toPercent(level = -1, scale = 5_000))
        assertEquals(0, BatteryPercentPolicy.toPercent(level = 50, scale = 0))
    }
}
