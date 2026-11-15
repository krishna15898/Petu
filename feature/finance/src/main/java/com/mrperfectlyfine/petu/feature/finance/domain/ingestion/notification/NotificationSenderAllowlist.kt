package com.mrperfectlyfine.petu.feature.finance.domain.ingestion.notification

/** Known finance packages seed the editable defaults; they never limit capture. */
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
        "com.hdfcbank.mobilebanking",
        "com.sbi.lotusintouch",
        "in.org.npci.upiapp", // BHIM
        "com.dreamplug.androidapp", // CRED
        "com.samsung.android.spay",
        "com.samsung.android.spaymini",
        "com.paypal.android.p2pmobile",
        "com.mobikwik_new",
        "com.freecharge.android",
    )
}
