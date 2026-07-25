package com.example.petu.feature.finance.ui.home

import com.example.petu.feature.finance.data.model.TxnSource

/** Short transparency label for auto-captured transactions - null for manual entries, the expected default case. */
val TxnSource.badgeLabel: String?
    get() = when (this) {
        TxnSource.SMS -> "SMS"
        TxnSource.NOTIFICATION -> "Notif"
        TxnSource.MANUAL -> null
    }
