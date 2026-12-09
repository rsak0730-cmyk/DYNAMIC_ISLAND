package com.ios27.island.service

/** Pure visibility rules shared by window and configuration-change handling. */
object IslandVisibilityPolicy {
    private val bankingPackages = setOf(
        "com.google.android.apps.nbu.paisa.user",
        "com.phonepe.app",
        "net.one97.paytm",
        "com.sbi.lotusintouch",
        "in.org.npci.upiapp",
        "com.csam.icici.bank.imobile",
        "com.snapwork.hdfc"
    )

    fun shouldHide(
        autoHideOnBankingApps: Boolean,
        autoHideInLandscape: Boolean,
        foregroundPackage: String?,
        isLandscape: Boolean
    ): Boolean =
        (autoHideOnBankingApps && foregroundPackage in bankingPackages) ||
            (autoHideInLandscape && isLandscape)
}
