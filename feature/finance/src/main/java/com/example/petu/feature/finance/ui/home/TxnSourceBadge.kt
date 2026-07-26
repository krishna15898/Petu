package com.example.petu.feature.finance.ui.home

import com.example.petu.feature.finance.data.model.Txn
import com.example.petu.feature.finance.data.model.TxnSource

/** Short transparency label for auto-captured transactions - null for manual entries, the expected default case. */
val TxnSource.badgeLabel: String?
    get() = when (this) {
        TxnSource.SMS -> "SMS"
        TxnSource.NOTIFICATION -> "Notif"
        TxnSource.MANUAL -> null
    }

/** [Txn.sourceApp] (the specific capturing app, e.g. "Google Pay") when known, falling back to the coarser [TxnSource.badgeLabel] - null for manual entries either way. */
val Txn.displayBadge: String?
    get() = sourceApp ?: source.badgeLabel
