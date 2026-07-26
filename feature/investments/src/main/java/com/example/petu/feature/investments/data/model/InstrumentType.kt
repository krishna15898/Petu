package com.example.petu.feature.investments.data.model

enum class InstrumentType { BANK_BALANCE, FD, MUTUAL_FUND, STOCK }

val InstrumentType.label: String
    get() = when (this) {
        InstrumentType.BANK_BALANCE -> "Bank balance"
        InstrumentType.FD -> "Fixed deposit"
        InstrumentType.MUTUAL_FUND -> "Mutual fund"
        InstrumentType.STOCK -> "Stock"
    }
