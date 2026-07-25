package com.example.petu.feature.finance.domain.ingestion.notification

/**
 * Default set of bank/UPI/wallet app packages whose notifications
 * [NotificationListenerServiceImpl] captures. Best-effort/illustrative package names,
 * not verified against real installs - compiled-in for now, since a user-editable
 * allowlist only makes sense alongside the Sources settings screen where it can
 * actually be edited (see the SMS-ingestion plan's PR6). Correct/expand this list
 * based on whichever bank/UPI apps are actually installed.
 */
object NotificationSenderAllowlist {
    val packages: Set<String> = setOf(
        "com.google.android.apps.nbu.paisa.user", // Google Pay
        "com.phonepe.app", // PhonePe
        "net.one97.paytm", // Paytm
        "com.csam.icici.bank.imobile", // ICICI iMobile
        "com.sbi.SBIFreedomPlus", // SBI YONO
        "com.axis.mobile", // Axis Mobile
        "com.msf.kbank.mobile", // Kotak Mobile Banking
        "com.snapwork.hdfc", // HDFC Bank
    )
}
