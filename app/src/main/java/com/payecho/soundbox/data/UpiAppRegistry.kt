package com.payecho.soundbox.data

/**
 * Strict allowlist of official Indian UPI and banking apps.
 *
 * Security model:
 * PayEcho ONLY inspects notifications whose exact Android package name matches
 * an entry in this allowlist. It never reads SMS messages or arbitrary third-party
 * app notifications, preventing fake SMS / spoofed-sender payment alerts.
 */
object UpiAppRegistry {

    val allApps: List<UpiAppInfo> = listOf(
        UpiAppInfo(
            packageName = "com.google.android.apps.nbu.paisa.user",
            displayName = "Google Pay",
            shortName = "GPay",
            badgeColorHex = 0xFF1A73E8
        ),
        UpiAppInfo(
            packageName = "com.phonepe.app",
            displayName = "PhonePe",
            shortName = "PhonePe",
            badgeColorHex = 0xFF5F259F
        ),
        UpiAppInfo(
            packageName = "net.one97.paytm",
            displayName = "Paytm",
            shortName = "Paytm",
            badgeColorHex = 0xFF00BAF2
        ),
        UpiAppInfo(
            packageName = "in.org.npci.upiapp",
            displayName = "BHIM UPI",
            shortName = "BHIM",
            badgeColorHex = 0xFF00897B
        ),
        UpiAppInfo(
            packageName = "in.amazon.mShop.android.shopping",
            displayName = "Amazon Pay",
            shortName = "Amazon",
            badgeColorHex = 0xFFFF9900
        ),
        UpiAppInfo(
            packageName = "com.dreamplug.androidapp",
            displayName = "CRED",
            shortName = "CRED",
            badgeColorHex = 0xFF222222
        ),
        UpiAppInfo(
            packageName = "com.naviapp",
            displayName = "Navi UPI",
            shortName = "Navi",
            badgeColorHex = 0xFF00C853
        ),
        UpiAppInfo(
            packageName = "money.super.payments",
            displayName = "super.money",
            shortName = "super",
            badgeColorHex = 0xFF6D28D9
        ),
        UpiAppInfo(
            packageName = "com.whatsapp",
            displayName = "WhatsApp Pay",
            shortName = "WhatsApp",
            badgeColorHex = 0xFF25D366,
            isChatApp = true
        ),
        UpiAppInfo(
            packageName = "com.mobikwik_new",
            displayName = "MobiKwik",
            shortName = "MobiKwik",
            badgeColorHex = 0xFF008CFF,
            defaultEnabled = false
        ),
        UpiAppInfo(
            packageName = "com.freecharge.android",
            displayName = "Freecharge",
            shortName = "Freecharge",
            badgeColorHex = 0xFFE65100,
            defaultEnabled = false
        ),
        UpiAppInfo(
            packageName = "com.sbi.lotusintouch",
            displayName = "YONO SBI",
            shortName = "SBI",
            badgeColorHex = 0xFF280071,
            defaultEnabled = false
        ),
        UpiAppInfo(
            packageName = "com.csam.icici.bank.imobile",
            displayName = "iMobile Pay (ICICI)",
            shortName = "ICICI",
            badgeColorHex = 0xFFB02A30,
            defaultEnabled = false
        ),
        UpiAppInfo(
            packageName = "com.snapwork.hdfc",
            displayName = "HDFC Bank",
            shortName = "HDFC",
            badgeColorHex = 0xFF004C8F,
            defaultEnabled = false
        ),
        UpiAppInfo(
            packageName = "com.axis.mobile",
            displayName = "Axis Mobile",
            shortName = "Axis",
            badgeColorHex = 0xFF97144D,
            defaultEnabled = false
        ),
        UpiAppInfo(
            packageName = "com.msf.kbank.mobile",
            displayName = "Kotak811",
            shortName = "Kotak",
            badgeColorHex = 0xFFED1C24,
            defaultEnabled = false
        )
    )

    private val byPackage: Map<String, UpiAppInfo> = allApps.associateBy { it.packageName }

    fun findByPackage(packageName: String): UpiAppInfo? = byPackage[packageName]

    fun isVerifiedUpiApp(packageName: String): Boolean = byPackage.containsKey(packageName)

    fun defaultEnabledPackages(): Set<String> =
        allApps.filter { it.defaultEnabled }.map { it.packageName }.toSet()
}
