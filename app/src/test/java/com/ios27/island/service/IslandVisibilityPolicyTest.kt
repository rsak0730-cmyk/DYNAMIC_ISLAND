package com.ios27.island.service

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class IslandVisibilityPolicyTest {
    @Test
    fun bankingAppStaysHiddenAfterReturningToPortrait() {
        assertTrue(
            IslandVisibilityPolicy.shouldHide(
                autoHideOnBankingApps = true,
                autoHideInLandscape = true,
                foregroundPackage = "com.phonepe.app",
                isLandscape = false
            )
        )
    }

    @Test
    fun disablingBankingRuleRestoresIslandInPortrait() {
        assertFalse(
            IslandVisibilityPolicy.shouldHide(
                autoHideOnBankingApps = false,
                autoHideInLandscape = true,
                foregroundPackage = "com.phonepe.app",
                isLandscape = false
            )
        )
    }

    @Test
    fun landscapeRuleAppliesRegardlessOfApp() {
        assertTrue(
            IslandVisibilityPolicy.shouldHide(
                autoHideOnBankingApps = false,
                autoHideInLandscape = true,
                foregroundPackage = "com.example.reader",
                isLandscape = true
            )
        )
    }
}
