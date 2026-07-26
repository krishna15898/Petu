package com.example.petu.feature.investments.domain.ingestion.notification

/**
 * Default set of broker/AMC app packages whose notifications
 * [InvestmentsNotificationListenerServiceImpl] captures, independent of finance's own
 * allowlist (ADR-010) even though bank apps that also send liability/loan statements
 * overlap between the two lists. Best-effort/illustrative package names, not verified
 * against real installs - same caveat as finance's `NotificationSenderAllowlist`.
 * Most AMC communication is SMS-only with no dedicated app, so the default SMS app
 * (checked separately, same as finance) likely matters more than this list in
 * practice - this mainly covers broker apps that post their own trade-confirmation
 * notifications.
 */
object InvestmentsNotificationSenderAllowlist {
    val packages: Set<String> = setOf(
        "com.zerodha.kite3", // Zerodha Kite
        "com.nextbillion.groww", // Groww
        "in.upstox.pro", // Upstox
        "com.paytmmoney", // Paytm Money
        "com.csam.icici.bank.imobile", // ICICI iMobile - also sends loan/credit-card statements
        "com.sbi.SBIFreedomPlus", // SBI YONO - also sends loan/credit-card statements
        "com.snapwork.hdfc", // HDFC Bank - also sends loan/credit-card statements
    )
}
